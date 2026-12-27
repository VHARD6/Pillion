package com.custom.athercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteProgressMathTest {

    @Test
    fun curvedRoadUsesArcLengthInsteadOfStraightLineDistance() {
        // Detour shaped like an upside-down U (~110m north, ~110m east, ~110m south)
        val poly = listOf(
            LatLon(18.5000, 73.8000),
            LatLon(18.5010, 73.8000),
            LatLon(18.5010, 73.8010),
            LatLon(18.5000, 73.8010)
        )
        val stepPoints = listOf(poly.first(), poly.last())
        val stepIcons = intArrayOf(9, 11)
        val cumArc = RouteProgressMath.buildCumulativeArcMeters(poly)
        val stepArc = RouteProgressMath.mapStepArcMeters(stepPoints, poly, cumArc)

        val snap = RouteProgressMath.computeProgress(
            lat = 18.5000,
            lon = 73.8000,
            stepPoints = stepPoints,
            stepIcons = stepIcons,
            polyline = poly,
            cumArc = cumArc,
            stepArcMeters = stepArc,
            currentStepIdx = 0,
            accOk = true
        )
        val straight = RouteProgressMath.haversineMeters(18.5000, 73.8000, 18.5000, 73.8010)
        assertTrue("Expected arc distance (${snap.distToTurnMeters}m) >> straight line (${straight.toInt()}m)", snap.distToTurnMeters > straight * 2.5)
    }

    @Test
    fun curvedApproachDoesNotPrematurelySkipTurn() {
        // Rider is near the curve heading toward turn1, even though turn2 sits closer as the crow flies
        val poly = listOf(
            LatLon(18.5000, 73.8000),
            LatLon(18.5006, 73.8000),
            LatLon(18.5006, 73.8005),
            LatLon(18.5000, 73.8005)
        )
        val stepPoints = listOf(poly[0], poly[2], poly[3])
        val stepIcons = intArrayOf(9, 11, 2)
        val cumArc = RouteProgressMath.buildCumulativeArcMeters(poly)
        val stepArc = RouteProgressMath.mapStepArcMeters(stepPoints, poly, cumArc)

        val snap = RouteProgressMath.computeProgress(
            lat = 18.5002,
            lon = 73.8000,
            stepPoints = stepPoints,
            stepIcons = stepIcons,
            polyline = poly,
            cumArc = cumArc,
            stepArcMeters = stepArc,
            currentStepIdx = 0,
            accOk = true
        )
        assertEquals(0, snap.stepIdx)
        assertEquals(1, snap.nextStepIdx)
        assertEquals(11, snap.displayIcon)
        assertFalse(snap.isArrived)
    }

    @Test
    fun arriveIconSuppressedUntilWithinArrivalRadius() {
        val poly = listOf(
            LatLon(18.5000, 73.8000),
            LatLon(18.5020, 73.8000)
        )
        val stepPoints = listOf(poly[0], poly[1])
        val stepIcons = intArrayOf(9, 2)
        val cumArc = RouteProgressMath.buildCumulativeArcMeters(poly)
        val stepArc = RouteProgressMath.mapStepArcMeters(stepPoints, poly, cumArc)

        val midSnap = RouteProgressMath.computeProgress(
            lat = 18.5010,
            lon = 73.8000,
            stepPoints = stepPoints,
            stepIcons = stepIcons,
            polyline = poly,
            cumArc = cumArc,
            stepArcMeters = stepArc,
            currentStepIdx = 0,
            accOk = true
        )
        assertFalse(midSnap.isArrived)
        assertEquals("Should show straight (9) while still >100m away", 9, midSnap.displayIcon)

        val endSnap = RouteProgressMath.computeProgress(
            lat = 18.5019,
            lon = 73.8000,
            stepPoints = stepPoints,
            stepIcons = stepIcons,
            polyline = poly,
            cumArc = cumArc,
            stepArcMeters = stepArc,
            currentStepIdx = 0,
            accOk = true
        )
        assertTrue(endSnap.isArrived)
        assertEquals(2, endSnap.displayIcon)
    }

    @Test
    fun mapManeuverFromTextMatchesRiztaDeepViewTable() {
        assertEquals(2, AtherBleProtocol.mapManeuverFromText("You have arrived at destination").first)
        assertEquals(15, AtherBleProtocol.mapManeuverFromText("Make a U-turn").first)
        assertEquals(13, AtherBleProtocol.mapManeuverFromText("At the roundabout, take left exit 2").first)
        assertEquals(2, AtherBleProtocol.mapManeuverFromText("At the roundabout, take left exit 2").second)
        assertEquals(19, AtherBleProtocol.mapManeuverFromText("Sharp left onto Main Rd").first)
        assertEquals(20, AtherBleProtocol.mapManeuverFromText("Sharp right onto Ring Rd").first)
        assertEquals(17, AtherBleProtocol.mapManeuverFromText("Keep left at the junction").first)
        assertEquals(18, AtherBleProtocol.mapManeuverFromText("Slight right").first)
        assertEquals(10, AtherBleProtocol.mapManeuverFromText("Turn left").first)
        assertEquals(11, AtherBleProtocol.mapManeuverFromText("Turn right").first)
        assertEquals(9, AtherBleProtocol.mapManeuverFromText("Continue straight").first)
        assertEquals(21, AtherBleProtocol.mapManeuverFromText("Fork left").first)
        assertEquals(22, AtherBleProtocol.mapManeuverFromText("Fork right").first)
        assertEquals(25, AtherBleProtocol.mapManeuverFromText("Merge onto highway").first)
    }
}
