package com.findme.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit tests for GeoHackProviderReliability host classification and source naming. */
class GeoHackProviderReliabilityTest {

    @Test
    fun knownHighHostsReturnHigh() {
        val highHosts = listOf(
            "google.com", "maps.google.com", "www.google.com",
            "openstreetmap.org", "bing.com", "yandex.ru", "mapy.cz", "wego.here.com"
        )
        for (host in highHosts) {
            assertEquals(
                "Expected HIGH for $host",
                GeoHackReliability.HIGH,
                GeoHackProviderReliability.reliabilityFor(host)
            )
        }
    }

    @Test
    fun knownMediumHostsReturnMedium() {
        val mediumHosts = listOf(
            "opentopomap.org", "mapillary.com", "geocaching.com",
            "flightradar24.com", "duckduckgo.com"
        )
        for (host in mediumHosts) {
            assertEquals(
                "Expected MEDIUM for $host",
                GeoHackReliability.MEDIUM,
                GeoHackProviderReliability.reliabilityFor(host)
            )
        }
    }

    @Test
    fun unknownHostReturnsLow() {
        assertEquals(
            GeoHackReliability.LOW,
            GeoHackProviderReliability.reliabilityFor("some-unknown-map-site.example")
        )
    }

    @Test
    fun wwwPrefixIgnored() {
        assertEquals(
            GeoHackReliability.HIGH,
            GeoHackProviderReliability.reliabilityFor("www.openstreetmap.org")
        )
    }

    @Test
    fun sourceNameForKnownHosts() {
        assertEquals("Google Maps", GeoHackProviderReliability.sourceNameFor("google.com"))
        assertEquals("OpenStreetMap", GeoHackProviderReliability.sourceNameFor("openstreetmap.org"))
        assertEquals("Apple Maps", GeoHackProviderReliability.sourceNameFor("maps.apple.com"))
    }

    @Test
    fun sourceNameForUnknownHostTitleCasesBase() {
        assertEquals("Example", GeoHackProviderReliability.sourceNameFor("example.com"))
    }

    @Test
    fun sourceNameForMapsSubdomainUsesBase() {
        assertEquals("Openstreetmap", GeoHackProviderReliability.sourceNameFor("maps.openstreetmap.org"))
    }
}
