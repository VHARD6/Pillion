package com.custom.athercompanion

/**
 * Pure-Kotlin formatting helpers for the Ather Rizta S backlit LCD dash.
 * Zero android.* or org.json.* dependencies so all logic runs natively on the JVM.
 */
object DashFormatter {

    private val INVISIBLE_FORMAT_CHARS = Regex(
        """[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFE0E\uFE0F\uFEFF]"""
    )

    private val CONTROL_AND_WHITESPACE = Regex(
        """[\u0000-\u001F\u007F-\u009F\u00A0\u2000-\u200A\u2028\u2029\u202F\u205F\u3000\s]+"""
    )

    private val NOISE_INNER = Regex(
        """^(?:(?:feat|ft)(?:\.|\b).*|(?:featuring|with)\b.*|(?:\d{4}\s+)?(?:digital\s+)?remaster(?:ed)?(?:\s+.*)?|super\s+deluxe(?:\s+.*)?|deluxe(?:\s+.*)?|(?:single\s+version|radio\s+edit|album\s+version|bonus\s+track)(?:\s+.*)?|live(?:\s+.*)?)$""",
        RegexOption.IGNORE_CASE
    )

    private val DASH_SUFFIX_NOISE = Regex(
        """\s+[-–—]\s+(?:(?:feat|ft)(?:\.|\b).*|featuring\b.*|(?:\d{4}\s+)?(?:digital\s+)?remaster(?:ed)?(?:\s+.*)?|(?:single\s+version|radio\s+edit|album\s+version|bonus\s+track)(?:\s+.*)?|super\s+deluxe(?:\s+.*)?|deluxe(?:\s+.*)?|live(?:\s+.*)?)\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val TRAILING_SEPARATORS = Regex("""[\s\-–—,:;]+$""")
    private val MULTIPLE_SPACES = Regex(""" {2,}""")
    private val SPACE_AFTER_OPEN = Regex("""([(\[]) +""")
    private val SPACE_BEFORE_CLOSE = Regex(""" +([)\]])""")

    /**
     * Rounds Turn-by-Turn distance in meters using Ather dash step-rounding thresholds
     * to prevent LCD flicker:
     * - `< 10m` -> `0m` (negatives clamped to `0`)
     * - `10..19m` -> `10m`
     * - `20..300m` -> nearest `10m`
     * - `301..1000m` -> nearest `50m`
     * - `> 1000m` -> nearest `100m` (using Long math to prevent Int overflow)
     */
    fun roundAtherDistance(meters: Int): Int {
        if (meters < 10) return 0
        if (meters < 20) return 10
        if (meters <= 300) return ((meters + 5) / 10) * 10
        if (meters <= 1000) return ((meters + 25) / 50) * 50
        return (((meters.toLong() + 50L) / 100L) * 100L).toInt()
    }

    /**
     * Cleans Spotify/media track titles by stripping invisible/control characters,
     * collapsing whitespace, removing common Spotify noise suffixes/parentheticals
     * while preserving legitimate hyphens, and truncating cleanly with "...".
     */
    fun formatMediaTitle(raw: String?, maxLen: Int = 28): String {
        val normalized = normalizeWhitespace(raw)
        if (normalized.isEmpty()) return ""

        var cleaned = normalized
        for (pass in 0 until 8) {
            val next = stripBalancedNoise(cleaned)
                .replace(DASH_SUFFIX_NOISE, "")
                .replace(TRAILING_SEPARATORS, "")
                .trim()
            if (next == cleaned) break
            cleaned = next
        }

        val effective = cleaned.ifEmpty { normalized }
        return truncateEllipsis(effective, maxLen)
    }

    /**
     * Cleans Spotify/media artist strings by normalizing whitespace/control characters,
     * trimming dangling trailing separators, and truncating cleanly with "...".
     */
    fun formatMediaArtist(raw: String?, maxLen: Int = 22): String {
        val normalized = normalizeWhitespace(raw)
        if (normalized.isEmpty()) return ""

        val cleaned = normalized.replace(TRAILING_SEPARATORS, "").trim()
        val effective = cleaned.ifEmpty { normalized }
        return truncateEllipsis(effective, maxLen)
    }

    /**
     * Sanitizes WhatsApp sender/message text for the Rizta S dash & BLE MTU:
     * strips bidi/variation marks, flattens newlines/controls to single spaces,
     * preserves printable emojis, and performs surrogate-safe "..." truncation.
     */
    fun formatWhatsappText(raw: String?, maxLen: Int = 80): String {
        val normalized = normalizeWhitespace(raw)
        if (normalized.isEmpty()) return ""
        return truncateEllipsis(normalized, maxLen)
    }

    private fun normalizeWhitespace(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val withoutInvisible = raw.replace(INVISIBLE_FORMAT_CHARS, "")
        return withoutInvisible.replace(CONTROL_AND_WHITESPACE, " ").trim()
    }

    private fun stripBalancedNoise(text: String): String {
        val n = text.length
        val openIndices = IntArray(n)
        val openChars = CharArray(n)
        var sp = 0
        var parenCount = 0
        var bracketCount = 0

        val removeStarts = ArrayList<Int>(4)
        val removeEnds = ArrayList<Int>(4)

        for (i in 0 until n) {
            when (val ch = text[i]) {
                '(' -> {
                    openIndices[sp] = i
                    openChars[sp] = '('
                    sp++
                    parenCount++
                }
                '[' -> {
                    openIndices[sp] = i
                    openChars[sp] = '['
                    sp++
                    bracketCount++
                }
                ')', ']' -> {
                    val expectedOpen = if (ch == ')') '(' else '['
                    val hasMatchingOpen = if (ch == ')') parenCount > 0 else bracketCount > 0
                    if (!hasMatchingOpen) continue

                    while (sp > 0) {
                        sp--
                        val openChar = openChars[sp]
                        val openIdx = openIndices[sp]
                        if (openChar == '(') parenCount-- else bracketCount--
                        if (openChar == expectedOpen) {
                            var firstInnerIdx = removeStarts.size
                            while (firstInnerIdx > 0 && removeStarts[firstInnerIdx - 1] > openIdx) {
                                firstInnerIdx--
                            }

                            var emptyAfterRemovals = true
                            var pos = openIdx + 1
                            for (k in firstInnerIdx until removeStarts.size) {
                                for (p in pos until removeStarts[k]) {
                                    if (!text[p].isWhitespace()) {
                                        emptyAfterRemovals = false
                                        break
                                    }
                                }
                                if (!emptyAfterRemovals) break
                                pos = removeEnds[k]
                            }
                            if (emptyAfterRemovals) {
                                for (p in pos until i) {
                                    if (!text[p].isWhitespace()) {
                                        emptyAfterRemovals = false
                                        break
                                    }
                                }
                            }

                            val shouldStrip = emptyAfterRemovals ||
                                NOISE_INNER.matches(text.substring(openIdx + 1, i).trim())

                            if (shouldStrip) {
                                while (removeStarts.size > firstInnerIdx) {
                                    removeStarts.removeAt(removeStarts.lastIndex)
                                    removeEnds.removeAt(removeEnds.lastIndex)
                                }
                                removeStarts.add(openIdx)
                                removeEnds.add(i + 1)
                            }
                            break
                        }
                    }
                }
            }
        }

        if (removeStarts.isEmpty()) return text

        val sb = StringBuilder(n)
        var cursor = 0
        for (k in removeStarts.indices) {
            val start = removeStarts[k]
            val end = removeEnds[k]
            if (start > cursor) {
                sb.append(text, cursor, start)
            }
            cursor = end
        }
        if (cursor < n) {
            sb.append(text, cursor, n)
        }

        return sb.toString()
            .replace(MULTIPLE_SPACES, " ")
            .replace(SPACE_AFTER_OPEN, "$1")
            .replace(SPACE_BEFORE_CLOSE, "$1")
            .trim()
    }

    private fun truncateEllipsis(text: String, maxLen: Int): String {
        if (maxLen <= 0) return ""
        if (text.length <= maxLen) return text
        if (maxLen <= 3) {
            var end = maxLen
            if (end > 0 && Character.isHighSurrogate(text[end - 1])) {
                end--
            }
            return text.substring(0, end)
        }
        var cut = maxLen - 3
        if (cut > 0 && Character.isHighSurrogate(text[cut - 1])) {
            cut--
        }
        val rawPrefix = text.substring(0, cut)
        val trimmed = rawPrefix.trimEnd(' ', ',', '-', '–', '—', ';', ':')
        val prefix = if (trimmed.isNotEmpty()) trimmed else rawPrefix
        return "$prefix..."
    }

    /**
     * Formats roundabout exits and upcoming street hints strictly for the 11-char
     * Rizta DeepView t=2 Music banner (A-Z, 0-9, space, '-' as decimal point).
     * Returns null when no nav banner override is needed so music track titles resume.
     */
    fun formatNavMusicBanner(
        icon: Int,
        exit: Int,
        distanceMeters: Int,
        instruction: String
    ): String? {
        val distCompact = formatSegmentDistance(distanceMeters)

        if (exit > 0 || icon in 12..14) {
            val exitTag = if (exit > 0) "EXIT $exit" else "RNDABOUT"
            return "$exitTag $distCompact".trim().take(11).trim().ifEmpty { null }
        }

        if (distanceMeters in 1..300) {
            val road = extractRoadName(instruction)
            val cleanRoad = cleanSegmentAlphanumeric(road)
            if (cleanRoad.isNotEmpty()) {
                val combined = "$distCompact $cleanRoad".trim()
                return combined.take(11).trim().ifEmpty { null }
            }
        }

        return null
    }

    private fun formatSegmentDistance(meters: Int): String {
        if (meters <= 0) return ""
        return if (meters >= 1000) {
            val tenths = (meters + 50) / 100
            val whole = tenths / 10
            val dec = tenths % 10
            if (dec == 0) "${whole}KM" else "${whole}-${dec}KM"
        } else {
            "${meters}M"
        }
    }

    private fun extractRoadName(instruction: String): String {
        val trimmed = instruction.trim()
        if (trimmed.isEmpty()) return ""
        val markers = listOf(" onto ", " on ", " toward ", " towards ")
        val lower = trimmed.lowercase(java.util.Locale.US)
        for (m in markers) {
            val idx = lower.indexOf(m)
            if (idx >= 0) {
                return trimmed.substring(idx + m.length).trim()
            }
        }
        return ""
    }

    private fun cleanSegmentAlphanumeric(input: String): String {
        return input
            .replace('.', '-')
            .uppercase(java.util.Locale.US)
            .replace(Regex("[^A-Z0-9\\- ]"), " ")
            .replace(MULTIPLE_SPACES, " ")
            .trim()
    }
}
