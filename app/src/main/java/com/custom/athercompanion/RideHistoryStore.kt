package com.custom.athercompanion

import android.content.Context

data class RideRecord(
    val destination: String,
    val distanceMeters: Int,
    val durationMin: Int,
    val timestampMs: Long
)

object RideHistoryStore {
    private const val PREFS_NAME = "ather_companion"
    private const val KEY_ENABLED = "ride_history_enabled"
    private const val KEY_HISTORY = "ride_history"
    private const val MAX_RECORDS = 15

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
    }

    fun recordRide(context: Context, destination: String, distanceMeters: Int, durationMin: Int) {
        if (!isEnabled(context)) return
        val list = loadRides(context).toMutableList()
        list.add(0, RideRecord(destination.ifBlank { "Ride" }, distanceMeters.coerceAtLeast(0), durationMin.coerceAtLeast(1), System.currentTimeMillis()))
        val trimmed = list.take(MAX_RECORDS)
        val encoded = trimmed.joinToString("\n") { r ->
            "${r.timestampMs}|${r.distanceMeters}|${r.durationMin}|${r.destination.replace("|", " ").replace("\n", " ")}"
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY, encoded)
            .apply()
    }

    fun loadRides(context: Context): List<RideRecord> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_HISTORY, null)
            .orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split("|", limit = 4)
            if (parts.size < 4) return@mapNotNull null
            val ts = parts[0].toLongOrNull() ?: return@mapNotNull null
            val dist = parts[1].toIntOrNull() ?: 0
            val dur = parts[2].toIntOrNull() ?: 1
            RideRecord(parts[3], dist, dur, ts)
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_HISTORY)
            .apply()
    }
}
