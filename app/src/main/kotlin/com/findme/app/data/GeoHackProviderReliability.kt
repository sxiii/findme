package com.findme.app.data

import java.util.Locale

/** Reliability rating for a GeoHack provider, used to tag source metadata on provider cards. */
enum class GeoHackReliability(val label: String) {
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low")
}

/**
 * Resolves a reliability rating and human-readable source name for a GeoHack
 * provider host. Well-known map providers are High; community/open sources are
 * Medium; everything else (or a raw host name) is Low.
 */
object GeoHackProviderReliability {

    /** Well-known, professionally maintained map providers. */
    private val HIGH_HOSTS = setOf(
        "google.com", "google.co.uk", "google.com.au", "google.de",
        "bing.com", "openstreetmap.org", "mapy.cz", "here.com",
        "wego.here.com", "yandex.com", "yandex.ru", "mapquest.com",
        "tomtom.com", "tomtom.com", "waze.com", "mapbox.com",
        "maptiler.com", "cisco.com", "apple.com", "amap.com",
        "naver.com", "petrovix.com", "mapio.net"
    )

    /** Community-maintained and open-data providers. */
    private val MEDIUM_HOSTS = setOf(
        "opentopomap.org", "openhistoricalmap.org", "openrailwaymap.org",
        "waterwaymap.org", "openinframap.org", "mapillary.com",
        "strava.com", "windy.com", "flightradar24.com", "marinetraffic.com",
        "geocaching.com", "peakfinder.org", "skyvector.com", "topozone.com",
        "caltopo.com", "naturalatlas.com", "duckduckgo.com", "arcgis.com",
        "livingatlas.arcgis.com", "earthengine.google.com"
    )

    /** Returns the reliability rating for a host. */
    fun reliabilityFor(host: String): GeoHackReliability {
        val hostLower = host.lowercase(Locale.ROOT).removePrefix("www.")
        return when {
            HIGH_HOSTS.any { hostLower == it || hostLower.endsWith("." + it) || it.endsWith(hostLower) } -> GeoHackReliability.HIGH
            MEDIUM_HOSTS.any { hostLower == it || hostLower.endsWith("." + it) || it.endsWith(hostLower) } -> GeoHackReliability.MEDIUM
            else -> GeoHackReliability.LOW
        }
    }

    /** Returns a human-readable source name for a host, falling back to a pretty-printed host. */
    fun sourceNameFor(host: String): String {
        val knownNames = mapOf(
            "google.com" to "Google Maps",
            "google.co.uk" to "Google Maps",
            "bing.com" to "Bing Maps",
            "openstreetmap.org" to "OpenStreetMap",
            "maps.apple.com" to "Apple Maps",
            "duckduckgo.com" to "DuckDuckGo",
            "earth.google.com" to "Google Earth",
            "earthengine.google.com" to "Google Earth Engine",
            "mapy.cz" to "Mapy.cz",
            "yandex.com" to "Yandex Maps",
            "yandex.ru" to "Yandex Maps",
            "maps.yandex.com" to "Yandex Maps",
            "wego.here.com" to "HERE WeGo",
            "here.com" to "HERE WeGo",
            "arcgis.com" to "ArcGIS",
            "livingatlas.arcgis.com" to "ArcGIS Living Atlas",
            "mapquest.com" to "MapQuest",
            "tomtom.com" to "TomTom",
            "waze.com" to "Waze",
            "opentopomap.org" to "OpenTopoMap",
            "openhistoricalmap.org" to "OpenHistoricalMap",
            "openrailwaymap.org" to "OpenRailwayMap",
            "waterwaymap.org" to "WaterwayMap",
            "openinframap.org" to "OpenInfraMap",
            "mapillary.com" to "Mapillary",
            "strava.com" to "Strava",
            "windy.com" to "Windy",
            "flightradar24.com" to "Flightradar24",
            "marinetraffic.com" to "MarineTraffic",
            "geocaching.com" to "Geocaching",
            "peakfinder.org" to "PeakFinder",
            "skyvector.com" to "SkyVector",
            "topozone.com" to "TopoZone",
            "caltopo.com" to "CalTopo",
            "naturalatlas.com" to "Natural Atlas"
        )
        knownNames[host.lowercase(Locale.ROOT)]?.let { return it }

        val parts = host.split('.')
        val base = if (parts.size >= 2 && parts[0] in listOf("maps", "map", "earth", "web", "kart", "viewer", "gis", "topo", "en", "www")) {
            parts[1]
        } else {
            parts[0]
        }
        return base.replaceFirstChar { it.titlecase(Locale.ROOT) }
    }
}