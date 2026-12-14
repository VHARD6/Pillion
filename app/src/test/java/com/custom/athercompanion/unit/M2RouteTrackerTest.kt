package com.custom.athercompanion.unit

import com.custom.athercompanion.LatLon
import com.custom.athercompanion.RerouteDecision
import com.custom.athercompanion.RouteTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

class M2RouteTrackerTest {

    private fun offsetLatLon(origin: LatLon, northMeters: Double, eastMeters: Double): LatLon {
        val dLat = northMeters / 111_320.0
        val cosLat = cos(Math.toRadians(origin.lat)).coerceAtLeast(0.01)
        val dLon = eastMeters / (111_320.0 * cosLat)
        return LatLon(origin.lat + dLat, origin.lon + dLon)
    }

    @Test
    fun haversineMeters_identicalAndKnownDistances_matchGeographicExpectations() {
        val tracker = RouteTracker()

        assertEquals(0.0, tracker.haversineMeters(12.9716, 77.5946, 12.9716, 77.5946), 1e-6)

        val oneDegLat = tracker.haversineMeters(0.0, 77.0, 1.0, 77.0)
        assertTrue("Expected ~111.2 km, got $oneDegLat", oneDegLat in 110_700.0..111_700.0)

        val ab = tracker.haversineMeters(12.9716, 77.5946, 12.2958, 76.6394)
        val ba = tracker.haversineMeters(12.2958, 76.6394, 12.9716, 77.5946)
        assertEquals(ab, ba, 1e-6)
        assertTrue("Expected ~128 km BLR-MYS, got $ab", ab in 125_000.0..132_000.0)

        val eqDeg = tracker.haversineMeters(0.0, 10.0, 0.0, 11.0)
        val lat60Deg = tracker.haversineMeters(60.0, 10.0, 60.0, 11.0)
        val ratio = lat60Deg / eqDeg
        assertTrue("Expected cos(60) ~0.5 ratio, got $ratio", ratio in 0.48..0.52)
    }

    @Test
    fun haversineMeters_antimeridianAndAntipodalPoints_stayFiniteAndAccurate() {
        val tracker = RouteTracker()

        val acrossAntimeridian = tracker.haversineMeters(0.0, 179.999, 0.0, -179.999)
        assertTrue("Expected ~222 m across antimeridian, got $acrossAntimeridian", acrossAntimeridian in 215.0..230.0)

        val eqAntipodal = tracker.haversineMeters(0.0, 0.0, 0.0, 180.0)
        assertFalse(eqAntipodal.isNaN())
        assertTrue("Expected ~20,015 km antipodal, got $eqAntipodal", eqAntipodal in 19_900_000.0..20_100_000.0)

        val poleAntipodal = tracker.haversineMeters(90.0, 0.0, -90.0, 0.0)
        assertFalse(poleAntipodal.isNaN())
        assertTrue("Expected ~20,015 km pole-to-pole, got $poleAntipodal", poleAntipodal in 19_900_000.0..20_100_000.0)
    }

    @Test
    fun distanceToPolylineMeters_emptySinglePointAndDegenerateSegments_doNotProduceNaN() {
        val tracker = RouteTracker()
        val p = LatLon(12.9716, 77.5946)

        val emptyDist = tracker.distanceToPolylineMeters(p.lat, p.lon, emptyList())
        assertFalse(emptyDist.isNaN())
        assertEquals(Double.POSITIVE_INFINITY, emptyDist, 0.0)

        val q75 = offsetLatLon(p, northMeters = 75.0, eastMeters = 0.0)
        val singleDist = tracker.distanceToPolylineMeters(q75.lat, q75.lon, listOf(p))
        assertTrue("Expected ~75 m, got $singleDist", singleDist in 70.0..80.0)

        val q50 = offsetLatLon(p, northMeters = 50.0, eastMeters = 0.0)
        val zeroLenDist = tracker.distanceToPolylineMeters(q50.lat, q50.lon, listOf(p, p))
        assertFalse(zeroLenDist.isNaN())
        assertTrue("Expected ~50 m, got $zeroLenDist", zeroLenDist in 45.0..55.0)
    }

