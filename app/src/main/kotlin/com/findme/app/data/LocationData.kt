package com.findme.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

@Serializable
data class LocationCoordinates(
    val latitude: Double,
    val longitude: Double
)

@Serializable
data class ReverseGeocodeResult(
    @SerialName("address")
    val address: AddressInfo,
    val lat: String,
    val lon: String,
    @SerialName("display_name")
    val displayName: String
)

@Serializable
data class AddressInfo(
    val road: String? = null,
    val suburb: String? = null,
    val city: String? = null,
    val town: String? = null,
    val county: String? = null,
    val state: String? = null,
    val postcode: String? = null,
    val country: String? = null,
    @SerialName("country_code")
    val countryCode: String? = null,
    /** Optional house number; present when Nominatim returns addressdetails=1. */
    @SerialName("house_number")
    val houseNumber: String? = null
)

data class PlaceInfo(
    val coordinates: LocationCoordinates,
    val address: String,
    val description: String,
    val displayName: String
)

@Serializable
data class OverpassResponse(
    val elements: List<OverpassElement> = emptyList()
)

@Serializable
data class OverpassCenter(
    val lat: Double = 0.0,
    val lon: Double = 0.0
)

@Serializable
data class OverpassElement(
    val id: Long,
    val type: String = "node",
    val lat: Double? = null,
    val lon: Double? = null,
    val center: OverpassCenter? = null,
    val tags: Map<String, String> = emptyMap()
)

@Serializable
data class NearbyPoi(
    val name: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Double = 0.0,
    val openingHours: String? = null,
    /** Stable OpenStreetMap object URL when the POI came from Overpass. */
    val osmUrl: String? = null
)

data class NearbyFetchResult(
    val pois: List<NearbyPoi>,
    val fromCache: Boolean = false
)

/** Geographic cell of POIs rendered as one marker for map performance. */
data class MapPoiCluster(
    val pois: List<NearbyPoi>,
    val latitude: Double,
    val longitude: Double
)

/** Groups POIs into a deterministic latitude/longitude grid in meters. */
fun clusterNearbyPois(
    pois: List<NearbyPoi>,
    gridSizeMeters: Double = 80.0
): List<MapPoiCluster> {
    require(gridSizeMeters.isFinite() && gridSizeMeters > 0.0) {
        "gridSizeMeters must be finite and greater than zero"
    }
    if (pois.isEmpty()) return emptyList()
    val metersPerDegree = 111_320.0
    val buckets = linkedMapOf<Pair<Int, Int>, MutableList<NearbyPoi>>()
    pois.forEach { poi ->
        val latitudeScale = (metersPerDegree * kotlin.math.cos(Math.toRadians(poi.latitude))).coerceAtLeast(1.0)
        val x = floor((poi.longitude * latitudeScale) / gridSizeMeters).toInt()
        val y = floor((poi.latitude * metersPerDegree) / gridSizeMeters).toInt()
        buckets.getOrPut(x to y) { mutableListOf() }.add(poi)
    }
    return buckets.values.map { members ->
        MapPoiCluster(
            pois = members.toList(),
            latitude = members.map { it.latitude }.average(),
            longitude = members.map { it.longitude }.average()
        )
    }
}

/** Result of a nearby-POI fetch; [fromCache] is true when Overpass failed and a snapshot was reused. */
@Serializable
data class NearbyPoiSnapshot(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val category: String,
    val pois: List<NearbyPoi>,
    val cachedAt: Long = System.currentTimeMillis()
)

/** Returns whether a nearby POI already exists in the bookmark list at exact coordinates. */
fun toggleNearbyPoiBookmark(poi: NearbyPoi, bookmarks: List<BookmarkedPlace>): Boolean =
    bookmarks.any { it.latitude == poi.latitude && it.longitude == poi.longitude }

/** Formats how long ago a cached result was created for offline status messaging. */
fun formatCacheAge(cachedAt: Long, now: Long = System.currentTimeMillis()): String {
    val ageMillis = (now - cachedAt).coerceAtLeast(0L)
    val ageMinutes = ageMillis / 60_000L
    return when {
        ageMinutes < 1L -> "just now"
        ageMinutes < 60L -> "$ageMinutes min ago"
        ageMinutes < 24L * 60L -> "${ageMinutes / 60L} h ago"
        else -> "${ageMinutes / (24L * 60L)} d ago"
    }
}

