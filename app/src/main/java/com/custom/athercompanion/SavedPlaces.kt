package com.custom.athercompanion

data class SavedPlace(
    val id: String,
    val label: String,
    val query: String,
    val lat: Double? = null,
    val lon: Double? = null
)

object SavedPlacesCodec {

    fun encode(places: List<SavedPlace>): String {
        val sb = StringBuilder("[")
        places.forEachIndexed { idx, p ->
            if (idx > 0) sb.append(',')
            sb.append('{')
            sb.append("\"id\":\"").append(AtherBleProtocol.escapeJson(p.id)).append("\",")
            sb.append("\"label\":\"").append(AtherBleProtocol.escapeJson(p.label)).append("\",")
            sb.append("\"query\":\"").append(AtherBleProtocol.escapeJson(p.query)).append('"')
            if (p.lat != null) sb.append(",\"lat\":").append(p.lat)
            if (p.lon != null) sb.append(",\"lon\":").append(p.lon)
            sb.append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun decode(json: String?): List<SavedPlace> {
        if (json.isNullOrBlank()) return emptyList()
        val trimmed = json.trim()
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return emptyList()
        val out = mutableListOf<SavedPlace>()
        var i = 1
        while (i < trimmed.length - 1) {
            while (i < trimmed.length - 1 && (trimmed[i].isWhitespace() || trimmed[i] == ',')) i++
            if (i >= trimmed.length - 1 || trimmed[i] != '{') break
            val end = findMatchingBrace(trimmed, i)
            if (end < 0) break
            val objStr = trimmed.substring(i, end + 1)
            parseObject(objStr)?.let { out += it }
            i = end + 1
        }
        return out
    }

    private fun findMatchingBrace(s: String, start: Int): Int {
        var depth = 0
        var inStr = false
        var esc = false
        for (idx in start until s.length) {
            val c = s[idx]
            if (esc) {
                esc = false
            } else if (c == '\\' && inStr) {
                esc = true
            } else if (c == '"') {
                inStr = !inStr
            } else if (!inStr) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) return idx
                }
            }
        }
        return -1
    }

    private fun parseObject(obj: String): SavedPlace? {
        val id = extractString(obj, "id")?.trim().orEmpty()
        val label = extractString(obj, "label")?.trim().orEmpty()
        val query = extractString(obj, "query")?.trim().orEmpty()
        if (id.isEmpty() || label.isEmpty() || query.isEmpty()) return null
        val lat = extractNumber(obj, "lat")
        val lon = extractNumber(obj, "lon")
        return SavedPlace(id, label, query, lat, lon)
    }

    private fun extractString(obj: String, key: String): String? {
        val pat = Regex("\"$key\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        val m = pat.find(obj) ?: return null
        val raw = m.groupValues[1]
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                val n = raw[i + 1]
                when (n) {
                    '"' -> { sb.append('"'); i += 2 }
                    '\\' -> { sb.append('\\'); i += 2 }
                    'n' -> { sb.append('\n'); i += 2 }
                    'r' -> { sb.append('\r'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    'u' -> {
                        if (i + 5 < raw.length) {
                            val code = raw.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) { sb.append(code.toChar()); i += 6; continue }
                        }
                        sb.append(c); i++
                    }
                    else -> { sb.append(n); i += 2 }
                }
            } else {
                sb.append(c); i++
            }
        }
        return sb.toString()
    }

    private fun extractNumber(obj: String, key: String): Double? {
        val pat = Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")
        return pat.find(obj)?.groupValues?.get(1)?.toDoubleOrNull()
    }

    fun addOrUpdate(list: List<SavedPlace>, place: SavedPlace): List<SavedPlace> {
        val idx = list.indexOfFirst { it.id == place.id }
        return if (idx >= 0) {
            list.toMutableList().apply { set(idx, place) }
        } else {
            list + place
        }
    }

    fun removeById(list: List<SavedPlace>, id: String): List<SavedPlace> {
        return list.filterNot { it.id == id }
    }
}
