package com.findme.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for GeoHackPageExtractor reliability/source metadata passthrough. */
class GeoHackPageExtractorTest {

    @Test
    fun parseAttachesReliabilityAndSourceName() {
        val html = """
            <html><head><title>GeoHack (40.712800; -74.006000)</title></head><body>
            <a href="https://www.openstreetmap.org/?mlat=40.7128&amp;mlon=-74.0060#map=16/40.7128/-74.0060">OpenStreetMap Map</a>
            <a href="https://unknown.example.com/map?lat=40.7128&amp;lon=-74.0060">Something Map</a>
            </body></html>
        """.trimIndent()

        val providers = GeoHackPageExtractor.parse(html, 40.7128, -74.0060)

        val osm = providers.firstOrNull { it.provider == "OpenStreetMap" }
        assertEquals(GeoHackReliability.HIGH, osm?.reliability)
        assertEquals("OpenStreetMap", osm?.sourceName)

        val unknown = providers.firstOrNull { it.provider == "Unknown" }
        assertEquals(GeoHackReliability.LOW, unknown?.reliability)
        assertEquals("Unknown", unknown?.sourceName)
    }

    @Test
    fun parseDeduplicatesSameUrl() {
        val html = """
            <a href="https://www.openstreetmap.org/?mlat=40.7128&amp;mlon=-74.0060#map=16/40.7128/-74.0060">OpenStreetMap Map</a>
            <a href="https://www.openstreetmap.org/?mlat=40.7128&amp;mlon=-74.0060#map=16/40.7128/-74.0060">OpenStreetMap Map</a>
        """.trimIndent()

        val providers = GeoHackPageExtractor.parse(html, 40.7128, -74.0060)
        val osm = providers.first { it.provider == "OpenStreetMap" }
        assertEquals(1, osm.map.size + osm.satellite.size + osm.other.size)
    }
}
