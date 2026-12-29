package com.custom.athercompanion

import android.content.Context
import kotlin.math.max

data class RideSavingsSummary(
    val rideCount: Int,
    val totalKm: Double,
    val totalMinutes: Int,
    val petrolCostInr: Double,
    val evCostInr: Double,
    val savedInr: Double
)

data class SharedDestination(
    val query: String,
    val lat: Double? = null,
    val lon: Double? = null,
    val label: String = ""
)

/**
 * Preferences and pure-Kotlin helpers for Experimental (Beta) features.
 * Each toggle stays independently controllable so riders can test and approve
 * features before promoting them out of Experimental.
 */
object ExperimentalPrefs {
    private const val PREFS_NAME = "ather_companion"

    const val KEY_SLEEP_WAKE_RX = "exp_sleep_wake_rx"
    const val KEY_QUEUE_COALESCE = "exp_queue_coalesce"
    const val KEY_AUDIO_ALERTS = "exp_audio_alerts"
    const val KEY_OVERSPEED_KMH = "exp_overspeed_kmh"
    const val KEY_NAV_BANNER_MUSIC = "exp_nav_banner_music"
    const val KEY_SHARE_INTENT_ENHANCED = "exp_share_intent_enhanced"
    const val KEY_FLEX_KEY_LEN = "exp_flex_key_len"
    const val KEY_PETROL_PRICE_INR = "exp_petrol_price_inr"