    @Test
    fun distanceToPolylineMeters_crossTrackProjectionEndpointClampingAndAntimeridian_areAccurate() {
        val tracker = RouteTracker()
        val p1 = LatLon(12.9716, 77.5946)
        val p2 = offsetLatLon(p1, northMeters = 0.0, eastMeters = 600.0)
        val p3 = offsetLatLon(p2, northMeters = 400.0, eastMeters = 0.0)
        val polyline = listOf(p1, p2, p3)

        assertTrue(tracker.distanceToPolylineMeters(p1.lat, p1.lon, polyline) < 1.0)
        val midSeg1 = offsetLatLon(p1, northMeters = 0.0, eastMeters = 300.0)
        assertTrue(tracker.distanceToPolylineMeters(midSeg1.lat, midSeg1.lon, polyline) < 1.5)

        val onSeg2 = offsetLatLon(p2, northMeters = 200.0, eastMeters = 0.0)
        assertTrue(tracker.distanceToPolylineMeters(onSeg2.lat, onSeg2.lon, polyline) < 2.0)

        val perp45 = offsetLatLon(p1, northMeters = 45.0, eastMeters = 300.0)
        val perpDist = tracker.distanceToPolylineMeters(perp45.lat, perp45.lon, listOf(p1, p2))
        assertTrue("Expected ~45 m perpendicular distance, got $perpDist", perpDist in 40.0..50.0)

        val beforeStart = offsetLatLon(p1, northMeters = 0.0, eastMeters = -80.0)
        val dBefore = tracker.distanceToPolylineMeters(beforeStart.lat, beforeStart.lon, listOf(p1, p2))
        assertTrue("Expected ~80 m clamped to p1, got $dBefore", dBefore in 75.0..85.0)

        val beyondEnd = offsetLatLon(p2, northMeters = 0.0, eastMeters = 100.0)
        val dBeyond = tracker.distanceToPolylineMeters(beyondEnd.lat, beyondEnd.lon, listOf(p1, p2))
        assertTrue("Expected ~100 m clamped to p2, got $dBeyond", dBeyond in 95.0..105.0)

        val antiA = LatLon(0.0, 179.999)
        val antiB = LatLon(0.0, -179.999)
        val antiMidOff = LatLon(0.00045, 180.0) // ~50m north of midpoint across antimeridian
        val antiDist = tracker.distanceToPolylineMeters(antiMidOff.lat, antiMidOff.lon, listOf(antiA, antiB))
        assertTrue("Expected ~50 m across antimeridian segment, got $antiDist", antiDist in 45.0..55.0)
    }

