package com.custom.athercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapTileMathTest {

    @Test
    fun latLonToWorldPixel_roundTripsAccurately() {
        val lat = 18.5204
        val lon = 73.8567
        val zoom = 17
        val (px, py) = MapTileMath.latLonToWorldPixel(lat, lon, zoom)
        val (rLat, rLon) = MapTileMath.worldPixelToLatLon(px, py, zoom)
        assertEquals(lat, rLat, 1e-6)
        assertEquals(lon, rLon, 1e-6)
    }

    @Test
    fun wrapTileX_wrapsNegativeAndOverflow() {
        assertEquals(3, MapTileMath.wrapTileX(-1, 2))
        assertEquals(0, MapTileMath.wrapTileX(4, 2))
    }

    @Test
    fun tileUrl_formatsValidCartoVoyagerUrl() {
        val url = MapTileMath.tileUrl(15, 23100, 14650)
        assertTrue(url.startsWith("https://a.basemaps.cartocdn.com/rastertiles/voyager/15/"))
        assertTrue(url.endsWith(".png"))
    }
}
