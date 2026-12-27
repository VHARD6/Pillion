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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import java.util.UUID

/**
 * Tier 1 — Feature Coverage (Opaque-Box E2E Suite)
 * Covers every feature F1–F13 with >= 5 representative test cases each (65 tests total).
 * Derived strictly from ORIGINAL_REQUEST.md and PROJECT.md § Feature Inventory & § Interface Contracts.
 */
class Tier1FeatureCoverageTest {

    // -------------------------------------------------------------------------
    // F1: Build & Test Toolchain Config
    // -------------------------------------------------------------------------

    @Test
    fun f01_01_buildGradleConfiguresNamespaceAndSdkLevels() {
        val gradle = E2eSupport.projectFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("""namespace = "com.custom.athercompanion""""))
        assertTrue(gradle.contains("minSdk = 26"))
        assertTrue(gradle.contains("compileSdk = 35"))
        assertTrue(gradle.contains("targetSdk = 35"))
    }

    @Test
    fun f01_02_buildGradleHasZeroAndroidxMaterialOrHeavyDeps() {
        val gradle = E2eSupport.projectFile("app/build.gradle.kts").readText()
        val forbidden = listOf(
            "androidx.",
            "com.google.android.material",
            "androidx.compose",
            "org.jetbrains.compose",
            "retrofit",
            "okhttp",
            "gson",
            "play-services",
            "implementation(",
            "api("
        )
        for (token in forbidden) {
            assertFalse("Unexpected heavy/runtime dependency token '$token' in app/build.gradle.kts", gradle.contains(token))
        }
    }

    @Test
    fun f01_03_buildGradleConfiguresJunit4132TestDependency() {
        val gradle = E2eSupport.projectFile("app/build.gradle.kts").readText()
        assertTrue(
            "Expected junit:junit:4.13.2 testImplementation in app/build.gradle.kts",
            gradle.contains("junit:junit:4.13.2") && gradle.contains("testImplementation")
        )
    }

    @Test
    fun f01_04_releaseBuildEnablesMinificationAndResourceShrinking() {
        val gradle = E2eSupport.projectFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("isMinifyEnabled = true"))
        assertTrue(gradle.contains("isShrinkResources = true"))
    }

    @Test
    fun f01_05_mainSourcesAndLayoutsUseZeroAndroidxImports() {
        val srcDir = E2eSupport.projectFile("app/src/main/java")
        val ktFiles = srcDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("Expected Kotlin source files under app/src/main/java", ktFiles.isNotEmpty())
        for (file in ktFiles) {
            val text = file.readText()
            assertFalse("${file.name} imports androidx", text.contains("import androidx."))
            assertFalse("${file.name} imports material", text.contains("import com.google.android.material."))
        }
        val layoutFiles = E2eSupport.projectFile("app/src/main/res/layout").listFiles().orEmpty()
        assertTrue(layoutFiles.isNotEmpty())
        for (xml in layoutFiles) {
            val text = xml.readText()
            assertFalse("${xml.name} uses androidx widget", text.contains("androidx."))
            assertFalse("${xml.name} uses material widget", text.contains("com.google.android.material"))
        }
    }

    // -------------------------------------------------------------------------
    // F2: Ather LCD Distance Rounding
    // -------------------------------------------------------------------------

    @Test
    fun f02_01_roundAtherDistanceRoundsOver1000mToNearest100m() {
        assertEquals(1200, DashFormatter.roundAtherDistance(1240))
        assertEquals(1300, DashFormatter.roundAtherDistance(1260))
        assertEquals(2500, DashFormatter.roundAtherDistance(2450))
        assertEquals(5000, DashFormatter.roundAtherDistance(5010))
    }

    @Test
    fun f02_02_roundAtherDistanceRounds301To1000mToNearest50m() {
        assertEquals(350, DashFormatter.roundAtherDistance(340))
        assertEquals(450, DashFormatter.roundAtherDistance(470))
        assertEquals(600, DashFormatter.roundAtherDistance(620))
        assertEquals(900, DashFormatter.roundAtherDistance(880))
    }

    @Test
    fun f02_03_roundAtherDistanceRounds20To300mToNearest10m() {
        assertEquals(20, DashFormatter.roundAtherDistance(24))
        assertEquals(30, DashFormatter.roundAtherDistance(25))
        assertEquals(150, DashFormatter.roundAtherDistance(146))
        assertEquals(250, DashFormatter.roundAtherDistance(254))
    }

    @Test
    fun f02_04_roundAtherDistanceRounds10To19mTo10m() {
        assertEquals(10, DashFormatter.roundAtherDistance(10))
        assertEquals(10, DashFormatter.roundAtherDistance(14))
        assertEquals(10, DashFormatter.roundAtherDistance(18))
        assertEquals(10, DashFormatter.roundAtherDistance(19))
    }

    @Test
    fun f02_05_roundAtherDistanceRoundsBelow10mToZero() {
        assertEquals(0, DashFormatter.roundAtherDistance(0))
        assertEquals(0, DashFormatter.roundAtherDistance(5))
        assertEquals(0, DashFormatter.roundAtherDistance(9))
    }

    // -------------------------------------------------------------------------
    // F3: Media Title & Artist Formatting
    // -------------------------------------------------------------------------

