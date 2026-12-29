package com.custom.athercompanion

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin along-route polyline projection and step-progress calculator.
 * Uses road arc-length instead of straight-line crow-flies distance so curved
 * roads, flyovers, and loops report accurate turn distances without false reroutes.
 */
object RouteProgressMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val DEG_TO_RAD = PI / 180.0

    data class PolylineProjection(
        val arcMeters: Double,
        val crossTrackMeters: Double,
        val segmentIndex: Int
    )

    data class ProgressSnapshot(
        val stepIdx: Int,
        val nextStepIdx: Int,
        val distToTurnMeters: Int,
        val remainingMeters: Int,
        val riderArcMeters: Double,
        val crossTrackMeters: Double,
        val isArrived: Boolean,
        val displayIcon: Int,
        val segmentIndex: Int = 0
    )

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        if (!lat1.isFinite() || !lon1.isFinite() || !lat2.isFinite() || !lon2.isFinite()) {
            return Double.POSITIVE_INFINITY
        }
        if (lat1 == lat2 && lon1 == lon2) return 0.0
        val rLat1 = lat1 * DEG_TO_RAD
        val rLat2 = lat2 * DEG_TO_RAD
        val dLat = (lat2 - lat1) * DEG_TO_RAD
        val dLon = normalizeDeltaLon(lon2 - lon1) * DEG_TO_RAD
        val shLat = sin(dLat * 0.5)
        val shLon = sin(dLon * 0.5)
        val a = (shLat * shLat + cos(rLat1) * cos(rLat2) * shLon * shLon).coerceIn(0.0, 1.0)
        return EARTH_RADIUS_METERS * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }

    fun buildCumulativeArcMeters(polyline: List<LatLon>): DoubleArray {
        val n = polyline.size
        if (n == 0) return DoubleArray(0)
        val cum = DoubleArray(n)
        for (i in 1 until n) {
            val d = haversineMeters(
                polyline[i - 1].lat, polyline[i - 1].lon,
                polyline[i].lat, polyline[i].lon
            )
            cum[i] = cum[i - 1] + if (d.isFinite()) d else 0.0
        }
        return cum
    }

    fun projectOntoPolyline(
        lat: Double,
        lon: Double,
        polyline: List<LatLon>,
        cumArc: DoubleArray,
        minSegmentIndex: Int = 0
    ): PolylineProjection {
        if (polyline.isEmpty() || cumArc.isEmpty()) {
            return PolylineProjection(0.0, Double.POSITIVE_INFINITY, 0)
        }
        if (polyline.size == 1) {
            return PolylineProjection(0.0, haversineMeters(lat, lon, polyline[0].lat, polyline[0].lon), 0)
        }
        val startIdx = minSegmentIndex.coerceIn(0, polyline.size - 2)
        var bestDist = Double.POSITIVE_INFINITY
        var bestArc = cumArc[startIdx]
        var bestSeg = startIdx

        for (i in startIdx until polyline.size - 1) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val t = projectParamOnSegment(lat, lon, a, b)
            val dLon = normalizeDeltaLon(b.lon - a.lon)
            val qLat = a.lat + t * (b.lat - a.lat)
            val qLon = normalizeDeltaLon(a.lon + t * dLon)
            val d = haversineMeters(lat, lon, qLat, qLon)
            if (d < bestDist) {
                bestDist = d
                val segLen = (cumArc[i + 1] - cumArc[i]).coerceAtLeast(0.0)
                bestArc = cumArc[i] + t * segLen
                bestSeg = i
            }
        }
        return PolylineProjection(bestArc, bestDist, bestSeg)
    }

    /**
     * Maps each maneuver step to a monotonic cumulative arc-length along [polyline].
     * Ensures overlapping roads, U-turns, or loops match steps in route order.
     */
    fun mapStepArcMeters(
        stepPoints: List<LatLon>,
        polyline: List<LatLon>,
        cumArc: DoubleArray
    ): DoubleArray {
        val m = stepPoints.size
        if (m == 0) return DoubleArray(0)
        val out = DoubleArray(m)
        if (polyline.size < 2 || cumArc.size != polyline.size) {
            for (i in 1 until m) {
                val d = haversineMeters(
                    stepPoints[i - 1].lat, stepPoints[i - 1].lon,
                    stepPoints[i].lat, stepPoints[i].lon
                )
                out[i] = out[i - 1] + if (d.isFinite()) d else 0.0
            }
            return out
        }

        var searchSeg = 0
        var prevArc = 0.0
        for (i in 0 until m) {
            val pt = stepPoints[i]
            // Prefer nearest match at or after previous step segment so loops don't snap backward
            val proj = projectOntoPolyline(pt.lat, pt.lon, polyline, cumArc, minSegmentIndex = searchSeg)
            if (proj.arcMeters >= prevArc) {
                out[i] = proj.arcMeters
                prevArc = proj.arcMeters
                searchSeg = proj.segmentIndex
            } else {
                out[i] = prevArc
            }
        }
        return out
    }

    /**
     * Advances step index along the polyline and computes exact road distance to the
     * next maneuver and destination. Suppresses icon=2 (DESTINATION REACHED) until
     * the rider actually reaches the final step (< [arrivalRadiusMeters]).
     */
    fun computeProgress(
        lat: Double,
        lon: Double,
        stepPoints: List<LatLon>,
        stepIcons: IntArray,
        polyline: List<LatLon>,
        cumArc: DoubleArray,
        stepArcMeters: DoubleArray,
        currentStepIdx: Int,
        accOk: Boolean,
        arrivalRadiusMeters: Double = 35.0,
        stepAdvanceRadiusMeters: Double = 25.0,
        lastSegmentIndex: Int = 0
    ): ProgressSnapshot {
        val count = stepPoints.size
        if (count == 0) {
            return ProgressSnapshot(0, 0, 0, 0, 0.0, 0.0, false, 9, 0)
        }

        val hasPoly = polyline.size >= 2 && cumArc.size == polyline.size && stepArcMeters.size == count
        val proj = if (hasPoly) {
            val maxSeg = polyline.size - 2
            if (lastSegmentIndex > 0 && lastSegmentIndex <= maxSeg) {
                val winStart = (lastSegmentIndex - 2).coerceAtLeast(0)
                val winEnd = (lastSegmentIndex + 25).coerceAtMost(maxSeg)
                val subPoly = polyline.subList(winStart, winEnd + 2)
                val subArc = cumArc.copyOfRange(winStart, winEnd + 2)
                val local = projectOntoPolyline(lat, lon, subPoly, subArc, minSegmentIndex = 0)
                if (local.crossTrackMeters <= 45.0) {
                    local.copy(segmentIndex = winStart + local.segmentIndex)
                } else {
                    projectOntoPolyline(lat, lon, polyline, cumArc, minSegmentIndex = 0)
                }
            } else {
                projectOntoPolyline(lat, lon, polyline, cumArc, minSegmentIndex = 0)
            }
        } else {
            PolylineProjection(0.0, Double.POSITIVE_INFINITY, 0)
        }
        val onPoly = hasPoly && proj.crossTrackMeters <= 60.0

        var idx = currentStepIdx.coerceIn(0, count - 1)
        if (accOk) {
            while (idx < count - 1) {
                val nextPt = stepPoints[idx + 1]
                val straightToNext = haversineMeters(lat, lon, nextPt.lat, nextPt.lon)
                val passedAlongRoute = onPoly && proj.arcMeters >= stepArcMeters[idx + 1] - 18.0
                val reachedTurn = straightToNext < stepAdvanceRadiusMeters
                if (passedAlongRoute || reachedTurn) {
                    idx++
                } else {
                    break
                }
            }
        }

        val nextIdx = (idx + 1).coerceAtMost(count - 1)
        val nextPt = stepPoints[nextIdx]
        val straightToNext = haversineMeters(lat, lon, nextPt.lat, nextPt.lon)
        val distToTurn = if (onPoly) {
            val arcGap = (stepArcMeters[nextIdx] - proj.arcMeters).coerceAtLeast(0.0)
            arcGap.toInt()
        } else {
            if (straightToNext.isFinite()) straightToNext.toInt().coerceAtLeast(0) else 0
        }

        val totalArc = if (hasPoly) cumArc[cumArc.lastIndex] else 0.0
        val remDist = if (onPoly) {
            (totalArc - proj.arcMeters).toInt().coerceAtLeast(distToTurn)
        } else {
            var sum = distToTurn
            for (i in nextIdx until count - 1) {
                val d = haversineMeters(
                    stepPoints[i].lat, stepPoints[i].lon,
                    stepPoints[i + 1].lat, stepPoints[i + 1].lon
                )
                if (d.isFinite()) sum += d.toInt()
            }
            sum
        }

        val finalPt = stepPoints[count - 1]
        val straightToFinal = haversineMeters(lat, lon, finalPt.lat, finalPt.lon)
        val isArrived = accOk && (
            (idx == count - 1 && (straightToFinal < arrivalRadiusMeters || (onPoly && remDist < arrivalRadiusMeters))) ||
                (straightToFinal < arrivalRadiusMeters && remDist < 60)
            )

        val rawIcon = stepIcons.getOrElse(nextIdx) { 9 }
        // Never flash green DESTINATION REACHED bar while still riding toward the destination
        val displayIcon = when {
            isArrived -> 2
            rawIcon == 2 -> 9
            else -> rawIcon
        }

        return ProgressSnapshot(
            stepIdx = idx,
            nextStepIdx = nextIdx,
            distToTurnMeters = distToTurn,
            remainingMeters = remDist,
            riderArcMeters = proj.arcMeters,
            crossTrackMeters = proj.crossTrackMeters,
            isArrived = isArrived,
            displayIcon = displayIcon,
            segmentIndex = proj.segmentIndex
        )
    }

    private fun projectParamOnSegment(lat: Double, lon: Double, a: LatLon, b: LatLon): Double {
        if (!a.lat.isFinite() || !a.lon.isFinite() || !b.lat.isFinite() || !b.lon.isFinite()) return 0.0
        val dLonAB = normalizeDeltaLon(b.lon - a.lon)
        val midLon = normalizeDeltaLon(a.lon + dLonAB * 0.5)
        val refLat = ((a.lat + b.lat) * 0.5).coerceIn(-90.0, 90.0)
        val cosRef = cos(refLat * DEG_TO_RAD)

        val ax = normalizeDeltaLon(a.lon - midLon) * DEG_TO_RAD * EARTH_RADIUS_METERS * cosRef
        val ay = (a.lat - refLat) * DEG_TO_RAD * EARTH_RADIUS_METERS
        val bx = normalizeDeltaLon(b.lon - midLon) * DEG_TO_RAD * EARTH_RADIUS_METERS * cosRef
        val by = (b.lat - refLat) * DEG_TO_RAD * EARTH_RADIUS_METERS
        val px = normalizeDeltaLon(lon - midLon) * DEG_TO_RAD * EARTH_RADIUS_METERS * cosRef
        val py = (lat - refLat) * DEG_TO_RAD * EARTH_RADIUS_METERS

        val abx = bx - ax
        val aby = by - ay
        val lenSq = abx * abx + aby * aby
        if (lenSq <= 1e-9) return 0.0
        return (((px - ax) * abx + (py - ay) * aby) / lenSq).coerceIn(0.0, 1.0)
    }

    private fun normalizeDeltaLon(deltaDeg: Double): Double {
        var d = deltaDeg % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }
}
