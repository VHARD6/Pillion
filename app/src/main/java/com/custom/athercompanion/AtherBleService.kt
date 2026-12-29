package com.custom.athercompanion

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.view.KeyEvent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList

@SuppressLint("MissingPermission")
class AtherBleService : Service() {

    companion object {
        const val CHANNEL_ID = "ather_companion_ble"
        const val NOTIF_ID = 1001
        const val ACTION_START = "com.custom.athercompanion.START"
        const val ACTION_STOP = "com.custom.athercompanion.STOP"
        const val EXTRA_KEY = "pairing_key"
        const val EXTRA_PAIRING_MODE = "pairing_mode"
        const val EXTRA_AUTO_FALLBACK = "auto_fallback"

        @Volatile
        var instance: AtherBleService? = null

        val callDeclineManager = CallDeclineManager()

        val logs = CopyOnWriteArrayList<String>()
        var onStateChanged: (() -> Unit)? = null
        @Volatile
        var tileStateListener: (() -> Unit)? = null
        @Volatile
        var lastRxCmd: Int = -1
        @Volatile
        var onRxCommand: ((Int) -> Unit)? = null
        @Volatile
        var onTxAck: ((UUID, Int) -> Unit)? = null
        @Volatile
        var isProbeActive: Boolean = false

        var isRunning = false
            private set
        var isScooterConnected = false
            private set
        var connectedDeviceName: String = "Not connected"
            private set
        var activeAdvertiseLabel: String = ""
            private set

        private val uiHandler = Handler(Looper.getMainLooper())
        private val logTimeFormat = ThreadLocal.withInitial { SimpleDateFormat("HH:mm:ss", Locale.US) }

        fun notifyUiListeners() {
            uiHandler.post {
                onStateChanged?.invoke()
                tileStateListener?.invoke()
            }
        }

        fun log(msg: String) {
            android.util.Log.d("AtherCompanion", msg)
            val ts = logTimeFormat.get()?.format(Date()) ?: "00:00:00"
            logs.add("[$ts] $msg")
            if (logs.size > 60) logs.removeAt(0)
            notifyUiListeners()
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var bluetoothManager: BluetoothManager
    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var scanner: BluetoothLeScanner? = null
    private var connectedDevice: BluetoothDevice? = null
    private var serviceIndex = 0
    private var negotiatedMtu = 23
    private var handshakeRetries = 0
    @Volatile
    private var isBonding = false
    @Volatile
    private var scooterAsleep = false

    private data class TxItem(val serviceUuid: UUID, val payload: ByteArray, val replaceable: Boolean = false)
    private val txQueue = ConcurrentLinkedQueue<TxItem>()
    private val subscribedServices = java.util.concurrent.ConcurrentHashMap.newKeySet<UUID>()
    @Volatile
    private var lastTxServiceUuid: UUID? = null
    @Volatile
    private var isSending = false

    fun isServiceSubscribed(serviceUuid: UUID): Boolean = subscribedServices.contains(serviceUuid)

    private var pairingKey: String = ""
    private var isPairingMode: Boolean = true
    private var autoFallback: Boolean = true

    private data class AdvCandidate(val label: String, val key: String, val token: String, val timeoutMs: Int, val isAes: Boolean)
    private var advCandidates: List<AdvCandidate> = emptyList()
    private var advCycleIndex = 0
    private val seenScanAddresses = HashSet<String>()

    private val bondReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_PAIRING_REQUEST -> {
                    val dev = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val variant = intent.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1)
                    log("PAIRING_REQUEST from ${dev?.name ?: dev?.address} (variant=$variant)")
                    isBonding = true
                    mainHandler.removeCallbacks(cycleRunnable)
                    mainHandler.removeCallbacks(handshakeRunnable)
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val dev = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
                    val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, -1)
                    val prev = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, -1)
                    when (state) {
                        BluetoothDevice.BOND_BONDING -> {
                            isBonding = true
                            mainHandler.removeCallbacks(cycleRunnable)
                            mainHandler.removeCallbacks(handshakeRunnable)
                            log("Bonding with ${dev.name ?: dev.address}... Accept on phone & scooter!")
                        }
                        BluetoothDevice.BOND_BONDED -> {
                            isBonding = false
                            val currentKey = advCandidates.getOrNull(advCycleIndex)?.key ?: pairingKey
                            log("BONDED with ${dev.name ?: dev.address}! Switching to Reconnect-AES('$currentKey')")
                            getSharedPreferences("ather_companion", MODE_PRIVATE).edit()
                                .putString("key", currentKey)
                                .putBoolean("pairing_mode", false)
                                .apply()
                            // Match BLEServerService.h: reset GATT & switch to AES reconnect token
                            pairingKey = currentKey
                            isPairingMode = false
                            autoFallback = true
                            mainHandler.postDelayed({
                                if (isRunning) {
                                    startFallbackCycle()
                                }
                            }, 400)
                        }
                        BluetoothDevice.BOND_NONE -> {
                            isBonding = false
                            if (prev == BluetoothDevice.BOND_BONDING) {
                                log("Bonding FAILED/canceled with ${dev.name ?: dev.address}")
                                if (isRunning && autoFallback) {
                                    mainHandler.postDelayed({ cycleNextAdvertisement() }, 1000)
                                }
                            }
                        }
                    }
                }
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                    if (state == BluetoothAdapter.STATE_OFF) {
                        log("Bluetooth turned OFF")
                        stopBle()
                    }
                }
            }
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            log("BLE Advertising active: $activeAdvertiseLabel")
        }

        override fun onStartFailure(errorCode: Int) {
            val reason = when (errorCode) {
                ADVERTISE_FAILED_DATA_TOO_LARGE -> "DATA_TOO_LARGE"
                ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "TOO_MANY_ADVERTISERS (force-stop official Ather app!)"
                ADVERTISE_FAILED_ALREADY_STARTED -> "ALREADY_STARTED"
                ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "FEATURE_UNSUPPORTED"
                else -> "ERR_$errorCode"
            }
            log("BLE Advertising FAILED: $reason")
            if (autoFallback && isRunning && connectedDevice == null && !isBonding) {
                mainHandler.postDelayed({ cycleNextAdvertisement() }, 2000)
            }
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val dev = result?.device ?: return
            val name = dev.name ?: result.scanRecord?.deviceName ?: ""
            val addr = dev.address ?: return
            if (seenScanAddresses.add(addr)) {
                if (isKnownScooterName(name)) {
                    log("SCANNER FOUND SCOOTER: '$name' ($addr) RSSI=${result.rssi}")
                }
            }
        }
    }

    private fun isKnownScooterName(name: String): Boolean =
        name.contains("Ather", true) ||
            name.contains("Rizta", true) ||
            name.contains("450", true) ||
            name.contains("Konarc", true)

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onServiceAdded(status: Int, service: BluetoothGattService?) {
            val ok = status == BluetoothGatt.GATT_SUCCESS
            log("GATT service added [${service?.uuid?.toString()?.take(8)}]: ok=$ok")
            if (ok) {
                serviceIndex++
                if (serviceIndex < AtherBleProtocol.SERVICES_ORDERED.size) {
                    addNextService()
                } else {
                    log("All 5 GATT services ready.")
                    if (!adoptAlreadyConnectedScooter()) {
                        startFallbackCycle()
                        startPassiveScan()
                    }
                }
            }
        }

        override fun onConnectionStateChange(device: BluetoothDevice?, status: Int, newState: Int) {
            val name = device?.name ?: device?.address ?: "Unknown"
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedDevice = device
                    connectedDeviceName = name
                    negotiatedMtu = 23
                    handshakeRetries = 0
                    scooterAsleep = false
                    mainHandler.removeCallbacks(cycleRunnable)
                    stopPassiveScan()
                    try {
                        advertiser?.stopAdvertising(advertiseCallback)
                    } catch (_: Exception) {
                    }
                    val bonded = device?.bondState == BluetoothDevice.BOND_BONDED
                    log("Scooter GATT CONNECTED: $name (addr=${device?.address}, bonded=$bonded, status=$status)")
                    updateNotification("Connecting to $name...")
                    if (!isBonding && bonded) {
                        mainHandler.removeCallbacks(handshakeRunnable)
                        mainHandler.postDelayed(handshakeRunnable, 3500)
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    log("Scooter GATT DISCONNECTED: $name (status=$status)")
                    if (connectedDevice == null || device?.address == connectedDevice?.address) {
                        connectedDevice = null
                        isScooterConnected = false
                        scooterAsleep = false
                        handshakeRetries = 0
                        connectedDeviceName = "Disconnected"
                        negotiatedMtu = 23
                        txQueue.clear()
                        subscribedServices.clear()
                        lastTxServiceUuid = null
                        isSending = false
                        mainHandler.removeCallbacks(handshakeRunnable)
                        mainHandler.removeCallbacks(handshakeRetryRunnable)
                        mainHandler.removeCallbacks(txTimeoutRunnable)
                        updateNotification("Waiting for scooter...")
                        if (isRunning && !isBonding) {
                            mainHandler.removeCallbacks(cycleRunnable)
                            mainHandler.postDelayed({
                                if (isRunning && connectedDevice == null && !isBonding) {
                                    startFallbackCycle()
                                }
                            }, 1200)
                        }
                        mainHandler.post { onStateChanged?.invoke() }
                    }
                }
            }
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice?,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic?
        ) {
            if (device != null) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, byteArrayOf())
            }
        }

        override fun onDescriptorReadRequest(
            device: BluetoothDevice?,
            requestId: Int,
            offset: Int,
            descriptor: BluetoothGattDescriptor?
        ) {
            if (device != null) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, byteArrayOf(0x01, 0x00))
            }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice?,
            requestId: Int,
            descriptor: BluetoothGattDescriptor?,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            if (responseNeeded && device != null) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            }
            val svcUuid = descriptor?.characteristic?.service?.uuid
            val enabled = value == null || value.isEmpty() || (value[0].toInt() and 0x01) != 0
            if (svcUuid != null) {
                if (enabled) subscribedServices.add(svcUuid) else subscribedServices.remove(svcUuid)
            }
            log("CCCD ${if (enabled) "subscribed" else "unsubscribed"} on svc=${svcUuid?.toString()?.take(8)}")
            if (device != null && connectedDevice == null) {
                connectedDevice = device
            }
            if (!isBonding && enabled) {
                mainHandler.removeCallbacks(handshakeRunnable)
                mainHandler.postDelayed(handshakeRunnable, 1500)
            }
        }

        override fun onMtuChanged(device: BluetoothDevice?, mtu: Int) {
            negotiatedMtu = mtu
            log("MTU negotiated: $mtu (device=${device?.name ?: device?.address})")
            if (mtu <= 450) {
                log("Fallback: allowing MTU=$mtu (official app rejects <= 450)")
            }
            if (device != null) {
                connectedDevice = device
                if (!isBonding) {
                    mainHandler.removeCallbacks(handshakeRunnable)
                    mainHandler.postDelayed(handshakeRunnable, 700)
                }
            }
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice?,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic?,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            if (device != null && connectedDevice == null) {
                connectedDevice = device
            }
            if (responseNeeded && device != null) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            }
            if (value == null) return
            if (value.size == 1) {
                handleScooterCommand(value[0].toInt() and 0xFF)
            } else {
                val text = String(value, Charsets.UTF_8)
                log("RX multi-byte (${value.size}B): $text")
                enqueue(7, true)
            }
        }

        override fun onNotificationSent(device: BluetoothDevice?, status: Int) {
            mainHandler.removeCallbacks(handshakeRetryRunnable)
            mainHandler.removeCallbacks(txTimeoutRunnable)
            val ackSvc = lastTxServiceUuid
            if (ackSvc != null) {
                val ackCb = onTxAck
                if (ackCb != null) {
                    mainHandler.post { ackCb(ackSvc, status) }
                }
            }
            if (status == BluetoothGatt.GATT_SUCCESS) {
                consecutiveTxFailures = 0
                if (!isScooterConnected) {
                    isScooterConnected = true
                    connectedDeviceName = device?.name ?: device?.address ?: "Ather Scooter"
                    getSharedPreferences("ather_companion", MODE_PRIVATE).edit()
                        .putLong("last_synced_ms", System.currentTimeMillis())
                        .putString("last_synced_name", connectedDeviceName)
                        .apply()
                    val subLabels = listOf(
                        AtherBleProtocol.SERVICE_A to "A(call/toast)",
                        AtherBleProtocol.SERVICE_B to "B(music)",
                        AtherBleProtocol.SERVICE_C to "C(WA)",
                        AtherBleProtocol.SERVICE_D to "D(TBT)",
                        AtherBleProtocol.SERVICE_E to "E(voice)"
                    ).filter { subscribedServices.contains(it.first) }.joinToString(",") { it.second }.ifEmpty { "none yet" }
                    log("Handshake ACK! Connected to $connectedDeviceName (MTU=$negotiatedMtu, subscribed=[$subLabels])")
                    updateNotification("Connected to $connectedDeviceName")
                    mainHandler.postDelayed({
                        if (isScooterConnected) {
                            AtherNotificationListener.syncCurrentMedia()
                            OfflineNavEngine.onScooterReconnected()
                        }
                    }, 250)
                    mainHandler.post { onStateChanged?.invoke() }
                }
            } else {
                consecutiveTxFailures++
                log("Notification send status=$status ($consecutiveTxFailures/3)")
                if (consecutiveTxFailures >= 3 && device != null) {
                    consecutiveTxFailures = 0
                    log("Repeated async TX failure — resetting stale GATT link...")
                    try {
                        gattServer?.cancelConnection(device)
                    } catch (_: Exception) {
                    }
                    connectedDevice = null
                    isScooterConnected = false
                    subscribedServices.clear()
                    txQueue.clear()
                    isSending = false
                    if (isRunning && !isBonding) {
                        mainHandler.postDelayed({ startFallbackCycle() }, 800)
                    }
                    return
                }
            }
            isSending = false
            if (ExperimentalPrefs.isQueueCoalesceEnabled(this@AtherBleService) && txQueue.isNotEmpty()) {
                mainHandler.removeCallbacks(delayedDrainRunnable)
                mainHandler.postDelayed(delayedDrainRunnable, 100L)
            } else {
                drainQueue()
            }
        }
    }

    private val delayedDrainRunnable = Runnable {
        drainQueue()
    }

    fun hasSmsPermission(): Boolean {
        return checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED
    }

    private val handshakeRunnable: Runnable = Runnable {
        val dev = connectedDevice ?: return@Runnable
        if (isBonding) return@Runnable
        val btName = dev.name ?: dev.address ?: "Ather"
        val smsGranted = hasSmsPermission()
        log("Sending handshake t=0 to $btName (MTU=$negotiatedMtu, smsPermission=$smsGranted)...")
        enqueue(0, AtherBleProtocol.buildHandshakeData(btName, smsGranted))
        mainHandler.removeCallbacks(handshakeRetryRunnable)
        mainHandler.postDelayed(handshakeRetryRunnable, 2200)
    }

    private val handshakeRetryRunnable: Runnable = Runnable {
        val dev = connectedDevice
        if (!isScooterConnected && dev != null && !isBonding) {
            if (handshakeRetries < 3) {
                handshakeRetries++
                isSending = false
                log("Fallback: retrying handshake t=0 (attempt $handshakeRetries)...")
                handshakeRunnable.run()
            } else {
                log("Handshake timed out — resetting stale GATT link & re-advertising...")
                try {
                    gattServer?.cancelConnection(dev)
                } catch (_: Exception) {
                }
                connectedDevice = null
                isScooterConnected = false
                isSending = false
                txQueue.clear()
                if (isRunning) {
                    startFallbackCycle()
                }
            }
        }
    }

    private val cycleRunnable = Runnable {
        if (isRunning && connectedDevice == null && !isBonding && autoFallback) {
            cycleNextAdvertisement()
        }
    }

    private val txTimeoutRunnable: Runnable = Runnable {
        if (isSending) {
            isSending = false
            drainQueue()
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        createNotificationChannel()
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_PAIRING_REQUEST)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        registerReceiver(bondReceiver, filter)
    }

    private var searchStartedAtMs = 0L
    private val stopScanRunnable = Runnable { stopPassiveScan() }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = getSharedPreferences("ather_companion", MODE_PRIVATE)
        when (intent?.action) {
            ACTION_STOP -> {
                prefs.edit().putBoolean("service_active", false).apply()
                OfflineNavEngine.stopNavigation()
                stopBle()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (intent == null && !prefs.getBoolean("service_active", false)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                pairingKey = intent?.getStringExtra(EXTRA_KEY)?.takeIf { it.isNotBlank() }
                    ?: prefs.getString("key", "")?.trim().orEmpty()
                isPairingMode = if (intent?.hasExtra(EXTRA_PAIRING_MODE) == true) {
                    intent.getBooleanExtra(EXTRA_PAIRING_MODE, false)
                } else {
                    prefs.getBoolean("pairing_mode", false)
                }
                autoFallback = intent?.getBooleanExtra(EXTRA_AUTO_FALLBACK, true) ?: true
                searchStartedAtMs = System.currentTimeMillis()
                prefs.edit().putBoolean("service_active", true).apply()
                startForeground(NOTIF_ID, buildNotification("Starting BLE bridge..."))
                startBle()
                return START_STICKY
            }
        }
    }

    private fun adoptAlreadyConnectedScooter(): Boolean {
        return try {
            val connected = bluetoothManager.getConnectedDevices(BluetoothProfile.GATT_SERVER)
            val scooter = connected.firstOrNull { dev ->
                isKnownScooterName(dev.name ?: "")
            } ?: connected.firstOrNull { it.bondState == BluetoothDevice.BOND_BONDED }
                ?: return false

            val name = scooter.name ?: scooter.address ?: "Ather Scooter"
            log("Recovered already-connected scooter ($name) — poking link & syncing music/nav!")
            connectedDevice = scooter
            connectedDeviceName = name
            scooterAsleep = false
            handshakeRetries = 0
            consecutiveTxFailures = 0
            updateNotification("Re-syncing $name...")
            mainHandler.removeCallbacks(handshakeRunnable)
            mainHandler.postDelayed({
                if (connectedDevice?.address == scooter.address) {
                    enqueue(0, AtherBleProtocol.buildHandshakeData(name, hasSmsPermission()))
                    enqueue(7, true)
                    AtherNotificationListener.syncCurrentMedia()
                    OfflineNavEngine.onScooterReconnected()
                }
            }, 350)
            true
        } catch (e: Exception) {
            log("adoptAlreadyConnectedScooter err: ${e.message}")
            false
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(bondReceiver)
        } catch (_: Exception) {
        }
        stopBle()
        instance = null
        super.onDestroy()
    }

    private fun startBle() {
        stopBle()
        val adapter: BluetoothAdapter? = bluetoothManager.adapter
        if (adapter == null || !adapter.isEnabled) {
            log("Bluetooth is OFF! Turn on Bluetooth and retry.")
            return
        }

        val bondedAther: List<BluetoothDevice> = try {
            adapter.bondedDevices?.filter { dev ->
                isKnownScooterName(dev.name ?: "")
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
        if (bondedAther.isNotEmpty()) {
            log("Bonded scooters found: ${bondedAther.joinToString { dev -> "${dev.name}(${dev.address})" }}")
            // If already bonded, prefer AES reconnect first
            if (isPairingMode && autoFallback) {
                isPairingMode = false
                log("Scooter already bonded — prioritizing Reconnect-AES (+ pairing fallback).")
            }
        } else {
            log("No bonded Ather/Rizta/Konarc found in Android BT settings.")
        }

        isRunning = true
        serviceIndex = 0
        gattServer = bluetoothManager.openGattServer(this, gattServerCallback)
        if (gattServer == null) {
            log("Failed to open BluetoothGattServer")
            isRunning = false
            return
        }
        addNextService()
        updateNotification("Waiting for scooter...")
        mainHandler.post { onStateChanged?.invoke() }
    }

    private fun addNextService() {
        val uuid = AtherBleProtocol.SERVICES_ORDERED[serviceIndex]
        val service = BluetoothGattService(uuid, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val props = BluetoothGattCharacteristic.PROPERTY_READ or
            BluetoothGattCharacteristic.PROPERTY_WRITE or
            BluetoothGattCharacteristic.PROPERTY_NOTIFY
        val perms = BluetoothGattCharacteristic.PERMISSION_READ or
            BluetoothGattCharacteristic.PERMISSION_WRITE

        for (charUuid in listOf(AtherBleProtocol.CHAR_TX, AtherBleProtocol.CHAR_RX)) {
            val ch = BluetoothGattCharacteristic(charUuid, props, perms)
            ch.addDescriptor(
                BluetoothGattDescriptor(
                    AtherBleProtocol.CCCD_UUID,
                    BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
                )
            )
            service.addCharacteristic(ch)
        }
        gattServer?.addService(service)
    }

    private fun startFallbackCycle() {
        val maxKeyLen = if (ExperimentalPrefs.isFlexKeyLenEnabled(this)) 16 else 11
        val raw = pairingKey.replace("\\s".toRegex(), "").take(maxKeyLen)
        val keys = linkedSetOf<String>().apply {
            if (raw.isNotEmpty()) add(raw)
            add("Ather")
        }
        val list = mutableListOf<AdvCandidate>()
        if (isPairingMode) {
            for (k in keys) {
                list += AdvCandidate("Pairing('$k')", k, k, 0, false)
                if (autoFallback) {
                    list += AdvCandidate("Reconnect-AES('$k')", k, AtherBleProtocol.encryptReconnectKey(k), 0, true)
                } else {
                    break
                }
            }
        } else {
            for (k in keys) {
                list += AdvCandidate("Reconnect-AES('$k')", k, AtherBleProtocol.encryptReconnectKey(k), 0, true)
                if (autoFallback) {
                    list += AdvCandidate("Pairing('$k')", k, k, 0, false)
                } else {
                    break
                }
            }
        }
        advCandidates = list
        advCycleIndex = 0
        advertiseCurrentCandidate()
    }

    private fun cycleNextAdvertisement() {
        if (advCandidates.isEmpty() || !isRunning || connectedDevice != null || isBonding) return
        advCycleIndex = (advCycleIndex + 1) % advCandidates.size
        advertiseCurrentCandidate()
    }

    private fun advertiseCurrentCandidate() {
        val adapter = bluetoothManager.adapter ?: return
        advertiser = adapter.bluetoothLeAdvertiser
        if (advertiser == null) {
            log("Device does not support BLE Advertising!")
            return
        }
        try {
            advertiser?.stopAdvertising(advertiseCallback)
        } catch (_: Exception) {
        }

        val candidate = advCandidates[advCycleIndex]
        activeAdvertiseLabel = candidate.label

        val phoneName = adapter.name ?: ""
        val includeName = (phoneName.toByteArray().size + candidate.token.toByteArray().size) < 19

        val elapsedMs = System.currentTimeMillis() - searchStartedAtMs
        val deepIdle = elapsedMs >= 60_000L
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(
                if (deepIdle) AdvertiseSettings.ADVERTISE_MODE_LOW_POWER
                else AdvertiseSettings.ADVERTISE_MODE_BALANCED
            )
            .setConnectable(true)
            .setTimeout(candidate.timeoutMs)
            .setTxPowerLevel(
                if (deepIdle) AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM
                else AdvertiseSettings.ADVERTISE_TX_POWER_HIGH
            )
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(includeName)
            .setIncludeTxPowerLevel(true)
            .addServiceData(AtherBleProtocol.ADV_SERVICE_DATA_UUID, candidate.token.toByteArray(Charsets.UTF_8))
            .build()

        log("Trying ${candidate.label} -> 0xFFA0='${candidate.token}' (power=${if (deepIdle) "LOW" else "BAL"})")
        try {
            advertiser?.startAdvertising(settings, data, advertiseCallback)
        } catch (e: Exception) {
            log("Advertise start error: ${e.javaClass.simpleName}: ${e.message}")
        }

        mainHandler.removeCallbacks(cycleRunnable)
        if (autoFallback && advCandidates.size > 1) {
            mainHandler.postDelayed(cycleRunnable, if (deepIdle) 25_000L else 12_000L)
        }
        mainHandler.post { onStateChanged?.invoke() }
    }

    private fun startPassiveScan() {
        val adapter = bluetoothManager.adapter ?: return
        scanner = adapter.bluetoothLeScanner ?: return
        seenScanAddresses.clear()
        try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
                .build()
            scanner?.startScan(null, settings, scanCallback)
            log("BLE Scanner active (low-power, 20s window)")
            mainHandler.removeCallbacks(stopScanRunnable)
            mainHandler.postDelayed(stopScanRunnable, 20_000L)
        } catch (e: Exception) {
            log("Scanner start error: ${e.message}")
        }
    }

    private fun stopPassiveScan() {
        mainHandler.removeCallbacks(stopScanRunnable)
        try {
            scanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
    }

    private fun stopBle() {
        isRunning = false
        isScooterConnected = false
        isBonding = false
        scooterAsleep = false
        activeAdvertiseLabel = ""
        mainHandler.removeCallbacks(handshakeRunnable)
        mainHandler.removeCallbacks(handshakeRetryRunnable)
        mainHandler.removeCallbacks(cycleRunnable)
        mainHandler.removeCallbacks(txTimeoutRunnable)
        mainHandler.removeCallbacks(delayedDrainRunnable)
        mainHandler.removeCallbacks(stopScanRunnable)
        stopPassiveScan()
        try {
            advertiser?.stopAdvertising(advertiseCallback)
        } catch (_: Exception) {
        }
        try {
            connectedDevice?.let { gattServer?.cancelConnection(it) }
            gattServer?.close()
        } catch (_: Exception) {
        }
        gattServer = null
        connectedDevice = null
        txQueue.clear()
        subscribedServices.clear()
        lastTxServiceUuid = null
        isSending = false
        notifyUiListeners()
    }

    fun sendToastMessage(text: String): Boolean {
        val trimmed = text.trim()
        if (!DashIconProbe.isValidToastMessage(trimmed)) {
            log("Toast rejected: empty or exceeds Ather t=9 byte limit (500B)")
            return false
        }
        if (connectedDevice == null || scooterAsleep) {
            log("Toast skipped: scooter disconnected or asleep")
            return false
        }
        enqueue(9, """{"message":"${AtherBleProtocol.escapeJson(trimmed)}"}""")
        return true
    }

    fun enqueue(t: Int, data: Any) {
        if (connectedDevice == null) {
            log("Cannot send t=$t: no scooter connected")
            return
        }
        if (scooterAsleep && t != 0) return
        if (t == 3 && ExperimentalPrefs.isQueueCoalesceEnabled(this) && txQueue.size > 3) {
            log("Queue coalesce: dropped t=3 album art (queue=${txQueue.size})")
            return
        }
        val payload = AtherBleProtocol.wrapPayload(t, data)
        val svcUuid = AtherBleProtocol.serviceForType(t)
        if (t == 6 && !subscribedServices.contains(svcUuid)) {
            val now = System.currentTimeMillis()
            if (now - lastTbtUnsubWarnAtMs > 15_000L) {
                lastTbtUnsubWarnAtMs = now
                log("WARNING: Scooter did not subscribe to TBT (SERVICE_D) — check AtherStack Pro or firmware!")
            }
        }
        val replaceable = when (t) {
            2 -> true
            6 -> {
                val p = String(payload, Charsets.UTF_8)
                // Never drop session init/stop (i=0), arrival (i=2), or reroute (i=3)
                !p.contains(""""i":0""") && !p.contains(""""i":2""") && !p.contains(""""i":3""")
            }
            else -> false
        }
        if (replaceable) {
            txQueue.removeAll { it.serviceUuid == svcUuid && it.replaceable }
        }
        while (txQueue.size >= 12) {
            val drop = txQueue.firstOrNull { it.replaceable } ?: txQueue.peek()
            if (drop != null) txQueue.remove(drop) else break
        }
        txQueue.offer(TxItem(svcUuid, payload, replaceable = replaceable))
        drainQueue()
    }

    /** Sends a single diagnostic packet on an explicit GATT service UUID using the standard queue. */
    fun enqueueOnService(serviceUuid: UUID, t: Int, data: Any): Boolean {
        if (connectedDevice == null) {
            log("Probe skipped (t=$t): no scooter connected")
            return false
        }
        if (scooterAsleep) {
            log("Probe skipped (t=$t): scooter asleep")
            return false
        }
        val payload = AtherBleProtocol.wrapPayload(t, data)
        while (txQueue.size >= 12) {
            val drop = txQueue.firstOrNull { it.replaceable } ?: txQueue.peek()
            if (drop != null) txQueue.remove(drop) else break
        }
        txQueue.offer(TxItem(serviceUuid, payload, replaceable = false))
        drainQueue()
        return true
    }

    @Volatile
    private var consecutiveTxFailures = 0

    @Volatile
    private var lastTbtUnsubWarnAtMs = 0L

    @Synchronized
    private fun drainQueue() {
        mainHandler.removeCallbacks(delayedDrainRunnable)
        if (isSending) return
        val item = txQueue.poll() ?: return
        val device = connectedDevice ?: return
        val service = gattServer?.getService(item.serviceUuid) ?: run {
            log("TX dropped: GATT service ${item.serviceUuid.toString().take(8)} missing")
            onTxAck?.let { cb -> mainHandler.post { cb(item.serviceUuid, -2) } }
            return
        }
        val ch = service.getCharacteristic(AtherBleProtocol.CHAR_TX) ?: run {
            log("TX dropped: CHAR_TX missing on ${item.serviceUuid.toString().take(8)}")
            onTxAck?.let { cb -> mainHandler.post { cb(item.serviceUuid, -3) } }
            return
        }

        isSending = true
        lastTxServiceUuid = item.serviceUuid
        val ok = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gattServer?.notifyCharacteristicChanged(device, ch, false, item.payload) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                ch.value = item.payload
                @Suppress("DEPRECATION")
                gattServer?.notifyCharacteristicChanged(device, ch, false) == true
            }
        } catch (e: Exception) {
            log("BLE notify error: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
        if (!ok) {
            consecutiveTxFailures++
            log("notifyCharacteristicChanged failed ($consecutiveTxFailures/3) for svc=${item.serviceUuid.toString().take(8)}")
            isSending = false
            onTxAck?.let { cb -> mainHandler.post { cb(item.serviceUuid, -1) } }
            if (consecutiveTxFailures >= 3) {
                consecutiveTxFailures = 0
                log("Stale GATT link detected — poking & resetting connection...")
                try {
                    gattServer?.cancelConnection(device)
                } catch (_: Exception) {
                }
                connectedDevice = null
                isScooterConnected = false
                subscribedServices.clear()
                txQueue.clear()
                if (isRunning && !isBonding) {
                    mainHandler.postDelayed({ startFallbackCycle() }, 800)
                }
            }
        } else {
            consecutiveTxFailures = 0
            mainHandler.removeCallbacks(txTimeoutRunnable)
            mainHandler.postDelayed(txTimeoutRunnable, 2500)
        }
    }

    private fun handleScooterCommand(cmd: Int) {
        lastRxCmd = cmd
        mainHandler.post { onRxCommand?.invoke(cmd) }
        log("RX Joystick/Scooter cmd=$cmd")
        val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val telecom = getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val customAction = ButtonMapper.getAction(this, cmd)
        if (customAction != null) {
            log("Custom RX mapping: cmd=$cmd -> $customAction")
            when (customAction) {
                "mute_toggle" -> audio.isMicrophoneMute = !audio.isMicrophoneMute
                "mute" -> audio.isMicrophoneMute = true
                "unmute" -> audio.isMicrophoneMute = false
                "vol_up" -> {
                    val s = if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
                    audio.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                }
                "vol_down" -> {
                    val s = if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
                    audio.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                }
                "cancel_nav" -> OfflineNavEngine.stopNavigation()
                "media_toggle" -> if (!AtherNotificationListener.controlMedia("toggle")) dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                "media_next" -> if (!AtherNotificationListener.controlMedia("next")) dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_NEXT)
                "media_prev" -> if (!AtherNotificationListener.controlMedia("prev")) dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                "call_answer" -> try { telecom?.acceptRingingCall() } catch (e: Exception) { log("Answer call error: ${e.message}") }
                "call_decline" -> {
                    endIncomingCall(telecom)
                    callDeclineManager.onCallDeclinedWithoutSms()
                }
                "call_decline_sms" -> {
                    endIncomingCall(telecom)
                    val quickReply = getSharedPreferences(CallDeclineManager.PREF_NAME, MODE_PRIVATE)
                        .getString(CallDeclineManager.PREF_KEY_QUICK_REPLY_SMS, CallDeclineManager.DEFAULT_QUICK_REPLY_SMS)
                    callDeclineManager.handleDeclineWithSms(hasSmsPermission(), quickReply) { target, msg ->
                        sendQuickReplySms(target, msg)
                    }
                }
            }
            return
        }
        when (cmd) {
            AtherBleProtocol.RX_READY -> log("Scooter ready ack (0)")
            AtherBleProtocol.RX_MEDIA_PREV -> {
                if (!AtherNotificationListener.controlMedia("prev")) {
                    dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                }
            }
            AtherBleProtocol.RX_MEDIA_TOGGLE -> {
                if (!AtherNotificationListener.controlMedia("toggle")) {
                    dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                }
            }
            AtherBleProtocol.RX_MEDIA_NEXT -> {
                if (!AtherNotificationListener.controlMedia("next")) {
                    dispatchMediaKey(audio, KeyEvent.KEYCODE_MEDIA_NEXT)
                }
            }
            AtherBleProtocol.RX_VOL_UP -> {
                val stream = if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) {
                    AudioManager.STREAM_VOICE_CALL
                } else {
                    AudioManager.STREAM_MUSIC
                }
                audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
            }
            AtherBleProtocol.RX_VOL_DOWN -> {
                val stream = if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) {
                    AudioManager.STREAM_VOICE_CALL
                } else {
                    AudioManager.STREAM_MUSIC
                }
                audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
            }
            10 -> {
                audio.isMicrophoneMute = true
                log("Mic muted (cmd=10)")
            }
            11 -> {
                audio.isMicrophoneMute = false
                log("Mic unmuted (cmd=11)")
            }
            12, 13 -> {
                val nextMute = !audio.isMicrophoneMute
                audio.isMicrophoneMute = nextMute
                log("Mic ${if (nextMute) "muted" else "unmuted"} (cmd=$cmd)")
            }
            AtherBleProtocol.RX_CALL_ANSWER -> {
                try {
                    telecom?.acceptRingingCall()
                } catch (e: Exception) {
                    log("Answer call error: ${e.message}")
                }
            }
            AtherBleProtocol.RX_CALL_DECLINE -> {
                endIncomingCall(telecom)
                callDeclineManager.onCallDeclinedWithoutSms()
            }
            AtherBleProtocol.RX_CALL_DECLINE_SMS -> {
                endIncomingCall(telecom)
                val smsAllowed = hasSmsPermission()
                val quickReply = getSharedPreferences(CallDeclineManager.PREF_NAME, MODE_PRIVATE)
                    .getString(
                        CallDeclineManager.PREF_KEY_QUICK_REPLY_SMS,
                        CallDeclineManager.DEFAULT_QUICK_REPLY_SMS
                    )
                val result = callDeclineManager.handleDeclineWithSms(
                    hasSmsPermission = smsAllowed,
                    configuredReply = quickReply
                ) { targetNumber, message ->
                    sendQuickReplySms(targetNumber, message)
                }
                when (result.status) {
                    CallDeclineManager.DeclineSmsStatus.SENT ->
                        log("Decline-with-SMS sent to ${result.targetNumber}")
                    CallDeclineManager.DeclineSmsStatus.SKIPPED_NO_PERMISSION ->
                        log("Decline-with-SMS: SEND_SMS not granted, call ended without SMS")
                    CallDeclineManager.DeclineSmsStatus.SKIPPED_NO_NUMBER ->
                        log("Decline-with-SMS: no valid caller number, call ended without SMS")
                    CallDeclineManager.DeclineSmsStatus.FAILED_DISPATCH ->
                        log("Decline-with-SMS failed for ${result.targetNumber}: ${result.error}")
                }
            }
            9 -> {
                if (ExperimentalPrefs.isSleepWakeRxEnabled(this)) {
                    log("RX=9 [BETA]: Scooter requested unpair — cleared queue (saved key kept safe)")
                    txQueue.clear()
                    isScooterConnected = false
                    scooterAsleep = false
                    updateNotification("Scooter requested re-pair — open Pillion")
                    notifyUiListeners()
                } else {
                    log("Scooter sent unpair command (9)")
                    txQueue.clear()
                }
            }
            16 -> {
                if (ExperimentalPrefs.isSleepWakeRxEnabled(this)) {
                    log("RX=16 [BETA]: Scooter resync/pause — resetting queue & marking waiting")
                    txQueue.clear()
                    scooterAsleep = false
                    isScooterConnected = false
                    callDeclineManager.onCallDeclinedWithoutSms()
                    updateNotification("Waiting for ${connectedDeviceName.ifBlank { "scooter" }}")
                    notifyUiListeners()
                } else {
                    log("Scooter paused BLE link (16)")
                    txQueue.clear()
                }
            }
            17 -> {
                if (ExperimentalPrefs.isSleepWakeRxEnabled(this)) {
                    log("RX=17 [BETA]: Scooter woke up / key ON — stopping adv & resyncing music/nav")
                    scooterAsleep = false
                    isScooterConnected = true
                    try {
                        advertiser?.stopAdvertising(advertiseCallback)
                    } catch (_: Exception) {
                    }
                    updateNotification("Connected to ${connectedDeviceName.ifBlank { "scooter" }}")
                    AtherNotificationListener.syncCurrentMedia()
                    OfflineNavEngine.onScooterReconnected()
                    notifyUiListeners()
                } else {
                    log("Scooter active/resumed (17) — syncing music & nav")
                    scooterAsleep = false
                    isScooterConnected = true
                    AtherNotificationListener.syncCurrentMedia()
                    OfflineNavEngine.onScooterReconnected()
                    mainHandler.post { onStateChanged?.invoke() }
                }
            }
            18 -> {
                if (ExperimentalPrefs.isSleepWakeRxEnabled(this)) {
                    log("RX=18 [BETA]: Scooter asleep / key OFF — keeping BLE bond, clearing queue & state")
                    scooterAsleep = true
                    isScooterConnected = false
                    txQueue.clear()
                    callDeclineManager.onCallDeclinedWithoutSms()
                    updateNotification("Waiting for ${connectedDeviceName.ifBlank { "scooter" }}")
                    notifyUiListeners()
                } else {
                    log("Scooter sleep/standby (18)")
                    scooterAsleep = true
                    txQueue.clear()
                }
            }
        }
    }

    private fun endIncomingCall(telecom: TelecomManager?) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                telecom?.endCall()
            }
        } catch (e: Exception) {
            log("Decline call error: ${e.message}")
        }
    }

    private fun sendQuickReplySms(targetNumber: String, message: String) {
        if (!hasSmsPermission()) {
            throw SecurityException("SEND_SMS permission not granted")
        }
        val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        } ?: throw IllegalStateException("SmsManager unavailable")

        val parts = smsManager.divideMessage(message)
        if (parts.size > 1) {
            smsManager.sendMultipartTextMessage(targetNumber, null, parts, null, null)
        } else {
            smsManager.sendTextMessage(targetNumber, null, message, null, null)
        }
    }

    private fun dispatchMediaKey(audio: AudioManager, keyCode: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Pillion Scooter Bridge", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, AtherBleService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopLabel = if (isScooterConnected) "Disconnect" else "Stop scanning"
        val stopAction = Notification.Action.Builder(
            android.graphics.drawable.Icon.createWithResource(
                this,
                android.R.drawable.ic_menu_close_clear_cancel
            ),
            stopLabel,
            stopPi
        ).build()
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Pillion")
            .setContentText(text)
            .setContentIntent(openIntent)
            .addAction(stopAction)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun updateNotification(text: String) {
        try {
            getSystemService(NotificationManager::class.java)?.notify(NOTIF_ID, buildNotification(text))
        } catch (_: Exception) {
        }
    }
}