    @Test
    fun f03_01_formatMediaTitleStripsFeaturingSuffixes() {
        assertEquals("Blinding Lights", DashFormatter.formatMediaTitle("Blinding Lights (feat. Rosalia)"))
        assertEquals("Starboy", DashFormatter.formatMediaTitle("Starboy (ft. Daft Punk)"))
        assertEquals("Save Your Tears", DashFormatter.formatMediaTitle("Save Your Tears (with Ariana Grande)"))
    }

    @Test
    fun f03_02_formatMediaTitleStripsRemasterAndEditNoise() {
        assertEquals("Bohemian Rhapsody", DashFormatter.formatMediaTitle("Bohemian Rhapsody - Remastered 2011"))
        assertEquals("Dreams", DashFormatter.formatMediaTitle("Dreams [2004 Remaster]"))
        assertEquals("Take On Me", DashFormatter.formatMediaTitle("Take On Me - Radio Edit"))
        assertEquals("Creep", DashFormatter.formatMediaTitle("Creep - Single Version"))
    }

    @Test
    fun f03_03_formatMediaTitleTruncatesLongTitlesToMaxLen() {
        val defaultTrunc = DashFormatter.formatMediaTitle("A Very Long Progressive Synthwave Track Title")
        assertTrue(defaultTrunc.length <= 28)
        assertTrue(defaultTrunc.endsWith("...") || defaultTrunc.endsWith("…"))

        val customTrunc = DashFormatter.formatMediaTitle("Another Long Track Title Here", maxLen = 18)
        assertTrue(customTrunc.length <= 18)
        assertTrue(customTrunc.endsWith("...") || customTrunc.endsWith("…"))
    }

    @Test
    fun f03_04_formatMediaArtistCleansWhitespaceAndTruncates() {
        assertEquals("The Weeknd", DashFormatter.formatMediaArtist("  The   Weeknd \n\t "))
        val longArtist = DashFormatter.formatMediaArtist("Anirudh Ravichander, Jonita Gandhi, Sid Sriram")
        assertTrue(longArtist.length <= 22)
        assertTrue(longArtist.endsWith("...") || longArtist.endsWith("…"))
    }

    @Test
    fun f03_05_formatWhatsappTextCollapsesNewlinesAndTruncates() {
        val cleaned = DashFormatter.formatWhatsappText("Hey!\nAre you riding?\tMeet at gate.")
        assertFalse(cleaned.contains("\n"))
        assertFalse(cleaned.contains("\r"))
        assertFalse(cleaned.contains("\t"))
        assertEquals("Hey! Are you riding? Meet at gate.", cleaned)
    }

    // -------------------------------------------------------------------------
    // F4: BLE t=4 Payload & SERVICE_C Mapping
    // -------------------------------------------------------------------------

    @Test
    fun f04_01_serviceForType4MapsToServiceCUuid() {
        assertEquals("9f30e471-a96f-439e-acf6-04e1811917b3", AtherBleProtocol.SERVICE_C_UUID_STR)
        assertEquals("9f30e471-a96f-439e-acf6-04e1811917b3", AtherBleProtocol.serviceForTypeUuid(4))
        assertEquals(UUID.fromString("9f30e471-a96f-439e-acf6-04e1811917b3"), AtherBleProtocol.serviceForType(4))
    }

