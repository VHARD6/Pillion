package com.custom.athercompanion

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

/**
 * Pure-Kotlin Web Mercator (EPSG:3857) slippy-map math for ultra-lightweight
 * 256x256 PNG tile rendering without WebView or Google Maps SDK.
 */
object MapTileMath {
    const val TILE_SIZE = 256
    private const val MIN_LAT = -85.05112878
    private const val MAX_LAT = 85.05112878
    const val INDIA_MIN_LAT = 6.5
    const val INDIA_MAX_LAT = 37.5
    const val INDIA_MIN_LON = 68.0
    const val INDIA_MAX_LON = 97.5

    fun clampLat(lat: Double): Double = lat.coerceIn(MIN_LAT, MAX_LAT)

    fun clampIndiaLat(lat: Double): Double = lat.coerceIn(INDIA_MIN_LAT, INDIA_MAX_LAT)

    fun clampIndiaLon(lon: Double): Double = lon.coerceIn(INDIA_MIN_LON, INDIA_MAX_LON)

    fun wrapLon(lon: Double): Double {
        var x = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
        if (x == -180.0 && lon > 0) x = 180.0
        return x
    }

    fun latLonToWorldPixel(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
        val clampedLat = clampLat(lat)
        val wrappedLon = wrapLon(lon)
        val scale = TILE_SIZE * 2.0.pow(zoom)
        val x = (wrappedLon + 180.0) / 360.0 * scale
        val latRad = Math.toRadians(clampedLat)
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * scale
        return x to y
    }

    fun worldPixelToLatLon(px: Double, py: Double, zoom: Int): Pair<Double, Double> {
        val scale = TILE_SIZE * 2.0.pow(zoom)
        val lon = wrapLon((px / scale) * 360.0 - 180.0)
        val n = PI - (2.0 * PI * py) / scale
        val lat = Math.toDegrees(atan(sinh(n)))
        return clampLat(lat) to lon
    }

    fun wrapTileX(tx: Int, zoom: Int): Int {
        val count = 1 shl zoom
        return ((tx % count) + count) % count
    }

    fun tileUrl(zoom: Int, tx: Int, ty: Int, tomTomKey: String = ""): String {
        val count = 1 shl zoom
        val wx = wrapTileX(tx, zoom)
        val cy = ty.coerceIn(0, count - 1)
        val key = tomTomKey.trim()
        return if (key.isNotEmpty()) {
            "https://api.tomtom.com/map/1/tile/basic/main/$zoom/$wx/$cy.png?key=$key&tileSize=256"
        } else {
            "https://tile.openstreetmap.org/$zoom/$wx/$cy.png"
        }
    }
}
