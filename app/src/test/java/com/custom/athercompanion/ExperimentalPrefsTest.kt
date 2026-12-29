package com.custom.athercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperimentalPrefsTest {

    @Test
    fun computeRideSavings_calculatesPetrolVsEvCorrectly() {
        val rides = listOf(
            RideRecord("Office", 10_000, 25, 1_700_000_000_000L),
            RideRecord("Home", 35_000, 70, 1_700_000_100_000L)
        )
        val s = ExperimentalPrefs.computeRideSavings(rides, petrolPriceInrPerLiter = 105)
        assertEquals(2, s.rideCount)
        assertEquals(45.0, s.totalKm, 0.001)
        assertEquals(95, s.totalMinutes)
        assertEquals(105.0, s.petrolCostInr, 0.01)
        assertEquals(11.25, s.evCostInr, 0.01)
        assertEquals(93.75, s.savedInr, 0.01)
    }

    @Test
    fun computeRideSavings_handlesEmptyList() {
        val s = ExperimentalPrefs.computeRideSavings(emptyList(), petrolPriceInrPerLiter = 105)
        assertEquals(0, s.rideCount)
        assertEquals(0.0, s.totalKm, 0.001)
        assertEquals(0.0, s.savedInr, 0.001)
    }

    @Test
    fun parseSharedDestination_parsesGeoUriWithLabel() {
        val parsed = ExperimentalPrefs.parseSharedDestination("geo:18.52040,73.85670?q=18.52040,73.85670(Shaniwar+Wada)")
        assertNotNull(parsed.lat)
        assertNotNull(parsed.lon)
        assertEquals(18.5204, parsed.lat!!, 0.0001)
        assertEquals(73.8567, parsed.lon!!, 0.0001)
        assertTrue(parsed.label.contains("Shaniwar Wada"))
    }

    @Test
    fun parseSharedDestination_parsesGoogleMapsAtUrlWithTitle() {
        val raw = "Pune Station\nhttps://www.google.com/maps/place/Pune/@18.52890,73.87440,17z"
        val parsed = ExperimentalPrefs.parseSharedDestination(raw)
        assertEquals(18.5289, parsed.lat!!, 0.0001)
        assertEquals(73.8744, parsed.lon!!, 0.0001)
        assertEquals("Pune Station", parsed.label)
    }

    @Test
    fun parseSharedDestination_parsesPlainQueryWithoutCoords() {
        val parsed = ExperimentalPrefs.parseSharedDestination("FC Road Pune")
        assertNull(parsed.lat)
        assertNull(parsed.lon)
        assertEquals("FC Road Pune", parsed.query)
    }
}
