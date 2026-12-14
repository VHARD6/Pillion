package com.custom.athercompanion.e2e

import com.custom.athercompanion.AtherBleProtocol
import com.custom.athercompanion.DashFormatter
import com.custom.athercompanion.LatLon
import com.custom.athercompanion.RerouteDecision
import com.custom.athercompanion.RouteTracker
import com.custom.athercompanion.SavedPlace
import com.custom.athercompanion.SavedPlacesCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tier 3 — Cross-Feature Combinations (Opaque-Box E2E Suite)
 * Covers pairwise and multi-feature interactions across F1–F13 (15 tests, >= N=13).
 */
class Tier3CrossFeatureTest {

    @Test
    fun t3_01_savedPlacePersistenceToCoordinateRouteAndPolylineTracking() {
        val place = SavedPlace(id = "office", label = "Office", query = "MG Road", lat = 12.9756, lon = 77.6066)
        val restored = SavedPlacesCodec.decode(SavedPlacesCodec.encode(listOf(place))).single()

        val cls = Class.forName("com.custom.athercompanion.OfflineNavEngine", false, this::class.java.classLoader)
        assertTrue(cls.declaredMethods.any { it.name == "startNavigation" && it.parameterTypes.size == 4 })

        val origin = LatLon(12.9716, 77.5946)
        val dest = LatLon(restored.lat!!, restored.lon!!)
        val route = listOf(origin, dest)
        val tracker = RouteTracker()
        val mid = LatLon((origin.lat + dest.lat) / 2.0, (origin.lon + dest.lon) / 2.0)
        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(mid.lat, mid.lon, 12f, 1_000L, route, false))
    }

    @Test
    fun t3_02_offRouteTriggerToReroutedDistanceAndAtherRounding() {
        val origin = LatLon(12.9716, 77.5946)
        val dest = E2eSupport.offsetLatLon(origin, 0.0, 1500.0)
        val route = listOf(origin, dest)
        val tracker = RouteTracker()

        val wrongTurn = E2eSupport.offsetLatLon(origin, 110.0, 400.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(wrongTurn.lat, wrongTurn.lon, 10f, 1_000L, route, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(wrongTurn.lat, wrongTurn.lon, 10f, 4_000L, route, false))

        val reroutedRemaining = tracker.haversineMeters(wrongTurn.lat, wrongTurn.lon, dest.lat, dest.lon).toInt()
        val roundedRemaining = DashFormatter.roundAtherDistance(reroutedRemaining)
        assertTrue("Expected >1000m rounded to 100m multiple, got $roundedRemaining", roundedRemaining % 100 == 0 && roundedRemaining >= 1000)
    }

    @Test
    fun t3_03_mapsTextParsingToAtherDistanceRoundingAndServiceDRouting() {
        val (icon, exit) = AtherBleProtocol.mapManeuverFromText("At the roundabout, take exit 3")
        val dist = AtherBleProtocol.parseDistanceMeters("470 m")
        val rounded = DashFormatter.roundAtherDistance(dist)

        assertEquals(18, icon)
        assertEquals(3, exit)
        assertEquals(450, rounded)
        assertEquals(AtherBleProtocol.SERVICE_D, AtherBleProtocol.serviceForType(6))
    }

    @Test
    fun t3_04_spotifyNoiseCleanupPairedWithServiceBRouting() {
        val cleanTitle = DashFormatter.formatMediaTitle("Midnight Rain (feat. Guest) - Remastered 2023")
        val cleanArtist = DashFormatter.formatMediaArtist("  Taylor   Swift  \n ")
        assertEquals("Midnight Rain", cleanTitle)
        assertEquals("Taylor Swift", cleanArtist)
        assertEquals(AtherBleProtocol.SERVICE_B, AtherBleProtocol.serviceForType(2))
        assertNotEquals(AtherBleProtocol.serviceForType(2), AtherBleProtocol.serviceForType(6))
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun t3_05_whatsappFormattingFeedsBuildWhatsappAlertJsonAndServiceC() {
        val rawMsg = "Hey!\nJust parked at gate 3.\tRunning 5 mins late due to traffic near Indiranagar."
        val formatted = DashFormatter.formatWhatsappText(rawMsg)
        val json = AtherBleProtocol.buildWhatsappAlertJson("Kiran", rawMsg, "com.whatsapp", 123456L)
        val root = E2eSupport.parseJsonObject(json)
        val data = root["data"] as Map<String, Any?>

        assertEquals(formatted, data["message"])
        assertEquals("9f30e471-a96f-439e-acf6-04e1811917b3", AtherBleProtocol.serviceForType(4).toString())
    }

    @Test
    fun t3_06_bleServicesDisjointAcrossCallMediaWhatsappAndTbt() {
        val svcCall = AtherBleProtocol.serviceForType(1)
        val svcMedia = AtherBleProtocol.serviceForType(2)
        val svcWhatsapp = AtherBleProtocol.serviceForType(4)
        val svcTbt = AtherBleProtocol.serviceForType(6)
        assertEquals(4, setOf(svcCall, svcMedia, svcWhatsapp, svcTbt).size)
    }

    @Test
    fun t3_07_lShapedRouteMissTurnWithGpsSpikeAndCooldown() {
        val a = LatLon(12.9716, 77.5946)
        val corner = E2eSupport.offsetLatLon(a, 0.0, 500.0)
        val b = E2eSupport.offsetLatLon(corner, 500.0, 0.0)
        val route = listOf(a, corner, b)
        val tracker = RouteTracker()

        // Approach corner on-route
        val nearCorner = E2eSupport.offsetLatLon(corner, 0.0, -30.0)
        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(nearCorner.lat, nearCorner.lon, 8f, 1_000L, route, false))

        // Rider misses left turn and continues straight east past corner
        val missed1 = E2eSupport.offsetLatLon(corner, 0.0, 75.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(missed1.lat, missed1.lon, 8f, 3_000L, route, false))

        // Transient GPS accuracy spike does not trigger reroute
        val glitch = E2eSupport.offsetLatLon(corner, 0.0, 120.0)
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(glitch.lat, glitch.lon, 95f, 5_000L, route, false))

        // Confirmed off-route triggers reroute
        val missed2 = E2eSupport.offsetLatLon(corner, 0.0, 110.0)
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(missed2.lat, missed2.lon, 8f, 7_000L, route, false))

        // Within 20s cooldown stays COOLDOWN_ACTIVE
        assertEquals(RerouteDecision.COOLDOWN_ACTIVE, tracker.evaluateLocation(missed2.lat, missed2.lon, 8f, 15_000L, route, false))
    }

    @Test
    fun t3_08_savedPlacesCrudAndDestinationSwitchResetsTracker() {
        var places = SavedPlacesCodec.addOrUpdate(emptyList(), SavedPlace("home", "Home", "Jayanagar", 12.9299, 77.5838))
        places = SavedPlacesCodec.addOrUpdate(places, SavedPlace("gym", "Gym", "Koramangala", 12.9352, 77.6245))
        places = SavedPlacesCodec.removeById(places, "home")
        val decoded = SavedPlacesCodec.decode(SavedPlacesCodec.encode(places))
        assertEquals(1, decoded.size)
        assertEquals("gym", decoded[0].id)

        val tracker1 = RouteTracker()
        val r1 = listOf(LatLon(12.9299, 77.5838), LatLon(12.9299, 77.5938))
        val off1 = E2eSupport.offsetLatLon(r1[0], 90.0, 100.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker1.evaluateLocation(off1.lat, off1.lon, 10f, 1_000L, r1, false))

        // Switching to gym creates/resets tracker
        val tracker2 = RouteTracker()
        val gymDest = LatLon(decoded[0].lat!!, decoded[0].lon!!)
        val r2 = listOf(LatLon(12.9300, 77.6200), gymDest)
        assertEquals(RerouteDecision.ON_ROUTE, tracker2.evaluateLocation(gymDest.lat, gymDest.lon, 10f, 2_000L, r2, false))
    }

    @Test
    fun t3_09_distanceCountdownAcrossAllFiveRoundingBands() {
        val rawSequence = listOf(1460, 960, 340, 155, 17, 4)
        val rounded = rawSequence.map { DashFormatter.roundAtherDistance(it) }
        assertEquals(listOf(1500, 950, 350, 160, 10, 0), rounded)
    }

    @Test
    fun t3_10_sendSmsManifestMainActivityPrefsAndBleServiceChain() {
        val manifest = E2eSupport.projectFile("app/src/main/AndroidManifest.xml").readText()
        val main = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/MainActivity.kt").readText()
        val store = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/SavedPlacesStore.kt").readText()
        val service = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/AtherBleService.kt").readText()

        assertTrue(manifest.contains("android.permission.SEND_SMS"))
        assertTrue(main.contains("Manifest.permission.SEND_SMS"))
        assertTrue(store.contains("quick_reply_sms"))
        assertTrue(service.contains("RX_CALL_DECLINE_SMS") && service.contains("hasSmsPermission"))
    }

    @Test
    fun t3_11_callAlertWhatsappAndDeclineSmsCoexistWithoutCollision() {
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(1))
        assertEquals(AtherBleProtocol.SERVICE_C, AtherBleProtocol.serviceForType(4))
        assertEquals(8, AtherBleProtocol.RX_CALL_DECLINE_SMS)
        val waPayload = AtherBleProtocol.buildWhatsappAlertJson("Mom", "Call me when you reach", "com.whatsapp", 777L)
        val parsed = E2eSupport.parseJsonObject(waPayload)
        assertEquals(4L, parsed["t"])
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun t3_12_whatsappAndBusinessPayloadsShareServiceCAndStrictSchema() {
        val personal = E2eSupport.parseJsonObject(
            AtherBleProtocol.buildWhatsappAlertJson("Alice", "Coffee?", "com.whatsapp", 10L)
        )
        val business = E2eSupport.parseJsonObject(
            AtherBleProtocol.buildWhatsappAlertJson("Ather Grid", "Fast charger available", "com.whatsapp.w4b", 20L)
        )
        assertEquals(4L, personal["t"])
        assertEquals(4L, business["t"])
        assertEquals("com.whatsapp", (personal["data"] as Map<String, Any?>)["package"])
        assertEquals("com.whatsapp.w4b", (business["data"] as Map<String, Any?>)["package"])
        assertEquals(AtherBleProtocol.SERVICE_C_UUID_STR, AtherBleProtocol.serviceForTypeUuid(4))
    }

    @Test
    fun t3_13_savedPlacesAndQuickReplyKeysIsolatedInAtherCompanionPrefs() {
        val store = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/SavedPlacesStore.kt").readText()
        assertTrue(store.contains("ather_companion"))
        assertTrue(store.contains("saved_places"))
        assertTrue(store.contains("quick_reply_sms"))
        assertNotEquals("saved_places", "quick_reply_sms")
    }

    @Test
    fun t3_14_uiLayoutMaintainsThemeWhileAddingSavedPlacesAndSmsConfig() {
        val layout = E2eSupport.projectFile("app/src/main/res/layout/activity_main.xml").readText()
        assertTrue(layout.contains("#F4F5F7"))
        assertTrue(layout.contains("#111418"))
        assertFalse(layout.contains("androidx."))
        assertFalse(layout.contains("com.google.android.material"))
        assertTrue(layout.lowercase().contains("saved") || layout.lowercase().contains("favorite"))
    }

    @Test
    fun t3_15_pureJvmPipelineRunsEndToEndWithZeroAndroidxAndSmallFootprint() {
        val gradle = E2eSupport.projectFile("app/build.gradle.kts").readText()
        assertFalse(gradle.contains("androidx."))
        val rounded = DashFormatter.roundAtherDistance(740)
        val title = DashFormatter.formatMediaTitle("Believer (feat. X) - Live")
        val wa = E2eSupport.parseJsonObject(AtherBleProtocol.buildWhatsappAlertJson("Sam", "At stop", "com.whatsapp", 1L))
        val places = SavedPlacesCodec.decode(SavedPlacesCodec.encode(listOf(SavedPlace("1", "Home", "BLR", 12.97, 77.59))))
        assertEquals(750, rounded)
        assertEquals("Believer", title)
        assertEquals(4L, wa["t"])
        assertEquals(1, places.size)
    }
}
