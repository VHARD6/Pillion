package com.custom.athercompanion

import android.location.Location
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class ChargerStation(
    val name: String,
    val address: String,
    val lat: Double,
    val lon: Double,
    val distanceMeters: Float,
    val chargerType: String,
    val availability: String
)

/**
 * Finds nearest Ather EV charging stations using TomTom Search + optional
 * EV Charging Stations Availability API (called only on explicit user tap).
 */
object AtherChargerFinder {

    fun findNearestAtherChargers(
        lat: Double,
        lon: Double,
        apiKey: String,
        limit: Int = 5
    ): List<ChargerStation> {
        val key = apiKey.trim()
        if (key.isEmpty()) return emptyList()
        val encodedKey = URLEncoder.encode(key, "UTF-8")
        val url = "https://api.tomtom.com/search/2/search/Ather%20Grid%20charging.json" +
            "?key=$encodedKey&lat=$lat&lon=$lon&countrySet=IN&limit=10"

        var conn: HttpURLConnection? = null
        val body = try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "Pillion-Android/2.0")
                connectTimeout = 6000
                readTimeout = 6000
            }
            if (conn.responseCode != 200) return emptyList()
            conn.inputStream.bufferedReader().readText()
        } catch (_: Exception) {
            return emptyList()
        } finally {
            conn?.disconnect()
        }

        val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<ChargerStation>()
        val distBuf = FloatArray(1)

        for (i in 0 until results.length()) {
            val r = results.optJSONObject(i) ?: continue
            val poi = r.optJSONObject("poi")
            val name = poi?.optString("name", "")?.trim().orEmpty()
            val addr = r.optJSONObject("address")?.optString("freeformAddress", "")?.trim().orEmpty()
            val combined = "$name $addr".lowercase(Locale.US)
            if (!combined.contains("ather")) continue

            val pos = r.optJSONObject("position") ?: continue
            val cLat = pos.optDouble("lat", Double.NaN)
            val cLon = pos.optDouble("lon", Double.NaN)
            if (!cLat.isFinite() || !cLon.isFinite()) continue

            Location.distanceBetween(lat, lon, cLat, cLon, distBuf)

            val chargerType = detectChargerType(r)
            val availId = r.optJSONObject("dataSources")
                ?.optJSONObject("chargingAvailability")
                ?.optString("id", "")
                .orEmpty()
            val availStr = if (availId.isNotEmpty() && out.size < 3) {
                fetchAvailability(availId, encodedKey)
            } else {
                "Status N/A"
            }

            out += ChargerStation(
                name = name.ifEmpty { "Ather Grid Charger" },
                address = addr.ifEmpty { "Ather Charging Station" },
                lat = cLat,
                lon = cLon,
                distanceMeters = distBuf[0],
                chargerType = chargerType,
                availability = availStr
            )
        }

        return out.sortedBy { it.distanceMeters }.take(limit)
    }

    private fun detectChargerType(resultObj: JSONObject): String {
        val connectors = resultObj.optJSONObject("chargingPark")?.optJSONArray("connectors")
            ?: return "Ather Grid"
        var maxKw = 0.0
        var hasDc = false
        for (i in 0 until connectors.length()) {
            val c = connectors.optJSONObject(i) ?: continue
            val kw = c.optDouble("ratedPowerKW", 0.0)
            if (kw > maxKw) maxKw = kw
            val currentType = c.optString("currentType", "").uppercase(Locale.US)
            if (currentType.contains("DC")) hasDc = true
        }
        return when {
            hasDc || maxKw >= 3.0 -> "Fast (${if (maxKw > 0) "${maxKw.toInt()} kW" else "DC"})"
            maxKw > 0 -> "Normal (${String.format(Locale.US, "%.1f", maxKw)} kW)"
            else -> "Ather Grid"
        }
    }

    private fun fetchAvailability(availabilityId: String, encodedKey: String): String {
        var conn: HttpURLConnection? = null
        return try {
            val encId = URLEncoder.encode(availabilityId, "UTF-8")
            val url = "https://api.tomtom.com/search/2/chargingAvailability.json?key=$encodedKey&chargingAvailability=$encId"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "Pillion-Android/2.0")
                connectTimeout = 4500
                readTimeout = 4500
            }
            if (conn.responseCode != 200) return "Status N/A"
            val root = JSONObject(conn.inputStream.bufferedReader().readText())
            val connectors = root.optJSONArray("connectors") ?: return "Status N/A"
            var total = 0
            var available = 0
            for (i in 0 until connectors.length()) {
                val c = connectors.optJSONObject(i) ?: continue
                total += c.optInt("total", 0)
                available += c.optJSONObject("availability")?.optJSONObject("current")?.optInt("available", 0) ?: 0
            }
            if (total > 0) "$available/$total free" else "Status N/A"
        } catch (_: Exception) {
            "Status N/A"
        } finally {
            conn?.disconnect()
        }
    }
}
