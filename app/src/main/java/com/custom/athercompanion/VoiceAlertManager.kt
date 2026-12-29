package com.custom.athercompanion

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Lazy, offline Android TextToSpeech cue engine for Experimental Audio Alerts.
 * Allocates zero RAM while disabled and shuts down cleanly when navigation stops.
 */
object VoiceAlertManager {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingUtterance: String? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var lastTurnKey = ""
    private var lastOverspeedAtMs = 0L
    private var lowBatteryWarnedThisTrip = false

    fun resetTripFlags() {
        lastTurnKey = ""
        lastOverspeedAtMs = 0L
        lowBatteryWarnedThisTrip = false
    }

    fun speakTest(context: Context) {
        speakNow(context.applicationContext, "Pillion voice alerts are working. In 100 meters, turn right.")
    }

    fun onNavProgress(
        context: Context,
        instruction: String,
        distanceMeters: Int,
        speedMps: Float,
        hasSpeed: Boolean
    ) {
        val appCtx = context.applicationContext
        if (!ExperimentalPrefs.isAudioAlertsEnabled(appCtx)) return

        val now = System.currentTimeMillis()

        // 1. Upcoming turn cue (once per step when within 150m)
        if (distanceMeters in 15..150 && instruction.isNotBlank()) {
            val clean = instruction.substringBefore(" (").trim()
            val turnKey = clean.lowercase(Locale.US)
            if (turnKey.isNotEmpty() && turnKey != lastTurnKey && !turnKey.startsWith("off route")) {
                lastTurnKey = turnKey
                val rounded = DashFormatter.roundAtherDistance(distanceMeters)
                speakNow(appCtx, "In $rounded meters, $clean")
            }
        }

        // 2. Optional overspeed warning (GPS speed, cooled down every 45s)
        if (hasSpeed && speedMps.isFinite() && speedMps > 0f) {
            val kmh = speedMps * 3.6f
            val limit = ExperimentalPrefs.getOverspeedKmh(appCtx)
            if (kmh > limit && now - lastOverspeedAtMs >= 45_000L) {
                lastOverspeedAtMs = now
                speakNow(appCtx, "Speed alert, ${kmh.toInt()} kilometers per hour")
            }
        }

        // 3. Low phone battery warning (once per trip at <= 15%)
        if (!lowBatteryWarnedThisTrip) {
            val pct = readBatteryPercent(appCtx)
            if (pct in 1..15) {
                lowBatteryWarnedThisTrip = true
                speakNow(appCtx, "Phone battery low, $pct percent remaining")
            }
        }
    }

    fun speakArrival(context: Context, destination: String) {
        val appCtx = context.applicationContext
        if (!ExperimentalPrefs.isAudioAlertsEnabled(appCtx)) return
        val dest = destination.ifBlank { "your destination" }
        speakNow(appCtx, "You have arrived at $dest")
    }

    fun shutdown() {
        mainHandler.post {
            pendingUtterance = null
            ready = false
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (_: Exception) {
            }
            tts = null
        }
    }

    private fun speakNow(appCtx: Context, text: String) {
        mainHandler.post {
            try {
                if (tts == null) {
                    pendingUtterance = text
                    tts = TextToSpeech(appCtx) { status ->
                        mainHandler.post {
                            if (status == TextToSpeech.SUCCESS) {
                                tts?.language = Locale.getDefault()
                                ready = true
                                val queued = pendingUtterance
                                pendingUtterance = null
                                if (!queued.isNullOrBlank()) {
                                    tts?.speak(queued, TextToSpeech.QUEUE_FLUSH, null, "pillion-cue")
                                }
                            } else {
                                ready = false
                                pendingUtterance = null
                            }
                        }
                    }
                    return@post
                }
                if (ready) {
                    tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "pillion-cue")
                } else {
                    pendingUtterance = text
                }
            } catch (e: Exception) {
                AtherBleService.log("VoiceAlert error: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun readBatteryPercent(context: Context): Int {
        return try {
            val bat = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1
            val level = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = bat.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val status = bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            if (charging || level < 0 || scale <= 0) return -1
            ((level * 100f) / scale).toInt()
        } catch (_: Exception) {
            -1
        }
    }
}