/** Builds a plain-text report users can share when an OSM POI is stale or incorrect. */
fun buildStalePoiReport(poi: NearbyPoi): String = buildString {
    appendLine("Report possibly outdated place data")
    appendLine("Name: ${poi.name}")
    appendLine("Category: ${poi.category}")
    appendLine("Coordinates: ${String.format(Locale.US, "%.6f, %.6f", poi.latitude, poi.longitude)}")
    poi.osmUrl?.let { appendLine("OpenStreetMap source: $it") }
}

/** Builds a concise accessibility announcement for nearby filters. */
fun accessibilitySummary(radiusMeters: Int, category: String, sortBy: String): String {
    val radiusLabel = if (radiusMeters >= 1000 && radiusMeters % 1000 == 0) {
        "${radiusMeters / 1000} km"
    } else {
        "$radiusMeters m"
    }
    val categoryLabel = category
        .replace('_', ' ')
        .trim()
        .ifEmpty { "all" }
        .replaceFirstChar { it.titlecase(Locale.US) }
    val sortLabel = when (sortBy.lowercase(Locale.US)) {
        "name" -> "name"
        "distance" -> "distance"
        else -> sortBy.ifBlank { "distance" }
    }
    return "Nearby filters: $radiusLabel radius, $categoryLabel category, sorted by $sortLabel"
}

/** Builds a concise TalkBack announcement for the visible nearby-results section. */
fun nearbyResultsAccessibilitySummary(
    resultCount: Int,
    radiusMeters: Int,
    category: String,
    fromCache: Boolean
): String {
    val count = resultCount.coerceAtLeast(0)
    val filters = accessibilitySummary(radiusMeters, category, "distance")
        .removePrefix("Nearby filters: ")
    val source = if (fromCache) " Showing cached results." else ""
    return "$count nearby places. $filters.$source"
}

/** Formats raw OSM opening-hours text for compact nearby-POI display. */
fun formatOpeningHoursLabel(openingHours: String): String {
    val value = openingHours.trim()
    if (value.isEmpty()) return ""
    return when (value.lowercase(Locale.US)) {
        "24/7" -> "Open 24/7"
        "off", "closed" -> "Closed"
        else -> "Hours: $value"
    }
}

/** Builds complete, reusable share text for a nearby POI. */
fun buildPoiShareText(
    poi: NearbyPoi,
    distanceUnit: DistanceUnit,
    locale: Locale? = null
): String = buildString {
    appendLine(poi.name)
    appendLine(poi.category)
    appendLine("Coordinates: ${String.format(Locale.US, "%.6f, %.6f", poi.latitude, poi.longitude)}")
    appendLine("Distance: ${formatDistance(poi.distanceMeters, distanceUnit, locale ?: Locale.US)}")
    poi.openingHours?.let { appendLine("Opening hours: $it") }
    poi.osmUrl?.let { appendLine("OpenStreetMap source: $it") }
}

fun nearbyCacheMatches(
    snapshot: NearbyPoiSnapshot,
    latitude: Double,
    longitude: Double,
    radiusMeters: Int,
    category: String
): Boolean {
    val latKey = String.format(Locale.US, "%.5f", latitude)
    val lonKey = String.format(Locale.US, "%.5f", longitude)
    val snapLat = String.format(Locale.US, "%.5f", snapshot.latitude)
    val snapLon = String.format(Locale.US, "%.5f", snapshot.longitude)
    return latKey == snapLat &&
        lonKey == snapLon &&
        snapshot.radiusMeters == radiusMeters &&
        snapshot.category.equals(category, ignoreCase = true)
}

fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
            Math.sin(dLon / 2) * Math.sin(dLon / 2)
    val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    return r * c
}

/** Equirectangular (plate carrée) great-circle approximation distance in meters. */
fun equirectangularMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371000.0
    val x = Math.toRadians(lon2 - lon1) * Math.cos(Math.toRadians((lat1 + lat2) / 2.0))
    val y = Math.toRadians(lat2 - lat1)
    return Math.sqrt(x * x + y * y) * r
}

/** Initial bearing (great-circle) from point 1 to point 2, in degrees 0..360. */
fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val lat1Rad = Math.toRadians(lat1)
    val lat2Rad = Math.toRadians(lat2)
    val dLon = Math.toRadians(lon2 - lon1)
    val y = Math.sin(dLon) * Math.cos(lat2Rad)
    val x = Math.cos(lat1Rad) * Math.sin(lat2Rad) - Math.sin(lat1Rad) * Math.cos(lat2Rad) * Math.cos(dLon)
    var brng = Math.toDegrees(Math.atan2(y, x))
    return (brng + 360.0) % 360.0
}

/** Compass point (16-wind) for a bearing in degrees. */
fun compassDirection(degrees: Double): String {
    val dirs = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    val idx = ((((degrees % 360.0) + 360.0) % 360.0) / 22.5 + 0.5).toInt() % 16
    return dirs[idx]
}

