package com.custom.athercompanion

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var tvBadge: TextView
    private lateinit var viewMintBar: View
    private lateinit var tvStatus: TextView
    private lateinit var tvSubStatus: TextView
    private lateinit var btnStartStop: TextView
    private lateinit var tabPairing: TextView
    private lateinit var tabReconnect: TextView
    private lateinit var etKey: EditText
    private lateinit var tvNavInstruction: TextView
    private lateinit var tvNavSummary: TextView
    private lateinit var etDestination: EditText
    private lateinit var btnNavGo: TextView
    private lateinit var btnSavePlace: TextView
    private lateinit var btnPickOnMap: TextView
    private lateinit var savedPlacesContainer: android.widget.LinearLayout
    private lateinit var etQuickReplySms: EditText
    private lateinit var btnSaveSms: TextView
    private lateinit var etTomTomKey: EditText
    private lateinit var btnSaveTomTomKey: TextView
    private lateinit var btnNearestCharger: TextView
    private lateinit var etDashNote: EditText
    private lateinit var btnSendDashNote: TextView
    private lateinit var btnButtonMap: TextView
    private lateinit var btnCheckUpdates: TextView
    private lateinit var tvTrackTitle: TextView
    private lateinit var tvTrackArtist: TextView
    private lateinit var btnPrev: TextView
    private lateinit var btnPlayPause: TextView
    private lateinit var btnNext: TextView
    private lateinit var btnPermissions: View
    private lateinit var tvPermSub: TextView
    private lateinit var btnNotifAccess: View
    private lateinit var btnTestNav: TextView
    private lateinit var btnTestCall: TextView
    private lateinit var btnToggleLogs: TextView
    private lateinit var btnTokenHelper: TextView
    private lateinit var btnForceRepair: TextView
    private lateinit var btnNightMode: TextView
    private lateinit var btnWaFallback: TextView
    private lateinit var btnRideHistory: TextView
    private lateinit var scrollLogs: ScrollView
    private lateinit var tvLogs: TextView

    private var isPairingMode = true
    private var logsVisible = false
    private var pulseAnimator: android.animation.ObjectAnimator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.parseColor("#F4F5F7")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        setContentView(R.layout.activity_main)

        tvBadge = findViewById(R.id.tvBadge)
        viewMintBar = findViewById(R.id.viewMintBar)
        tvStatus = findViewById(R.id.tvStatus)
        tvSubStatus = findViewById(R.id.tvSubStatus)
        btnStartStop = findViewById(R.id.btnStartStop)
        tabPairing = findViewById(R.id.tabPairing)
        tabReconnect = findViewById(R.id.tabReconnect)
        etKey = findViewById(R.id.etKey)
        tvNavInstruction = findViewById(R.id.tvNavInstruction)
        tvNavSummary = findViewById(R.id.tvNavSummary)
        etDestination = findViewById(R.id.etDestination)
        btnNavGo = findViewById(R.id.btnNavGo)
        btnSavePlace = findViewById(R.id.btnSavePlace)
        btnPickOnMap = findViewById(R.id.btnPickOnMap)
        savedPlacesContainer = findViewById(R.id.savedPlacesContainer)
        etQuickReplySms = findViewById(R.id.etQuickReplySms)
        btnSaveSms = findViewById(R.id.btnSaveSms)
        etTomTomKey = findViewById(R.id.etTomTomKey)
        btnSaveTomTomKey = findViewById(R.id.btnSaveTomTomKey)
        btnNearestCharger = findViewById(R.id.btnNearestCharger)
        etDashNote = findViewById(R.id.etDashNote)
        btnSendDashNote = findViewById(R.id.btnSendDashNote)
        btnButtonMap = findViewById(R.id.btnButtonMap)
        btnCheckUpdates = findViewById(R.id.btnCheckUpdates)
        tvTrackTitle = findViewById(R.id.tvTrackTitle)
        tvTrackArtist = findViewById(R.id.tvTrackArtist)
        btnPrev = findViewById(R.id.btnPrev)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        btnNext = findViewById(R.id.btnNext)
        btnPermissions = findViewById(R.id.btnPermissions)
        tvPermSub = findViewById(R.id.tvPermSub)
        btnNotifAccess = findViewById(R.id.btnNotifAccess)
        btnTestNav = findViewById(R.id.btnTestNav)
        btnTestCall = findViewById(R.id.btnTestCall)
        btnToggleLogs = findViewById(R.id.btnToggleLogs)
        btnTokenHelper = findViewById(R.id.btnTokenHelper)
        btnForceRepair = findViewById(R.id.btnForceRepair)
        btnNightMode = findViewById(R.id.btnNightMode)
        btnWaFallback = findViewById(R.id.btnWaFallback)
        btnRideHistory = findViewById(R.id.btnRideHistory)
        scrollLogs = findViewById(R.id.scrollLogs)
        tvLogs = findViewById(R.id.tvLogs)

        val prefs = getSharedPreferences("ather_companion", MODE_PRIVATE)
        etKey.setText(prefs.getString("key", ""))
        etQuickReplySms.setText(SavedPlacesStore.getQuickReplySms(this))
        etTomTomKey.setText(prefs.getString("tomtom_api_key", ""))
        isPairingMode = prefs.getBoolean("pairing_mode", true)
        updateModeTabs()
        renderSavedPlaces()
        UpdateChecker.checkForUpdates(this)
        attachPressScale(
            btnStartStop, btnNavGo, btnSavePlace, btnPickOnMap, btnNearestCharger,
            btnPrev, btnPlayPause, btnNext, btnSaveSms, btnSaveTomTomKey,
            btnSendDashNote, btnButtonMap, btnCheckUpdates,
            btnTokenHelper, btnForceRepair, btnNightMode, btnWaFallback,
            btnRideHistory, btnPermissions, btnNotifAccess, btnTestNav,
            btnTestCall, btnToggleLogs
        )

        btnSaveTomTomKey.setOnClickListener {
            val k = etTomTomKey.text.toString().trim()
            prefs.edit().putString("tomtom_api_key", k).apply()
            if (k.isEmpty()) {
                android.widget.Toast.makeText(this, "TomTom key cleared (using OSRM)", android.widget.Toast.LENGTH_SHORT).show()
                AtherBleService.log("TomTom key cleared (using OSRM)")
                return@setOnClickListener
            }
            btnSaveTomTomKey.text = "..."
            kotlin.concurrent.thread(name = "tomtom-verify", isDaemon = true) {
                var conn: java.net.HttpURLConnection? = null
                val status = try {
                    val enc = java.net.URLEncoder.encode(k, "UTF-8")
                    val url = "https://api.tomtom.com/routing/1/calculateRoute/18.5204,73.8567:18.5304,73.8667/json?key=$enc&traffic=true&travelMode=motorcycle"
                    conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    conn.responseCode
                } catch (_: Exception) {
                    -1
                } finally {
                    conn?.disconnect()
                }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    when (status) {
                        200 -> {
                            btnSaveTomTomKey.text = "✓ OK"
                            android.widget.Toast.makeText(this, "TomTom live traffic connected!", android.widget.Toast.LENGTH_SHORT).show()
                            AtherBleService.log("TomTom live-traffic key verified (200 OK)")
                        }
                        401, 403 -> {
                            btnSaveTomTomKey.text = "✗ Key"
                            android.widget.Toast.makeText(this, "Invalid TomTom key or Routing API disabled", android.widget.Toast.LENGTH_LONG).show()
                            AtherBleService.log("TomTom key rejected ($status)")
                        }
                        else -> {
                            btnSaveTomTomKey.text = "Offline"
                            android.widget.Toast.makeText(this, "Saved — could not reach TomTom (check internet)", android.widget.Toast.LENGTH_SHORT).show()
                            AtherBleService.log("TomTom key saved (network status=$status)")
                        }
                    }
                    btnSaveTomTomKey.postDelayed({ btnSaveTomTomKey.text = "Save" }, 2500L)
                }
            }
        }

        btnCheckUpdates.setOnClickListener {
            UpdateChecker.checkForUpdates(this, manualCheck = true)
        }

        btnSendDashNote.setOnClickListener {
            val text = etDashNote.text.toString().trim()
            if (text.isEmpty()) {
                android.widget.Toast.makeText(this, "Enter a short note first", android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val svc = AtherBleService.instance
            if (svc == null || !AtherBleService.isScooterConnected) {
                android.widget.Toast.makeText(this, "Connect to scooter first", android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val line1 = text.take(11)
            val line2 = if (text.length > 11) text.substring(11).take(11) else ""
            svc.enqueue(4, AtherBleProtocol.buildWhatsappAlertData(line1, line2, "pillion.note"))
            android.widget.Toast.makeText(this, "Note sent to dash!", android.widget.Toast.LENGTH_SHORT).show()
        }

        btnNearestCharger.setOnClickListener {
            val ttKey = prefs.getString("tomtom_api_key", "")?.trim().orEmpty()
            if (ttKey.isEmpty()) {
                android.widget.Toast.makeText(this, "Add a TomTom API key first", android.widget.Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val lm = getSystemService(LOCATION_SERVICE) as? LocationManager
            val loc = try {
                lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                    ?: lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            } catch (_: SecurityException) {
                null
            }
            if (loc == null) {
                android.widget.Toast.makeText(this, "Waiting for GPS fix — enable Location", android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            btnNearestCharger.text = "Finding Ather Chargers..."
            kotlin.concurrent.thread(name = "ather-chargers", isDaemon = true) {
                val stations = AtherChargerFinder.findNearestAtherChargers(loc.latitude, loc.longitude, ttKey, limit = 5)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    btnNearestCharger.text = "Nearest Ather Charger"
                    if (stations.isEmpty()) {
                        android.widget.Toast.makeText(this, "No Ather chargers found nearby", android.widget.Toast.LENGTH_SHORT).show()
                        return@runOnUiThread
                    }
                    val items = stations.map { c ->
                        val km = if (c.distanceMeters < 1000f) "${c.distanceMeters.toInt()} m" else String.format(java.util.Locale.US, "%.1f km", c.distanceMeters / 1000f)
                        "${c.name} ($km)\n${c.chargerType} • ${c.availability}\n${c.address}"
                    }.toTypedArray()
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Nearest Ather Chargers")
                        .setItems(items) { _, which ->
                            val picked = stations[which]
                            etDestination.setText(String.format(java.util.Locale.US, "%.5f,%.5f", picked.lat, picked.lon))
                            OfflineNavEngine.startNavigation(this, picked.name, picked.lat, picked.lon)
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
        }

        btnButtonMap.setOnClickListener {
            var activeCmd = AtherBleService.lastRxCmd
            val tvLive = android.widget.TextView(this).apply {
                textSize = 14f
                setPadding(48, 28, 48, 12)
                text = if (activeCmd >= 0) {
                    val existing = ButtonMapper.getAction(this@MainActivity, activeCmd)
                    val mapLabel = if (existing != null) ButtonMapper.labelFor(existing) else "Default"
                    "Last handlebar button: cmd=$activeCmd ($mapLabel)\nPress any scooter button to capture its code."
                } else {
                    "Press any button on your scooter handlebar to see its RX code here."
                }
            }
            val btnProbe = android.widget.Button(this).apply {
                text = "Probe Dash Icons (test t values)"
                isAllCaps = false
            }
            val mapperBox = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                addView(tvLive)
                addView(btnProbe, android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(48, 8, 48, 8)
                })
            }
            val dialog = android.app.AlertDialog.Builder(this)
                .setTitle("Handlebar Button Mapper")
                .setView(mapperBox)
                .setPositiveButton("Map Last Button") { _, _ ->
                    if (activeCmd < 0) {
                        android.widget.Toast.makeText(this, "No button code captured yet", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        val labels = ButtonMapper.ACTIONS.map { it.second }.toTypedArray()
                        android.app.AlertDialog.Builder(this)
                            .setTitle("Map cmd=$activeCmd to...")
                            .setItems(labels) { _, which ->
                                val (key, label) = ButtonMapper.ACTIONS[which]
                                ButtonMapper.setAction(this, activeCmd, key)
                                android.widget.Toast.makeText(this, "Mapped cmd=$activeCmd → $label", android.widget.Toast.LENGTH_SHORT).show()
                            }
                            .setNegativeButton("Cancel", null)
                            .show()
                    }
                }
                .setNeutralButton("Reset All") { _, _ ->
                    ButtonMapper.clearAll(this)
                    android.widget.Toast.makeText(this, "Cleared custom button mappings", android.widget.Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Close", null)
                .create()
            btnProbe.setOnClickListener {
                dialog.dismiss()
                showDashProbeChooser()
            }
            val listener: (Int) -> Unit = { cmd ->
                activeCmd = cmd
                val existing = ButtonMapper.getAction(this@MainActivity, cmd)
                val mapLabel = if (existing != null) ButtonMapper.labelFor(existing) else "Default"
                tvLive.text = "Captured button: cmd=$cmd ($mapLabel)\nTap 'Map Last Button' to assign an action."
            }
            AtherBleService.onRxCommand = listener
            dialog.setOnDismissListener {
                if (AtherBleService.onRxCommand == listener) {
                    AtherBleService.onRxCommand = null
                }
            }
            dialog.show()
        }

        btnSavePlace.setOnClickListener {
            val q = etDestination.text.toString().trim()
            if (q.isEmpty()) {
                android.widget.Toast.makeText(this, "Enter or pick a location first", android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val suggested = q.substringBefore(",").take(18).trim().ifEmpty { "Place" }
            showSavePlaceDialog(existingId = null, query = q, initialLabel = suggested)
        }

        btnSaveSms.setOnClickListener {
            SavedPlacesStore.setQuickReplySms(this, etQuickReplySms.text.toString())
            AtherBleService.log("Saved quick-reply SMS")
        }

        tabPairing.setOnClickListener {
            isPairingMode = true
            updateModeTabs()
        }
        tabReconnect.setOnClickListener {
            isPairingMode = false
            updateModeTabs()
        }

        btnPermissions.setOnClickListener { requestAllPermissions() }
        btnNotifAccess.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        btnStartStop.setOnClickListener {
            if (AtherBleService.isRunning) {
                val intent = Intent(this, AtherBleService::class.java).apply {
                    action = AtherBleService.ACTION_STOP
                }
                startService(intent)
            } else {
                val btManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
                val adapter = btManager.adapter
                if (adapter == null || !adapter.isEnabled) {
                    AtherBleService.log("Bluetooth is OFF — requesting enable...")
                    startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    return@setOnClickListener
                }
                val locManager = getSystemService(LOCATION_SERVICE) as LocationManager
                if (!locManager.isLocationEnabled) {
                    AtherBleService.log("Location is OFF — needed for BLE & GPS!")
                    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    return@setOnClickListener
                }
                val key = etKey.text.toString().trim()
                prefs.edit().putString("key", key).putBoolean("pairing_mode", isPairingMode).apply()

                val intent = Intent(this, AtherBleService::class.java).apply {
                    action = AtherBleService.ACTION_START
                    putExtra(AtherBleService.EXTRA_KEY, key)
                    putExtra(AtherBleService.EXTRA_PAIRING_MODE, isPairingMode)
                    putExtra(AtherBleService.EXTRA_AUTO_FALLBACK, true)
                }
                startForegroundService(intent)
            }
        }

        btnNavGo.setOnClickListener {
            if (OfflineNavEngine.isNavigating) {
                OfflineNavEngine.stopNavigation()
            } else {
                val dest = etDestination.text.toString().trim()
                if (dest.isNotEmpty()) {
                    OfflineNavEngine.startNavigation(this, dest)
                } else {
                    AtherBleService.log("Enter a destination or share from Google Maps!")
                }
            }
        }

        btnPickOnMap.setOnClickListener {
            val intent = Intent(this, MapPickerActivity::class.java).apply {
                putExtra(MapPickerActivity.EXTRA_INITIAL_QUERY, etDestination.text.toString().trim())
            }
            @Suppress("DEPRECATION")
            startActivityForResult(intent, 1001)
        }

        btnPrev.setOnClickListener { AtherNotificationListener.controlMedia("prev") }
        btnPlayPause.setOnClickListener { AtherNotificationListener.controlMedia("toggle") }
        btnNext.setOnClickListener { AtherNotificationListener.controlMedia("next") }

        btnTestNav.setOnClickListener {
            AtherBleService.instance?.enqueue(
                6,
                AtherBleProtocol.buildTbtData(
                    maneuverIcon = 11,
                    distanceMeters = 250,
                    etaMinutes = 12,
                    remainingMeters = 3400,
                    roundaboutExit = 0
                )
            ) ?: AtherBleService.log("Start BLE bridge first!")
        }

        btnTestCall.setOnClickListener {
            AtherBleService.instance?.enqueue(
                1, AtherBleProtocol.buildCallData("Test Caller", 1)
            ) ?: AtherBleService.log("Start BLE bridge first!")
        }

        btnToggleLogs.setOnClickListener {
            logsVisible = !logsVisible
            scrollLogs.visibility = if (logsVisible) View.VISIBLE else View.GONE
            btnToggleLogs.text = if (logsVisible) "Hide log" else "Debug log"
            if (logsVisible) refreshUi()
        }

        val applyNightMode = { enabled: Boolean ->
            val rootView = findViewById<View>(android.R.id.content)
            rootView.setBackgroundColor(Color.parseColor(if (enabled) "#0B1220" else "#F4F5F7"))
            window.statusBarColor = Color.parseColor(if (enabled) "#0B1220" else "#F4F5F7")
            btnNightMode.text = if (enabled) "Night: On" else "Night: Off"
        }
        applyNightMode(prefs.getBoolean("night_mode", false))
        btnNightMode.setOnClickListener {
            val next = !prefs.getBoolean("night_mode", false)
            prefs.edit().putBoolean("night_mode", next).apply()
            applyNightMode(next)
        }

        val syncWaLabel = {
            val on = prefs.getBoolean("wa_music_fallback", false)
            btnWaFallback.text = if (on) "WA→Music: On" else "WA→Music: Off"
        }
        syncWaLabel()
        btnWaFallback.setOnClickListener {
            val next = !prefs.getBoolean("wa_music_fallback", false)
            prefs.edit().putBoolean("wa_music_fallback", next).apply()
            syncWaLabel()
        }

        val syncHistoryLabel = {
            btnRideHistory.text = if (RideHistoryStore.isEnabled(this)) "History: On" else "History: Off"
        }
        syncHistoryLabel()
        btnRideHistory.setOnClickListener {
            if (!RideHistoryStore.isEnabled(this)) {
                RideHistoryStore.setEnabled(this, true)
                syncHistoryLabel()
                AtherBleService.log("Local ride history enabled")
            } else {
                val rides = RideHistoryStore.loadRides(this)
                val fmt = java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault())
                val msg = if (rides.isEmpty()) {
                    "No rides recorded yet."
                } else {
                    rides.joinToString("\n\n") { r ->
                        val km = String.format(java.util.Locale.US, "%.1f km", r.distanceMeters / 1000f)
                        "${r.destination}\n$km • ${r.durationMin} min • ${fmt.format(java.util.Date(r.timestampMs))}"
                    }
                }
                android.app.AlertDialog.Builder(this)
                    .setTitle("Ride History (Optional)")
                    .setMessage(msg)
                    .setPositiveButton("Close", null)
                    .setNeutralButton("Clear") { _, _ -> RideHistoryStore.clear(this) }
                    .setNegativeButton("Turn Off") { _, _ ->
                        RideHistoryStore.setEnabled(this, false)
                        syncHistoryLabel()
                    }
                    .show()
            }
        }

        btnForceRepair.setOnClickListener {
            isPairingMode = true
            prefs.edit().putBoolean("pairing_mode", true).apply()
            updateModeTabs()
            if (AtherBleService.isRunning) {
                startService(Intent(this, AtherBleService::class.java).apply { action = AtherBleService.ACTION_STOP })
            }
            AtherBleService.log("Reset to Pairing mode — tap Connect scooter to pair fresh.")
        }

        btnTokenHelper.setOnClickListener {
            android.app.AlertDialog.Builder(this)
                .setTitle("How to find your Pairing Key")
                .setMessage(
                    "1. Open the official Ather app and look at your scooter's name.\n" +
                    "2. Type your scooter's name here (up to 11 letters, no spaces).\n\n" +
                    "Example:\n" +
                    "• If your scooter name is \"Rizta Scooter\", type: RiztaScoote (first 11 letters)\n" +
                    "• If your scooter name is shorter (like \"Rizta\"), just type: Rizta\n\n" +
                    "3. Tap Connect scooter."
                )
                .setPositiveButton("Paste Clipboard") { _, _ ->
                    val cm = getSystemService(CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    val clip = cm?.primaryClip?.getItemAt(0)?.text?.toString()?.trim().orEmpty()
                    if (clip.isNotEmpty()) {
                        etKey.setText(clip.take(11))
                    }
                }
                .setNegativeButton("Close", null)
                .show()
        }

        handleShareIntent(intent)
        refreshUi()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent) {
        val shared = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }?.trim() ?: return

        if (shared.isNotEmpty()) {
            etDestination.setText(shared)
            OfflineNavEngine.startNavigation(this, shared)
        }
    }

    override fun onResume() {
        super.onResume()
        AtherBleService.onStateChanged = { runOnUiThread { refreshUi() } }
        refreshUi()
    }

    override fun onPause() {
        AtherBleService.onStateChanged = null
        stopPulse()
        super.onPause()
    }

    private fun startPulse(minAlpha: Float, maxAlpha: Float) {
        if (pulseAnimator?.isRunning == true) return
        pulseAnimator = android.animation.ObjectAnimator.ofFloat(viewMintBar, View.ALPHA, minAlpha, maxAlpha).apply {
            duration = 1100L
            repeatMode = android.animation.ValueAnimator.REVERSE
            repeatCount = android.animation.ValueAnimator.INFINITE
            start()
        }
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun attachPressScale(vararg views: View) {
        for (v in views) {
            v.setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN ->
                        view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(60L).start()
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                        view.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                }
                false
            }
        }
    }

    private fun stopPulse() {
        pulseAnimator?.cancel()
        pulseAnimator = null
    }

    private fun updateModeTabs() {
        if (isPairingMode) {
            tabPairing.setBackgroundResource(R.drawable.bg_pill_white)
            tabPairing.setTextColor(Color.parseColor("#111418"))
            tabReconnect.background = null
            tabReconnect.setTextColor(Color.parseColor("#636C7A"))
        } else {
            tabReconnect.setBackgroundResource(R.drawable.bg_pill_white)
            tabReconnect.setTextColor(Color.parseColor("#111418"))
            tabPairing.background = null
            tabPairing.setTextColor(Color.parseColor("#636C7A"))
        }
    }

    private fun refreshUi() {
        val running = AtherBleService.isRunning
        val connected = AtherBleService.isScooterConnected

        when {
            connected -> {
                tvBadge.text = "Connected"
                tvBadge.setTextColor(Color.parseColor("#15803D"))
                stopPulse()
                viewMintBar.alpha = 1.0f
                tvStatus.text = "Connected to ${AtherBleService.connectedDeviceName}"
                tvSubStatus.text = "Navigation, music & calls active"
                btnStartStop.setBackgroundResource(R.drawable.bg_pill_navy_subtle)
                btnStartStop.setTextColor(Color.parseColor("#FFFFFF"))
                btnStartStop.text = "Disconnect"
            }
            running -> {
                tvBadge.text = "Searching"
                tvBadge.setTextColor(Color.parseColor("#162538"))
                startPulse(0.35f, 1.0f)
                tvStatus.text = "Looking for your Rizta S"
                val label = AtherBleService.activeAdvertiseLabel.ifBlank { "Starting Bluetooth bridge" }
                tvSubStatus.text = "Trying $label"
                btnStartStop.setBackgroundResource(R.drawable.bg_pill_navy_subtle)
                btnStartStop.setTextColor(Color.parseColor("#FFFFFF"))
                btnStartStop.text = "Stop searching"
            }
            else -> {
                tvBadge.text = "Offline"
                tvBadge.setTextColor(Color.parseColor("#5B6472"))
                stopPulse()
                viewMintBar.alpha = 0.25f
                tvStatus.text = "Ready to ride"
                val prefs = getSharedPreferences("ather_companion", MODE_PRIVATE)
                val lastMs = prefs.getLong("last_synced_ms", 0L)
                val lastName = prefs.getString("last_synced_name", "")?.trim().orEmpty()
                tvSubStatus.text = if (lastMs > 0L) {
                    val fmt = java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault())
                    val whenStr = fmt.format(java.util.Date(lastMs))
                    if (lastName.isNotEmpty()) "Last synced: $whenStr ($lastName)" else "Last synced: $whenStr"
                } else {
                    "Tap Connect scooter when near your Rizta S"
                }
                btnStartStop.setBackgroundResource(R.drawable.bg_pill_mint)
                btnStartStop.setTextColor(Color.parseColor("#111418"))
                btnStartStop.text = "Connect scooter"
            }
        }

        if (OfflineNavEngine.isNavigating || OfflineNavEngine.currentInstruction.isNotBlank()) {
            tvNavInstruction.text = OfflineNavEngine.currentInstruction
            tvNavSummary.text = OfflineNavEngine.currentSummary
            btnNavGo.text = if (OfflineNavEngine.isNavigating) "Stop" else "Route"
        } else {
            tvNavInstruction.text = "Where to?"
            tvNavSummary.text = "Pick on map, type a place, or share from Maps"
            btnNavGo.text = "Route"
        }

        val title = AtherNotificationListener.currentTrackTitle
        if (title.isNotBlank()) {
            tvTrackTitle.text = title
            val artist = AtherNotificationListener.currentTrackArtist
            val stateLabel = if (AtherNotificationListener.isMediaPlaying) "Playing on earbuds" else "Paused"
            tvTrackArtist.text = if (artist.isNotBlank()) "$artist, $stateLabel" else stateLabel
            btnPlayPause.text = if (AtherNotificationListener.isMediaPlaying) "Pause" else "Play"
        } else {
            tvTrackTitle.text = "No active music"
            tvTrackArtist.text = "Play Spotify on earbuds, control from dash"
            btnPlayPause.text = "Play / Pause"
        }

        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        val batteryOk = pm.isIgnoringBatteryOptimizations(packageName)
        val missingCount = missingRuntimePermissions().size
        tvPermSub.text = when {
            missingCount > 0 -> "$missingCount permissions needed"
            !batteryOk -> "Tap to set battery unrestricted"
            else -> "All ready"
        }

        if (logsVisible) {
            tvLogs.text = AtherBleService.logs.joinToString("\n")
            scrollLogs.post { scrollLogs.fullScroll(ScrollView.FOCUS_DOWN) }
        }
    }

    private fun showSavePlaceDialog(existingId: String?, query: String, initialLabel: String) {
        val dp = resources.displayMetrics.density
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (12 * dp).toInt(), (20 * dp).toInt(), (4 * dp).toInt())
        }
        val etName = EditText(this).apply {
            hint = "Name (e.g. Home, Office, Gate 2)"
            setSingleLine(true)
            filters = arrayOf(android.text.InputFilter.LengthFilter(20))
            setText(initialLabel)
            setSelection(text.length)
        }
        container.addView(etName)

        val presetsRow = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            setPadding(0, (10 * dp).toInt(), 0, 0)
        }
        for (preset in listOf("Home", "Work", "College", "Gym")) {
            val pill = TextView(this).apply {
                text = preset
                textSize = 12f
                setTextColor(Color.parseColor("#111418"))
                setBackgroundResource(R.drawable.bg_pill_chip)
                setPadding((12 * dp).toInt(), (6 * dp).toInt(), (12 * dp).toInt(), (6 * dp).toInt())
                setOnClickListener {
                    etName.setText(preset)
                    etName.setSelection(preset.length)
                }
            }
            val lp = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = (8 * dp).toInt() }
            presetsRow.addView(pill, lp)
        }
        container.addView(presetsRow)

        val title = if (existingId == null) "Save Location" else "Rename Location"
        android.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val label = etName.text.toString().trim().ifEmpty { "Place" }
                val id = existingId ?: "p_${System.currentTimeMillis()}"
                val updated = SavedPlacesCodec.addOrUpdate(SavedPlacesStore.loadPlaces(this), SavedPlace(id, label, query))
                SavedPlacesStore.savePlaces(this, updated)
                renderSavedPlaces()
                AtherBleService.log("Saved place: $label")
                android.widget.Toast.makeText(this, "Saved '$label'", android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun renderSavedPlaces() {
        savedPlacesContainer.removeAllViews()
        val places = SavedPlacesStore.loadPlaces(this).sortedBy { it.label.lowercase(java.util.Locale.US) }
        if (places.isEmpty()) {
            val empty = TextView(this).apply {
                text = "No saved places yet"
                setTextColor(Color.parseColor("#8A94A6"))
                textSize = 12f
            }
            savedPlacesContainer.addView(empty)
            return
        }
        for (p in places) {
            val chip = TextView(this).apply {
                text = p.label
                setBackgroundResource(R.drawable.bg_pill_chip)
                setTextColor(Color.parseColor("#111418"))
                textSize = 12f
                setPadding(28, 14, 28, 14)
                setOnClickListener {
                    etDestination.setText(p.query)
                    OfflineNavEngine.startNavigation(this@MainActivity, p.query)
                }
                setOnLongClickListener {
                    android.app.AlertDialog.Builder(this@MainActivity)
                        .setTitle(p.label)
                        .setItems(arrayOf("Navigate", "Rename", "Delete")) { _, which ->
                            when (which) {
                                0 -> {
                                    etDestination.setText(p.query)
                                    OfflineNavEngine.startNavigation(this@MainActivity, p.query)
                                }
                                1 -> showSavePlaceDialog(existingId = p.id, query = p.query, initialLabel = p.label)
                                2 -> {
                                    val updated = SavedPlacesCodec.removeById(SavedPlacesStore.loadPlaces(this@MainActivity), p.id)
                                    SavedPlacesStore.savePlaces(this@MainActivity, updated)
                                    renderSavedPlaces()
                                }
                            }
                        }
                        .setNegativeButton("Close", null)
                        .show()
                    true
                }
            }
            val lp = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 16 }
            savedPlacesContainer.addView(chip, lp)
        }
    }

    private fun missingRuntimePermissions(): List<String> {
        val perms = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms += Manifest.permission.BLUETOOTH_CONNECT
            perms += Manifest.permission.BLUETOOTH_ADVERTISE
            perms += Manifest.permission.BLUETOOTH_SCAN
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
        }
        return perms.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
    }

    private fun requestAllPermissions() {
        val missing = missingRuntimePermissions()
        if (missing.isEmpty()) {
            val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                AtherBleService.log("Opening Battery settings — set Ather Companion to Unrestricted!")
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } else {
                AtherBleService.log("All permissions & battery settings ready!")
            }
        } else {
            requestPermissions(missing.toTypedArray(), 100)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val denied = permissions.indices.filter { grantResults[it] != PackageManager.PERMISSION_GRANTED }
            .map { permissions[it].substringAfterLast('.') }
        if (denied.isEmpty()) {
            AtherBleService.log("All runtime permissions granted!")
        } else {
            AtherBleService.log("Denied: $denied")
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            val lat = data.getDoubleExtra(MapPickerActivity.EXTRA_LAT, Double.NaN)
            val lon = data.getDoubleExtra(MapPickerActivity.EXTRA_LON, Double.NaN)
            val label = data.getStringExtra(MapPickerActivity.EXTRA_LABEL)?.trim().orEmpty()
            if (lat.isFinite() && lon.isFinite()) {
                val coordText = String.format(java.util.Locale.US, "%.5f,%.5f", lat, lon)
                etDestination.setText(coordText)
                OfflineNavEngine.startNavigation(this, label.ifEmpty { coordText }, lat, lon)
            }
        }
    }

    private fun showDashProbeChooser() {
        val svc = AtherBleService.instance
        if (svc == null || !AtherBleService.isScooterConnected) {
            android.widget.Toast.makeText(this, "Connect to your scooter first", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val options = arrayOf(
            "Audio / Call / Voice states (13 steps, ~36s)",
            "TBT nav icons i=9..25, 3, 2 (20 steps, ~56s)",
            "Sweep t=10..20 on SVC_A (11 steps, ~31s)",
            "Sweep t=10..20 on SVC_B (11 steps, ~31s)",
            "Sweep t=10..20 on SVC_C (11 steps, ~31s)",
            "Sweep t=10..20 on SVC_D (11 steps, ~31s)",
            "Sweep t=10..20 on SVC_E (11 steps, ~31s)",
            "Reset dash to idle"
        )
        android.app.AlertDialog.Builder(this)
            .setTitle("Dash Icon Probe")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> runDashProbeSuite("Audio / Call / Voice", DashIconProbe.audioAndVoiceSuite())
                    1 -> runDashProbeSuite("TBT Icons", DashIconProbe.tbtIconSuite())
                    2 -> runDashProbeSuite("Sweep SVC_A (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_A, "SVC_A"))
                    3 -> runDashProbeSuite("Sweep SVC_B (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_B, "SVC_B", data = """{"state":1}"""))
                    4 -> runDashProbeSuite("Sweep SVC_C (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_C, "SVC_C", data = """{"f":"TEST","m":"PROBE","isG":false,"ts":${System.currentTimeMillis()}}"""))
                    5 -> runDashProbeSuite("Sweep SVC_D (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_D, "SVC_D", data = """{"i":10,"d":200,"eta_t":5,"eta_d":1200,"e":0}"""))
                    6 -> runDashProbeSuite("Sweep SVC_E (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_E, "SVC_E", data = """{"s":1,"c":null,"p":null,"id":"pillion-1","st":null}"""))
                    7 -> {
                        resetDashAfterProbe()
                        android.widget.Toast.makeText(this, "Sent idle reset packets", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun runDashProbeSuite(title: String, steps: List<DashIconProbe.ProbeStep>) {
        if (steps.isEmpty()) return
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val hits = ArrayList<String>()
        var index = -1
        var stopped = false
        var lastAckStatus = "waiting..."
        var ackOkCount = 0
        var ackFailCount = 0

        val tvStatus = android.widget.TextView(this).apply {
            textSize = 13f
            setPadding(48, 28, 48, 16)
            text = "Starting ${steps.size} verified probes (1 every 2.8s)..."
        }
        val dlg = android.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setView(tvStatus)
            .setPositiveButton("Mark HIT", null)
            .setNeutralButton("Copy Hits", null)
            .setNegativeButton("Stop & Reset", null)
            .create()

        var tickRunnable: Runnable? = null

        fun updateText(extra: String = "") {
            val svc = AtherBleService.instance
            val stepText = if (index in steps.indices) {
                val st = steps[index]
                val cccd = if (svc?.isServiceSubscribed(st.serviceUuid) == true) "YES" else "NO (unseen)"
                "Step ${index + 1}/${steps.size}\n${st.summary()}\nCCCD: $cccd  |  ACK: $lastAckStatus"
            } else {
                "Finished ${steps.size}/${steps.size} steps."
            }
            val totals = "\nACKs: $ackOkCount ok, $ackFailCount failed"
            val hitText = if (hits.isEmpty()) "\n\nHits: none yet" else "\n\nHits (${hits.size}):\n${hits.joinToString("\n") { "• $it" }}"
            tvStatus.text = stepText + totals + (if (extra.isNotEmpty()) "\n\n$extra" else "") + hitText
        }

        val ackListener: (java.util.UUID, Int) -> Unit = { svcUuid, status ->
            if (!stopped && index in steps.indices && steps[index].serviceUuid == svcUuid) {
                if (status == android.bluetooth.BluetoothGatt.GATT_SUCCESS) {
                    ackOkCount++
                    lastAckStatus = "OK ✓"
                } else {
                    ackFailCount++
                    lastAckStatus = "FAIL (status=$status)"
                }
                updateText("Watch dash… next in ~2.8s")
            }
        }

        fun sendNext() {
            if (stopped) return
            index++
            if (index >= steps.size) {
                stopped = true
                AtherBleService.isProbeActive = false
                if (AtherBleService.onTxAck == ackListener) AtherBleService.onTxAck = null
                resetDashAfterProbe()
                updateText("Done — reset packets sent.")
                AtherBleService.log("Probe complete ($title): $ackOkCount ok, $ackFailCount fail, ${hits.size} hit(s)")
                return
            }
            val step = steps[index]
            lastAckStatus = "waiting..."
            val svc = AtherBleService.instance
            val sent = svc?.enqueueOnService(step.serviceUuid, step.t, step.data) == true
            if (!sent) {
                stopped = true
                AtherBleService.isProbeActive = false
                if (AtherBleService.onTxAck == ackListener) AtherBleService.onTxAck = null
                updateText("Stopped — scooter disconnected or asleep.")
                return
            }
            val cccdNote = if (svc.isServiceSubscribed(step.serviceUuid)) "CCCD=Y" else "CCCD=N"
            AtherBleService.log("PROBE ${index + 1}/${steps.size}: t=${step.t} [${step.serviceTag} $cccdNote] ${step.label}")
            updateText("Watch dash… awaiting BLE ACK")
            tickRunnable?.let { handler.postDelayed(it, DashIconProbe.DEFAULT_INTERVAL_MS) }
        }

        tickRunnable = Runnable { sendNext() }

        dlg.setOnShowListener {
            AtherBleService.isProbeActive = true
            AtherBleService.onTxAck = ackListener
            dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (index in steps.indices) {
                    val mark = "t=${steps[index].t} [${steps[index].serviceTag}] ${steps[index].label} ($lastAckStatus)"
                    if (!hits.contains(mark)) {
                        hits.add(mark)
                        AtherBleService.log("PROBE HIT: $mark data=${steps[index].data}")
                    }
                    updateText("Marked as HIT!")
                }
            }
            dlg.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val report = if (hits.isNotEmpty()) {
                    "Suite: $title (ACKs: $ackOkCount ok, $ackFailCount fail)\n" + hits.joinToString("\n")
                } else {
                    "Suite: $title (ACKs: $ackOkCount ok, $ackFailCount fail) — 0 hits"
                }
                val clip = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clip.setPrimaryClip(android.content.ClipData.newPlainText("Pillion Probe Report", report))
                android.widget.Toast.makeText(this, "Copied probe report", android.widget.Toast.LENGTH_SHORT).show()
            }
            dlg.getButton(android.app.AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                stopped = true
                tickRunnable?.let { handler.removeCallbacks(it) }
                AtherBleService.isProbeActive = false
                if (AtherBleService.onTxAck == ackListener) AtherBleService.onTxAck = null
                resetDashAfterProbe()
                dlg.dismiss()
            }
        }
        dlg.setOnDismissListener {
            stopped = true
            tickRunnable?.let { handler.removeCallbacks(it) }
            AtherBleService.isProbeActive = false
            if (AtherBleService.onTxAck == ackListener) AtherBleService.onTxAck = null
        }
        dlg.show()
        sendNext()
    }

    private fun resetDashAfterProbe() {
        val svc = AtherBleService.instance ?: return
        DashIconProbe.resetSteps().forEach { step ->
            svc.enqueueOnService(step.serviceUuid, step.t, step.data)
        }
        AtherNotificationListener.syncCurrentMedia()
    }
}
