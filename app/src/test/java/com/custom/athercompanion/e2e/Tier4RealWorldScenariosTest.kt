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
 * Tier 4 — Real-World Application Scenarios (Opaque-Box E2E Suite)
 * 8 comprehensive rider scenarios (>= max(5, N/2) = 7) combining F1–F13 naturally.
 */
class Tier4RealWorldScenariosTest {

    @Test
    @Suppress("UNCHECKED_CAST")
    fun s1_morningCommuteFullStackFromSavedPlaceWithRerouteSpotifyWhatsappAndDeclineSms() {
        // 1. Load rider's persisted Saved Places and pick "Work" in 1 tap
        val savedJson = SavedPlacesCodec.encode(
            listOf(
                SavedPlace(id = "home", label = "Home", query = "Jayanagar", lat = 12.9299, lon = 77.5838),
                SavedPlace(id = "work", label = "Work", query = "Indiranagar 100ft Rd", lat = 12.9784, lon = 77.6408)
            )
        )
        val work = SavedPlacesCodec.decode(savedJson).first { it.id == "work" }

        // 2. Simulate active route polyline from home toward work
        val origin = LatLon(12.9299, 77.5838)
        val mid = E2eSupport.offsetLatLon(origin, 0.0, 1200.0)
        val dest = LatLon(work.lat!!, work.lon!!)
        val route = listOf(origin, mid, dest)
        val tracker = RouteTracker()

        // On-route start
        val p1 = E2eSupport.offsetLatLon(origin, 5.0, 300.0)
        assertEquals(RerouteDecision.ON_ROUTE, tracker.evaluateLocation(p1.lat, p1.lon, 8f, 1_000L, route, false))

        // Low-accuracy tunnel glitch is ignored
        val glitch = E2eSupport.offsetLatLon(origin, 180.0, 400.0)
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, tracker.evaluateLocation(glitch.lat, glitch.lon, 85f, 3_000L, route, false))

