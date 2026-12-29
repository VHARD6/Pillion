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

    private lateinit var rootScroll: ScrollView
    private lateinit var tvBrand: TextView
    private lateinit var tvBrandSub: TextView
    private lateinit var btnThemeToggle: android.widget.ImageView
    private lateinit var badgeContainer: View
    private lateinit var dotStatus: View
    private lateinit var tvBadge: TextView
    private lateinit var viewMintBar: View
    private lateinit var radarView: RadarStatusView
    private lateinit var tvDashPreviewNav: TextView
    private lateinit var tvDashPreviewMedia: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvSubStatus: TextView
    private lateinit var btnStartStop: TextView
    private lateinit var cardNav: View
    private lateinit var navBadgeBox: View
    private lateinit var navArrowView: NavArrowView
    private lateinit var cardMedia: View
    private lateinit var mediaBadgeBox: View
    private lateinit var imgMusicIcon: android.widget.ImageView
    private lateinit var eqView: EqualizerView
    private lateinit var wellTransport: View
    private lateinit var cardConnection: View
    private lateinit var cardAlerts: View
    private lateinit var cardRouting: View
    private lateinit var cardSystem: View
    private lateinit var cardExperimental: View
    private lateinit var wellMode: View
    private lateinit var imgPermIcon: android.widget.ImageView
    private lateinit var tvPermTitle: TextView
    private lateinit var imgNotifIcon: android.widget.ImageView
    private lateinit var tvNotifTitle: TextView
    private lateinit var tvNotifSub: TextView
    private lateinit var imgThemeRowIcon: android.widget.ImageView
    private lateinit var lblThemeRow: TextView
    private lateinit var rowCheckUpdates: View
    private lateinit var rowExpFeatures: View
    private lateinit var imgExpLabIcon: android.widget.ImageView
    private lateinit var tvExpLabTitle: TextView
    private lateinit var tvExpLabSub: TextView
    private lateinit var rowKonarcInfo: View
    private lateinit var btnDashProbe: View
    private lateinit var imgExpIcon: android.widget.ImageView
    private lateinit var tvKonarcTitle: TextView
    private lateinit var tvKonarcSub: TextView
    private lateinit var imgMapperIcon: android.widget.ImageView
    private lateinit var tvMapperSub: TextView
    private lateinit var imgProbeIcon: android.widget.ImageView
    private lateinit var tvProbeTitle: TextView
    private lateinit var tvProbeSub: TextView
    private lateinit var tagBeta: TextView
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
    private var isDarkMode = false
    private var pulseAnimator: android.animation.ObjectAnimator? = null
    private var lastBadgeState = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        rootScroll = findViewById(R.id.rootScroll)
        tvBrand = findViewById(R.id.tvBrand)
        tvBrandSub = findViewById(R.id.tvBrandSub)
        btnThemeToggle = findViewById(R.id.btnThemeToggle)
        badgeContainer = findViewById(R.id.badgeContainer)
        dotStatus = findViewById(R.id.dotStatus)
        tvBadge = findViewById(R.id.tvBadge)
        viewMintBar = findViewById(R.id.viewMintBar)
        radarView = findViewById(R.id.radarView)
        tvDashPreviewNav = findViewById(R.id.tvDashPreviewNav)
        tvDashPreviewMedia = findViewById(R.id.tvDashPreviewMedia)
        tvStatus = findViewById(R.id.tvStatus)
        tvSubStatus = findViewById(R.id.tvSubStatus)
        btnStartStop = findViewById(R.id.btnStartStop)
        cardNav = findViewById(R.id.cardNav)
        navBadgeBox = findViewById(R.id.navBadgeBox)
        navArrowView = findViewById(R.id.navArrowView)
        cardMedia = findViewById(R.id.cardMedia)
        mediaBadgeBox = findViewById(R.id.mediaBadgeBox)
        imgMusicIcon = findViewById(R.id.imgMusicIcon)
        eqView = findViewById(R.id.eqView)
        wellTransport = findViewById(R.id.wellTransport)
        cardConnection = findViewById(R.id.cardConnection)
        cardAlerts = findViewById(R.id.cardAlerts)
        cardRouting = findViewById(R.id.cardRouting)
        cardSystem = findViewById(R.id.cardSystem)
        cardExperimental = findViewById(R.id.cardExperimental)
        wellMode = findViewById(R.id.wellMode)
        imgPermIcon = findViewById(R.id.imgPermIcon)
        tvPermTitle = findViewById(R.id.tvPermTitle)
        imgNotifIcon = findViewById(R.id.imgNotifIcon)
        tvNotifTitle = findViewById(R.id.tvNotifTitle)
        tvNotifSub = findViewById(R.id.tvNotifSub)
        imgThemeRowIcon = findViewById(R.id.imgThemeRowIcon)
        lblThemeRow = findViewById(R.id.lblThemeRow)
        rowCheckUpdates = findViewById(R.id.rowCheckUpdates)
        rowExpFeatures = findViewById(R.id.rowExpFeatures)
        imgExpLabIcon = findViewById(R.id.imgExpLabIcon)
        tvExpLabTitle = findViewById(R.id.tvExpLabTitle)
        tvExpLabSub = findViewById(R.id.tvExpLabSub)
        rowKonarcInfo = findViewById(R.id.rowKonarcInfo)
        btnDashProbe = findViewById(R.id.btnDashProbe)
        imgExpIcon = findViewById(R.id.imgExpIcon)
        tvKonarcTitle = findViewById(R.id.tvKonarcTitle)
        tvKonarcSub = findViewById(R.id.tvKonarcSub)
        imgMapperIcon = findViewById(R.id.imgMapperIcon)
        tvMapperSub = findViewById(R.id.tvMapperSub)
        imgProbeIcon = findViewById(R.id.imgProbeIcon)
        tvProbeTitle = findViewById(R.id.tvProbeTitle)
        tvProbeSub = findViewById(R.id.tvProbeSub)
        tagBeta = findViewById(R.id.tagBeta)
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
        val savedKey = prefs.getString("key", "")?.trim().orEmpty()
        etKey.setText(savedKey)
        etQuickReplySms.setText(SavedPlacesStore.getQuickReplySms(this))
        etTomTomKey.setText(prefs.getString("tomtom_api_key", ""))
        isPairingMode = prefs.getBoolean("pairing_mode", true)

        rowCheckUpdates.setOnClickListener { btnCheckUpdates.performClick() }
        rowExpFeatures.setOnClickListener { showExperimentalFeaturesDialog() }
        btnDashProbe.setOnClickListener { showDashProbeChooser() }
        rowKonarcInfo.setOnClickListener {
            android.app.AlertDialog.Builder(this)
                .setTitle("Konarc S125 & 450S (Ather v14.0.0)")
                .setMessage(
                    "Confirmed in official Ather app v14.0.0:\n" +
                    "All DeepView models share the exact same 5 GATT services, TX/RX UUIDs, 0xFFA0 beacon, and t=0..9 protocol.\n\n" +
                    "• Ather Konarc S125 (EL platform):\n" +
                    "  - Supported in v14.0.0 (connect_konarc / icon_konarc).\n" +
                    "  - If TBT arrows don't appear on dash, check Debug Log for 'subscribed=[...]' — if D(TBT) is missing, Konarc firmware requires AtherStack Pro for TBT.\n" +
                    "  - If controls don't respond on BOTH Ather app & Pillion, check Handlebar button mapper for live RX bytes (may require AtherStack Pro or different button code).\n" +
                    "  - v14.0.0 supports platform key lengths: turn on Flexible Key Length in Experimental only if your token is 12–16 chars.\n\n" +
                    "• Ather 450S:\n" +
                    "  - Identical blueberry BLE protocol as Rizta S (RX 1..8 match).\n" +
                    "  - Requires Pro Pack / AtherStack Pro.\n\n" +
                    "• Poco / Xiaomi HyperOS / Realme / Oppo Tips:\n" +
                    "  - Set Battery saver to No restrictions\n" +
                    "  - Turn Autostart ON & Lock Pillion in Recents\n" +
                    "  - Disable 'Pause app activity if unused'\n" +
                    "  - Force-stop the official Ather app before testing"
                )
                .setPositiveButton("Got it", null)
                .show()
        }

        updateModeTabs()
        refreshExpSummary()
        renderSavedPlaces()
        UpdateChecker.checkForUpdates(this)
        attachPressScale(
            btnStartStop, btnNavGo, btnSavePlace, btnPickOnMap, btnNearestCharger,
            btnPrev, btnPlayPause, btnNext, btnSaveSms, btnSaveTomTomKey,
            btnSendDashNote, btnButtonMap, btnDashProbe, rowKonarcInfo, rowExpFeatures,
            btnCheckUpdates, rowCheckUpdates, btnThemeToggle,
            btnTokenHelper, btnForceRepair, btnNightMode, btnWaFallback,
            btnRideHistory, btnPermissions, btnNotifAccess, btnTestNav,
            btnTestCall, btnToggleLogs
        )
        playEntranceAnimation()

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
            btnToggleLogs.text = if (logsVisible) "HIDE LOG" else "DEBUG LOG"
            if (logsVisible) refreshUi()
        }

        val toggleTheme = {
            val next = !prefs.getBoolean("night_mode", false)
            prefs.edit().putBoolean("night_mode", next).apply()
            applyTheme(next)
            btnThemeToggle.animate().rotationBy(180f).setDuration(260L).start()
        }
        applyTheme(prefs.getBoolean("night_mode", false))
        btnNightMode.setOnClickListener { toggleTheme() }
        btnThemeToggle.setOnClickListener { toggleTheme() }

        val syncWaLabel = {
            val on = prefs.getBoolean("wa_music_fallback", false)
            btnWaFallback.text = if (on) "On" else "Off"
            btnWaFallback.background = makeRoundedBg(
                if (on) (if (isDarkMode) "#1D00E5A3" else "#1A059669") else (if (isDarkMode) "#1E2736" else "#EEF1F6"),
                null, 999f, if (isDarkMode) "#28FFFFFF" else "#140E141B"
            )
            btnWaFallback.setTextColor(Color.parseColor(if (on) (if (isDarkMode) "#3DF7BA" else "#047857") else (if (isDarkMode) "#8A99AF" else "#647082")))
        }
        syncWaLabel()
        btnWaFallback.setOnClickListener {
            val next = !prefs.getBoolean("wa_music_fallback", false)
            prefs.edit().putBoolean("wa_music_fallback", next).apply()
            syncWaLabel()
        }

        val syncHistoryLabel = {
            val on = RideHistoryStore.isEnabled(this)
            btnRideHistory.text = if (on) "On" else "Off"
            btnRideHistory.background = makeRoundedBg(
                if (on) (if (isDarkMode) "#1D00E5A3" else "#1A059669") else (if (isDarkMode) "#1E2736" else "#EEF1F6"),
                null, 999f, if (isDarkMode) "#28FFFFFF" else "#140E141B"
            )
            btnRideHistory.setTextColor(Color.parseColor(if (on) (if (isDarkMode) "#3DF7BA" else "#047857") else (if (isDarkMode) "#8A99AF" else "#647082")))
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
            if (ExperimentalPrefs.isShareIntentEnhancedEnabled(this)) {
                val parsed = ExperimentalPrefs.parseSharedDestination(shared)
                if (parsed.lat != null && parsed.lon != null) {
                    val label = parsed.label.ifEmpty { String.format(java.util.Locale.US, "%.5f, %.5f", parsed.lat, parsed.lon) }
                    etDestination.setText(label)
                    android.widget.Toast.makeText(this, "Navigating to shared pin: $label", android.widget.Toast.LENGTH_SHORT).show()
                    OfflineNavEngine.startNavigation(this, label, parsed.lat, parsed.lon)
                } else {
                    etDestination.setText(parsed.query)
                    OfflineNavEngine.startNavigation(this, parsed.query)
                }
            } else {
                etDestination.setText(shared)
                OfflineNavEngine.startNavigation(this, shared)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        radarView.setHostActive(true)
        eqView.setHostActive(true)
        AtherBleService.onStateChanged = { runOnUiThread { refreshUi() } }
        refreshUi()
    }

    override fun onPause() {
        AtherBleService.onStateChanged = null
        stopPulse()
        radarView.setHostActive(false)
        eqView.setHostActive(false)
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

    private fun playEntranceAnimation() {
        val dp = resources.displayMetrics.density
        val items = listOf<View>(findViewById(R.id.headerRow), findViewById(R.id.cardHero), cardNav, cardMedia, cardConnection, cardAlerts)
        val decel = android.view.animation.DecelerateInterpolator(2.0f)
        items.forEachIndexed { idx, v ->
            v.alpha = 0f
            v.translationY = 16f * dp
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(idx * 40L)
                .setDuration(320L)
                .setInterpolator(decel)
                .start()
        }
    }

    private fun setCompoundIcon(tv: TextView, resId: Int, tint: Int, sizeDp: Int) {
        val d = getDrawable(resId)?.mutate() ?: return
        val px = (sizeDp * resources.displayMetrics.density).toInt()
        d.setBounds(0, 0, px, px)
        d.setTint(tint)
        tv.setCompoundDrawables(d, null, null, null)
    }

    private fun makeRoundedBg(fillHex: String, strokeHex: String?, radiusDp: Float, rippleHex: String? = null): android.graphics.drawable.Drawable {
        val dp = resources.displayMetrics.density
        val shape = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.parseColor(fillHex))
            cornerRadius = radiusDp * dp
            if (strokeHex != null) {
                setStroke((1f * dp).toInt().coerceAtLeast(1), Color.parseColor(strokeHex))
            }
        }
        return if (rippleHex != null) {
            android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Color.parseColor(rippleHex)),
                shape,
                null
            )
        } else {
            shape
        }
    }

    @Suppress("DEPRECATION")
    private fun applyTheme(dark: Boolean) {
        isDarkMode = dark
        val bgPage = if (dark) "#080C12" else "#F2F4F8"
        val bgCard = if (dark) "#111722" else "#FFFFFF"
        val bgWell = if (dark) "#1A2331" else "#EFF2F6"
        val dividerColor = Color.parseColor(if (dark) "#1FFFFFFF" else "#EAEEF3")
        val inkPrimary = Color.parseColor(if (dark) "#F1F5F9" else "#0E141B")
        val inkMuted = Color.parseColor(if (dark) "#8A99AF" else "#647082")
        val inkHint = Color.parseColor(if (dark) "#5E6E85" else "#8A94A6")
        val inkChev = Color.parseColor(if (dark) "#4F5F76" else "#B4BCC8")
        val ripple = if (dark) "#24FFFFFF" else "#140E141B"
        val accent = Color.parseColor(if (dark) "#00E5A3" else "#059669")
        val badgeBg = if (dark) "#161F2D" else "#E9EDF3"

        rootScroll.setBackgroundColor(Color.parseColor(bgPage))
        findViewById<View>(android.R.id.content).setBackgroundColor(Color.parseColor(bgPage))
        window.statusBarColor = Color.parseColor(bgPage)
        window.navigationBarColor = Color.parseColor(bgPage)
        window.decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        // Header
        tvBrand.setTextColor(inkPrimary)
        tvBrandSub.setTextColor(inkMuted)
        btnThemeToggle.setImageResource(if (dark) R.drawable.ic_sun else R.drawable.ic_moon)
        btnThemeToggle.setColorFilter(if (dark) Color.parseColor("#FDE68A") else Color.parseColor("#334155"))
        btnThemeToggle.background = makeRoundedBg(badgeBg, null, 999f, ripple)
        badgeContainer.background = makeRoundedBg(badgeBg, null, 999f)

        // Frameless tonal category surfaces (zero heavy outer strokes!)
        listOf(cardNav, cardMedia, cardConnection, cardAlerts, cardRouting, cardSystem, cardExperimental).forEach {
            it.background = makeRoundedBg(bgCard, null, 24f)
        }

        // Section headers
        listOf(
            R.id.secNavLabel, R.id.secAudioLabel, R.id.secConnLabel,
            R.id.secAlertsLabel, R.id.secRoutingLabel, R.id.secSystemLabel, R.id.secExpLabel
        ).forEach { findViewById<TextView>(it).setTextColor(inkMuted) }

        // Internal hairline dividers
        listOf(
            R.id.divNav1, R.id.divNav2, R.id.divNavVert,
            R.id.divConn1, R.id.divConn2, R.id.divConnVert,
            R.id.divAlerts1, R.id.divAlerts2, R.id.divRoute1,
            R.id.divSys1, R.id.divSys2, R.id.divSys3,
            R.id.divExp0, R.id.divExp1, R.id.divExp2, R.id.divExp3, R.id.divExpV1, R.id.divExpV2
        ).forEach { findViewById<View>(it).setBackgroundColor(dividerColor) }

        // Primary & muted copy
        listOf(
            tvNavInstruction, tvTrackTitle, tvPermTitle, tvNotifTitle, lblThemeRow,
            btnCheckUpdates, tvExpLabTitle, tvKonarcTitle, btnButtonMap, tvProbeTitle, btnToggleLogs,
            btnTokenHelper, btnPickOnMap
        ).forEach { it.setTextColor(inkPrimary) }
        listOf(
            tvNavSummary, tvTrackArtist, tvPermSub, tvNotifSub,
            tvExpLabSub, tvKonarcSub, tvMapperSub, tvProbeSub, btnTestNav, btnTestCall, btnSavePlace
        ).forEach { it.setTextColor(inkMuted) }
        listOf(R.id.lblKey, R.id.lblWaSub, R.id.lblHistorySub).forEach { findViewById<TextView>(it).setTextColor(inkMuted) }
        listOf(R.id.lblWaTitle, R.id.lblHistoryTitle).forEach { findViewById<TextView>(it).setTextColor(inkPrimary) }

        // Accent buttons & beta pill
        listOf(btnSaveSms, btnSaveTomTomKey, btnSendDashNote, btnNearestCharger).forEach { it.setTextColor(accent) }
        tagBeta.background = makeRoundedBg(if (dark) "#2B2110" else "#FEF3C7", null, 999f)
        tagBeta.setTextColor(Color.parseColor(if (dark) "#FCD34D" else "#B45309"))

        // Badges & icons
        navBadgeBox.background = makeRoundedBg(if (dark) "#1A00E5A3" else "#16059669", null, 14f)
        mediaBadgeBox.background = makeRoundedBg(if (dark) "#1A00E5A3" else "#16059669", null, 12f)
        navArrowView.setTintColor(accent)
        eqView.setBarColor(accent)
        imgMusicIcon.setColorFilter(accent)
        imgPermIcon.setColorFilter(accent)
        imgNotifIcon.setColorFilter(accent)
        imgThemeRowIcon.setImageResource(if (dark) R.drawable.ic_sun else R.drawable.ic_moon)
        imgThemeRowIcon.setColorFilter(if (dark) Color.parseColor("#FDE68A") else inkPrimary)
        imgExpLabIcon.setColorFilter(accent)
        imgExpIcon.setColorFilter(Color.parseColor(if (dark) "#FCD34D" else "#D97706"))
        imgMapperIcon.setColorFilter(inkPrimary)
        imgProbeIcon.setColorFilter(accent)
        listOf(R.id.chevPerm, R.id.chevNotif, R.id.chevUpdates, R.id.chevExpLab, R.id.chevKonarc, R.id.chevMapper, R.id.chevProbe).forEach {
            findViewById<android.widget.ImageView>(it).setColorFilter(inkChev)
        }

        // Recessed wells & inputs (no heavy inner borders!)
        listOf(wellTransport, wellMode).forEach { it.background = makeRoundedBg(bgWell, null, 999f) }
        etDestination.background = makeRoundedBg(bgWell, null, 12f)
        listOf(etDestination, etKey, etQuickReplySms, etTomTomKey, etDashNote).forEach {
            it.setTextColor(inkPrimary)
            it.setHintTextColor(inkHint)
        }
        listOf(btnPermissions, btnNotifAccess, rowCheckUpdates, rowExpFeatures, rowKonarcInfo, btnDashProbe).forEach {
            it.background = makeRoundedBg("#00000000", null, 0f, ripple)
        }

        // Action icons inside Nav & Transport
        setCompoundIcon(btnPickOnMap, R.drawable.ic_map, inkPrimary, 16)
        setCompoundIcon(btnNearestCharger, R.drawable.ic_bolt, accent, 16)
        btnNavGo.background = makeRoundedBg(if (dark) "#F1F5F9" else "#0F172A", null, 999f, ripple)
        btnNavGo.setTextColor(if (dark) Color.parseColor("#0B1220") else Color.WHITE)
        setCompoundIcon(btnPrev, R.drawable.ic_skip_prev, inkPrimary, 14)
        setCompoundIcon(btnNext, R.drawable.ic_skip_next, inkPrimary, 14)
        setCompoundIcon(
            btnPlayPause,
            if (AtherNotificationListener.isMediaPlaying) R.drawable.ic_pause else R.drawable.ic_play,
            inkPrimary,
            14
        )
        btnPrev.setTextColor(inkPrimary)
        btnNext.setTextColor(inkPrimary)
        btnPlayPause.setTextColor(inkPrimary)

        btnNightMode.text = if (dark) "Dark" else "Light"
        btnNightMode.background = makeRoundedBg(bgWell, null, 999f, ripple)
        btnNightMode.setTextColor(inkPrimary)

        val waOn = getSharedPreferences("ather_companion", MODE_PRIVATE).getBoolean("wa_music_fallback", false)
        btnWaFallback.text = if (waOn) "On" else "Off"
        btnWaFallback.background = makeRoundedBg(
            if (waOn) (if (dark) "#1D00E5A3" else "#1A059669") else bgWell,
            null, 999f, ripple
        )
        btnWaFallback.setTextColor(Color.parseColor(if (waOn) (if (dark) "#3DF7BA" else "#047857") else (if (dark) "#8A99AF" else "#647082")))

        val histOn = RideHistoryStore.isEnabled(this)
        btnRideHistory.text = if (histOn) "On" else "Off"
        btnRideHistory.background = makeRoundedBg(
            if (histOn) (if (dark) "#1D00E5A3" else "#1A059669") else bgWell,
            null, 999f, ripple
        )
        btnRideHistory.setTextColor(Color.parseColor(if (histOn) (if (dark) "#3DF7BA" else "#047857") else (if (dark) "#8A99AF" else "#647082")))

        updateModeTabs()
        renderSavedPlaces()
    }

    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private fun attachPressScale(vararg views: View) {
        val springUp = android.view.animation.OvershootInterpolator(2.1f)
        for (v in views) {
            v.setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        view.animate().scaleX(0.955f).scaleY(0.955f).setDuration(65L).start()
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
                        view.animate().scaleX(1f).scaleY(1f).setDuration(190L).setInterpolator(springUp).start()
                    }
                    android.view.MotionEvent.ACTION_CANCEL -> {
                        view.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                    }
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
        val activeBg = makeRoundedBg(if (isDarkMode) "#2A384D" else "#FFFFFF", null, 999f)
        val activeInk = Color.parseColor(if (isDarkMode) "#F8FAFC" else "#0E141B")
        val idleInk = Color.parseColor(if (isDarkMode) "#8A99AF" else "#647082")
        if (isPairingMode) {
            tabPairing.background = activeBg
            tabPairing.setTextColor(activeInk)
            tabReconnect.background = null
            tabReconnect.setTextColor(idleInk)
        } else {
            tabReconnect.background = activeBg
            tabReconnect.setTextColor(activeInk)
            tabPairing.background = null
            tabPairing.setTextColor(idleInk)
        }
    }

    private fun refreshUi() {
        val running = AtherBleService.isRunning
        val connected = AtherBleService.isScooterConnected
        val prefs = getSharedPreferences("ather_companion", MODE_PRIVATE)

        val stateKey: String
        when {
            connected -> {
                stateKey = "connected"
                tvBadge.text = "CONNECTED"
                tvBadge.setTextColor(Color.parseColor(if (isDarkMode) "#3DF7BA" else "#047857"))
                dotStatus.background = makeRoundedBg("#00E5A3", null, 999f)
                radarView.setMode(RadarStatusView.Mode.CONNECTED)
                stopPulse()
                viewMintBar.alpha = 1.0f
                tvStatus.text = "Connected to ${AtherBleService.connectedDeviceName}"
                tvSubStatus.text = "Navigation, music & calls synced"
                btnStartStop.setBackgroundResource(R.drawable.bg_pill_navy_subtle)
                btnStartStop.setTextColor(Color.WHITE)
                btnStartStop.text = "Disconnect"
            }
            running -> {
                stateKey = "searching"
                tvBadge.text = "SEARCHING"
                tvBadge.setTextColor(Color.parseColor(if (isDarkMode) "#FDE68A" else "#92400E"))
                dotStatus.background = makeRoundedBg("#F59E0B", null, 999f)
                radarView.setMode(RadarStatusView.Mode.SEARCHING)
                startPulse(0.35f, 1.0f)
                tvStatus.text = "Scanning for scooter"
                val label = AtherBleService.activeAdvertiseLabel.ifBlank { "Starting Bluetooth bridge" }
                tvSubStatus.text = "Trying $label"
                btnStartStop.setBackgroundResource(R.drawable.bg_pill_navy_subtle)
                btnStartStop.setTextColor(Color.WHITE)
                btnStartStop.text = "Stop searching"
            }
            else -> {
                stateKey = "offline"
                tvBadge.text = "OFFLINE"
                tvBadge.setTextColor(Color.parseColor(if (isDarkMode) "#8A99AF" else "#5B6472"))
                dotStatus.background = makeRoundedBg("#94A3B8", null, 999f)
                radarView.setMode(RadarStatusView.Mode.OFFLINE)
                stopPulse()
                viewMintBar.alpha = 0.28f
                tvStatus.text = "Ready to ride"
                val lastMs = prefs.getLong("last_synced_ms", 0L)
                val lastName = prefs.getString("last_synced_name", "")?.trim().orEmpty()
                tvSubStatus.text = if (lastMs > 0L) {
                    val fmt = java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault())
                    val whenStr = fmt.format(java.util.Date(lastMs))
                    if (lastName.isNotEmpty()) "Last synced: $whenStr · $lastName" else "Last synced: $whenStr"
                } else {
                    "Tap Connect scooter when near your Ather"
                }
                btnStartStop.setBackgroundResource(R.drawable.bg_pill_mint)
                btnStartStop.setTextColor(Color.parseColor("#091310"))
                btnStartStop.text = "Connect scooter"
            }
        }
        if (stateKey != lastBadgeState) {
            lastBadgeState = stateKey
            badgeContainer.animate().scaleX(1.06f).scaleY(1.06f).setDuration(110L).withEndAction {
                badgeContainer.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
            }.start()
        }

        // Navigation card + live mini-cluster preview
        if (OfflineNavEngine.isNavigating || OfflineNavEngine.currentInstruction.isNotBlank()) {
            tvNavInstruction.text = OfflineNavEngine.currentInstruction
            tvNavSummary.text = OfflineNavEngine.currentSummary
            btnNavGo.text = if (OfflineNavEngine.isNavigating) "Stop" else "Route"
            navArrowView.setIconId(OfflineNavEngine.currentIconId)
            val d = OfflineNavEngine.currentDistMeters
            val eta = OfflineNavEngine.currentEtaMin
            tvDashPreviewNav.text = if (d > 0 && eta > 0) "${d}M · ${eta}M ETA" else OfflineNavEngine.currentInstruction.take(14).uppercase()
            tvDashPreviewNav.setTextColor(Color.parseColor("#3DF7BA"))
        } else {
            tvNavInstruction.text = "Where to?"
            tvNavSummary.text = "Pick on map, type a place, or share from Maps"
            btnNavGo.text = "Route"
            navArrowView.setIconId(9)
            tvDashPreviewNav.text = "IDLE"
            tvDashPreviewNav.setTextColor(Color.parseColor("#94A3B8"))
        }

        // Media card + live equalizer + mini-cluster preview
        val title = AtherNotificationListener.currentTrackTitle
        val playing = AtherNotificationListener.isMediaPlaying
        eqView.setPlaying(playing && title.isNotBlank())
        val playTint = Color.parseColor(if (isDarkMode) "#F1F5F9" else "#0E141B")
        if (title.isNotBlank()) {
            tvTrackTitle.text = title
            val artist = AtherNotificationListener.currentTrackArtist
            val stateLabel = if (playing) "Playing on earbuds" else "Paused"
            tvTrackArtist.text = if (artist.isNotBlank()) "$artist · $stateLabel" else stateLabel
            btnPlayPause.text = if (playing) "Pause" else "Play"
            setCompoundIcon(btnPlayPause, if (playing) R.drawable.ic_pause else R.drawable.ic_play, playTint, 14)
            tvDashPreviewMedia.text = title.take(11).uppercase()
            tvDashPreviewMedia.setTextColor(if (playing) Color.parseColor("#3DF7BA") else Color.parseColor("#CBD5E1"))
        } else {
            tvTrackTitle.text = "No active music"
            tvTrackArtist.text = "Play Spotify on earbuds, control from dash"
            btnPlayPause.text = "Play"
            setCompoundIcon(btnPlayPause, R.drawable.ic_play, playTint, 14)
            tvDashPreviewMedia.text = "NO AUDIO"
            tvDashPreviewMedia.setTextColor(Color.parseColor("#94A3B8"))
        }
        btnPlayPause.background = makeRoundedBg(
            if (isDarkMode) "#2A384D" else "#FFFFFF",
            null,
            999f,
            if (isDarkMode) "#3300E5A3" else "#140E141B"
        )

        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        val batteryOk = pm.isIgnoringBatteryOptimizations(packageName)
        val missingCount = missingRuntimePermissions().size
        tvPermSub.text = when {
            missingCount > 0 -> "$missingCount needed"
            !batteryOk -> "Set unrestricted"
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
                setTextColor(Color.parseColor(if (isDarkMode) "#5E6E85" else "#8A94A6"))
                textSize = 12f
            }
            savedPlacesContainer.addView(empty)
            return
        }
        val chipBgHex = if (isDarkMode) "#1A2331" else "#EFF2F6"
        val chipInk = Color.parseColor(if (isDarkMode) "#E2E8F0" else "#0E141B")
        val chipRipple = if (isDarkMode) "#24FFFFFF" else "#140E141B"
        val dp = resources.displayMetrics.density
        for (p in places) {
            val chip = TextView(this).apply {
                text = p.label
                background = makeRoundedBg(chipBgHex, null, 999f, chipRipple)
                setTextColor(chipInk)
                textSize = 12f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
                setOnClickListener {
                    it.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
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
                AtherBleService.log("Opening Battery settings — set Pillion to Unrestricted!")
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
            "Proactive Alerts & Toast (t=8 s=7, t=9) (6 steps, ~17s)",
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
                    1 -> runDashProbeSuite("Proactive Alerts & Toast", DashIconProbe.proactiveAndToastSuite())
                    2 -> runDashProbeSuite("TBT Icons", DashIconProbe.tbtIconSuite())
                    3 -> runDashProbeSuite("Sweep SVC_A (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_A, "SVC_A"))
                    4 -> runDashProbeSuite("Sweep SVC_B (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_B, "SVC_B", data = """{"state":1}"""))
                    5 -> runDashProbeSuite("Sweep SVC_C (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_C, "SVC_C", data = """{"f":"TEST","m":"PROBE","isG":false,"ts":${System.currentTimeMillis()}}"""))
                    6 -> runDashProbeSuite("Sweep SVC_D (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_D, "SVC_D", data = """{"i":10,"d":200,"eta_t":5,"eta_d":1200,"e":0}"""))
                    7 -> runDashProbeSuite("Sweep SVC_E (t=10..20)", DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_E, "SVC_E", data = """{"s":1,"c":null,"p":null,"id":"pillion-1","st":null}"""))
                    8 -> {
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

    private fun refreshExpSummary() {
        val active = ExperimentalPrefs.countEnabled(this)
        tvExpLabSub.text = "$active/6 toggles on · tap to explain & test each Beta feature"
    }

    private fun showExperimentalFeaturesDialog() {
        val dp = resources.displayMetrics.density
        val pad = (18 * dp).toInt()
        val ink = Color.parseColor(if (isDarkMode) "#F1F5F9" else "#0E141B")
        val muted = Color.parseColor(if (isDarkMode) "#94A3B8" else "#5A677A")
        val accent = Color.parseColor(if (isDarkMode) "#00E5A3" else "#059669")
        val divColor = Color.parseColor(if (isDarkMode) "#22FFFFFF" else "#140E141B")

        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, (10 * dp).toInt(), pad, (10 * dp).toInt())
        }

        fun addDivider() {
            container.addView(View(this).apply {
                setBackgroundColor(divColor)
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    (1 * dp).toInt().coerceAtLeast(1)
                ).apply { topMargin = (10 * dp).toInt(); bottomMargin = (10 * dp).toInt() }
            })
        }

        fun addToggleRow(title: String, desc: String, testHint: String, key: String, getVal: () -> Boolean, extraAction: Pair<String, () -> Unit>? = null) {
            val row = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
            }
            val top = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            val tvTitle = TextView(this).apply {
                text = title
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(ink)
                layoutParams = android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val sw = android.widget.Switch(this).apply {
                isChecked = getVal()
                setOnCheckedChangeListener { _, checked ->
                    ExperimentalPrefs.setBoolean(this@MainActivity, key, checked)
                    refreshExpSummary()
                    AtherBleService.log("BETA [$title] -> ${if (checked) "ON" else "OFF"}")
                }
            }
            top.addView(tvTitle)
            top.addView(sw)
            row.addView(top)

            row.addView(TextView(this).apply {
                text = desc
                textSize = 12f
                setTextColor(muted)
                setLineSpacing(2f * dp, 1.0f)
                setPadding(0, (3 * dp).toInt(), 0, 0)
            })
            row.addView(TextView(this).apply {
                text = "Test: $testHint"
                textSize = 11f
                setTextColor(accent)
                setPadding(0, (3 * dp).toInt(), 0, 0)
            })
            if (extraAction != null) {
                row.addView(TextView(this).apply {
                    text = extraAction.first
                    textSize = 12f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(accent)
                    setPadding(0, (6 * dp).toInt(), (12 * dp).toInt(), (2 * dp).toInt())
                    setOnClickListener { extraAction.second() }
                })
            }
            container.addView(row)
            addDivider()
        }

        fun addActionRow(title: String, desc: String, testHint: String, buttonText: String, onClick: () -> Unit) {
            val row = android.widget.LinearLayout(this).apply {
                orientation = android.widget.LinearLayout.VERTICAL
            }
            row.addView(TextView(this).apply {
                text = title
                textSize = 14f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(ink)
            })
            row.addView(TextView(this).apply {
                text = desc
                textSize = 12f
                setTextColor(muted)
                setLineSpacing(2f * dp, 1.0f)
                setPadding(0, (3 * dp).toInt(), 0, 0)
            })
            row.addView(TextView(this).apply {
                text = "Test: $testHint"
                textSize = 11f
                setTextColor(accent)
                setPadding(0, (3 * dp).toInt(), 0, 0)
            })
            row.addView(TextView(this).apply {
                text = buttonText
                textSize = 12f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(accent)
                setPadding(0, (6 * dp).toInt(), (12 * dp).toInt(), (2 * dp).toInt())
                setOnClickListener { onClick() }
            })
            container.addView(row)
            addDivider()
        }

        addToggleRow(
            title = "1. RX 9/16/17/18 Sleep, Wake & Safe Unpair",
            desc = "From Ather v14.0.0: cleanly handles scooter key-off (RX=18), key-on wake (RX=17), pause/reset (RX=16), and remote unpair requests (RX=9) without dropping your Bluetooth bond or wiping your saved key.",
            testHint = "Turn scooter OFF and back ON while watching Debug Log; verify notification switches to Waiting then auto-resyncs music/nav.",
            key = ExperimentalPrefs.KEY_SLEEP_WAKE_RX,
            getVal = { ExperimentalPrefs.isSleepWakeRxEnabled(this) }
        )

        addToggleRow(
            title = "2. Smart TX Queue Coalescing (100ms)",
            desc = "Matches Ather v14.0.0 pacing: waits 100ms between consecutive BLE sends, keeps only the latest media update, and drops t=3 album-art URLs when the queue exceeds 3 items to avoid lagging DeepView.",
            testHint = "Rapidly skip 4-5 songs on Spotify and check that the dash stays responsive with no freeze.",
            key = ExperimentalPrefs.KEY_QUEUE_COALESCE,
            getVal = { ExperimentalPrefs.isQueueCoalesceEnabled(this) }
        )

        addActionRow(
            title = "3. Quick Settings Tile",
            desc = "Adds a Pillion toggle tile in Android's Quick Settings shade showing live Connected / Waiting / Off state. Tap once to start scanning or disconnect without opening the app.",
            testHint = "Add the tile, pull down Quick Settings, tap it to start/stop BLE scanning, and watch the status subtitle update.",
            buttonText = "Add tile to Quick Settings →",
            onClick = { requestAddQuickSettingsTile() }
        )

        addToggleRow(
            title = "4. Enhanced Maps Share & geo: Pins",
            desc = "Parses shared Google Maps links, WhatsApp pins, @lat,lon URLs, and geo: URIs directly into coordinates and a clean label instead of sending raw URL text.",
            testHint = "In Google Maps, tap Share on any pin and pick Pillion — it should show the clean name/coords and route right away.",
            key = ExperimentalPrefs.KEY_SHARE_INTENT_ENHANCED,
            getVal = { ExperimentalPrefs.isShareIntentEnhancedEnabled(this) }
        )

        addToggleRow(
            title = "5. Roundabout Exit & Street Banner (t=2)",
            desc = "DeepView's LCD EXIT digit isn't driven by standard t=6 packets. This briefly flashes hints like EXIT 2 150M or upcoming street names in the t=2 Music zone (within 300m), then restores your song.",
            testHint = "Start navigation through a roundabout or turn < 300m away; toggle off to compare music-only vs banner mode.",
            key = ExperimentalPrefs.KEY_NAV_BANNER_MUSIC,
            getVal = { ExperimentalPrefs.isNavBannerMusicEnabled(this) }
        )

        addToggleRow(
            title = "6. Phone / Earbud Voice Alerts (Offline TTS)",
            desc = "Uses Android's built-in offline TextToSpeech (zero internet, zero idle RAM) to speak upcoming turns (≤150m), arrival, low phone battery (≤15%), and overspeed warnings (default >${ExperimentalPrefs.getOverspeedKmh(this)} km/h).",
            testHint = "Tap Test Voice below with earbuds or speaker, then start a short ride to hear turn cues.",
            key = ExperimentalPrefs.KEY_AUDIO_ALERTS,
            getVal = { ExperimentalPrefs.isAudioAlertsEnabled(this) },
            extraAction = "Test voice  •  Set speed limit →" to {
                android.app.AlertDialog.Builder(this)
                    .setTitle("Voice Alerts")
                    .setItems(arrayOf("Speak test cue now", "Speed warning: 50 km/h", "Speed warning: 60 km/h", "Speed warning: 65 km/h (default)", "Speed warning: 70 km/h", "Speed warning: 80 km/h")) { _, which ->
                        when (which) {
                            0 -> VoiceAlertManager.speakTest(this)
                            1 -> ExperimentalPrefs.setInt(this, ExperimentalPrefs.KEY_OVERSPEED_KMH, 50)
                            2 -> ExperimentalPrefs.setInt(this, ExperimentalPrefs.KEY_OVERSPEED_KMH, 60)
                            3 -> ExperimentalPrefs.setInt(this, ExperimentalPrefs.KEY_OVERSPEED_KMH, 65)
                            4 -> ExperimentalPrefs.setInt(this, ExperimentalPrefs.KEY_OVERSPEED_KMH, 70)
                            5 -> ExperimentalPrefs.setInt(this, ExperimentalPrefs.KEY_OVERSPEED_KMH, 80)
                        }
                        if (which > 0) {
                            android.widget.Toast.makeText(this, "Overspeed alert set to ${ExperimentalPrefs.getOverspeedKmh(this)} km/h", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("Close", null)
                    .show()
            }
        )

        addToggleRow(
            title = "7. Flexible Pairing Key Length (Konarc S125 / EL)",
            desc = "Ather v14.0.0 supports platform-specific key lengths (bleAdvertisingKeyLengthByPlatform). When ON, Pillion accepts up to 16 chars for Pairing mode instead of truncating at 11.",
            testHint = "Leave OFF on Rizta S / 450S (11 chars). Turn ON only if your Konarc S125 token is 12–16 chars long.",
            key = ExperimentalPrefs.KEY_FLEX_KEY_LEN,
            getVal = { ExperimentalPrefs.isFlexKeyLenEnabled(this) }
        )

        addActionRow(
            title = "8. Custom Idle Banner (t=2) & Toast (t=9)",
            desc = "Send a short note/score/status (up to 11 chars) to the Music zone when idle, OR send an Ather t=9 toast message (<400B, envelope ≤500B) to test if your dash renders popups while riding.",
            testHint = "Try t=2 preset 'TEST OK' first, then t=9 toast; tap Restore Music when done. (100% offline — no external weather/cricket API added.)",
            buttonText = "Open banner & toast tester →",
            onClick = { showCustomBannerOrToastDialog() }
        )

        addActionRow(
            title = "9. Local Ride Savings Insights",
            desc = "Estimates ₹ saved across your locally stored Ride History vs a 45 km/L petrol scooter (minus ~₹0.25/km EV electricity cost). 100% on-device — no cloud login required.",
            testHint = "Enable Ride History under System, complete a short trip, then check total km and estimated savings here.",
            buttonText = "View ride savings →",
            onClick = { showRideSavingsDialog() }
        )

        val scroll = ScrollView(this).apply { addView(container) }
        android.app.AlertDialog.Builder(this)
            .setTitle("Experimental Features (Beta)")
            .setView(scroll)
            .setPositiveButton("Done") { _, _ -> refreshExpSummary() }
            .setOnDismissListener { refreshExpSummary() }
            .show()
    }

    private fun requestAddQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val sbm = getSystemService(android.app.StatusBarManager::class.java)
                val comp = android.content.ComponentName(this, PillionTileService::class.java)
                sbm?.requestAddTileService(
                    comp,
                    "Pillion",
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_bolt),
                    mainExecutor
                ) { code ->
                    val msg = when (code) {
                        android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Pillion tile added to Quick Settings!"
                        android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Pillion tile is already in Quick Settings."
                        else -> "You can add 'Pillion' manually from Edit Quick Settings."
                    }
                    android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
                return
            } catch (_: Exception) {
            }
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Add Quick Settings Tile")
            .setMessage("Swipe down twice from the top of your screen → tap the pencil (Edit) button → drag 'Pillion' into your active tiles.")
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showCustomBannerOrToastDialog() {
        val input = EditText(this).apply {
            hint = "e.g. TEST OK, IND 142-3, ON MY WAY"
            setSingleLine(true)
            setPadding(48, 32, 48, 24)
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Idle Banner (t=2) & Toast (t=9)")
            .setMessage("t=2 shows up to 11 alphanumeric chars in the Music zone. t=9 sends Ather's official toast packet (≤500B envelope).")
            .setView(input)
            .setPositiveButton("Send t=2") { _, _ ->
                val svc = AtherBleService.instance
                val raw = input.text.toString().trim().ifEmpty { "TEST OK" }
                if (svc == null || !AtherBleService.isScooterConnected) {
                    android.widget.Toast.makeText(this, "Connect to scooter first", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    val clean = raw.replace('.', '-').uppercase(java.util.Locale.US).replace(Regex("[^A-Z0-9\\- ]"), " ").take(11).trim().ifEmpty { "TEST OK" }
                    svc.enqueue(2, AtherBleProtocol.buildMediaData(clean, "", true, 100f, 1f))
                    android.widget.Toast.makeText(this, "Sent t=2 banner: $clean", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .setNeutralButton("Send t=9 toast") { _, _ ->
                val svc = AtherBleService.instance
                val raw = input.text.toString().trim().ifEmpty { "PILLION TEST TOAST" }
                if (svc == null || !AtherBleService.isScooterConnected) {
                    android.widget.Toast.makeText(this, "Connect to scooter first", android.widget.Toast.LENGTH_SHORT).show()
                } else if (svc.sendToastMessage(raw)) {
                    android.widget.Toast.makeText(this, "Sent t=9 toast!", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    android.widget.Toast.makeText(this, "Toast too long or scooter asleep", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Restore music") { _, _ ->
                AtherNotificationListener.syncCurrentMedia()
            }
            .show()
    }

    private fun showRideSavingsDialog() {
        val rides = RideHistoryStore.loadRides(this)
        val petrolPrice = ExperimentalPrefs.getPetrolPriceInr(this)
        val summary = ExperimentalPrefs.computeRideSavings(rides, petrolPrice)
        val msg = if (summary.rideCount == 0) {
            "No local rides recorded yet.\n\n" +
                "Turn on Ride History under System to track rides locally on this phone. " +
                "Baseline: 45 km/L petrol at ₹$petrolPrice/L vs ₹0.25/km EV charging."
        } else {
            "Rides recorded: ${summary.rideCount}\n" +
                "Total distance: ${String.format(java.util.Locale.US, "%.1f km", summary.totalKm)}\n" +
                "Total ride time: ${summary.totalMinutes} min\n\n" +
                "Est. petrol cost (45 km/L @ ₹$petrolPrice/L): ₹${String.format(java.util.Locale.US, "%.0f", summary.petrolCostInr)}\n" +
                "Est. EV cost (₹0.25/km): ₹${String.format(java.util.Locale.US, "%.0f", summary.evCostInr)}\n" +
                "Estimated saved: ₹${String.format(java.util.Locale.US, "%.0f", summary.savedInr)}"
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Local Ride Savings Insights")
            .setMessage(msg)
            .setPositiveButton("Close", null)
            .setNeutralButton("Change petrol ₹/L") { _, _ ->
                val prices = arrayOf(95, 100, 105, 110, 115)
                android.app.AlertDialog.Builder(this)
                    .setTitle("Petrol Price (₹/L)")
                    .setItems(prices.map { "₹$it / L" }.toTypedArray()) { _, i ->
                        ExperimentalPrefs.setInt(this, ExperimentalPrefs.KEY_PETROL_PRICE_INR, prices[i])
                        showRideSavingsDialog()
                    }
                    .show()
            }
            .show()
    }
}