    @Test
    fun evaluateLocation_accuracyGate_ignoresNullZeroNegativeNonFiniteAndOverThreshold() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, offsetLatLon(start, 0.0, 500.0))
        val onPt = offsetLatLon(start, 10.0, 200.0)

        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(onPt.lat, onPt.lon, 50.0f, 1_000L, polyline))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(onPt.lat, onPt.lon, 50.1f, 2_000L, polyline))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(onPt.lat, onPt.lon, null, 3_000L, polyline))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(onPt.lat, onPt.lon, 0f, 4_000L, polyline))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(onPt.lat, onPt.lon, -5f, 5_000L, polyline))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(onPt.lat, onPt.lon, Float.NaN, 6_000L, polyline))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(onPt.lat, onPt.lon, Float.POSITIVE_INFINITY, 7_000L, polyline))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(Double.NaN, onPt.lon, 10f, 8_000L, polyline))
    }

    @Test
    fun evaluateLocation_lowAccuracyFix_preservesExistingOffRouteStreak() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, offsetLatLon(start, 0.0, 500.0))
        val off65 = offsetLatLon(start, 65.0, 200.0)
        val off120 = offsetLatLon(start, 120.0, 200.0)

        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(off65.lat, off65.lon, 10f, 1_000L, polyline, false))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(off120.lat, off120.lon, 80f, 3_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(off65.lat, off65.lon, 10f, 5_000L, polyline, false))
    }

    @Test
    fun evaluateLocation_offRouteThresholdAndConsecutiveHysteresis_requireTwoGoodFixes() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, offsetLatLon(start, 0.0, 500.0))
        val inside55 = offsetLatLon(start, 55.0, 200.0)
        val outside65 = offsetLatLon(start, 65.0, 200.0)

        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(inside55.lat, inside55.lon, 10f, 1_000L, polyline, false))
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(outside65.lat, outside65.lon, 10f, 2_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(outside65.lat, outside65.lon, 10f, 4_000L, polyline, false))

        val strictTracker = RouteTracker(requiredConsecutiveOffRoute = 3)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, strictTracker.evaluateLocation(outside65.lat, outside65.lon, 10f, 1_000L, polyline, false))
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, strictTracker.evaluateLocation(outside65.lat, outside65.lon, 10f, 3_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, strictTracker.evaluateLocation(outside65.lat, outside65.lon, 10f, 5_000L, polyline, false))
    }

    @Test
    fun evaluateLocation_recoveryBackOnRoute_resetsConsecutiveOffRouteStreak() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, offsetLatLon(start, 0.0, 500.0))
        val off = offsetLatLon(start, 90.0, 200.0)
        val on = offsetLatLon(start, 10.0, 200.0)

        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(off.lat, off.lon, 10f, 1_000L, polyline, false))
        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(on.lat, on.lon, 10f, 3_000L, polyline, false))
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(off.lat, off.lon, 10f, 5_000L, polyline, false))
    }

    @Test
    fun evaluateLocation_cooldown_blocksThrashingUntilExact20sBoundary() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, offsetLatLon(start, 0.0, 500.0))
        val off = offsetLatLon(start, 95.0, 200.0)

        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(off.lat, off.lon, 10f, 8_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(off.lat, off.lon, 10f, 10_000L, polyline, false))

        assertEquals(RerouteDecision.COOLDOWN_ACTIVE, tracker.evaluateLocation(off.lat, off.lon, 10f, 10_001L, polyline, false))
        assertEquals(RerouteDecision.COOLDOWN_ACTIVE, tracker.evaluateLocation(off.lat, off.lon, 10f, 20_000L, polyline, false))
        assertEquals(RerouteDecision.COOLDOWN_ACTIVE, tracker.evaluateLocation(off.lat, off.lon, 10f, 29_999L, polyline, false))

        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(off.lat, off.lon, 10f, 30_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(off.lat, off.lon, 10f, 32_000L, polyline, false))
    }

    @Test
    fun evaluateLocation_smallInitialTimestamps_doNotFalselyActivateCooldown() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, offsetLatLon(start, 0.0, 500.0))
        val off = offsetLatLon(start, 95.0, 200.0)

        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(off.lat, off.lon, 10f, 0L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(off.lat, off.lon, 10f, 500L, polyline, false))
    }

    @Test
    fun evaluateLocation_recoveryOnRouteDuringCooldown_returnsOnRouteAndClearsStreak() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, offsetLatLon(start, 0.0, 500.0))
        val off = offsetLatLon(start, 95.0, 200.0)
        val on = offsetLatLon(start, 10.0, 200.0)

        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(off.lat, off.lon, 10f, 8_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(off.lat, off.lon, 10f, 10_000L, polyline, false))

        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(on.lat, on.lon, 10f, 15_000L, polyline, false))
        assertEquals(RerouteDecision.COOLDOWN_ACTIVE, tracker.evaluateLocation(off.lat, off.lon, 10f, 18_000L, polyline, false))
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(off.lat, off.lon, 10f, 30_000L, polyline, false))
    }

    @Test
    fun evaluateLocation_isReroutingLock_suppressesTriggerAcrossRepeatedOffRouteFixes() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, offsetLatLon(start, 0.0, 500.0))
        val off = offsetLatLon(start, 100.0, 200.0)
        val on = offsetLatLon(start, 5.0, 200.0)

        val d1 = tracker.evaluateLocation(off.lat, off.lon, 8f, 1_000L, polyline, isRerouting = true)
        val d2 = tracker.evaluateLocation(off.lat, off.lon, 8f, 4_000L, polyline, isRerouting = true)
        val d3 = tracker.evaluateLocation(off.lat, off.lon, 8f, 7_000L, polyline, isRerouting = true)
        assertNotEquals(RerouteDecision.TRIGGER_REROUTE, d1)
        assertNotEquals(RerouteDecision.TRIGGER_REROUTE, d2)
        assertNotEquals(RerouteDecision.TRIGGER_REROUTE, d3)

        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(on.lat, on.lon, 8f, 10_000L, polyline, isRerouting = false))
    }

    @Test
    fun evaluateLocation_emptyPolyline_neverTriggersReroute() {
        val tracker = RouteTracker()
        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(12.9716, 77.5946, 5f, 1_000L, emptyList(), false))
        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(13.0000, 77.6000, 5f, 3_000L, emptyList(), false))
        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(13.1000, 77.7000, 5f, 5_000L, emptyList(), false))
    }

    @Test
    fun reset_clearsPendingStreakAndActiveCooldown() {
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, offsetLatLon(start, 0.0, 500.0))
        val off = offsetLatLon(start, 95.0, 200.0)

        // Case A: clears pending off-route streak
        val trackerA = RouteTracker()
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, trackerA.evaluateLocation(off.lat, off.lon, 10f, 1_000L, polyline, false))
        trackerA.reset()
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, trackerA.evaluateLocation(off.lat, off.lon, 10f, 3_000L, polyline, false))

        // Case B: clears active cooldown
        val trackerB = RouteTracker()
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, trackerB.evaluateLocation(off.lat, off.lon, 10f, 10_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, trackerB.evaluateLocation(off.lat, off.lon, 10f, 12_000L, polyline, false))
        trackerB.reset()
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, trackerB.evaluateLocation(off.lat, off.lon, 10f, 13_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, trackerB.evaluateLocation(off.lat, off.lon, 10f, 15_000L, polyline, false))
    }
}
