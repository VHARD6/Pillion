package com.custom.athercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavBannerAndUpdateCheckerTest {

    @Test
    fun formatNavMusicBanner_roundaboutWithExit_formatsWithin11Chars() {
        val banner = DashFormatter.formatNavMusicBanner(
            icon = 13,
            exit = 2,
            distanceMeters = 150,
            instruction = "At roundabout, take exit 2 onto Ring Road"
        )
        assertEquals("EXIT 2 150M", banner)
        assertTrue(banner!!.length <= 11)
    }

    @Test
    fun formatNavMusicBanner_roundaboutWithoutExitNumber_usesRndabout() {
        val banner = DashFormatter.formatNavMusicBanner(
            icon = 14,
            exit = 0,
            distanceMeters = 80,
            instruction = "Enter roundabout"
        )
        assertEquals("RNDABOUT 80", banner)
        assertTrue(banner!!.length <= 11)
    }

    @Test
    fun formatNavMusicBanner_upcomingStreetWithin300m_formatsStreetHint() {
        val banner = DashFormatter.formatNavMusicBanner(
            icon = 10,
            exit = 0,
            distanceMeters = 120,
            instruction = "Turn left onto MG Road"
        )
        assertEquals("120M MG ROA", banner)
        assertTrue(banner!!.length <= 11)
    }

    @Test
    fun formatNavMusicBanner_farTurnWithoutRoundabout_returnsNull() {
        val banner = DashFormatter.formatNavMusicBanner(
            icon = 10,
            exit = 0,
            distanceMeters = 650,
            instruction = "Turn left onto MG Road"
        )
        assertNull(banner)
    }

    @Test
    fun isNewerVersion_comparesTagsCorrectly() {
        assertTrue(UpdateChecker.isNewerVersion("v2.1.0", "2.0-lite"))
        assertTrue(UpdateChecker.isNewerVersion("2.0.1", "2.0-lite"))
        assertFalse(UpdateChecker.isNewerVersion("v2.0", "2.0-lite"))
        assertFalse(UpdateChecker.isNewerVersion("v1.9.5", "2.0-lite"))
    }
}
