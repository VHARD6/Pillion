package com.custom.athercompanion

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(
    val lat: Double,
    val lon: Double
)

enum class RerouteDecision {
    ON_ROUTE,
    IGNORED_LOW_ACCURACY,
    OFF_ROUTE_PENDING,
    TRIGGER_REROUTE,
    COOLDOWN_ACTIVE
}

/**
 * Pure-Kotlin off-route detector and reroute cooldown state machine.
 * Zero android.* or org.json.* imports so all math and state transitions run natively on the JVM.
 */
class RouteTracker(
    val offRouteThresholdMeters: Double = 60.0,
    val maxAcceptableAccuracyMeters: Float = 50f,
    val requiredConsecutiveOffRoute: Int = 2,
    val rerouteCooldownMs: Long = 20_000L
) {
    private var consecutiveOffRoute: Int = 0
    private var lastRerouteAtMs: Long? = null

    @Synchronized
    fun reset() {
        consecutiveOffRoute = 0
        lastRerouteAtMs = null
    }

    @Synchronized
    fun evaluateLocation(
        lat: Double,
        lon: Double,
        accuracyMeters: Float?,
        nowMs: Long,
        polyline: List<LatLon>,
        isRerouting: Boolean = false
    ): RerouteDecision {
        if (!lat.isFinite() || !lon.isFinite()) {
            return RerouteDecision.IGNORED_LOW_ACCURACY
        }
        if (
            accuracyMeters == null ||
            !accuracyMeters.isFinite() ||
            accuracyMeters <= 0f ||
            accuracyMeters > maxAcceptableAccuracyMeters
        ) {
            return RerouteDecision.IGNORED_LOW_ACCURACY
        }

        if (polyline.isEmpty()) {
            consecutiveOffRoute = 0
            return RerouteDecision.ON_ROUTE
        }

        if (isRerouting) {
            consecutiveOffRoute = 0
            return RerouteDecision.COOLDOWN_ACTIVE
        }

        val distanceMeters = distanceToPolylineMeters(lat, lon, polyline)
        if (distanceMeters <= offRouteThresholdMeters) {
            consecutiveOffRoute = 0
            return RerouteDecision.ON_ROUTE
        }

        val lastTriggerMs = lastRerouteAtMs
        if (lastTriggerMs != null) {
            val elapsedMs = nowMs - lastTriggerMs
            if (elapsedMs >= 0L && elapsedMs < rerouteCooldownMs) {
                consecutiveOffRoute = 0
                return RerouteDecision.COOLDOWN_ACTIVE
            }
        }

        consecutiveOffRoute++
        val needed = requiredConsecutiveOffRoute.coerceAtLeast(1)
        if (consecutiveOffRoute >= needed) {
            consecutiveOffRoute = 0
            lastRerouteAtMs = nowMs
            return RerouteDecision.TRIGGER_REROUTE
        }

        return RerouteDecision.OFF_ROUTE_PENDING
    }

    fun haversineMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        if (!lat1.isFinite() || !lon1.isFinite() || !lat2.isFinite() || !lon2.isFinite()) {
            return Double.POSITIVE_INFINITY
        }
        if (lat1 == lat2 && lon1 == lon2) return 0.0

        val rLat1 = lat1 * DEG_TO_RAD
        val rLat2 = lat2 * DEG_TO_RAD
        val dLat = (lat2 - lat1) * DEG_TO_RAD
        val dLon = normalizeDeltaLon(lon2 - lon1) * DEG_TO_RAD

        val sinHalfLat = sin(dLat * 0.5)
        val sinHalfLon = sin(dLon * 0.5)
        val a = (sinHalfLat * sinHalfLat + cos(rLat1) * cos(rLat2) * sinHalfLon * sinHalfLon)
            .coerceIn(0.0, 1.0)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun distanceToPolylineMeters(
        lat: Double,
        lon: Double,
        polyline: List<LatLon>
    ): Double {
        if (!lat.isFinite() || !lon.isFinite() || polyline.isEmpty()) {
            return Double.POSITIVE_INFINITY
        }
        if (polyline.size == 1) {
            val p = polyline[0]
            return haversineMeters(lat, lon, p.lat, p.lon)
        }

        var minDistance = Double.POSITIVE_INFINITY
        for (i in 0 until polyline.size - 1) {
            val d = distanceToSegmentMeters(lat, lon, polyline[i], polyline[i + 1])
            if (d < minDistance) {
                minDistance = d
            }
        }
        if (!minDistance.isFinite()) {
            for (pt in polyline) {
                val d = haversineMeters(lat, lon, pt.lat, pt.lon)
                if (d < minDistance) minDistance = d
            }
        }
        return minDistance
    }

    private fun distanceToSegmentMeters(
        lat: Double,
        lon: Double,
        a: LatLon,
        b: LatLon
    ): Double {
        if (!a.lat.isFinite() || !a.lon.isFinite() || !b.lat.isFinite() || !b.lon.isFinite()) {
            return Double.POSITIVE_INFINITY
        }

        val dLonAB = normalizeDeltaLon(b.lon - a.lon)
        val midLon = normalizeDeltaLon(a.lon + dLonAB * 0.5)

        val aLonRel = normalizeDeltaLon(a.lon - midLon)
        val bLonRel = normalizeDeltaLon(b.lon - midLon)
        val pLonRel = normalizeDeltaLon(lon - midLon)

        val refLat = ((a.lat + b.lat) * 0.5).coerceIn(-90.0, 90.0)
        val cosRefLat = cos(refLat * DEG_TO_RAD)

        val ax = aLonRel * DEG_TO_RAD * EARTH_RADIUS_METERS * cosRefLat
        val ay = (a.lat - refLat) * DEG_TO_RAD * EARTH_RADIUS_METERS
        val bx = bLonRel * DEG_TO_RAD * EARTH_RADIUS_METERS * cosRefLat
        val by = (b.lat - refLat) * DEG_TO_RAD * EARTH_RADIUS_METERS
        val px = pLonRel * DEG_TO_RAD * EARTH_RADIUS_METERS * cosRefLat
        val py = (lat - refLat) * DEG_TO_RAD * EARTH_RADIUS_METERS

        val abx = bx - ax
        val aby = by - ay
        val lenSq = abx * abx + aby * aby
        if (lenSq <= 1e-9) {
            return haversineMeters(lat, lon, a.lat, a.lon)
        }

        val apx = px - ax
        val apy = py - ay
        val t = ((apx * abx + apy * aby) / lenSq).coerceIn(0.0, 1.0)

        val qLat = a.lat + t * (b.lat - a.lat)
        val qLon = normalizeDeltaLon(a.lon + t * dLonAB)
        return haversineMeters(lat, lon, qLat, qLon)
    }

    private fun normalizeDeltaLon(deltaDeg: Double): Double {
        var d = deltaDeg % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }

    companion object {
        private const val EARTH_RADIUS_METERS = 6_371_000.0
        private const val DEG_TO_RAD = PI / 180.0
    }
}