    const val DEFAULT_OVERSPEED_KMH = 65
    const val DEFAULT_PETROL_PRICE_INR = 105
    const val PETROL_KM_PER_LITER = 45.0
    const val EV_COST_PER_KM_INR = 0.25

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isSleepWakeRxEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SLEEP_WAKE_RX, false)

    fun isQueueCoalesceEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_QUEUE_COALESCE, false)

    fun isAudioAlertsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUDIO_ALERTS, false)

    fun getOverspeedKmh(context: Context): Int =
        prefs(context).getInt(KEY_OVERSPEED_KMH, DEFAULT_OVERSPEED_KMH).coerceIn(30, 110)

    fun isNavBannerMusicEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_NAV_BANNER_MUSIC, true)

    fun isShareIntentEnhancedEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHARE_INTENT_ENHANCED, true)

    fun isFlexKeyLenEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FLEX_KEY_LEN, false)

    fun getPetrolPriceInr(context: Context): Int =
        prefs(context).getInt(KEY_PETROL_PRICE_INR, DEFAULT_PETROL_PRICE_INR).coerceIn(50, 200)

    fun setBoolean(context: Context, key: String, value: Boolean) {
        prefs(context).edit().putBoolean(key, value).apply()
    }

    fun setInt(context: Context, key: String, value: Int) {
        prefs(context).edit().putInt(key, value).apply()
    }

    fun countEnabled(context: Context): Int {
        var count = 0
        if (isSleepWakeRxEnabled(context)) count++
        if (isQueueCoalesceEnabled(context)) count++
        if (isAudioAlertsEnabled(context)) count++
        if (isNavBannerMusicEnabled(context)) count++
        if (isShareIntentEnhancedEnabled(context)) count++
        if (isFlexKeyLenEnabled(context)) count++
        return count
    }

    /**
     * Pure-Kotlin savings estimate comparing recorded rides against a 45 km/L petrol scooter.
     */
    fun computeRideSavings(
        rides: List<RideRecord>,
        petrolPriceInrPerLiter: Int = DEFAULT_PETROL_PRICE_INR,
        petrolKmPerLiter: Double = PETROL_KM_PER_LITER,
        evCostPerKmInr: Double = EV_COST_PER_KM_INR
    ): RideSavingsSummary {
        val totalMeters = rides.sumOf { it.distanceMeters.coerceAtLeast(0).toLong() }
        val totalKm = totalMeters / 1000.0
        val totalMin = rides.sumOf { it.durationMin.coerceAtLeast(0) }
        val safeMileage = if (petrolKmPerLiter > 0.0) petrolKmPerLiter else PETROL_KM_PER_LITER
        val petrolCost = (totalKm / safeMileage) * petrolPriceInrPerLiter.coerceAtLeast(1)
        val evCost = totalKm * evCostPerKmInr.coerceAtLeast(0.0)
        return RideSavingsSummary(
            rideCount = rides.size,
            totalKm = totalKm,
            totalMinutes = totalMin,
            petrolCostInr = petrolCost,
            evCostInr = evCost,
            savedInr = max(0.0, petrolCost - evCost)
        )
    }

    private val COORD_PAIR = Regex("""(-?\d{1,2}\.\d{3,})\s*,\s*(-?\d{1,3}\.\d{3,})""")
    private val GEO_URI = Regex("""^geo:\s*(-?\d{1,2}(?:\.\d+)?)\s*,\s*(-?\d{1,3}(?:\.\d+)?)(?:\?q=([^&]+))?""", RegexOption.IGNORE_CASE)
    private val AT_COORD = Regex("""@(-?\d{1,2}\.\d{3,}),(-?\d{1,3}\.\d{3,})""")
    private val Q_PARAM = Regex("""[?&](?:q|destination|query)=([^&\s]+)""", RegexOption.IGNORE_CASE)

    /**
     * Parses shared Google Maps text, geo: URIs, or plain coordinates into a clean destination.
     */
    fun parseSharedDestination(raw: String): SharedDestination {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return SharedDestination("")

        GEO_URI.find(trimmed)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            val qRaw = decodeUrlSafe(m.groupValues[3])
            val cleanLabel = qRaw.replace(COORD_PAIR, "").trim(' ', '(', ')', ',')
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0 && (lat != 0.0 || lon != 0.0)) {
                val label = cleanLabel.ifEmpty { String.format(java.util.Locale.US, "%.5f, %.5f", lat, lon) }
                return SharedDestination(label, lat, lon, label)
            }
            if (qRaw.isNotBlank()) return SharedDestination(qRaw, null, null, qRaw)
        }

        AT_COORD.find(trimmed)?.let { m ->
            val lat = m.groupValues[1].toDoubleOrNull()
            val lon = m.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                val label = extractTitleBeforeUrl(trimmed).ifEmpty { String.format(java.util.Locale.US, "%.5f, %.5f", lat, lon) }
                return SharedDestination(label, lat, lon, label)
            }
        }

        Q_PARAM.find(trimmed)?.let { m ->
            val q = decodeUrlSafe(m.groupValues[1])
            COORD_PAIR.find(q)?.let { cm ->
                val lat = cm.groupValues[1].toDoubleOrNull()
                val lon = cm.groupValues[2].toDoubleOrNull()
                if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    val label = extractTitleBeforeUrl(trimmed).ifEmpty {
                        q.replace(COORD_PAIR, "").trim(' ', '(', ')', ',').ifEmpty {
                            String.format(java.util.Locale.US, "%.5f, %.5f", lat, lon)
                        }
                    }
                    return SharedDestination(label, lat, lon, label)
                }
            }
            if (q.isNotBlank()) return SharedDestination(q, null, null, q)
        }

        COORD_PAIR.find(trimmed)?.let { cm ->
            val lat = cm.groupValues[1].toDoubleOrNull()
            val lon = cm.groupValues[2].toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                val label = extractTitleBeforeUrl(trimmed).ifEmpty {
                    String.format(java.util.Locale.US, "%.5f, %.5f", lat, lon)
                }
                return SharedDestination(label, lat, lon, label)
            }
        }

        return SharedDestination(trimmed, null, null, "")
    }

    private fun decodeUrlSafe(encoded: String): String {
        if (encoded.isEmpty()) return ""
        return try {
            java.net.URLDecoder.decode(encoded.replace("+", " "), "UTF-8").trim()
        } catch (_: Exception) {
            encoded.trim()
        }
    }

    private fun extractTitleBeforeUrl(raw: String): String {
        val urlIdx = raw.indexOf("http", ignoreCase = true)
        if (urlIdx <= 0) return ""
        return raw.substring(0, urlIdx).replace("\n", " ").trim(' ', '-', ':', ',')
    }
}
