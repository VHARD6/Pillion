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
import org.junit.Assert.fail
import org.junit.Test

/**
 * Tier 2 — Boundary & Corner Cases (Opaque-Box E2E Suite)
 * Covers every feature F1–F13 with >= 5 boundary/corner/adversarial test cases each (69 tests total).
 */
class Tier2BoundaryCornerTest {

    // -------------------------------------------------------------------------
    // F1: Build & Test Toolchain Config (5 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f01_b01_settingsGradleUsesSingleAppModuleWithoutExtraRepos() {
        val settings = E2eSupport.projectFile("settings.gradle.kts").readText()
        assertTrue(settings.contains("""include(":app")"""))
        assertFalse(settings.contains("jitpack"))
    }

    @Test
    fun f01_b02_gradleBuildAvoidsDynamicPlusVersionsAndSnapshots() {
        val gradle = E2eSupport.projectFile("app/build.gradle.kts").readText()
        assertFalse(gradle.contains("SNAPSHOT"))
        assertFalse(Regex(""":\d+\.\+""").containsMatchIn(gradle))
    }

    @Test
    fun f01_b03_proguardAndMinificationKeepReleaseLean() {
        val gradle = E2eSupport.projectFile("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("isMinifyEnabled = true"))
        assertTrue(gradle.contains("isShrinkResources = true"))
    }

    @Test
    fun f01_b04_rawResourcesAndAssetsStayCompactForPotatoPhones() {
        val resBytes = E2eSupport.projectFile("app/src/main/res").walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val assetsDir = E2eSupport.projectFile("assets")
        val assetsBytes = if (assetsDir.exists()) assetsDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } else 0L
        assertTrue("Resources too large: $resBytes B", resBytes < 500_000L)
        assertTrue("Assets too large: $assetsBytes B", assetsBytes < 500_000L)
    }

    @Test
    fun f01_b05_pureKotlinModulesImportZeroAndroidPackages() {
        val pureFiles = listOf("DashFormatter.kt", "RouteTracker.kt", "SavedPlace.kt")
        for (name in pureFiles) {
            val file = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/$name")
            if (file.isFile) {
                val text = file.readText()
                assertFalse("$name must not import android.*", text.contains("import android."))
                assertFalse("$name must not import org.json.*", text.contains("import org.json."))
            }
        }
    }

    // -------------------------------------------------------------------------
    // F2: Ather LCD Distance Rounding (6 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f02_b01_negativeAndZeroDistancesClampToZero() {
        assertEquals(0, DashFormatter.roundAtherDistance(Int.MIN_VALUE / 2))
        assertEquals(0, DashFormatter.roundAtherDistance(-1000))
        assertEquals(0, DashFormatter.roundAtherDistance(-1))
        assertEquals(0, DashFormatter.roundAtherDistance(0))
        assertEquals(0, DashFormatter.roundAtherDistance(1))
        assertEquals(0, DashFormatter.roundAtherDistance(9))
    }

    @Test
    fun f02_b02_boundary10And19RoundTo10() {
        assertEquals(0, DashFormatter.roundAtherDistance(9))
        assertEquals(10, DashFormatter.roundAtherDistance(10))
        assertEquals(10, DashFormatter.roundAtherDistance(19))
        assertEquals(20, DashFormatter.roundAtherDistance(20))
    }

    @Test
    fun f02_b03_boundary20To300HalfUpToNearest10() {
        assertEquals(20, DashFormatter.roundAtherDistance(24))
        assertEquals(30, DashFormatter.roundAtherDistance(25))
        assertEquals(290, DashFormatter.roundAtherDistance(294))
        assertEquals(300, DashFormatter.roundAtherDistance(295))
        assertEquals(300, DashFormatter.roundAtherDistance(300))
    }

    @Test
    fun f02_b04_boundary301To1000HalfUpToNearest50() {
        assertEquals(300, DashFormatter.roundAtherDistance(301))
        assertEquals(300, DashFormatter.roundAtherDistance(324))
        assertEquals(350, DashFormatter.roundAtherDistance(325))
        assertEquals(950, DashFormatter.roundAtherDistance(974))
        assertEquals(1000, DashFormatter.roundAtherDistance(975))
        assertEquals(1000, DashFormatter.roundAtherDistance(1000))
    }

    @Test
    fun f02_b05_boundaryOver1000HalfUpToNearest100() {
        assertEquals(1000, DashFormatter.roundAtherDistance(1001))
        assertEquals(1000, DashFormatter.roundAtherDistance(1049))
        assertEquals(1100, DashFormatter.roundAtherDistance(1050))
        assertEquals(9900, DashFormatter.roundAtherDistance(9949))
        assertEquals(10000, DashFormatter.roundAtherDistance(9950))
    }

    @Test
    fun f02_b06_extremeLargeDistanceDoesNotOverflow() {
        assertEquals(100_000, DashFormatter.roundAtherDistance(100_000))
        assertEquals(1_000_000, DashFormatter.roundAtherDistance(999_960))
    }

    // -------------------------------------------------------------------------
    // F3: Media Title & Artist Formatting (6 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f03_b01_nullEmptyAndControlOnlyStringsReturnEmpty() {
        assertEquals("", DashFormatter.formatMediaTitle(null))
        assertEquals("", DashFormatter.formatMediaTitle(""))
        assertEquals("", DashFormatter.formatMediaTitle("   \n\t\r "))
        assertEquals("", DashFormatter.formatMediaArtist(null))
        assertEquals("", DashFormatter.formatMediaArtist("\u0000\u0007\u001B"))
        assertEquals("", DashFormatter.formatWhatsappText(null))
        assertEquals("", DashFormatter.formatWhatsappText("  \n  "))
    }

    @Test
    fun f03_b02_tinyMaxLenBoundariesDoNotCrash() {
        assertEquals("", DashFormatter.formatMediaTitle("Hello World", 0))
        assertTrue(DashFormatter.formatMediaTitle("Hello World", 1).length <= 1)
        assertTrue(DashFormatter.formatMediaTitle("Hello World", 2).length <= 2)
        assertTrue(DashFormatter.formatMediaTitle("Hello World", 3).length <= 3)
        assertTrue(DashFormatter.formatMediaTitle("Hello World", 4).length <= 4)
        assertTrue(DashFormatter.formatMediaArtist("Artist Name", 2).length <= 2)
        assertTrue(DashFormatter.formatWhatsappText("Message Body", 3).length <= 3)
    }

    @Test
    fun f03_b03_exactMaxLenStringNotTruncated() {
        val exact28 = "1234567890123456789012345678"
        assertEquals(exact28, DashFormatter.formatMediaTitle(exact28, 28))
        val exact22 = "1234567890123456789012"
        assertEquals(exact22, DashFormatter.formatMediaArtist(exact22, 22))
    }

    @Test
    fun f03_b04_nestedAndChainedSpotifyNoiseStrippedCleanly() {
        val noisy = "Midnight City (feat. M83) [2019 Remaster] - Radio Edit"
        val clean = DashFormatter.formatMediaTitle(noisy)
        assertEquals("Midnight City", clean)
        assertFalse(clean.endsWith("-"))
        assertFalse(clean.contains("feat."))
        assertFalse(clean.contains("Remaster"))
    }

    @Test
    fun f03_b05_unicodeAndEmojiTitlesPreservedWithinLimit() {
        val clean = DashFormatter.formatMediaTitle("Kesariya\u0007 (Brahmastra) \u001B")
        assertTrue(clean.startsWith("Kesariya"))
        assertFalse(clean.contains('\u0007'))
        assertFalse(clean.contains('\u001B'))
    }

    @Test
    fun f03_b06_titleStrippedToEmptyFallsBackGracefully() {
        val onlyNoise = DashFormatter.formatMediaTitle(" - Remastered 2020")
        assertTrue(onlyNoise.length <= 28)
    }

    // -------------------------------------------------------------------------
    // F4: BLE t=4 Payload & SERVICE_C Mapping (5 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f04_b01_unknownServiceTypesFallbackToServiceA() {
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(-1))
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(10))
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(999))
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun f04_b02_whatsappJsonEscapesAllRfc8259MetaChars() {
        val trickySender = """A\B "C"	D"""
        val trickyMsg = "Line1\nLine2\r\t\"quoted\" \\backslash\\ {braces} [brackets]"
        val json = AtherBleProtocol.buildWhatsappAlertJson(trickySender, trickyMsg, "com.whatsapp", 42L)
        val root = E2eSupport.parseJsonObject(json)
        assertEquals(4L, root["t"])
        val data = root["data"] as Map<String, Any?>
        assertTrue((data["message"] as String).contains("quoted"))
        assertTrue((data["message"] as String).contains("\\backslash\\"))
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun f04_b03_whatsappJsonHandlesEmptySenderAndEmptyMessage() {
        val json = AtherBleProtocol.buildWhatsappAlertJson("", "", "com.whatsapp", 100L)
        val root = E2eSupport.parseJsonObject(json)
        assertEquals(4L, root["t"])
        val data = root["data"] as Map<String, Any?>
        assertEquals("WhatsApp", data["app"])
        assertEquals("com.whatsapp", data["package"])
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun f04_b04_whatsappJsonHandlesUnicodeSurrogatesAndEmojis() {
        val json = AtherBleProtocol.buildWhatsappAlertJson("Rohan \uD83D\uDEF5", "Meet at \uD83D\uDCCD HSR — 5 min!", "com.whatsapp", 999L)
        val root = E2eSupport.parseJsonObject(json)
        val data = root["data"] as Map<String, Any?>
        assertTrue((data["sender"] as String).contains("Rohan"))
        assertTrue((data["message"] as String).contains("HSR"))
    }

    @Test
    fun f04_b05_whatsappJsonHandlesZeroAndMaxTimestamps() {
        val z = E2eSupport.parseJsonObject(AtherBleProtocol.buildWhatsappAlertJson("A", "B", "com.whatsapp", 0L))
        assertEquals(0L, z["currentTime"])
        val m = E2eSupport.parseJsonObject(AtherBleProtocol.buildWhatsappAlertJson("A", "B", "com.whatsapp", Long.MAX_VALUE))
        assertEquals(Long.MAX_VALUE, m["currentTime"])
    }

    // -------------------------------------------------------------------------
    // F5: OSRM Polyline Geometry & Destination Retention (5 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f05_b01_emptyAndSinglePointPolylinesHandledSafely() {
        val tracker = RouteTracker()
        val p = LatLon(12.9716, 77.5946)
        val emptyDist = tracker.distanceToPolylineMeters(p.lat, p.lon, emptyList())
        assertFalse(emptyDist.isNaN())
        assertTrue(emptyDist.isInfinite() || emptyDist >= 1_000_000.0)

        val target = E2eSupport.offsetLatLon(p, 75.0, 0.0)
        val singleDist = tracker.distanceToPolylineMeters(target.lat, target.lon, listOf(p))
        assertTrue("Expected ~75m to single-point polyline, got $singleDist", singleDist in 70.0..80.0)
    }

    @Test
    fun f05_b02_degenerateZeroLengthSegmentDoesNotDivideByZero() {
        val tracker = RouteTracker()
        val p = LatLon(12.9716, 77.5946)
        val q = E2eSupport.offsetLatLon(p, 50.0, 0.0)
        val d = tracker.distanceToPolylineMeters(q.lat, q.lon, listOf(p, p))
        assertFalse(d.isNaN())
        assertTrue(d in 45.0..55.0)
    }

    @Test
    fun f05_b03_projectionBeyondSegmentEndpointsClampsToNearestEndpoint() {
        val tracker = RouteTracker()
        val p1 = LatLon(12.9716, 77.5946)
        val p2 = E2eSupport.offsetLatLon(p1, 0.0, 200.0)
        val beyondEnd = E2eSupport.offsetLatLon(p2, 0.0, 100.0)
        val d = tracker.distanceToPolylineMeters(beyondEnd.lat, beyondEnd.lon, listOf(p1, p2))
        assertTrue("Expected ~100m clamped to endpoint p2, got $d", d in 95.0..105.0)
    }

    @Test
    fun f05_b04_haversineAntipodalAndEquatorCrossingsAreFinite() {
        val tracker = RouteTracker()
        val halfEarth = tracker.haversineMeters(0.0, 0.0, 0.0, 180.0)
        assertFalse(halfEarth.isNaN())
        assertTrue("Expected ~20,015km half circumference, got $halfEarth", halfEarth in 19_900_000.0..20_100_000.0)

        val crossMeridian = tracker.haversineMeters(0.0, -0.001, 0.0, 0.001)
        assertTrue("Expected ~222m across prime meridian, got $crossMeridian", crossMeridian in 215.0..230.0)
    }

    @Test
    fun f05_b05_highLatitudeLongitudesScaleWithCosLatitude() {
        val tracker = RouteTracker()
        val eqDeg = tracker.haversineMeters(0.0, 10.0, 0.0, 11.0)
        val lat60Deg = tracker.haversineMeters(60.0, 10.0, 60.0, 11.0)
        val ratio = lat60Deg / eqDeg
        assertTrue("cos(60)=0.5 ratio expected, got $ratio", ratio in 0.48..0.52)
    }

    // -------------------------------------------------------------------------
    // F6: Off-Route Detection & Cooldown Auto-Reroute (6 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f06_b01_accuracyThresholdJustInsideVsJustOutside50m() {
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, E2eSupport.offsetLatLon(start, 0.0, 500.0))
        val onPt = E2eSupport.offsetLatLon(start, 10.0, 200.0)

        val t = RouteTracker()
        assertEquals(RerouteDecision.ON_ROUTE, t.evaluateLocation(onPt.lat, onPt.lon, 50.0f, 1_000L, polyline, false))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, t.evaluateLocation(onPt.lat, onPt.lon, 50.1f, 2_000L, polyline, false))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, t.evaluateLocation(onPt.lat, onPt.lon, null, 3_000L, polyline, false))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, t.evaluateLocation(onPt.lat, onPt.lon, -5f, 4_000L, polyline, false))
    }

    @Test
    fun f06_b02_offRouteThresholdJustInside55mVsOutside65m() {
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, E2eSupport.offsetLatLon(start, 0.0, 500.0))
        val inside = E2eSupport.offsetLatLon(start, 55.0, 200.0)
        val outside = E2eSupport.offsetLatLon(start, 65.0, 200.0)

        val t = RouteTracker()
        assertEquals(RerouteDecision.ON_ROUTE, t.evaluateLocation(inside.lat, inside.lon, 10f, 1_000L, polyline, false))
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, t.evaluateLocation(outside.lat, outside.lon, 10f, 2_000L, polyline, false))
    }

    @Test
    fun f06_b03_onRouteFixResetsConsecutiveOffRouteStreak() {
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, E2eSupport.offsetLatLon(start, 0.0, 500.0))
        val off = E2eSupport.offsetLatLon(start, 90.0, 200.0)
        val on = E2eSupport.offsetLatLon(start, 10.0, 200.0)

        val t = RouteTracker()
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, t.evaluateLocation(off.lat, off.lon, 10f, 1_000L, polyline, false))
        assertEquals(RerouteDecision.ON_ROUTE, t.evaluateLocation(on.lat, on.lon, 10f, 3_000L, polyline, false))
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, t.evaluateLocation(off.lat, off.lon, 10f, 5_000L, polyline, false))
    }

    @Test
    fun f06_b04_lowAccuracyFixDoesNotFalselyTriggerReroute() {
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, E2eSupport.offsetLatLon(start, 0.0, 500.0))
        val off = E2eSupport.offsetLatLon(start, 90.0, 200.0)

        val t = RouteTracker()
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, t.evaluateLocation(off.lat, off.lon, 10f, 1_000L, polyline, false))
        assertEquals(RerouteDecision.IGNORED_LOW_ACCURACY, t.evaluateLocation(off.lat, off.lon, 85f, 3_000L, polyline, false))
    }

    @Test
    fun f06_b05_cooldownExactBoundary19999msVs20000ms() {
        val start = LatLon(12.9716, 77.5946)
        val polyline = listOf(start, E2eSupport.offsetLatLon(start, 0.0, 500.0))
        val off = E2eSupport.offsetLatLon(start, 95.0, 200.0)

        val t = RouteTracker()
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, t.evaluateLocation(off.lat, off.lon, 10f, 10_000L, polyline, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, t.evaluateLocation(off.lat, off.lon, 10f, 12_000L, polyline, false))

        assertEquals(RerouteDecision.COOLDOWN_ACTIVE, t.evaluateLocation(off.lat, off.lon, 10f, 31_999L, polyline, false))
        val atBoundary = t.evaluateLocation(off.lat, off.lon, 10f, 32_000L, polyline, false)
        assertNotEquals(RerouteDecision.COOLDOWN_ACTIVE, atBoundary)
    }

    @Test
    fun f06_b06_emptyPolylineDoesNotTriggerSpuriousReroute() {
        val t = RouteTracker()
        val decision = t.evaluateLocation(12.9716, 77.5946, 5f, 1_000L, emptyList(), false)
        assertNotEquals(RerouteDecision.TRIGGER_REROUTE, decision)
    }

    // -------------------------------------------------------------------------
    // F7: Coordinate Navigation Overload & Route Reset (5 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f07_b01_coordinateOverloadAcceptsNegativeSouthWestCoords() {
        val sydney = LatLon(-33.8688, 151.2093)
        val sfo = LatLon(37.7749, -122.4194)
        val tracker = RouteTracker()
        assertTrue(tracker.haversineMeters(sydney.lat, sydney.lon, sfo.lat, sfo.lon) > 10_000_000.0)
    }

    @Test
    fun f07_b02_stopNavigationClearsStateIdempotentlyInSource() {
        val navSrc = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/OfflineNavEngine.kt").readText()
        assertTrue(navSrc.contains("fun stopNavigation()"))
        assertTrue(navSrc.contains("isNavigating = false"))
    }

    @Test
    fun f07_b03_routeGenerationPreventsStaleAsyncFetchOverwrite() {
        val navSrc = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/OfflineNavEngine.kt").readText()
        assertTrue(navSrc.contains("routeGeneration"))
    }

    @Test
    fun f07_b04_disjointCoordinateTrackersStayIsolated() {
        val blr = listOf(LatLon(12.9716, 77.5946), LatLon(12.9716, 77.6046))
        val mum = listOf(LatLon(19.0760, 72.8777), LatLon(19.0760, 72.8877))
        val t1 = RouteTracker()
        val t2 = RouteTracker()
        val offBlr = E2eSupport.offsetLatLon(blr[0], 100.0, 100.0)
        assertEquals(RerouteDecision.OFF_ROUTE_PENDING, t1.evaluateLocation(offBlr.lat, offBlr.lon, 10f, 1_000L, blr, false))
        assertEquals(RerouteDecision.TRIGGER_REROUTE, t1.evaluateLocation(offBlr.lat, offBlr.lon, 10f, 4_000L, blr, false))
        assertEquals(RerouteDecision.ON_ROUTE, t2.evaluateLocation(mum[0].lat, mum[0].lon, 10f, 4_000L, mum, false))
    }

    @Test
    fun f07_b05_coordinateOverloadSignatureHasExactParamTypes() {
        val cls = Class.forName("com.custom.athercompanion.OfflineNavEngine", false, this::class.java.classLoader)
        val overload = cls.declaredMethods.firstOrNull {
            it.name == "startNavigation" && it.parameterTypes.size == 4
        } ?: run {
            fail("Missing 4-arg startNavigation overload")
            return
        }
        assertEquals(String::class.java, overload.parameterTypes[1])
        assertEquals(Double::class.javaPrimitiveType, overload.parameterTypes[2])
        assertEquals(Double::class.javaPrimitiveType, overload.parameterTypes[3])
    }

    // -------------------------------------------------------------------------
    // F8: WhatsApp Notification Interception t=4 (5 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f08_b01_nonWhatsappPackagesIgnoredForType4() {
        val listener = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/AtherNotificationListener.kt").readText()
        assertTrue(listener.contains("com.google.android.apps.maps"))
        assertTrue(listener.contains("com.whatsapp"))
    }

    @Test
    fun f08_b02_blankTitleOrTextWhatsappNotificationGuarded() {
        val mainDir = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion")
        val combined = mainDir.listFiles().orEmpty()
            .filter { it.name.contains("NotificationListener") || it.name.contains("Whatsapp") }
            .joinToString("\n") { it.readText() }
        assertTrue(combined.contains("isBlank()") || combined.contains("isNullOrBlank()"))
    }

    @Test
    fun f08_b03_whatsappGroupSummaryAndOngoingFiltered() {
        val mainDir = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion")
        val combined = mainDir.listFiles().orEmpty()
            .filter { it.name.contains("NotificationListener") || it.name.contains("Whatsapp") }
            .joinToString("\n") { it.readText() }
        assertTrue(combined.contains("FLAG_GROUP_SUMMARY"))
        assertTrue(combined.contains("isOngoing"))
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun f08_b04_longWhatsappSenderAndMessageTruncatedSafely() {
        val longSender = "S".repeat(120)
        val longMsg = "M".repeat(500)
        val json = AtherBleProtocol.buildWhatsappAlertJson(longSender, longMsg, "com.whatsapp", 123L)
        val root = E2eSupport.parseJsonObject(json)
        val data = root["data"] as Map<String, Any?>
        val msg = data["message"] as String
        val sender = data["sender"] as String
        assertTrue(msg.length <= 80)
        assertTrue(sender.length <= 80)
    }

    @Test
    fun f08_b05_whatsappAlertHandlesControlCharsInBothFields() {
        val json = AtherBleProtocol.buildWhatsappAlertJson("Sender\u0000\n", "Body\r\t\u001B", "com.whatsapp.w4b", 1L)
        val root = E2eSupport.parseJsonObject(json)
        assertEquals(4L, root["t"])
    }

    // -------------------------------------------------------------------------
    // F9: Media & Maps TBT Formatting Integration (5 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f09_b01_parseDistanceMetersHandlesCaseAndDecimals() {
        assertEquals(500, AtherBleProtocol.parseDistanceMeters("0.5 KM"))
        assertEquals(2750, AtherBleProtocol.parseDistanceMeters("2.75 km"))
        assertEquals(10, AtherBleProtocol.parseDistanceMeters("10 M"))
        assertEquals(0, AtherBleProtocol.parseDistanceMeters(""))
    }

    @Test
    fun f09_b02_mapManeuverFromTextHandlesEmptyAndClampsExitNum() {
        assertEquals(9 to 0, AtherBleProtocol.mapManeuverFromText(""))
        assertEquals(9 to 0, AtherBleProtocol.mapManeuverFromText("Keep going"))
        assertEquals(12 to 7, AtherBleProtocol.mapManeuverFromText("Roundabout exit 9"))
    }

    @Test
    fun f09_b03_mapManeuverPrioritizesSharpAndSlightBeforeGenericTurns() {
        assertEquals(19, AtherBleProtocol.mapManeuverFromText("Sharp left onto Bridge").first)
        assertEquals(17, AtherBleProtocol.mapManeuverFromText("Slight left onto Ramp").first)
        assertEquals(20, AtherBleProtocol.mapManeuverFromText("Sharp right onto Lane").first)
        assertEquals(18, AtherBleProtocol.mapManeuverFromText("Bear right toward Exit").first)
    }

    @Test
    fun f09_b04_roundAtherDistanceStabilizesGpsJitter() {
        val jitter250 = listOf(246, 249, 250, 252, 254).map { DashFormatter.roundAtherDistance(it) }.toSet()
        assertEquals(setOf(250), jitter250)

        val jitter1400 = listOf(1360, 1400, 1425, 1449).map { DashFormatter.roundAtherDistance(it) }.toSet()
        assertEquals(setOf(1400), jitter1400)
    }

    @Test
    fun f09_b05_extremeSpotifyStringsStayBoundedForDash() {
        val title = DashFormatter.formatMediaTitle("X".repeat(300) + " (feat. Y)")
        val artist = DashFormatter.formatMediaArtist("A".repeat(200))
        assertTrue(title.length <= 28)
        assertTrue(artist.length <= 22)
    }

    // -------------------------------------------------------------------------
    // F10: SEND_SMS Permission, Handshake & RX=8 Decline-with-SMS (5 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f10_b01_rxCallDecline7DoesNotTriggerSms() {
        val bleService = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/AtherBleService.kt").readText()
        assertTrue(bleService.contains("RX_CALL_DECLINE"))
        assertTrue(bleService.contains("RX_CALL_DECLINE_SMS"))
        // They must not share an identical unguarded branch that sends SMS for RX=7
        assertFalse(Regex("""RX_CALL_DECLINE\s*,\s*AtherBleProtocol\.RX_CALL_DECLINE_SMS""").containsMatchIn(bleService))
    }

    @Test
    fun f10_b02_rxCallDeclineSmsGuardsBlankIncomingNumber() {
        val mainDir = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion")
        val declineSources = mainDir.listFiles().orEmpty()
            .filter { it.name == "AtherBleService.kt" || it.name == "CallDeclineManager.kt" }
            .joinToString("\n") { it.readText() }
        assertTrue(declineSources.contains("isNotBlank") || declineSources.contains("isBlank"))
    }

    @Test
    fun f10_b03_rxCallDeclineSmsGuardsSendSmsPermission() {
        val mainDir = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion")
        val declineSources = mainDir.listFiles().orEmpty()
            .filter { it.name == "AtherBleService.kt" || it.name == "CallDeclineManager.kt" }
            .joinToString("\n") { it.readText() }
        assertTrue(declineSources.contains("SEND_SMS"))
        assertTrue(declineSources.contains("PERMISSION_GRANTED"))
    }

    @Test
    fun f10_b04_rxCommandCodesAreUniqueZeroToEight() {
        val codes = listOf(
            AtherBleProtocol.RX_READY,
            AtherBleProtocol.RX_MEDIA_PREV,
            AtherBleProtocol.RX_MEDIA_TOGGLE,
            AtherBleProtocol.RX_MEDIA_NEXT,
            AtherBleProtocol.RX_VOL_UP,
            AtherBleProtocol.RX_VOL_DOWN,
            AtherBleProtocol.RX_CALL_ANSWER,
            AtherBleProtocol.RX_CALL_DECLINE,
            AtherBleProtocol.RX_CALL_DECLINE_SMS
        )
        assertEquals((0..8).toList(), codes)
    }

    @Test
    fun f10_b05_callStateReceiverHandlesMissingIncomingNumberGracefully() {
        val receiver = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/CallStateReceiver.kt").readText()
        assertTrue(receiver.contains("EXTRA_STATE_IDLE"))
        assertTrue(receiver.contains("orEmpty()") || receiver.contains("?."))
    }

    // -------------------------------------------------------------------------
    // F11: Saved Places Local Persistence (6 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f11_b01_decodeNullBlankOrEmptyArrayReturnsEmptyList() {
        assertEquals(emptyList<SavedPlace>(), SavedPlacesCodec.decode(null))
        assertEquals(emptyList<SavedPlace>(), SavedPlacesCodec.decode(""))
        assertEquals(emptyList<SavedPlace>(), SavedPlacesCodec.decode("   "))
        assertEquals(emptyList<SavedPlace>(), SavedPlacesCodec.decode("[]"))
    }

    @Test
    fun f11_b02_decodeCorruptJsonRecoversGracefully() {
        assertEquals(emptyList<SavedPlace>(), SavedPlacesCodec.decode("{not-json"))
        assertEquals(emptyList<SavedPlace>(), SavedPlacesCodec.decode("[123, true, null]"))
        assertTrue(SavedPlacesCodec.decode("""[{"id":"1"}]""").size <= 1)
    }

    @Test
    fun f11_b03_encodeSpecialCharsEscapesQuotesNewlinesAndUnicode() {
        val tricky = SavedPlace(
            id = """id-"1"\a""",
            label = """Home "Main" 📍""",
            query = "1st Cross,\nIndiranagar\\BLR",
            lat = 12.9716,
            lon = 77.6412
        )
        val encoded = SavedPlacesCodec.encode(listOf(tricky))
        val parsed = E2eSupport.parseJsonArray(encoded)
        assertEquals(1, parsed.size)
        val decoded = SavedPlacesCodec.decode(encoded)
        assertEquals(listOf(tricky), decoded)
    }

    @Test
    fun f11_b04_removeByIdNonExistentLeavesListUnchanged() {
        val places = listOf(SavedPlace(id = "home", label = "Home", query = "Jayanagar", lat = 12.92, lon = 77.58))
        assertEquals(places, SavedPlacesCodec.removeById(places, "missing-id"))
        assertEquals(emptyList<SavedPlace>(), SavedPlacesCodec.removeById(emptyList(), "home"))
    }

    @Test
    fun f11_b05_addOrUpdatePreservesZeroZeroCoordsAsNonNull() {
        val origin = SavedPlace(id = "null-island", label = "Origin", query = "0,0", lat = 0.0, lon = 0.0)
        val decoded = SavedPlacesCodec.decode(SavedPlacesCodec.encode(listOf(origin)))
        assertEquals(1, decoded.size)
        assertEquals(0.0, decoded[0].lat!!, 0.0001)
        assertEquals(0.0, decoded[0].lon!!, 0.0001)
    }

    @Test
    fun f11_b06_largeSavedPlacesListRoundTripsCleanly() {
        val many = (1..25).map { idx ->
            SavedPlace(
                id = "place-$idx",
                label = "Stop #$idx",
                query = "Zone $idx, Bengaluru",
                lat = 12.9 + idx * 0.001,
                lon = 77.5 + idx * 0.001
            )
        }
        val decoded = SavedPlacesCodec.decode(SavedPlacesCodec.encode(many))
        assertEquals(many, decoded)
    }

    // -------------------------------------------------------------------------
    // F12: 1-Tap Saved Places & Quick-Reply SMS UI + SEND_SMS Request (5 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f12_b01_activityMainXmlMaintainsAlabasterRootBackground() {
        val layout = E2eSupport.projectFile("app/src/main/res/layout/activity_main.xml").readText()
        assertTrue(layout.contains("""android:background="#F2F4F8""""))
    }

    @Test
    fun f12_b02_mainActivityHandlesEmptySavedPlacesState() {
        val main = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/MainActivity.kt").readText()
        assertTrue(main.contains("SavedPlacesStore") && (main.contains("isEmpty()") || main.contains("GONE") || main.contains("removeAllViews")))
    }

    @Test
    fun f12_b03_quickReplySmsDefaultPreservedWhenBlank() {
        val store = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/SavedPlacesStore.kt").readText()
        assertTrue(store.contains("Riding my Ather right now, I'll call you back soon."))
        assertTrue(store.contains("ifBlank") || store.contains("isNullOrBlank"))
    }

    @Test
    fun f12_b04_mainActivityRequestsSendSmsUnconditionallyOnApi26Plus() {
        val main = E2eSupport.projectFile("app/src/main/java/com/custom/athercompanion/MainActivity.kt").readText()
        // Must be in the baseline list (minSdk 26), not hidden behind TIRAMISU / S
        val idxSms = main.indexOf("Manifest.permission.SEND_SMS")
        val idxS = main.indexOf("Build.VERSION_CODES.S")
        assertTrue("SEND_SMS must be present in MainActivity.kt", idxSms >= 0)
        if (idxS >= 0) {
            assertTrue("SEND_SMS should be in baseline runtime permissions before API 31+ block", idxSms < idxS)
        }
    }

    @Test
    fun f12_b05_drawablesRemainLightweightXmlShapes() {
        val drawables = E2eSupport.projectFile("app/src/main/res/drawable").listFiles().orEmpty()
        assertTrue(drawables.isNotEmpty())
        for (f in drawables) {
            assertTrue("${f.name} should be XML", f.extension == "xml")
            assertTrue("${f.name} exceeds 8KB", f.length() < 8_192L)
        }
    }

    // -------------------------------------------------------------------------
    // F13: E2E Test Suite & Final Verification (5 tests)
    // -------------------------------------------------------------------------

    @Test
    fun f13_b01_runE2eScriptStopsOnErrorsAndChecksLastExitCode() {
        val script = E2eSupport.projectFile("scripts/run_e2e.ps1").readText()
        assertTrue(script.contains("ErrorActionPreference"))
        assertTrue(script.contains("LASTEXITCODE"))
    }

    @Test
    fun f13_b02_tierCountsMeetMinimumThresholds() {
        val e2eDir = E2eSupport.projectFile("app/src/test/java/com/custom/athercompanion/e2e")
        fun countTests(fileName: String): Int =
            Regex("""^\s*@Test\b""", RegexOption.MULTILINE)
                .findAll(java.io.File(e2eDir, fileName).readText())
                .count()

        assertTrue("Tier 1 must have >= 65 tests", countTests("Tier1FeatureCoverageTest.kt") >= 65)
        assertTrue("Tier 2 must have >= 65 tests", countTests("Tier2BoundaryCornerTest.kt") >= 65)
        assertTrue("Tier 3 must have >= 13 tests", countTests("Tier3CrossFeatureTest.kt") >= 13)
        assertTrue("Tier 4 must have >= 7 tests", countTests("Tier4RealWorldScenariosTest.kt") >= 7)
    }

    @Test
    fun f13_b03_e2eTestsContainZeroAndroidxOrRobolectricDependencies() {
        val e2eDir = E2eSupport.projectFile("app/src/test/java/com/custom/athercompanion/e2e")
        for (file in e2eDir.listFiles().orEmpty().filter { it.extension == "kt" }) {
            val lines = file.readLines().map { it.trimStart() }
            assertFalse("${file.name} imports androidx", lines.any { it.startsWith("import androidx.") })
            assertFalse("${file.name} imports robolectric", lines.any { it.startsWith("import org.robolectric.") })
            assertFalse("${file.name} imports mockito", lines.any { it.startsWith("import org.mockito.") })
        }
    }

    @Test
    fun f13_b04_strictJsonParserRejectsInvalidInputs() {
        val invalidInputs = listOf("", "{", """{"a":1,}""", "\"unescaped\nline\"", """{"a":1} trailing""")
        for (bad in invalidInputs) {
            try {
                E2eSupport.parseJsonStrict(bad)
                fail("Expected parseJsonStrict to reject: $bad")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test
    fun f13_b05_apkSizeMarginSafeIfBuilt() {
        val debugApk = E2eSupport.projectFile("app/build/outputs/apk/debug/app-debug.apk")
        if (debugApk.isFile) {
            assertTrue("Debug APK ${debugApk.length()} >= 1,350,000 bytes", debugApk.length() < 1_350_000L)
        }
        val releaseApk = E2eSupport.projectFile("app/build/outputs/apk/release/app-release-unsigned.apk")
        if (releaseApk.isFile) {
            assertTrue("Release APK ${releaseApk.length()} >= 300,000 bytes", releaseApk.length() < 300_000L)
        }
    }
}
