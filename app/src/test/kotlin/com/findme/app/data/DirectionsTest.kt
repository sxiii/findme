package com.findme.app.data

import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for directions URL builders:
 *  - [poiDirectionsUrl]        → OpenStreetMap directions (browser fallback)
 *  - [googleMapsDirectionsUrl] → Google Maps deep link (native app when installed)
 *
 * Both format coordinates with 6 decimals in Locale.US so the generated
 * links are deterministic and parseable by the target apps.
 */
class DirectionsTest {

    private val poi = NearbyPoi(
        name = "Cafe",
        category = "cafe",
        latitude = 40.712801,
        longitude = -74.005973,
        distanceMeters = 250.0
    )

    @Test
    fun poiDirectionsUrl_withoutOrigin_linksToDestinationOnly() {
        val url = poiDirectionsUrl(poi)
        assertEquals(
            "https://www.openstreetmap.org/directions/osm?to=40.712801,-74.005973",
            url
        )
        assertFalse(url.contains("from="))
    }

    @Test
    fun poiDirectionsUrl_withOrigin_includesFromParameter() {
        val url = poiDirectionsUrl(poi, origin = 40.720 to -74.010)
        assertEquals(
            "https://www.openstreetmap.org/directions/osm?from=40.720000,-74.010000&to=40.712801,-74.005973",
            url
        )
    }

    @Test
    fun poiDirectionsUrl_formatsCoordinatesWithSixDecimals() {
        val poiRounded = poi.copy(latitude = 1.0, longitude = 2.0)
        val url = poiDirectionsUrl(poiRounded, origin = 1.2345678 to 2.9876543)
        assertTrue(url.contains("from=1.234568,2.987654"))
        assertTrue(url.contains("to=1.000000,2.000000"))
    }

    @Test
    fun googleMapsDirectionsUrl_withoutOrigin() {
        val url = googleMapsDirectionsUrl(40.712801, -74.005973)
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&destination=40.712801,-74.005973&travelmode=driving",
            url
        )
    }

    @Test
    fun googleMapsDirectionsUrl_withOriginAndTravelMode() {
        val url = googleMapsDirectionsUrl(
            40.712801,
            -74.005973,
            origin = 40.72 to -74.01,
            travelMode = "walking"
        )
        assertEquals(
            "https://www.google.com/maps/dir/?api=1&origin=40.720000,-74.010000&destination=40.712801,-74.005973&travelmode=walking",
            url
        )
    }

    @Test
    fun googleMapsDirectionsUrl_rejectsUnknownTravelModeByDefaultingToDriving() {
        // The API only accepts driving|walking|bicycling|transit; unknown
        // values must fall back to driving so the deep link stays valid.
        val url = googleMapsDirectionsUrl(1.0, 2.0, travelMode = "flying")
        assertTrue(url.contains("travelmode=driving"))
    }
}