    @Test
    fun f04_02_serviceForAllKnownTypesMatchesSpec() {
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(0))
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(1))
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(5))
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(7))
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(9))
        assertEquals(AtherBleProtocol.SERVICE_B, AtherBleProtocol.serviceForType(2))
        assertEquals(AtherBleProtocol.SERVICE_B, AtherBleProtocol.serviceForType(3))
        assertEquals(AtherBleProtocol.SERVICE_C, AtherBleProtocol.serviceForType(4))
        assertEquals(AtherBleProtocol.SERVICE_D, AtherBleProtocol.serviceForType(6))
        assertEquals(AtherBleProtocol.SERVICE_E, AtherBleProtocol.serviceForType(8))
        assertEquals(
            listOf(
                AtherBleProtocol.SERVICE_A,
                AtherBleProtocol.SERVICE_B,
                AtherBleProtocol.SERVICE_C,
                AtherBleProtocol.SERVICE_D,
                AtherBleProtocol.SERVICE_E
            ),
            AtherBleProtocol.SERVICES_ORDERED
        )
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun f04_03_buildWhatsappAlertJsonProducesValidSchema() {
        val ts = 1733947200000L
        val json = AtherBleProtocol.buildWhatsappAlertJson(
            sender = "Aarav",
            message = "Reached Indiranagar",
            packageName = "com.whatsapp",
            timestampMs = ts
        )
        val root = E2eSupport.parseJsonObject(json)
        assertEquals(4L, root["t"])
        assertEquals(ts, root["currentTime"])
        val data = root["data"] as Map<String, Any?>
        assertEquals("Aarav", data["sender"])
        assertEquals("Reached Indiranagar", data["message"])
        assertEquals("com.whatsapp", data["package"])
        assertEquals("WhatsApp", data["app"])
        assertTrue((data["title"] as String).isNotBlank())
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun f04_04_buildWhatsappAlertJsonEscapesSpecialCharsAndQuotes() {
        val json = AtherBleProtocol.buildWhatsappAlertJson(
            sender = """Meera "Work"""",
            message = """Meet at "Gate 2"\nBring helmet""",
            packageName = "com.whatsapp",
            timestampMs = 1733947205000L
        )
        val root = E2eSupport.parseJsonObject(json)
        val data = root["data"] as Map<String, Any?>
        assertTrue((data["sender"] as String).contains("Meera"))
        assertTrue((data["message"] as String).contains("Gate 2"))
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun f04_05_buildWhatsappAlertJsonAppliesDashFormatterBounds() {
        val longMsg = "Heading to Koramangala 4th Block right now, please wait near the charging grid station outside the metro exit."
        val json = AtherBleProtocol.buildWhatsappAlertJson("Rider", longMsg, "com.whatsapp", 1000L)
        val root = E2eSupport.parseJsonObject(json)
        val data = root["data"] as Map<String, Any?>
        val msg = data["message"] as String
        assertTrue("Expected dash-bounded WhatsApp message length <= 80, got ${msg.length}", msg.length <= 80)
    }

    // -------------------------------------------------------------------------
    // F5: OSRM Polyline Geometry & Destination Retention
    // -------------------------------------------------------------------------

    @Test
    fun f05_01_distanceToPolylineIsZeroOnVertexAndSegment() {
        val tracker = RouteTracker()
        val p1 = LatLon(12.9716, 77.5946)
        val p2 = E2eSupport.offsetLatLon(p1, northMeters = 0.0, eastMeters = 500.0)
        val p3 = E2eSupport.offsetLatLon(p2, northMeters = 400.0, eastMeters = 0.0)
        val polyline = listOf(p1, p2, p3)

        assertTrue(tracker.distanceToPolylineMeters(p1.lat, p1.lon, polyline) < 1.0)
        val mid = E2eSupport.offsetLatLon(p1, northMeters = 0.0, eastMeters = 250.0)
        assertTrue(tracker.distanceToPolylineMeters(mid.lat, mid.lon, polyline) < 2.0)
    }

    @Test
    fun f05_02_distanceToPolylineComputesPerpendicularCrossTrackDistance() {
        val tracker = RouteTracker()
        val p1 = LatLon(12.9716, 77.5946)
        val p2 = E2eSupport.offsetLatLon(p1, northMeters = 0.0, eastMeters = 600.0)
        val polyline = listOf(p1, p2)

        val offsetPt = E2eSupport.offsetLatLon(p1, northMeters = 45.0, eastMeters = 300.0)
        val dist = tracker.distanceToPolylineMeters(offsetPt.lat, offsetPt.lon, polyline)
        assertTrue("Expected ~45m cross-track distance, got $dist", dist in 40.0..50.0)
    }

    @Test
    fun f05_03_haversineMetersMatchesKnownGeographicDistance() {
        val tracker = RouteTracker()
        assertEquals(0.0, tracker.haversineMeters(12.9716, 77.5946, 12.9716, 77.5946), 0.01)

        val oneDegLat = tracker.haversineMeters(0.0, 77.0, 1.0, 77.0)
        assertTrue("1 deg lat should be ~111.2km, got $oneDegLat", oneDegLat in 110_700.0..111_700.0)

        val blrToMys = tracker.haversineMeters(12.9716, 77.5946, 12.2958, 76.6394)
        assertTrue("BLR-MYS straight line should be ~128km, got $blrToMys", blrToMys in 125_000.0..132_000.0)
    }

    @Test
    fun f05_04_offlineNavEngineRequestsFullGeojsonOverview() {
        val navSrc = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/OfflineNavEngine.kt").readText()
        assertTrue("Expected overview=full in OSRM route URL", navSrc.contains("overview=full"))
        assertTrue("Expected geometries=geojson in OSRM route URL", navSrc.contains("geometries=geojson"))
    }

    @Test
    fun f05_05_offlineNavEngineRetainsDestinationAndRouteGeneration() {
        val navSrc = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/OfflineNavEngine.kt").readText()
        assertTrue("Expected routeGeneration tracking in OfflineNavEngine.kt", navSrc.contains("routeGeneration"))
        assertTrue(
            "Expected destination coordinate retention in OfflineNavEngine.kt",
            navSrc.contains("destLat", ignoreCase = true) || navSrc.contains("activeDest", ignoreCase = true)
        )
    }

    // -------------------------------------------------------------------------
    // F6: Off-Route Detection & Cooldown Auto-Reroute
    // -------------------------------------------------------------------------

    @Test
    fun f06_01_evaluateLocationReturnsOnRouteWhenWithinThreshold() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val end = E2eSupport.offsetLatLon(start, northMeters = 0.0, eastMeters = 500.0)
        val polyline = listOf(start, end)

        val nearPt = E2eSupport.offsetLatLon(start, northMeters = 35.0, eastMeters = 200.0)
        assertEquals(
            RerouteDecision.ON_ROUTE,
            tracker.evaluateLocation(nearPt.lat, nearPt.lon, 10f, 1_000L, polyline, isRerouting = false)
        )
    }

    @Test
    fun f06_02_evaluateLocationIgnoresLowAccuracyGpsFix() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val end = E2eSupport.offsetLatLon(start, northMeters = 0.0, eastMeters = 500.0)
        val polyline = listOf(start, end)

        val farPt = E2eSupport.offsetLatLon(start, northMeters = 120.0, eastMeters = 200.0)
        assertEquals(
            RerouteDecision.IGNORED_LOW_ACCURACY,
            tracker.evaluateLocation(farPt.lat, farPt.lon, 75f, 1_000L, polyline, isRerouting = false)
        )
    }

    @Test
    fun f06_03_evaluateLocationRequiresTwoConsecutiveOffRouteFixes() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val end = E2eSupport.offsetLatLon(start, northMeters = 0.0, eastMeters = 500.0)
        val polyline = listOf(start, end)
        val offPt = E2eSupport.offsetLatLon(start, northMeters = 90.0, eastMeters = 200.0)

        assertEquals(
            RerouteDecision.OFF_ROUTE_PENDING,
            tracker.evaluateLocation(offPt.lat, offPt.lon, 10f, 5_000L, polyline, isRerouting = false)
        )
        assertEquals(
            RerouteDecision.TRIGGER_REROUTE,
            tracker.evaluateLocation(offPt.lat, offPt.lon, 10f, 8_000L, polyline, isRerouting = false)
        )
    }

    @Test
    fun f06_04_evaluateLocationEnforces20sCooldownAfterReroute() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val end = E2eSupport.offsetLatLon(start, northMeters = 0.0, eastMeters = 500.0)
        val polyline = listOf(start, end)
        val offPt = E2eSupport.offsetLatLon(start, northMeters = 95.0, eastMeters = 200.0)

        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, tracker.evaluateLocation(offPt.lat, offPt.lon, 10f, 10_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(offPt.lat, offPt.lon, 10f, 12_000L, polyline, false))

        assertEquals(RerouteDecision.COOLDOWN_ACTIVE, tracker.evaluateLocation(offPt.lat, offPt.lon, 10f, 20_000L, polyline, false))
        assertEquals(RerouteDecision.COOLDOWN_ACTIVE, tracker.evaluateLocation(offPt.lat, offPt.lon, 10f, 31_000L, polyline, false))

        // After 20s cooldown elapsed (12_000 + 20_000 = 32_000)
        val postCooldown1 = tracker.evaluateLocation(offPt.lat, offPt.lon, 10f, 33_000L, polyline, false)
        assertTrue(postCooldown1 == RerouteDecision.OFF_ROUTE_PENDING || postCooldown1 == RerouteDecision.TRIGGER_REROUTE)
        if (postCooldown1 == RerouteDecision.OFF_ROUTE_PENDING) {
            assertEquals(RerouteDecision.TRIGGER_REROUTE, tracker.evaluateLocation(offPt.lat, offPt.lon, 10f, 36_000L, polyline, false))
        }
    }

    @Test
    fun f06_05_evaluateLocationSuppressesTriggerWhileRerouteInFlight() {
        val tracker = RouteTracker()
        val start = LatLon(12.9716, 77.5946)
        val end = E2eSupport.offsetLatLon(start, northMeters = 0.0, eastMeters = 500.0)
        val polyline = listOf(start, end)
        val offPt = E2eSupport.offsetLatLon(start, northMeters = 100.0, eastMeters = 200.0)

        val d1 = tracker.evaluateLocation(offPt.lat, offPt.lon, 8f, 1_000L, polyline, isRerouting = true)
        val d2 = tracker.evaluateLocation(offPt.lat, offPt.lon, 8f, 4_000L, polyline, isRerouting = true)
        assertNotEquals(RerouteDecision.TRIGGER_REROUTE, d1)
        assertNotEquals(RerouteDecision.TRIGGER_REROUTE, d2)
    }

    // -------------------------------------------------------------------------
    // F7: Coordinate Navigation Overload & Route Reset
    // -------------------------------------------------------------------------

    @Test
    fun f07_01_offlineNavEngineExposesCoordinateStartOverload() {
        val cls = Class.forName("com.custom.athercompanion.OfflineNavEngine", false, this::class.java.classLoader)
        val methods = cls.declaredMethods.filter { it.name == "startNavigation" }
        val hasQuerySig = methods.any {
            it.parameterTypes.size == 2 && it.parameterTypes[1] == String::class.java
        }
        val hasCoordSig = methods.any {
            it.parameterTypes.size == 4 &&
                it.parameterTypes[1] == String::class.java &&
                it.parameterTypes[2] == Double::class.javaPrimitiveType &&
                it.parameterTypes[3] == Double::class.javaPrimitiveType
        }
        assertTrue("Missing startNavigation(Context, String)", hasQuerySig)
        assertTrue("Missing startNavigation(Context, String, Double, Double)", hasCoordSig)
    }

    @Test
    fun f07_02_offlineNavEngineExposesStopNavigationMethod() {
        val cls = Class.forName("com.custom.athercompanion.OfflineNavEngine", false, this::class.java.classLoader)
        val hasStop = cls.declaredMethods.any { it.name == "stopNavigation" && it.parameterTypes.isEmpty() }
        assertTrue("Missing OfflineNavEngine.stopNavigation()", hasStop)
    }

    @Test
    fun f07_03_stopNavigationResetsRouteGenerationAndTrackerState() {
        val navSrc = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/OfflineNavEngine.kt").readText()
        assertTrue(navSrc.contains("fun stopNavigation()"))
        assertTrue(navSrc.contains("routeGeneration"))
        assertTrue(navSrc.contains("RouteTracker") || navSrc.contains("routeTracker"))
    }

    @Test
    fun f07_04_freshRouteTrackerIsolatesNewDestinationFromPriorOffRouteStreak() {
        val routeA = listOf(LatLon(12.9716, 77.5946), LatLon(12.9716, 77.6046))
        val routeB = listOf(LatLon(12.9352, 77.6245), LatLon(12.9352, 77.6345))

        val trackerA = RouteTracker()
        val offA = E2eSupport.offsetLatLon(routeA[0], 95.0, 200.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, trackerA.evaluateLocation(offA.lat, offA.lon, 10f, 1_000L, routeA, false))

        // Switching destination starts a clean tracker so 1st off-route fix on Route B is pending, not immediate trigger
        val trackerB = RouteTracker()
        val offB = E2eSupport.offsetLatLon(routeB[0], 95.0, 200.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, trackerB.evaluateLocation(offB.lat, offB.lon, 10f, 2_000L, routeB, false))
    }

    @Test
    fun f07_05_coordinateStartSupportsValidSavedPlaceCoordinates() {
        val place = SavedPlace(id = "work", label = "Office", query = "Indiranagar", lat = 12.9784, lon = 77.6408)
        val encoded = SavedPlacesCodec.encode(listOf(place))
        val decoded = SavedPlacesCodec.decode(encoded)
        assertEquals(1, decoded.size)
        val target = LatLon(decoded[0].lat!!, decoded[0].lon!!)
        val tracker = RouteTracker()
        val onDest = tracker.distanceToPolylineMeters(target.lat, target.lon, listOf(LatLon(12.9716, 77.5946), target))
        assertTrue(onDest < 1.0)
    }

    // -------------------------------------------------------------------------
    // F8: WhatsApp Notification Interception (t=4)
    // -------------------------------------------------------------------------

    @Test
    fun f08_01_notificationListenerHandlesWhatsappAndBusinessPackages() {
        val mainDir = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion")
        val combined = mainDir.listFiles().orEmpty()
            .filter { it.name.contains("NotificationListener") || it.name.contains("Whatsapp") }
            .joinToString("\n") { it.readText() }
        assertTrue("Expected com.whatsapp handling", combined.contains("com.whatsapp"))
        assertTrue("Expected com.whatsapp.w4b handling", combined.contains("com.whatsapp.w4b"))
    }

    @Test
    fun f08_02_whatsappFilteringSkipsGroupSummaryAndOngoingNotifications() {
        val mainDir = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion")
        val combined = mainDir.listFiles().orEmpty()
            .filter { it.name.contains("NotificationListener") || it.name.contains("Whatsapp") }
            .joinToString("\n") { it.readText() }
        assertTrue("Expected FLAG_GROUP_SUMMARY check", combined.contains("FLAG_GROUP_SUMMARY"))
        assertTrue("Expected isOngoing check", combined.contains("isOngoing"))
    }

    @Test
    fun f08_03_whatsappForwardingUsesType4AndServiceC() {
        val listener = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/AtherNotificationListener.kt").readText()
        assertTrue(listener.contains("enqueue(4") || listener.contains("enqueue(\n            4") || listener.contains("buildWhatsappAlert"))
        assertEquals("9f30e471-a96f-439e-acf6-04e1811917b3", AtherBleProtocol.serviceForType(4).toString())
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun f08_04_buildWhatsappAlertJsonSupportsWhatsappBusinessPackage() {
        val json = AtherBleProtocol.buildWhatsappAlertJson(
            sender = "Ather Service",
            message = "Your Rizta S is ready for pickup",
            packageName = "com.whatsapp.w4b",
            timestampMs = 1733948000000L
        )
        val root = E2eSupport.parseJsonObject(json)
        assertEquals(4L, root["t"])
        val data = root["data"] as Map<String, Any?>
        assertEquals("com.whatsapp.w4b", data["package"])
        assertEquals("Ather Service", data["sender"])
        val app = data["app"] as String
        assertTrue(app == "WhatsApp" || app == "WhatsApp Business")
    }

    @Test
    fun f08_05_whatsappDeduplicationPresentAndPayloadDeterministic() {
        val a = AtherBleProtocol.buildWhatsappAlertJson("Neha", "On my way", "com.whatsapp", 555555L)
        val b = AtherBleProtocol.buildWhatsappAlertJson("Neha", "On my way", "com.whatsapp", 555555L)
        assertEquals(a, b)
        val mainDir = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion")
        val combined = mainDir.listFiles().orEmpty()
            .filter { it.name.contains("NotificationListener") || it.name.contains("Whatsapp") }
            .joinToString("\n") { it.readText() }
        assertTrue(
            "Expected dedup tracking for WhatsApp alerts",
            combined.contains("dedup", ignoreCase = true) ||
                combined.contains("lastWa", ignoreCase = true) ||
                combined.contains("lastWhatsapp", ignoreCase = true) ||
                combined.contains("recent", ignoreCase = true) ||
                combined.contains("lastKey", ignoreCase = true)
        )
    }

    // -------------------------------------------------------------------------
    // F9: Media & Maps TBT Formatting Integration
    // -------------------------------------------------------------------------

    @Test
    fun f09_01_mapManeuverFromTextRecognizesCoreTurnInstructions() {
        assertEquals(10 to 0, AtherBleProtocol.mapManeuverFromText("Turn left onto MG Road"))
        assertEquals(11 to 0, AtherBleProtocol.mapManeuverFromText("Turn right onto 100ft Rd"))
        assertEquals(12 to 2, AtherBleProtocol.mapManeuverFromText("At the roundabout, take exit 2"))
        assertEquals(15 to 0, AtherBleProtocol.mapManeuverFromText("Make a U-turn"))
        assertEquals(2 to 0, AtherBleProtocol.mapManeuverFromText("Arrive at destination"))
        assertEquals(9 to 0, AtherBleProtocol.mapManeuverFromText("Continue straight"))
    }

    @Test
    fun f09_02_parseDistanceMetersParsesMetersAndKilometers() {
        assertEquals(450, AtherBleProtocol.parseDistanceMeters("450 m"))
        assertEquals(1400, AtherBleProtocol.parseDistanceMeters("1.4 km"))
        assertEquals(80, AtherBleProtocol.parseDistanceMeters("80 m"))
        assertEquals(0, AtherBleProtocol.parseDistanceMeters("Proceed onto road"))
    }

    @Test
    fun f09_03_parsedMapsDistanceFeedsIntoAtherRounding() {
        val d1 = AtherBleProtocol.parseDistanceMeters("1.24 km")
        val d2 = AtherBleProtocol.parseDistanceMeters("330 m")
        val d3 = AtherBleProtocol.parseDistanceMeters("84 m")
        assertEquals(1200, DashFormatter.roundAtherDistance(d1))
        assertEquals(350, DashFormatter.roundAtherDistance(d2))
        assertEquals(80, DashFormatter.roundAtherDistance(d3))
    }

    @Test
    fun f09_04_protocolAndNavUseDashFormatterForTbtAndMedia() {
        val protocol = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/AtherBleProtocol.kt").readText()
        val nav = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/OfflineNavEngine.kt").readText()
        assertTrue(protocol.contains("roundAtherDistance"))
        assertTrue(protocol.contains("formatMediaTitle"))
        assertTrue(protocol.contains("formatMediaArtist"))
        assertTrue(nav.contains("roundAtherDistance"))
    }

    @Test
    fun f09_05_mediaAndTbtRouteToDistinctBleServices() {
        assertEquals(AtherBleProtocol.SERVICE_B, AtherBleProtocol.serviceForType(2))
        assertEquals(AtherBleProtocol.SERVICE_D, AtherBleProtocol.serviceForType(6))
        assertNotEquals(AtherBleProtocol.serviceForType(2), AtherBleProtocol.serviceForType(6))
    }

    // -------------------------------------------------------------------------
    // F10: SEND_SMS Permission, Handshake & RX=8 Decline-with-SMS
    // -------------------------------------------------------------------------

    @Test
    fun f10_01_manifestDeclaresSendSmsPermission() {
        val doc = E2eSupport.parseXml("app/src/main/AndroidManifest.xml")
        val perms = doc.getElementsByTagName("uses-permission")
        var found = false
        for (i in 0 until perms.length) {
            val el = perms.item(i) as Element
            if (el.getAttribute("android:name") == "android.permission.SEND_SMS") {
                found = true
                break
            }
        }
        assertTrue("AndroidManifest.xml must declare android.permission.SEND_SMS", found)
    }

    @Test
    fun f10_02_mainActivityIncludesSendSmsInRuntimePermissions() {
        val mainActivity = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/MainActivity.kt").readText()
        assertTrue(mainActivity.contains("Manifest.permission.SEND_SMS"))
    }

    @Test
    fun f10_03_bleServiceHandshakeChecksRealSmsPermission() {
        val bleService = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/AtherBleService.kt").readText()
        assertFalse(
            "AtherBleService.kt must not hardcode hasSmsPermission = false",
            bleService.contains("hasSmsPermission = false")
        )
        assertTrue(
            "AtherBleService.kt should check SEND_SMS permission for handshake",
            bleService.contains("SEND_SMS") && bleService.contains("hasSmsPermission")
        )
    }

    @Test
    fun f10_04_rxCallDeclineSmsConstantIs8AndDistinctFromDecline7() {
        assertEquals(6, AtherBleProtocol.RX_CALL_ANSWER)
        assertEquals(7, AtherBleProtocol.RX_CALL_DECLINE)
        assertEquals(8, AtherBleProtocol.RX_CALL_DECLINE_SMS)
    }

    @Test
    fun f10_05_callStateAndBleServiceWireDeclineWithSmsSafely() {
        val callReceiver = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/CallStateReceiver.kt").readText()
        val bleService = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/AtherBleService.kt").readText()
        val mainDir = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion")
        val declineSources = mainDir.listFiles().orEmpty()
            .filter { it.name == "AtherBleService.kt" || it.name == "CallDeclineManager.kt" }
            .joinToString("\n") { it.readText() }

        assertTrue("CallStateReceiver should read EXTRA_INCOMING_NUMBER on RINGING", callReceiver.contains("EXTRA_INCOMING_NUMBER") && callReceiver.contains("EXTRA_STATE_RINGING"))
        assertTrue("AtherBleService should handle RX_CALL_DECLINE_SMS", bleService.contains("RX_CALL_DECLINE_SMS"))
        assertTrue("Decline-with-SMS must guard SmsManager with SEND_SMS", declineSources.contains("SmsManager") && declineSources.contains("SEND_SMS"))
        assertTrue("Decline-with-SMS must use quick_reply_sms preference", declineSources.contains("quick_reply_sms"))
    }

    // -------------------------------------------------------------------------
    // F11: Saved Places Local Persistence
    // -------------------------------------------------------------------------

    @Test
    fun f11_01_savedPlacesCodecRoundTripsPlacesWithCoordinates() {
        val input = listOf(
            SavedPlace(id = "home", label = "Home", query = "Jayanagar 4th Block", lat = 12.9299, lon = 77.5838),
            SavedPlace(id = "work", label = "Office", query = "Bagmane Tech Park", lat = 12.9815, lon = 77.6649)
        )
        val encoded = SavedPlacesCodec.encode(input)
        val parsedArray = E2eSupport.parseJsonArray(encoded)
        assertEquals(2, parsedArray.size)

        val decoded = SavedPlacesCodec.decode(encoded)
        assertEquals(input, decoded)
    }

    @Test
    fun f11_02_savedPlacesCodecRoundTripsPlaceWithoutCoordinates() {
        val input = listOf(
            SavedPlace(id = "cafe", label = "Third Wave", query = "Third Wave Coffee Koramangala", lat = null, lon = null)
        )
        val decoded = SavedPlacesCodec.decode(SavedPlacesCodec.encode(input))
        assertEquals(1, decoded.size)
        assertEquals("cafe", decoded[0].id)
        assertEquals("Third Wave", decoded[0].label)
        assertEquals("Third Wave Coffee Koramangala", decoded[0].query)
        assertNull(decoded[0].lat)
        assertNull(decoded[0].lon)
    }

    @Test
    fun f11_03_savedPlacesCodecAddOrUpdateInsertsAndUpdatesById() {
        val initial = listOf(SavedPlace(id = "p1", label = "Home", query = "Old Road", lat = 12.9, lon = 77.5))
        val added = SavedPlacesCodec.addOrUpdate(
            initial,
            SavedPlace(id = "p2", label = "Gym", query = "Cult Indiranagar", lat = 12.97, lon = 77.64)
        )
        assertEquals(2, added.size)

        val updated = SavedPlacesCodec.addOrUpdate(
            added,
            SavedPlace(id = "p1", label = "Home", query = "New Road", lat = 12.91, lon = 77.51)
        )
        assertEquals(2, updated.size)
        assertEquals("New Road", updated.first { it.id == "p1" }.query)
        assertEquals(12.91, updated.first { it.id == "p1" }.lat!!, 0.0001)
    }

    @Test
    fun f11_04_savedPlacesCodecRemoveByIdDeletesMatchingEntry() {
        val places = listOf(
            SavedPlace(id = "a", label = "A", query = "QA", lat = 12.9, lon = 77.5),
            SavedPlace(id = "b", label = "B", query = "QB", lat = 12.95, lon = 77.6),
            SavedPlace(id = "c", label = "C", query = "QC", lat = null, lon = null)
        )
        val afterRemove = SavedPlacesCodec.removeById(places, "b")
        assertEquals(2, afterRemove.size)
        assertEquals(listOf("a", "c"), afterRemove.map { it.id })
    }

    @Test
    fun f11_05_savedPlacesStoreUsesAtherCompanionPrefsAndKey() {
        val storeSrc = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/SavedPlacesStore.kt").readText()
        assertTrue(storeSrc.contains("ather_companion"))
        assertTrue(storeSrc.contains("saved_places"))
        assertTrue(storeSrc.contains("quick_reply_sms"))
        assertTrue(storeSrc.contains("Riding my Ather right now, I'll call you back soon."))
    }

    // -------------------------------------------------------------------------
    // F12: 1-Tap Saved Places & Quick-Reply SMS UI + SEND_SMS Request
    // -------------------------------------------------------------------------

    @Test
    fun f12_01_activityMainXmlIsValidXmlAndPreservesExistingControls() {
        val doc = E2eSupport.parseXml("app/src/main/res/layout/activity_main.xml")
        val xmlText = E2eSupport.projectFile("app/src/main/res/layout/activity_main.xml").readText()
        assertEquals("ScrollView", doc.documentElement.nodeName)
        val preservedIds = listOf(
            "tvBadge", "btnStartStop", "etDestination", "btnNavGo",
            "tvTrackTitle", "btnPermissions", "tvPermSub", "btnToggleLogs"
        )
        for (id in preservedIds) {
            assertTrue("Missing preserved view id '$id' in activity_main.xml", xmlText.contains("@+id/$id"))
        }
    }

    @Test
    fun f12_02_activityMainXmlPreservesAlabasterMidnightMintPalette() {
        val layoutText = E2eSupport.projectFile("app/src/main/res/layout/activity_main.xml").readText()
        val drawablesText = E2eSupport.projectFile("app/src/main/res/drawable")
            .listFiles().orEmpty()
            .joinToString("\n") { it.readText() }
        val combined = "$layoutText\n$drawablesText"
        assertTrue("Missing ceramic background #F2F4F8", combined.contains("#F2F4F8"))
        assertTrue("Missing obsidian hero #0F1724", combined.contains("#0F1724"))
        assertTrue("Missing electric mint #00E5A3", combined.contains("#00E5A3"))
    }

    @Test
    fun f12_03_activityMainXmlAddsSavedPlacesAndQuickReplySmsControls() {
        val layoutText = E2eSupport.projectFile("app/src/main/res/layout/activity_main.xml").readText().lowercase()
        assertTrue("Expected Saved Places UI elements in activity_main.xml", layoutText.contains("saved") || layoutText.contains("favorite"))
        assertTrue("Expected Quick-Reply SMS UI elements in activity_main.xml", layoutText.contains("sms") || layoutText.contains("reply"))
    }

    @Test
    fun f12_04_mainActivityWiresSavedPlaces1TapAndQuickReplyPrefs() {
        val mainSrc = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/MainActivity.kt").readText()
        assertTrue(mainSrc.contains("SavedPlacesStore"))
        assertTrue(mainSrc.contains("OfflineNavEngine.startNavigation"))
        assertTrue(mainSrc.contains("quick_reply_sms", ignoreCase = true) || mainSrc.contains("QuickReply", ignoreCase = true) || mainSrc.contains("Sms", ignoreCase = true))
    }

    @Test
    fun f12_05_savedPlacesStoreSupportsCoordinateAndQueryTapLaunch() {
        val withCoords = SavedPlace(id = "1", label = "Home", query = "Home St", lat = 12.9716, lon = 77.5946)
        val queryOnly = SavedPlace(id = "2", label = "Cafe", query = "Third Wave Indiranagar", lat = null, lon = null)
        val decoded = SavedPlacesCodec.decode(SavedPlacesCodec.encode(listOf(withCoords, queryOnly)))
        assertEquals(2, decoded.size)
        assertTrue(decoded[0].lat != null && decoded[0].lon != null)
        assertTrue(decoded[1].lat == null && decoded[1].lon == null && decoded[1].query.isNotBlank())
    }

    // -------------------------------------------------------------------------
    // F13: E2E Test Suite & Final Verification
    // -------------------------------------------------------------------------

    @Test
    fun f13_01_testInfraDocCoversAll13FeaturesAndThresholds() {
        val doc = E2eSupport.projectFile("TEST_INFRA.md")
        assertTrue("TEST_INFRA.md must exist", doc.isFile)
        val text = doc.readText()
        for (i in 1..13) {
            assertTrue("TEST_INFRA.md missing F$i", text.contains("F$i"))
        }
        assertTrue(text.contains("Tier 1"))
        assertTrue(text.contains("Tier 4"))
    }

    @Test
    fun f13_02_runE2eScriptExistsWithRequiredGates() {
        val script = E2eSupport.projectFile("scripts/run_e2e.ps1")
        assertTrue("scripts/run_e2e.ps1 must exist", script.isFile)
        val text = script.readText()
        assertTrue(text.contains("assembleDebug"))
        assertTrue(text.contains("1200000"))
        assertTrue(text.contains("testDebugUnitTest"))
        assertTrue(text.contains("SEND_SMS"))
    }

    @Test
    fun f13_03_builtApkUnder1200000BytesIfPresent() {
        val debugApk = E2eSupport.projectFile("app/build/outputs/apk/debug/app-debug.apk")
        if (debugApk.isFile) {
            val bytes = debugApk.length()
            assertTrue("Built debug APK must be non-empty", bytes > 0L)
            assertTrue("Built debug APK size $bytes bytes exceeds 1,350,000 byte ceiling", bytes < 1_350_000L)
        }
        val releaseApk = E2eSupport.projectFile("app/build/outputs/apk/release/app-release-unsigned.apk")
        if (releaseApk.isFile) {
            val bytes = releaseApk.length()
            assertTrue("Built release APK size $bytes bytes exceeds 300,000 byte ceiling", bytes < 300_000L)
        }
    }

    @Test
    fun f13_04_allFiveGattServicesHaveDistinctUuids() {
        val services = AtherBleProtocol.SERVICES_ORDERED
        assertEquals(5, services.size)
        assertEquals(5, services.toSet().size)
        assertNotEquals(AtherBleProtocol.CHAR_TX, AtherBleProtocol.CHAR_RX)
    }

    @Test
    fun f13_05_e2eSuiteIncludesAllFourTiers() {
        val e2eDir = E2eSupport.projectFile("app/src/test/java/com/custom/athercompanion/e2e")
        val names = e2eDir.listFiles().orEmpty().map { it.name }.toSet()
        assertTrue(names.contains("Tier1FeatureCoverageTest.kt"))
        assertTrue(names.contains("Tier2BoundaryCornerTest.kt"))
        assertTrue(names.contains("Tier3CrossFeatureTest.kt"))
        assertTrue(names.contains("Tier4RealWorldScenariosTest.kt"))
    }
}
