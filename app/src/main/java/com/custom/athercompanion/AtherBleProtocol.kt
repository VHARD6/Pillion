package com.custom.athercompanion

import android.os.Build
import android.os.ParcelUuid
import android.util.Base64
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object AtherBleProtocol {
    const val ADV_SERVICE_DATA_UUID_STR = "0000ffa0-0000-1000-8000-00805f9b34fb"

    // Defer ParcelUuid instantiation so JVM unit tests never trigger Stub! during <clinit>
    val ADV_SERVICE_DATA_UUID: ParcelUuid by lazy {
        ParcelUuid(UUID.fromString(ADV_SERVICE_DATA_UUID_STR))
    }

    // 5 GATT Services (added sequentially in this exact order)
    const val SERVICE_A_UUID_STR = "69e318bc-1dd0-49b5-92cb-8540817f47a2" // t = 0, 1, 5, 7, 9
    const val SERVICE_B_UUID_STR = "69e318de-1dd0-49b5-92cb-8540817f47a2" // t = 2, 3
    const val SERVICE_C_UUID_STR = "9f30e471-a96f-439e-acf6-04e1811917b3" // t = 4 (WhatsApp)
    const val SERVICE_D_UUID_STR = "bd617e62-44ca-11ef-9454-0242ac120002" // t = 6 (TBT)
    const val SERVICE_E_UUID_STR = "bd617e63-44ca-11ef-9454-0242ac120002" // t = 8 (Voice/HMI)

    val SERVICE_A: UUID = UUID.fromString(SERVICE_A_UUID_STR)
    val SERVICE_B: UUID = UUID.fromString(SERVICE_B_UUID_STR)
    val SERVICE_C: UUID = UUID.fromString(SERVICE_C_UUID_STR)
    val SERVICE_D: UUID = UUID.fromString(SERVICE_D_UUID_STR)
    val SERVICE_E: UUID = UUID.fromString(SERVICE_E_UUID_STR)

    val SERVICES_ORDERED = listOf(SERVICE_A, SERVICE_B, SERVICE_C, SERVICE_D, SERVICE_E)

    val CHAR_TX: UUID = UUID.fromString("69e318be-1dd0-49b5-92cb-8540817f47a2")
    val CHAR_RX: UUID = UUID.fromString("69e318be-1d0d-49b5-92cb-8540817f47a2")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val MAX_BLE_PAYLOAD_BYTES = 450

    private const val AES_KEY = "Ather#4532121212"
    private const val AES_IV = "Ather@8765232323"

    // RX 1-byte commands from scooter handlebar joystick
    const val RX_READY = 0
    const val RX_MEDIA_PREV = 1
    const val RX_MEDIA_TOGGLE = 2
    const val RX_MEDIA_NEXT = 3
    const val RX_VOL_UP = 4
    const val RX_VOL_DOWN = 5
    const val RX_CALL_ANSWER = 6
    const val RX_CALL_DECLINE = 7
    const val RX_CALL_DECLINE_SMS = 8

    fun serviceForTypeUuid(t: Int): String = when (t) {
        0, 1, 5, 7, 9 -> SERVICE_A_UUID_STR
        2, 3 -> SERVICE_B_UUID_STR
        4 -> SERVICE_C_UUID_STR
        6 -> SERVICE_D_UUID_STR
        8 -> SERVICE_E_UUID_STR
        else -> SERVICE_A_UUID_STR
    }

    fun serviceForType(t: Int): UUID = when (t) {
        0, 1, 5, 7, 9 -> SERVICE_A
        2, 3 -> SERVICE_B
        4 -> SERVICE_C
        6 -> SERVICE_D
        8 -> SERVICE_E
        else -> SERVICE_A
    }

    /**
     * Reconnect advertising token: AES-128-CBC(key), Base64, substring(4, 15).
     */
    fun encryptReconnectKey(rawKey: String): String {
        val cipher = Cipher.getInstance("AES/CBC/PKCS7PADDING")
        val keySpec = SecretKeySpec(AES_KEY.toByteArray(Charsets.UTF_8), "AES")
        val ivSpec = IvParameterSpec(AES_IV.toByteArray(Charsets.UTF_8))
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)
        val encoded = Base64.encodeToString(cipher.doFinal(rawKey.toByteArray(Charsets.UTF_8)), Base64.DEFAULT)
        return encoded.substring(4, minOf(15, encoded.length))
    }

    fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch < ' ') {
                        sb.append("\\u")
                        sb.append(String.format(Locale.US, "%04x", ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        return sb.toString()
    }

    private const val MAX_JSON_DEPTH = 64

    private enum class JsonValueKind {
        OBJECT, ARRAY, STRING, NUMBER, BOOLEAN, NULL
    }

    private fun isRfc8259Whitespace(c: Char): Boolean =
        c == ' ' || c == '\t' || c == '\n' || c == '\r'

    private fun trimRfc8259Whitespace(s: String): String {
        var start = 0
        var end = s.length
        while (start < end && isRfc8259Whitespace(s[start])) start++
        while (end > start && isRfc8259Whitespace(s[end - 1])) end--
        return if (start == 0 && end == s.length) s else s.substring(start, end)
    }

    private fun formatJsonNumber(value: Number): String = when (value) {
        is Byte, is Short, is Int, is Long -> value.toString()
        is Float -> if (value.isFinite()) value.toString() else "0.0"
        is Double -> if (value.isFinite()) value.toString() else "0.0"
        else -> {
            val s = value.toString()
            val parser = Rfc8259Parser(s)
            if (parser.parseNumber() && parser.isAtEnd()) s else "0.0"
        }
    }

    private fun inspectTopLevelJsonObject(input: String): Map<String, JsonValueKind>? {
        val parser = Rfc8259Parser(input)
        parser.skipWhitespace()
        if (parser.isAtEnd() || input[parser.pos] != '{') return null
        val topLevel = parser.parseObject(depth = 1, collectTopLevel = true) ?: return null
        parser.skipWhitespace()
        return if (parser.isAtEnd()) topLevel else null
    }

    private class Rfc8259Parser(private val s: String) {
        var pos: Int = 0
            private set

        fun isAtEnd(): Boolean = pos >= s.length

        fun skipWhitespace() {
            while (pos < s.length && isRfc8259Whitespace(s[pos])) {
                pos++
            }
        }

        fun parseObject(depth: Int, collectTopLevel: Boolean): Map<String, JsonValueKind>? {
            if (depth > MAX_JSON_DEPTH) return null
            if (pos >= s.length || s[pos] != '{') return null
            pos++ // '{'
            skipWhitespace()
            val keys: MutableMap<String, JsonValueKind>? = if (collectTopLevel) HashMap(8) else null
            if (pos < s.length && s[pos] == '}') {
                pos++
                return keys ?: EMPTY_MAP
            }
            while (true) {
                skipWhitespace()
                if (pos >= s.length || s[pos] != '"') return null
                val key = parseString(capture = collectTopLevel) ?: return null
                skipWhitespace()
                if (pos >= s.length || s[pos] != ':') return null
                pos++ // ':'
                val kind = parseValue(depth) ?: return null
                keys?.set(key, kind)
                skipWhitespace()
                if (pos >= s.length) return null
                when (s[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return keys ?: EMPTY_MAP
                    }
                    else -> return null
                }
            }
        }

        private fun parseArray(depth: Int): Boolean {
            if (depth > MAX_JSON_DEPTH) return false
            if (pos >= s.length || s[pos] != '[') return false
            pos++ // '['
            skipWhitespace()
            if (pos < s.length && s[pos] == ']') {
                pos++
                return true
            }
            while (true) {
                if (parseValue(depth) == null) return false
                skipWhitespace()
                if (pos >= s.length) return false
                when (s[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return true
                    }
                    else -> return false
                }
            }
        }

        private fun parseValue(depth: Int): JsonValueKind? {
            skipWhitespace()
            if (pos >= s.length) return null
            return when (s[pos]) {
                '{' -> if (parseObject(depth + 1, collectTopLevel = false) != null) JsonValueKind.OBJECT else null
                '[' -> if (parseArray(depth + 1)) JsonValueKind.ARRAY else null
                '"' -> if (parseString(capture = false) != null) JsonValueKind.STRING else null
                't' -> if (consumeLiteral("true")) JsonValueKind.BOOLEAN else null
                'f' -> if (consumeLiteral("false")) JsonValueKind.BOOLEAN else null
                'n' -> if (consumeLiteral("null")) JsonValueKind.NULL else null
                '-', in '0'..'9' -> if (parseNumber()) JsonValueKind.NUMBER else null
                else -> null
            }
        }

        private fun consumeLiteral(lit: String): Boolean {
            if (!s.startsWith(lit, pos)) return false
            pos += lit.length
            return true
        }

        private fun parseString(capture: Boolean): String? {
            if (pos >= s.length || s[pos] != '"') return null
            pos++ // '"'
            val sb = if (capture) StringBuilder() else null
            while (pos < s.length) {
                val c = s[pos++]
                when {
                    c == '"' -> return sb?.toString() ?: ""
                    c.code < 0x20 -> return null
                    c == '\\' -> {
                        if (pos >= s.length) return null
                        when (val esc = s[pos++]) {
                            '"' -> sb?.append('"')
                            '\\' -> sb?.append('\\')
                            '/' -> sb?.append('/')
                            'b' -> sb?.append('\b')
                            'f' -> sb?.append('\u000C')
                            'n' -> sb?.append('\n')
                            'r' -> sb?.append('\r')
                            't' -> sb?.append('\t')
                            'u' -> {
                                if (pos + 4 > s.length) return null
                                var code = 0
                                for (i in 0 until 4) {
                                    val h = s[pos + i]
                                    val digit = when (h) {
                                        in '0'..'9' -> h.code - '0'.code
                                        in 'a'..'f' -> h.code - 'a'.code + 10
                                        in 'A'..'F' -> h.code - 'A'.code + 10
                                        else -> return null
                                    }
                                    code = (code shl 4) or digit
                                }
                                sb?.append(code.toChar())
                                pos += 4
                            }
                            else -> return null
                        }
                    }
                    else -> sb?.append(c)
                }
            }
            return null
        }

        fun parseNumber(): Boolean {
            if (pos >= s.length) return false
            if (s[pos] == '-') pos++
            if (pos >= s.length) return false
            if (s[pos] == '0') {
                pos++
            } else if (s[pos] in '1'..'9') {
                while (pos < s.length && s[pos] in '0'..'9') pos++
            } else {
                return false
            }
            if (pos < s.length && s[pos] == '.') {
                pos++
                if (pos >= s.length || s[pos] !in '0'..'9') return false
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                if (pos >= s.length || s[pos] !in '0'..'9') return false
                while (pos < s.length && s[pos] in '0'..'9') pos++
            }
            return true
        }

        companion object {
            private val EMPTY_MAP = emptyMap<String, JsonValueKind>()
        }
    }

    fun wrapPayload(t: Int, data: Any): ByteArray {
        if (data is String) {
            val topLevel = inspectTopLevelJsonObject(data)
            if (topLevel != null) {
                val trimmed = trimRfc8259Whitespace(data)
                val isPreSerializedEnvelope =
                    topLevel["t"] == JsonValueKind.NUMBER &&
                    "data" in topLevel &&
                    topLevel["currentTime"] == JsonValueKind.NUMBER
                if (isPreSerializedEnvelope) {
                    return trimmed.toByteArray(Charsets.UTF_8)
                }
                return """{"t":$t,"data":$trimmed,"currentTime":${System.currentTimeMillis()}}"""
                    .toByteArray(Charsets.UTF_8)
            }
            return """{"t":$t,"data":"${escapeJson(data)}","currentTime":${System.currentTimeMillis()}}"""
                .toByteArray(Charsets.UTF_8)
        }
        if (data is Boolean) {
            return """{"t":$t,"data":$data,"currentTime":${System.currentTimeMillis()}}"""
                .toByteArray(Charsets.UTF_8)
        }
        if (data is Number) {
            return """{"t":$t,"data":${formatJsonNumber(data)},"currentTime":${System.currentTimeMillis()}}"""
                .toByteArray(Charsets.UTF_8)
        }
        val json = JSONObject().apply {
            put("t", t)
            put("data", data)
            put("currentTime", System.currentTimeMillis())
        }
        return json.toString().toByteArray(Charsets.UTF_8)
    }

    fun buildHandshakeData(btName: String, hasSmsPermission: Boolean): JSONObject {
        return JSONObject().apply {
            put("btName", btName)
            put("modelName", "${Build.MANUFACTURER}(${Build.MODEL},${Build.DEVICE})")
            put("os", Build.VERSION.SDK_INT)
            put("libVersion", 0)
            put("smsPermission", if (hasSmsPermission) 1 else 0)
        }
    }

    fun buildMediaJson(
        title: String,
        artist: String,
        isPlaying: Boolean,
        trackSec: Float = 0f,
        elapsedSec: Float = 0f
    ): String {
        val cleanTitle = DashFormatter.formatMediaTitle(title)
        val cleanArtist = DashFormatter.formatMediaArtist(artist)
        val state = if (isPlaying) 1 else 0
        val safeTrackSec = if (trackSec.isFinite()) trackSec else 0f
        val safeElapsedSec = if (elapsedSec.isFinite()) elapsedSec else 0f
        return """{"t":"${escapeJson(cleanTitle)}","st":"${escapeJson(cleanArtist)}","state":$state,"trackTime":$safeTrackSec,"elapsedTime":$safeElapsedSec}"""
    }

    fun buildMediaData(
        title: String,
        artist: String,
        isPlaying: Boolean,
        trackSec: Float = 0f,
        elapsedSec: Float = 0f
    ): JSONObject {
        val cleanTitle = DashFormatter.formatMediaTitle(title)
        val cleanArtist = DashFormatter.formatMediaArtist(artist)
        val safeTrackSec = if (trackSec.isFinite()) trackSec else 0f
        val safeElapsedSec = if (elapsedSec.isFinite()) elapsedSec else 0f
        return JSONObject().apply {
            put("t", cleanTitle)
            put("st", cleanArtist)
            put("state", if (isPlaying) 1 else 0)
            put("trackTime", safeTrackSec)
            put("elapsedTime", safeElapsedSec)
        }
    }

    fun buildCallData(
        callerName: String,
        state: Int, // 0=idle, 1=ringing, 2=active
        isWhatsapp: Boolean = false,
        isVideoCall: Boolean = false
    ): JSONObject {
        return JSONObject().apply {
            put("callerName", callerName)
            put("state", state)
            put("isWhatsapp", isWhatsapp)
            put("isVideoCall", isVideoCall)
        }
    }

    fun buildTbtJson(
        maneuverIcon: Int,
        distanceMeters: Int,
        etaMinutes: Int,
        remainingMeters: Int,
        roundaboutExit: Int = 0
    ): String {
        val roundedDist = DashFormatter.roundAtherDistance(distanceMeters)
        val roundedRem = DashFormatter.roundAtherDistance(remainingMeters)
        return """{"i":$maneuverIcon,"d":$roundedDist,"eta_t":$etaMinutes,"eta_d":$roundedRem,"e":$roundaboutExit}"""
    }

    fun buildTbtData(
        maneuverIcon: Int,
        distanceMeters: Int,
        etaMinutes: Int,
        remainingMeters: Int,
        roundaboutExit: Int = 0
    ): JSONObject {
        val roundedDist = DashFormatter.roundAtherDistance(distanceMeters)
        val roundedRem = DashFormatter.roundAtherDistance(remainingMeters)
        return JSONObject().apply {
            put("i", maneuverIcon)
            put("d", roundedDist)
            put("eta_t", etaMinutes)
            put("eta_d", roundedRem)
            put("e", roundaboutExit)
        }
    }

    fun buildWhatsappDataJson(
        sender: String,
        message: String,
        packageName: String = "com.whatsapp",
        timestampDigits: Int = 13
    ): String {
        val cleanPkg = DashFormatter.formatWhatsappText(packageName, 40).ifBlank { "com.whatsapp" }
        var senderBudget = 28
        var msgBudget = 80
        val envelopeFixedOverhead = """{"t":4,"data":,"currentTime":}""".toByteArray(Charsets.UTF_8).size +
            timestampDigits.coerceAtLeast(13)

        fun render(sBudget: Int, mBudget: Int): String {
            val cleanSender = DashFormatter.formatWhatsappText(sender, sBudget).ifBlank { "WhatsApp" }
            val cleanMsg = DashFormatter.formatWhatsappText(message, mBudget)
            val escapedSender = escapeJson(cleanSender)
            val escapedMsg = escapeJson(cleanMsg)
            val escapedPkg = escapeJson(cleanPkg)
            return """{"title":"$escapedSender","message":"$escapedMsg","sender":"$escapedSender","package":"$escapedPkg","app":"WhatsApp"}"""
        }

        var dataJson = render(senderBudget, msgBudget)
        while (dataJson.toByteArray(Charsets.UTF_8).size + envelopeFixedOverhead > MAX_BLE_PAYLOAD_BYTES && msgBudget > 0) {
            msgBudget = (msgBudget - 4).coerceAtLeast(0)
            dataJson = render(senderBudget, msgBudget)
        }
        while (dataJson.toByteArray(Charsets.UTF_8).size + envelopeFixedOverhead > MAX_BLE_PAYLOAD_BYTES && senderBudget > 4) {
            senderBudget = (senderBudget - 4).coerceAtLeast(4)
            dataJson = render(senderBudget, msgBudget)
        }
        return dataJson
    }

    fun buildWhatsappAlertJson(
        sender: String,
        message: String,
        packageName: String = "com.whatsapp",
        timestampMs: Long = System.currentTimeMillis()
    ): String {
        val digits = timestampMs.toString().length.coerceAtLeast(13)
        val dataJson = buildWhatsappDataJson(sender, message, packageName, digits)
        return """{"t":4,"data":$dataJson,"currentTime":$timestampMs}"""
    }

    fun buildWhatsappAlertData(
        sender: String,
        message: String,
        packageName: String = "com.whatsapp"
    ): Any = buildWhatsappDataJson(sender, message, packageName)

    /**
     * Maps Google Maps navigation notification text to verified Rizta DeepView icon IDs.
     */
    fun mapManeuverFromText(text: String): Pair<Int, Int> {
        val lower = text.lowercase()
        val exitMatch = Regex("""exit\s*(\d+)""").find(lower)
        val exitNum = exitMatch?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 7) ?: 0
        val icon = when {
            "arrive" in lower || "destination" in lower || "reached" in lower -> 2
            "u-turn" in lower || "uturn" in lower || "make a u" in lower -> 15
            "roundabout" in lower || "rotary" in lower || exitNum > 0 -> when {
                "left" in lower -> 13
                "right" in lower -> 14
                else -> 12
            }
            "fork left" in lower -> 21
            "fork right" in lower -> 22
            "exit left" in lower || "ramp left" in lower -> 23
            "exit right" in lower || "ramp right" in lower -> 24
            "merge" in lower -> 25
            "sharp left" in lower -> 19
            "sharp right" in lower -> 20
            "slight left" in lower || "keep left" in lower || "bear left" in lower -> 17
            "slight right" in lower || "keep right" in lower || "bear right" in lower -> 18
            "left" in lower -> 10
            "right" in lower -> 11
            else -> 9 // straight / continue
        }
        return icon to exitNum
    }

    fun parseDistanceMeters(text: String): Int {
        val kmMatch = Regex("""(\d+(?:\.\d+)?)\s*km""", RegexOption.IGNORE_CASE).find(text)
        if (kmMatch != null) {
            return ((kmMatch.groupValues[1].toDoubleOrNull() ?: 0.0) * 1000).toInt()
        }
        val mMatch = Regex("""(\d+)\s*m\b""", RegexOption.IGNORE_CASE).find(text)
        if (mMatch != null) {
            return mMatch.groupValues[1].toIntOrNull() ?: 0
        }
        return 0
    }
}