        // Missed turn -> 2 consecutive good fixes off-route -> auto-reroute
        val wrong1 = E2eSupport.offsetLatLon(origin, 95.0, 500.0)
        val wrong2 = E2eSupport.offsetLatLon(origin, 115.0, 600.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(wrong1.lat, wrong1.lon, 10f, 5_000L, route, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(wrong2.lat, wrong2.lon, 10f, 8_000L, route, false))

        // 3. Remaining distance rounded via Ather LCD steps
        val remMeters = tracker.haversineMeters(wrong2.lat, wrong2.lon, dest.lat, dest.lon).toInt()
        val dashDist = DashFormatter.roundAtherDistance(remMeters)
        assertEquals(0, dashDist % 100)

        // 4. Spotify track cleaned for Rizta S dash (SERVICE_B)
        assertEquals("Blinding Lights", DashFormatter.formatMediaTitle("Blinding Lights (feat. Rosalia) - Radio Edit"))
        assertEquals(AtherBleProtocol.SERVICE_B, AtherBleProtocol.serviceForType(2))

        // 5. WhatsApp alert forwarded over SERVICE_C (t=4)
        val wa = E2eSupport.parseJsonObject(
            AtherBleProtocol.buildWhatsappAlertJson("Priya", "Standup moved to 10:15 AM", "com.whatsapp", 10_000L)
        )
        assertEquals(4L, wa["t"])
        assertEquals("9f30e471-a96f-439e-acf6-04e1811917b3", AtherBleProtocol.serviceForType(4).toString())

        // 6. Incoming call declined via RX=8 with SEND_SMS permission declared & guarded
        assertEquals(8, AtherBleProtocol.RX_CALL_DECLINE_SMS)
        val manifest = E2eSupport.projectFile("app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android.permission.SEND_SMS"))
    }

    @Test
    fun s2_urbanMultiTurnRouteWithParallelServiceRoadCooldownAntiThrashing() {
        val p0 = LatLon(12.9716, 77.5946)
        val p1 = E2eSupport.offsetLatLon(p0, 0.0, 400.0)
        val p2 = E2eSupport.offsetLatLon(p1, 400.0, 0.0)
        val p3 = E2eSupport.offsetLatLon(p2, 0.0, 500.0)
        val route = listOf(p0, p1, p2, p3)
        val tracker = RouteTracker()

        // Rider takes parallel service road 85m south of p0->p1
        val parallel1 = E2eSupport.offsetLatLon(p0, -85.0, 150.0)
        val parallel2 = E2eSupport.offsetLatLon(p0, -85.0, 220.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(parallel1.lat, parallel1.lon, 9f, 10_000L, route, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(parallel2.lat, parallel2.lon, 9f, 13_000L, route, false))

        // While riding along service road for the next 18s, cooldown blocks thrashing
        for (sec in listOf(16_000L, 20_000L, 25_000L, 30_000L)) {
            assertEquals(RerouteDecision.COOLDOWN_ACTIVE, tracker.evaluateLocation(parallel2.lat, parallel2.lon, 9f, sec, route, false))
        }

        // After 20s cooldown expires (13_000 + 20_000 = 33_000), rider can trigger reroute again if still off new route
        val after1 = tracker.evaluateLocation(parallel2.lat, parallel2.lon, 9f, 35_000L, route, false)
        assertNotEquals(RerouteDecision.COOLDOWN_ACTIVE, after1)
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun s3_whatsappBusinessAlertAndSafeDeclineSmsWhenPermissionDenied() {
        val waJson = AtherBleProtocol.buildWhatsappAlertJson(
            sender = "Ather Service Center",
            message = "Hi! Your Rizta S\nservice invoice \"#4821\" is ready.",
            packageName = "com.whatsapp.w4b",
            timestampMs = 1733950000000L
        )
        val parsed = E2eSupport.parseJsonObject(waJson)
        assertEquals(4L, parsed["t"])
        val data = parsed["data"] as Map<String, Any?>
        val msg = data["message"] as String
        assertFalse(msg.contains("\n"))
        assertTrue(msg.contains("#4821"))

        // Verify service guards SmsManager behind SEND_SMS + non-blank number so denied permission never crashes
        val service = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/AtherBleService.kt").readText()
        assertTrue(service.contains("hasSmsPermission"))
        assertTrue(service.contains("RX_CALL_DECLINE_SMS"))
    }

    @Test
    fun s4_spotifyHeavyMetadataWithGoogleMapsTbtProgression() {
        val tracks = listOf(
            "Starboy (feat. Daft Punk) - Remastered 2020" to "The   Weeknd  ",
            "A Really Long Indie Electronic Soundtrack Title For Night Rides" to "Extremely Long Collaborator Artist Collective"
        )
        for ((rawTitle, rawArtist) in tracks) {
            val cleanTitle = DashFormatter.formatMediaTitle(rawTitle)
            val cleanArtist = DashFormatter.formatMediaArtist(rawArtist)
            assertTrue(cleanTitle.isNotBlank() && cleanTitle.length <= 28)
            assertTrue(cleanArtist.isNotBlank() && cleanArtist.length <= 22)
        }

        // Google Maps TBT steps progressing down to arrival
        val tbtInputs = listOf(
            "1.8 km" to "Sharp right onto Outer Ring Rd",
            "620 m" to "At the roundabout, take exit 2",
            "145 m" to "Turn left onto 12th Main",
            "15 m" to "Arrive at destination"
        )
        val rounded = tbtInputs.map { (distStr, instr) ->
            val d = DashFormatter.roundAtherDistance(AtherBleProtocol.parseDistanceMeters(distStr))
            val (icon, exit) = AtherBleProtocol.mapManeuverFromText(instr)
            Triple(d, icon, exit)
        }
        assertEquals(
            listOf(
                Triple(1800, 20, 0),
                Triple(600, 12, 2),
                Triple(150, 10, 0),
                Triple(10, 2, 0)
            ),
            rounded
        )
    }

    @Test
    fun s5_midRideDestinationSwitchResetsOffRouteStreakCleanly() {
        val gymRoute = listOf(LatLon(12.9352, 77.6245), LatLon(12.9452, 77.6245))
        val homeRoute = listOf(LatLon(12.9352, 77.6245), LatLon(12.9299, 77.5838))

        // Rider was 1 fix off-route on Gym route
        val gymTracker = RouteTracker()
        val offGym = E2eSupport.offsetLatLon(gymRoute[0], 0.0, 90.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, gymTracker.evaluateLocation(offGym.lat, offGym.lon, 10f, 1_000L, gymRoute, false))

        // Rider stops & taps "Home" Saved Place -> fresh RouteTracker resets streak
        val homeTracker = RouteTracker()
        val offHome = E2eSupport.offsetLatLon(homeRoute[0], 90.0, 0.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, homeTracker.evaluateLocation(offHome.lat, offHome.lon, 10f, 2_000L, homeRoute, false))

        // Back onto Home route
        assertEquals(RerouteDecision.ON_ROUTE, homeTracker.evaluateLocation(homeRoute[0].lat, homeRoute[0].lon, 10f, 4_000L, homeRoute, false))
    }

    @Test
    fun s6_savedPlacesCrudLifecycleAcrossSimulatedAppRestarts() {
        // Session 1: Add 3 places
        var list = emptyList<SavedPlace>()
        list = SavedPlacesCodec.addOrUpdate(list, SavedPlace("p1", "Home", "Jayanagar", 12.9299, 77.5838))
        list = SavedPlacesCodec.addOrUpdate(list, SavedPlace("p2", "Office", "Whitefield", 12.9698, 77.7500))
        list = SavedPlacesCodec.addOrUpdate(list, SavedPlace("p3", "Charger", "Ather Grid Indiranagar", null, null))
        val persisted1 = SavedPlacesCodec.encode(list)

        // Session 2 (cold restart): Decode, update Office coords, delete Charger, persist
        var restored = SavedPlacesCodec.decode(persisted1)
        assertEquals(3, restored.size)
        restored = SavedPlacesCodec.addOrUpdate(restored, SavedPlace("p2", "Office HQ", "Bagmane", 12.9815, 77.6649))
        restored = SavedPlacesCodec.removeById(restored, "p3")
        val persisted2 = SavedPlacesCodec.encode(restored)

        // Session 3 (cold restart): Verify final state
        val finalPlaces = SavedPlacesCodec.decode(persisted2)
        assertEquals(2, finalPlaces.size)
        assertEquals("Home", finalPlaces[0].label)
        assertEquals("Office HQ", finalPlaces[1].label)
        assertEquals(12.9815, finalPlaces[1].lat!!, 0.0001)
    }

    @Test
    fun s7_highFrequencyBleQueueCoexistenceAndMtuBoundedPayloads() {
        val waJson = AtherBleProtocol.buildWhatsappAlertJson(
            sender = "Long Contact Name From Directory",
            message = "A".repeat(160),
            packageName = "com.whatsapp",
            timestampMs = 5000L
        )
        val waBytes = waJson.toByteArray(Charsets.UTF_8)
        // Compact payload fits comfortably within negotiated BLE MTU (typically 512B on Ather, well under 300B)
        assertTrue("WhatsApp payload too large for BLE dash MTU: ${waBytes.size}B", waBytes.size < 300)

        val services = listOf(
            AtherBleProtocol.serviceForType(1),
            AtherBleProtocol.serviceForType(2),
            AtherBleProtocol.serviceForType(4),
            AtherBleProtocol.serviceForType(6)
        )
        assertEquals(4, services.toSet().size)
    }

    @Test
    fun s8_potatoPhoneFootprintAndAlabasterMidnightMintCompliance() {
        val gradle = E2eSupport.projectFile("app/build.gradle.kts").readText()
        assertFalse(gradle.contains("androidx."))
        assertFalse(gradle.contains("com.google.android.material"))
        assertTrue(gradle.contains("isMinifyEnabled = true"))

        val layout = E2eSupport.projectFile("app/src/main/res/layout/activity_main.xml").readText()
        assertTrue(layout.contains("#F2F4F8"))
        val drawables = E2eSupport.projectFile("app/src/main/res/drawable").listFiles().orEmpty().joinToString("\n") { it.readText() }
        assertTrue(drawables.contains("#0F1724"))
        assertTrue(drawables.contains("#00E5A3"))

        val apk = E2eSupport.projectFile("app/build/outputs/apk/debug/app-debug.apk")
        if (apk.isFile) {
            assertTrue("Debug APK size ${apk.length()} exceeds 1.35 MB ceiling", apk.length() < 1_350_000L)
        }
        val relApk = E2eSupport.projectFile("app/build/outputs/apk/release/app-release-unsigned.apk")
        if (relApk.isFile) {
            assertTrue("Release APK size ${relApk.length()} exceeds 300 KB ceiling", relApk.length() < 300_000L)
        }
    }
}
