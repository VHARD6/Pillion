package com.custom.athercompanion.unit

import com.custom.athercompanion.AtherBleProtocol
import com.custom.athercompanion.DashFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class M1FormatterAndProtocolTest {

    @Test
    fun roundAtherDistance_belowTenAndNegative_clampsToZero() {
        assertEquals(0, DashFormatter.roundAtherDistance(Int.MIN_VALUE))
        assertEquals(0, DashFormatter.roundAtherDistance(-500))
        assertEquals(0, DashFormatter.roundAtherDistance(-1))
        assertEquals(0, DashFormatter.roundAtherDistance(0))
        assertEquals(0, DashFormatter.roundAtherDistance(1))
        assertEquals(0, DashFormatter.roundAtherDistance(9))
    }

    @Test
    fun roundAtherDistance_tenToTwenty_roundsToTen() {
        assertEquals(10, DashFormatter.roundAtherDistance(10))
        assertEquals(10, DashFormatter.roundAtherDistance(11))
        assertEquals(10, DashFormatter.roundAtherDistance(15))
        assertEquals(10, DashFormatter.roundAtherDistance(19))
    }

    @Test
    fun roundAtherDistance_twentyToThreeHundred_roundsToNearestTen() {
        assertEquals(20, DashFormatter.roundAtherDistance(20))
        assertEquals(20, DashFormatter.roundAtherDistance(24))
        assertEquals(30, DashFormatter.roundAtherDistance(25))
        assertEquals(140, DashFormatter.roundAtherDistance(144))
        assertEquals(150, DashFormatter.roundAtherDistance(145))
        assertEquals(290, DashFormatter.roundAtherDistance(294))
        assertEquals(300, DashFormatter.roundAtherDistance(295))
        assertEquals(300, DashFormatter.roundAtherDistance(300))
    }

    @Test
    fun roundAtherDistance_threeHundredOneToThousand_roundsToNearestFifty() {
        assertEquals(300, DashFormatter.roundAtherDistance(301))
        assertEquals(300, DashFormatter.roundAtherDistance(324))
        assertEquals(350, DashFormatter.roundAtherDistance(325))
        assertEquals(350, DashFormatter.roundAtherDistance(374))
        assertEquals(400, DashFormatter.roundAtherDistance(375))
        assertEquals(950, DashFormatter.roundAtherDistance(974))
        assertEquals(1000, DashFormatter.roundAtherDistance(975))
        assertEquals(1000, DashFormatter.roundAtherDistance(1000))
    }

    @Test
    fun roundAtherDistance_aboveThousandAndMaxInt_roundsToNearestHundredWithoutOverflow() {
        assertEquals(1000, DashFormatter.roundAtherDistance(1001))
        assertEquals(1000, DashFormatter.roundAtherDistance(1049))
        assertEquals(1100, DashFormatter.roundAtherDistance(1050))
        assertEquals(2300, DashFormatter.roundAtherDistance(2299))
        assertEquals(2400, DashFormatter.roundAtherDistance(2350))
        assertEquals(2_147_483_600, DashFormatter.roundAtherDistance(Int.MAX_VALUE))
    }

    @Test
    fun roundAtherDistance_isIdempotentAcrossAllBuckets() {
        val samples = listOf(
            Int.MIN_VALUE, -50, 0, 5, 9, 10, 15, 19, 20, 25, 295, 300,
            301, 325, 550, 975, 1000, 1001, 1050, 2349, 12345, Int.MAX_VALUE
        )
        for (value in samples) {
            val once = DashFormatter.roundAtherDistance(value)
            val twice = DashFormatter.roundAtherDistance(once)
            assertEquals("Idempotence failed for $value", once, twice)
        }
    }

    @Test
    fun formatMediaTitle_stripsSpotifyNoiseAndStackedSuffixes() {
        assertEquals("Blinding Lights", DashFormatter.formatMediaTitle("Blinding Lights (feat. Rosalía)"))
        assertEquals("Numb", DashFormatter.formatMediaTitle("Numb (ft. Jay-Z)"))
        assertEquals("Stay", DashFormatter.formatMediaTitle("Stay (with Justin Bieber)"))
        assertEquals("Hotel California", DashFormatter.formatMediaTitle("Hotel California [2013 Remaster]"))
        assertEquals("Bohemian Rhapsody", DashFormatter.formatMediaTitle("Bohemian Rhapsody - Remastered 2011"))
        assertEquals("Yellow", DashFormatter.formatMediaTitle("Yellow - Radio Edit"))
        assertEquals("Fix You", DashFormatter.formatMediaTitle("Fix You - Single Version"))
        assertEquals("Time", DashFormatter.formatMediaTitle("Time (2023 Remaster) - Live at Wembley"))
        assertEquals("Encore", DashFormatter.formatMediaTitle("Encore (feat. Linkin Park) [Deluxe Edition] - Radio Edit"))
    }

    @Test
    fun formatMediaTitle_preservesLegitimateHyphensPunctuationAndFallback() {
        assertEquals("Spider-Man", DashFormatter.formatMediaTitle("Spider-Man"))
        assertEquals("Blink-182", DashFormatter.formatMediaTitle("Blink-182"))
        assertEquals("Part I - The Beginning", DashFormatter.formatMediaTitle("Part I - The Beginning"))
        assertEquals("Stand - With Me", DashFormatter.formatMediaTitle("Stand - With Me"))
        assertEquals("Help!", DashFormatter.formatMediaTitle("Help!"))
        assertEquals("Mr. Brightside", DashFormatter.formatMediaTitle("Mr. Brightside"))
        assertEquals("(feat. Someone)", DashFormatter.formatMediaTitle("  (feat. Someone)  "))
        assertEquals("", DashFormatter.formatMediaTitle(null))
        assertEquals("", DashFormatter.formatMediaTitle("   \t\n  "))
    }

    @Test
    fun formatMediaTitleAndArtist_truncateSafelyIncludingSurrogatePairs() {
        val longTitle = "Very Long Track Title That Must Truncate Cleanly"
        val formattedTitle = DashFormatter.formatMediaTitle(longTitle, maxLen = 28)
        assertTrue(formattedTitle.length <= 28)
        assertTrue(formattedTitle.endsWith("..."))
        assertFalse(formattedTitle.endsWith(" ..."))

        // "A\uD83D\uDC4B\uD83D\uDC4B\uD83D\uDC4B" = "A👋👋👋" (length 7)
        val emojiTitle = "A\uD83D\uDC4B\uD83D\uDC4B\uD83D\uDC4B"
        val cut5 = DashFormatter.formatMediaTitle(emojiTitle, maxLen = 5)
        assertEquals("A...", cut5)
        assertFalse(Character.isHighSurrogate(cut5.last()))

        val tiny = DashFormatter.formatMediaTitle(emojiTitle, maxLen = 2)
        assertEquals("A", tiny)
        assertEquals("", DashFormatter.formatMediaTitle(emojiTitle, maxLen = 0))

        assertEquals("Blink-182", DashFormatter.formatMediaArtist("  Blink-182 \n\t "))
        assertEquals("Live", DashFormatter.formatMediaArtist("Live"))
        val longArtist = "Daft Punk, Pharrell Williams, Nile Rodgers"
        val formattedArtist = DashFormatter.formatMediaArtist(longArtist, maxLen = 22)
        assertTrue(formattedArtist.length <= 22)
        assertTrue(formattedArtist.endsWith("..."))
    }

    @Test
    fun formatWhatsappText_stripsBidiMarksFlattensNewlinesAndPreservesEmoji() {
        val dirty = "\u200E\uFEFFHey\r\n  team\t\u202Acheck\u2069  this\uFE0F  \uD83D\uDE80"
        assertEquals("Hey team check this \uD83D\uDE80", DashFormatter.formatWhatsappText(dirty))
        assertEquals("", DashFormatter.formatWhatsappText(null))
        assertEquals("", DashFormatter.formatWhatsappText("\u200B\u200E\n\t "))

        val emojiSpam = "\uD83D\uDE00".repeat(50)
        val truncated = DashFormatter.formatWhatsappText(emojiSpam, maxLen = 12)
        assertTrue(truncated.length <= 12)
        assertTrue(truncated.endsWith("..."))
        val prefix = truncated.removeSuffix("...")
        for (i in prefix.indices) {
            if (Character.isHighSurrogate(prefix[i])) {
                assertTrue(i + 1 < prefix.length && Character.isLowSurrogate(prefix[i + 1]))
            }
        }
    }

    @Test
    fun atherBleProtocol_serviceForType_mapsWhatsappToServiceCOnJvm() {
        assertEquals(
            "9f30e471-a96f-439e-acf6-04e1811917b3",
            AtherBleProtocol.serviceForType(4).toString()
        )
        assertEquals(
            "9f30e471-a96f-439e-acf6-04e1811917b3",
            AtherBleProtocol.serviceForTypeUuid(4)
        )
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(0))
        assertEquals(AtherBleProtocol.SERVICE_A, AtherBleProtocol.serviceForType(1))
        assertEquals(AtherBleProtocol.SERVICE_B, AtherBleProtocol.serviceForType(2))
        assertEquals(AtherBleProtocol.SERVICE_D, AtherBleProtocol.serviceForType(6))
        assertEquals(AtherBleProtocol.SERVICE_E, AtherBleProtocol.serviceForType(8))
    }

    @Test
    fun atherBleProtocol_whatsappJsonPayload_hasRequiredStructureEscapingAndMtuCeiling() {
        val json = AtherBleProtocol.buildWhatsappAlertJson(
            sender = "Mom \"Home\"",
            message = "Line1\nLine2 \\ backslash\t\"quoted\"",
            packageName = "com.whatsapp",
            timestampMs = 1733947540000L
        )
        assertTrue(json.startsWith("""{"t":4,"data":{"""))
        assertTrue(json.contains(""""title":"Mom \"Home\"""""))
        assertTrue(json.contains(""""sender":"Mom \"Home\"""""))
        assertTrue(json.contains(""""message":"Line1 Line2 \\ backslash \"quoted\"""""))
        assertTrue(json.contains(""""package":"com.whatsapp""""))
        assertTrue(json.contains(""""app":"WhatsApp""""))
        assertTrue(json.endsWith(""","currentTime":1733947540000}"""))
        assertTrue(json.toByteArray(Charsets.UTF_8).size <= AtherBleProtocol.MAX_BLE_PAYLOAD_BYTES)

        val emojiHeavy = AtherBleProtocol.buildWhatsappAlertJson(
            sender = "\uD83D\uDE00".repeat(20),
            message = "\uD83D\uDE80".repeat(100),
            packageName = "com.whatsapp.w4b",
            timestampMs = 1733947540000L
        )
        assertTrue(
            "Payload exceeded ${AtherBleProtocol.MAX_BLE_PAYLOAD_BYTES} bytes",
            emojiHeavy.toByteArray(Charsets.UTF_8).size <= AtherBleProtocol.MAX_BLE_PAYLOAD_BYTES
        )
    }

    @Test
    fun atherBleProtocol_wrapPayload_handlesWhatsappDataRawJsonAndBooleanWithoutStubs() {
        val data = AtherBleProtocol.buildWhatsappAlertData("Alex", "See you at 6", "com.whatsapp")
        val wrappedBytes = AtherBleProtocol.wrapPayload(4, data)
        val wrapped = wrappedBytes.toString(Charsets.UTF_8)
        assertTrue(wrapped.startsWith("""{"t":4,"data":{"""))
        assertTrue(wrapped.contains(""""sender":"Alex""""))
        assertTrue(wrapped.contains(""""message":"See you at 6""""))
        assertTrue(wrapped.contains(""""app":"WhatsApp""""))
        assertTrue(wrapped.contains(""""currentTime":"""))
        assertTrue(wrappedBytes.size <= AtherBleProtocol.MAX_BLE_PAYLOAD_BYTES)

        val fullJson = AtherBleProtocol.buildWhatsappAlertJson("Alex", "Ping", timestampMs = 1234567890123L)
        val noDoubleWrap = AtherBleProtocol.wrapPayload(4, fullJson).toString(Charsets.UTF_8)
        assertEquals(fullJson, noDoubleWrap)

        val boolPayload = AtherBleProtocol.wrapPayload(7, true).toString(Charsets.UTF_8)
        assertTrue(boolPayload.startsWith("""{"t":7,"data":true,"currentTime":"""))
    }

    @Test
    fun atherBleProtocol_tbtAndMediaJson_applyDashFormatterRules() {
        val tbt = AtherBleProtocol.buildTbtJson(
            maneuverIcon = 11,
            distanceMeters = 325,
            etaMinutes = 12,
            remainingMeters = 2349,
            roundaboutExit = 2
        )
        assertEquals("""{"i":11,"d":350,"eta_t":12,"eta_d":2300,"e":2}""", tbt)

        val media = AtherBleProtocol.buildMediaJson(
            title = "Midnight City - 2011 Remaster (feat. Guest)",
            artist = "M83   ",
            isPlaying = true,
            trackSec = 243f,
            elapsedSec = 10f
        )
        assertEquals(
            """{"t":"Midnight City","st":"M83","state":1,"trackTime":243.0,"elapsedTime":10.0}""",
            media
        )
    }

    @Test
    fun formatMediaTitle_stripsNestedParenthesesBracketsAndDanglingEmptyPairs() {
        assertEquals("Song", DashFormatter.formatMediaTitle("Song (feat. Artist (Remix))"))
        assertEquals("Song", DashFormatter.formatMediaTitle("Song (Live (at Wembley))"))
        assertEquals("Song", DashFormatter.formatMediaTitle("Song ((feat. A))"))
        assertEquals("Song", DashFormatter.formatMediaTitle("Song (feat. A (B (C)))"))
        assertEquals("Song", DashFormatter.formatMediaTitle("Song [feat. Artist [Remix]]"))
        assertEquals("Song", DashFormatter.formatMediaTitle("Song [[feat. A]]"))
        assertEquals("Song", DashFormatter.formatMediaTitle("Song (feat. Artist [Remix])"))
        assertEquals("Song", DashFormatter.formatMediaTitle("Song [Live (at Wembley)]"))
        assertEquals("Song", DashFormatter.formatMediaTitle("Song ()"))
        assertEquals("Song", DashFormatter.formatMediaTitle("Song []"))
        assertEquals("Song (Part 1)", DashFormatter.formatMediaTitle("Song (Part 1 (feat. X))"))
        assertEquals("Theme (Part I (Overture))", DashFormatter.formatMediaTitle("Theme (Part I (Overture))"))
        assertEquals("()", DashFormatter.formatMediaTitle("()"))
    }

    @Test
    fun formatters_collapseUnicodeLineAndParagraphSeparators() {
        assertEquals("Line1 Line2 Line3", DashFormatter.formatMediaTitle("Line1\u2028Line2\u2029Line3"))
        assertEquals("Artist Name", DashFormatter.formatMediaArtist("Artist\u2028Name\u2029"))
        assertEquals("Hi there !", DashFormatter.formatWhatsappText("Hi\u2028there\u2029!"))
    }

    @Test
    fun formatMediaTitle_handlesDeeplyNestedAndUnbalancedDelimitersInLinearTime() {
        val deepBalanced = "Song " + "(".repeat(200) + "feat. A" + ")".repeat(200)
        assertEquals("Song", DashFormatter.formatMediaTitle(deepBalanced))

        assertEquals("Song (feat. A", DashFormatter.formatMediaTitle("Song (feat. A"))
        assertEquals("Song )", DashFormatter.formatMediaTitle("Song )"))

        val unbalanced = "(".repeat(500) + "feat. " + "a ".repeat(500)
        val startNs = System.nanoTime()
        val result = DashFormatter.formatMediaTitle(unbalanced, maxLen = 28)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        assertTrue(result.length <= 28)
        assertTrue("Expected linear runtime, took ${elapsedMs}ms", elapsedMs < 500L)
    }

    @Test
    fun atherBleProtocol_wrapPayload_escapesInvalidBraceAndMalformedEnvelopeStringsAsJsonStrings() {
        val deepJson = "{\"a\":".repeat(200) + "1" + "}".repeat(200)
        val inputs = listOf(
            "{hello}",
            "{hello world}",
            "{not: valid, json}",
            """{"t":4,"data":"x","currentTime":123""",
            """{"t":4,"data":"x","currentTime":123} trailing""",
            """{"t":4,"data":1,"currentTime":1} garbage""",
            """{"t":4,"data":NaN,"currentTime":1}""",
            "\u00A0{\"a\":1}",
            """{"a":01}""",
            deepJson
        )
        for (raw in inputs) {
            val wrapped = AtherBleProtocol.wrapPayload(4, raw).toString(Charsets.UTF_8)
            val obj = parseJsonObjectStrict(wrapped)
            assertEquals(4L, obj["t"])
            assertTrue("Missing top-level currentTime for input=$raw", obj.containsKey("currentTime"))
            assertEquals("Expected plain string payload for input=$raw", raw, obj["data"])
        }
    }

    @Test
    @Suppress("UNCHECKED_CAST")
    fun atherBleProtocol_wrapPayload_doesNotMistakeNestedCurrentTimeForEnvelope() {
        val nested = """{"t":4,"data":{"currentTime":1}}"""
        val wrapped = AtherBleProtocol.wrapPayload(4, nested).toString(Charsets.UTF_8)
        val obj = parseJsonObjectStrict(wrapped)
        assertEquals(4L, obj["t"])
        assertTrue("Expected top-level currentTime in $wrapped", obj.containsKey("currentTime"))
        val outerData = obj["data"] as Map<String, Any?>
        assertEquals(4L, outerData["t"])
        val innerData = outerData["data"] as Map<String, Any?>
        assertEquals(1L, innerData["currentTime"])

        val validObjWrapped = AtherBleProtocol.wrapPayload(4, """{"k":1}""").toString(Charsets.UTF_8)
        val validObj = parseJsonObjectStrict(validObjWrapped)
        assertEquals(1L, (validObj["data"] as Map<String, Any?>)["k"])

        val escapedKeyEnvelope = """{"\u0074":4,"data":"x","currentTime":123}"""
        assertEquals(escapedKeyEnvelope, AtherBleProtocol.wrapPayload(4, escapedKeyEnvelope).toString(Charsets.UTF_8))
    }

    @Test
    fun atherBleProtocol_wrapPayload_sanitizesNonFiniteNumbersToValidRfc8259Json() {
        val nonFiniteSamples: List<Number> = listOf(
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY,
            Float.NaN,
            Float.POSITIVE_INFINITY,
            Float.NEGATIVE_INFINITY
        )
        for (sample in nonFiniteSamples) {
            val wrapped = AtherBleProtocol.wrapPayload(7, sample).toString(Charsets.UTF_8)
            assertFalse("Emitted NaN in $wrapped", wrapped.contains("NaN"))
            assertFalse("Emitted Infinity in $wrapped", wrapped.contains("Infinity"))
            val obj = parseJsonObjectStrict(wrapped)
            assertEquals(7L, obj["t"])
            assertTrue(obj.containsKey("currentTime"))
            assertTrue("Expected finite numeric data in $wrapped", obj["data"] is Number)
        }
    }

    @Test
    fun atherBleProtocol_buildMediaJson_sanitizesNonFiniteTrackAndElapsedSeconds() {
        val cases = listOf(
            Float.NaN to 12f,
            120f to Float.NaN,
            Float.POSITIVE_INFINITY to Float.NEGATIVE_INFINITY,
            Float.NEGATIVE_INFINITY to Float.POSITIVE_INFINITY
        )
        for ((trackSec, elapsedSec) in cases) {
            val json = AtherBleProtocol.buildMediaJson(
                title = "Song (feat. Artist (Remix))",
                artist = "Artist",
                isPlaying = true,
                trackSec = trackSec,
                elapsedSec = elapsedSec
            )
            assertFalse("Emitted NaN in $json", json.contains("NaN"))
            assertFalse("Emitted Infinity in $json", json.contains("Infinity"))
            val obj = parseJsonObjectStrict(json)
            assertEquals("Song", obj["t"])
            assertEquals("Artist", obj["st"])
            assertEquals(1L, obj["state"])
            assertTrue(obj["trackTime"] is Number)
            assertTrue(obj["elapsedTime"] is Number)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseJsonObjectStrict(json: String): Map<String, Any?> {
        var pos = 0
        fun skipWs() {
            while (pos < json.length && (json[pos] == ' ' || json[pos] == '\t' || json[pos] == '\n' || json[pos] == '\r')) {
                pos++
            }
        }
        lateinit var parseValue: () -> Any?
        fun parseString(): String {
            assertEquals('"', json[pos++])
            val sb = StringBuilder()
            while (pos < json.length) {
                val c = json[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c.code < 0x20 -> throw AssertionError("Unescaped control char 0x${c.code.toString(16)} in $json")
                    c == '\\' -> {
                        assertTrue("Unterminated escape in $json", pos < json.length)
                        when (val esc = json[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                assertTrue("Invalid \\u escape in $json", pos + 4 <= json.length)
                                sb.append(json.substring(pos, pos + 4).toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw AssertionError("Invalid escape \\$esc in $json")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw AssertionError("Unterminated string in $json")
        }
        fun parseNumber(): Number {
            val start = pos
            if (json[pos] == '-') pos++
            assertTrue("Invalid number at $start in $json", pos < json.length && json[pos] in '0'..'9')
            if (json[pos] == '0') pos++ else while (pos < json.length && json[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < json.length && json[pos] == '.') {
                isFloat = true
                pos++
                assertTrue("Invalid fraction at $start in $json", pos < json.length && json[pos] in '0'..'9')
                while (pos < json.length && json[pos] in '0'..'9') pos++
            }
            if (pos < json.length && (json[pos] == 'e' || json[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < json.length && (json[pos] == '+' || json[pos] == '-')) pos++
                assertTrue("Invalid exponent at $start in $json", pos < json.length && json[pos] in '0'..'9')
                while (pos < json.length && json[pos] in '0'..'9') pos++
            }
            val token = json.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }
        fun parseObject(): Map<String, Any?> {
            assertEquals('{', json[pos++])
            skipWs()
            val map = linkedMapOf<String, Any?>()
            if (pos < json.length && json[pos] == '}') { pos++; return map }
            while (true) {
                skipWs()
                assertTrue("Expected key at $pos in $json", pos < json.length && json[pos] == '"')
                val key = parseString()
                skipWs()
                assertTrue("Expected ':' at $pos in $json", pos < json.length && json[pos] == ':')
                pos++
                map[key] = parseValue()
                skipWs()
                assertTrue("Unterminated object in $json", pos < json.length)
                when (json[pos++]) {
                    ',' -> continue
                    '}' -> return map
                    else -> throw AssertionError("Expected ',' or '}' at ${pos - 1} in $json")
                }
            }
        }
        fun parseArray(): List<Any?> {
            assertEquals('[', json[pos++])
            skipWs()
            val list = mutableListOf<Any?>()
            if (pos < json.length && json[pos] == ']') { pos++; return list }
            while (true) {
                list.add(parseValue())
                skipWs()
                assertTrue("Unterminated array in $json", pos < json.length)
                when (json[pos++]) {
                    ',' -> continue
                    ']' -> return list
                    else -> throw AssertionError("Expected ',' or ']' at ${pos - 1} in $json")
                }
            }
        }
        parseValue = {
            skipWs()
            assertTrue("Unexpected EOF at $pos in $json", pos < json.length)
            when (val c = json[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> { assertTrue(json.startsWith("true", pos)); pos += 4; true }
                'f' -> { assertTrue(json.startsWith("false", pos)); pos += 5; false }
                'n' -> { assertTrue(json.startsWith("null", pos)); pos += 4; null }
                '-', in '0'..'9' -> parseNumber()
                else -> throw AssertionError("Unexpected char '$c' at $pos in $json")
            }
        }
        val parsed = parseValue()
        skipWs()
        assertEquals("Trailing content in $json", json.length, pos)
        return parsed as Map<String, Any?>
    }
}
