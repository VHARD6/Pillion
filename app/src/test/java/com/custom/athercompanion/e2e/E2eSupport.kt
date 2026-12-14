package com.custom.athercompanion.e2e

import com.custom.athercompanion.LatLon
import org.w3c.dom.Document
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.cos

internal object E2eSupport {

    fun resolveProjectRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "app/build.gradle.kts").isFile) {
                return dir
            }
            dir = dir.parentFile
        }
        val fallback = File(".").absoluteFile
        if (File(fallback, "app/build.gradle.kts").isFile) return fallback
        val parent = fallback.parentFile
        if (parent != null && File(parent, "app/build.gradle.kts").isFile) return parent
        throw IllegalStateException("Could not locate ather-companion project root from user.dir=${System.getProperty("user.dir")}")
    }

    fun projectFile(relativePath: String): File = File(resolveProjectRoot(), relativePath)

    fun parseXml(relativePath: String): Document {
        val file = projectFile(relativePath)
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }
        return factory.newDocumentBuilder().parse(file)
    }

    fun offsetLatLon(origin: LatLon, northMeters: Double, eastMeters: Double): LatLon {
        val dLat = northMeters / 111_320.0
        val cosLat = cos(Math.toRadians(origin.lat)).coerceAtLeast(0.01)
        val dLon = eastMeters / (111_320.0 * cosLat)
        return LatLon(origin.lat + dLat, origin.lon + dLon)
    }

    @Suppress("UNCHECKED_CAST")
    fun parseJsonObject(json: String): Map<String, Any?> {
        val parsed = parseJsonStrict(json)
        require(parsed is Map<*, *>) { "Expected JSON object, got ${parsed?.javaClass?.simpleName}: $json" }
        return parsed as Map<String, Any?>
    }

    @Suppress("UNCHECKED_CAST")
    fun parseJsonArray(json: String): List<Any?> {
        val parsed = parseJsonStrict(json)
        require(parsed is List<*>) { "Expected JSON array, got ${parsed?.javaClass?.simpleName}: $json" }
        return parsed as List<Any?>
    }

    fun parseJsonStrict(input: String): Any? {
        val parser = StrictJsonParser(input)
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) {
            throw IllegalArgumentException("Unexpected trailing JSON content at index ${parser.pos}: '${input.substring(parser.pos)}'")
        }
        return value
    }

    private class StrictJsonParser(private val s: String) {
        var pos: Int = 0
            private set

        fun isAtEnd(): Boolean = pos >= s.length

        fun skipWhitespace() {
            while (pos < s.length && (s[pos] == ' ' || s[pos] == '\t' || s[pos] == '\n' || s[pos] == '\r')) {
                pos++
            }
        }

        fun parseValue(): Any? {
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of JSON at $pos")
            return when (val c = s[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                '-', in '0'..'9' -> parseNumber()
                else -> throw IllegalArgumentException("Unexpected JSON char '$c' at $pos")
            }
        }

        private fun parseLiteral(expected: String, result: Any?): Any? {
            if (!s.startsWith(expected, pos)) {
                throw IllegalArgumentException("Expected '$expected' at $pos")
            }
            pos += expected.length
            return result
        }

        private fun parseObject(): Map<String, Any?> {
            pos++ // '{'
            skipWhitespace()
            val map = linkedMapOf<String, Any?>()
            if (!isAtEnd() && s[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                if (isAtEnd() || s[pos] != '"') throw IllegalArgumentException("Expected JSON key at $pos")
                val key = parseString()
                skipWhitespace()
                if (isAtEnd() || s[pos] != ':') throw IllegalArgumentException("Expected ':' at $pos")
                pos++
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated JSON object")
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            pos++ // '['
            skipWhitespace()
            val list = mutableListOf<Any?>()
            if (!isAtEnd() && s[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(parseValue())
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated JSON array")
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun parseString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < s.length) {
                val c = s[pos++]
                when {
                    c == '"' -> return sb.toString()
                    c.code < 0x20 -> throw IllegalArgumentException("Unescaped control character 0x${c.code.toString(16)} in JSON string")
                    c == '\\' -> {
                        if (pos >= s.length) throw IllegalArgumentException("Unterminated escape in JSON string")
                        when (val esc = s[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) throw IllegalArgumentException("Invalid \\u escape at $pos")
                                val hex = s.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid JSON escape '\\$esc'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (s[pos] == '-') pos++
            if (pos >= s.length || s[pos] !in '0'..'9') throw IllegalArgumentException("Invalid JSON number at $start")
            if (s[pos] == '0') {
                pos++
            } else {
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            var isFloat = false
            if (pos < s.length && s[pos] == '.') {
                isFloat = true
                pos++
                if (pos >= s.length || s[pos] !in '0'..'9') throw IllegalArgumentException("Invalid JSON fraction at $start")
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                if (pos >= s.length || s[pos] !in '0'..'9') throw IllegalArgumentException("Invalid JSON exponent at $start")
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            val token = s.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }
    }
}