/** Degrees-minutes-seconds string for a single coordinate. Seconds are rounded before splitting so the value never rolls over to 60 seconds / 60 minutes (e.g. no "59° 12′ 60″"). */
fun dms(coordinate: Double, isLatitude: Boolean): String {
    val abs = kotlin.math.abs(coordinate)
    val totalSeconds = (abs * 3600.0).roundToInt()
    val degrees = totalSeconds / 3600
    val remainder = totalSeconds % 3600
    val minutes = remainder / 60
    val seconds = remainder % 60
    val hemisphere = when {
        isLatitude -> if (coordinate < 0) "S" else "N"
        else -> if (coordinate < 0) "W" else "E"
    }
    return String.format(Locale.US, "%d° %d' %d\" %s", degrees, minutes, seconds, hemisphere)
}

enum class CoordinateFormat { DECIMAL, DMS }

/** Format a lat/lon pair as decimal or DMS string. */
fun formatCoordinate(latitude: Double, longitude: Double, format: CoordinateFormat): String =
    when (format) {
        CoordinateFormat.DECIMAL -> String.format(Locale.US, "%.6f, %.6f", latitude, longitude)
        CoordinateFormat.DMS -> "${dms(latitude, true)}, ${dms(longitude, false)}"
    }

enum class DistanceUnit { METRIC, IMPERIAL }

/**
 * Format a distance in meters, optionally localized.
 * Non-finite or negative values render as "—". Sub-metre / sub-foot distances
 * use "< 1 m" / "< 1 ft". Thresholds use 999.5 m / 5279.5 ft so `%.0f` never
 * rounds up into a bare "1000 m" / "5280 ft".
 */
fun formatDistance(meters: Double, unit: DistanceUnit, locale: java.util.Locale?): String {
    val l = locale ?: java.util.Locale.US
    if (!meters.isFinite() || meters < 0.0) return "—"
    return when (unit) {
        DistanceUnit.METRIC -> when {
            meters < 1.0 -> String.format(l, "< 1 m")
            // 999.5 rounds to 1000 with %.0f — show km instead.
            meters >= 999.5 -> String.format(l, "%.2f km", meters / 1000.0)
            else -> String.format(l, "%.0f m", meters)
        }
        DistanceUnit.IMPERIAL -> {
            val feet = meters * 3.28084
            when {
                feet < 1.0 -> String.format(l, "< 1 ft")
                feet >= 5279.5 -> String.format(l, "%.2f mi", feet / 5280.0)
                else -> String.format(l, "%.0f ft", feet)
            }
        }
    }
}

/**
 * Sort nearby POIs for display. `sortBy` is "distance" (default when unknown)
 * or "name" (case-insensitive, stable). Returns a new list; input is untouched.
 */
fun sortNearbyPois(pois: List<NearbyPoi>, sortBy: String): List<NearbyPoi> =
    when (sortBy.lowercase(Locale.US)) {
        "name" -> pois.sortedBy { it.name.lowercase(Locale.US) }
        else -> pois.sortedBy { it.distanceMeters }
    }

/**
 * Distance (meters) and bearing (degrees) from an origin to a bookmark.
 * Returns null when any coordinate is non-finite so the UI can hide the line.
 */
fun bookmarkDistanceAndBearing(
    originLat: Double,
    originLon: Double,
    bookmark: BookmarkedPlace
): Pair<Double, Double>? {
    if (!originLat.isFinite() || !originLon.isFinite() ||
        !bookmark.latitude.isFinite() || !bookmark.longitude.isFinite()
    ) return null
    val distance = haversineMeters(originLat, originLon, bookmark.latitude, bookmark.longitude)
    val bearing = bearingDegrees(originLat, originLon, bookmark.latitude, bookmark.longitude)
    return distance to bearing
}

/** Filter bookmarks by name, category, or coordinates; empty query returns all items. */
fun filterBookmarks(bookmarks: List<BookmarkedPlace>, query: String): List<BookmarkedPlace> {
    val normalized = query.trim().lowercase(Locale.US)
    if (normalized.isBlank()) return bookmarks.sortedByDescending { it.savedAt }

    return bookmarks
        .filter { bookmark ->
            buildString {
                bookmark.name?.let { append(it).append(' ') }
                bookmark.category?.let { append(it).append(' ') }
                append(String.format(Locale.US, "%.6f, %.6f", bookmark.latitude, bookmark.longitude))
            }.lowercase(Locale.US).contains(normalized)
        }
        .sortedByDescending { it.savedAt }
}

