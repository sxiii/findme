package com.findme.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Locale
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
    val type: String? = null,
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
    /** Direct link to the OpenStreetMap source page for this POI (node/way/relation). */
    val osmUrl: String? = null,
    /** OSM `review:rating` average (0..5) when the POI has reviews; null when absent. */
    val rating: Double? = null,
    /** OSM `review:count` — number of reviews behind [rating]; null when unknown. */
    val reviewCount: Int? = null,
    /** Phone number when available; null otherwise. */
    val phone: String? = null,
    /** Website URL when available; null otherwise. */
    val website: String? = null,
    /** Wheelchair accessibility tag; null when not specified, "yes"/"no"/"limited" when set. */
    val wheelchair: String? = null,
    /** Cuisine type(s) for food establishments; null when not specified. */
    val cuisine: String? = null
)

/**
 * Result of a nearby-POI fetch; [fromCache] is true when Overpass failed and a
 * snapshot was reused.
 *
 * [totalMatches] is the number of distinct category-matching POIs the fetch
 * found before the display cap, so the UI can show a "top N of M" truncation
 * hint; null when the count is unknown (e.g. a persisted snapshot replay).
 * [cachedAt] is the snapshot creation time (epoch millis) when [fromCache]
 * is true, so the UI can render the cache age; null for fresh fetches.
 */
data class NearbyFetchResult(
    val pois: List<NearbyPoi>,
    val fromCache: Boolean = false,
    val totalMatches: Int? = null,
    val cachedAt: Long? = null
)

/** Persisted last-successful nearby list for offline / Overpass-outage fallback. */
@Serializable
data class NearbyPoiSnapshot(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val category: String,
    val pois: List<NearbyPoi>,
    val cachedAt: Long = System.currentTimeMillis(),
    /**
     * Distinct category-matching POIs found before the display cap, captured at
     * fetch time so the "top N of M" truncation hint survives a cache replay.
     * Defaults to null: snapshots persisted before this field existed
     * (and the `ignoreUnknownKeys`-tolerant store) still deserialize, and the
     * caller falls back to `pois.size`.
     */
    val totalMatches: Int? = null
)

/** True when [snapshot] may be reused for the requested query (5-decimal coord match). */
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

/** Default age threshold (120 seconds) above which a cached GPS fix is considered stale. */
const val GPS_FIX_STALE_MS = 120_000L

/**
 * Returns true when a cached GPS fix age exceeds [thresholdMs].
 * Small or negative ages (clock skew) are treated as fresh.
 */
fun isFixStale(ageMs: Long, thresholdMs: Long = GPS_FIX_STALE_MS): Boolean {
    return ageMs > thresholdMs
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
 * Sort nearby POIs for display. `sortBy` is "distance" (default when unknown),
 * "name" (case-insensitive, stable), or "rating" (highest OSM review:rating
 * first; unreviewed POIs last since their null rating scores 0.0 — the minimum
 * of OSM's 0..5 scale; ties broken by review count then distance).
 * Returns a new list; input is untouched.
 */
fun sortNearbyPois(pois: List<NearbyPoi>, sortBy: String): List<NearbyPoi> =
    when (sortBy.lowercase(Locale.US)) {
        "name" -> pois.sortedBy { it.name.lowercase(Locale.US) }
        "rating" -> pois.sortedWith(
            compareByDescending<NearbyPoi> { it.rating ?: 0.0 }
                .thenByDescending { it.reviewCount ?: 0 }
                .thenBy { it.distanceMeters }
        )
        else -> pois.sortedBy { it.distanceMeters }
    }

/** Compact "★ 4.5 (12)" label for a POI rating; null when the POI has no rating. */
fun formatPoiRating(poi: NearbyPoi): String? = poi.rating?.let { rating ->
    val count = poi.reviewCount?.let { " ($it)" } ?: ""
    "★ ${String.format(Locale.US, "%.1f", rating)}$count"
}

/**
 * Human-readable relative age of a cached nearby snapshot, e.g. "just now",
 * "12 min ago", "3 h ago", "2 d ago".
 *
 * Non-positive ages (clock skew) render as "just now". The function is pure
 * and unit-testable: pass [nowMs] explicitly in tests.
 */
fun formatSnapshotAge(cachedAtMs: Long, nowMs: Long): String {
    val ageMs = nowMs - cachedAtMs
    if (ageMs <= 0L) return "just now"
    val minutes = ageMs / 60_000L
    return when {
        minutes < 1L -> "just now"
        minutes < 60L -> String.format(Locale.US, "%d min ago", minutes)
        (minutes / 60L) < 24L -> String.format(Locale.US, "%d h ago", minutes / 60L)
        else -> String.format(Locale.US, "%d d ago", minutes / (60L * 24L))
    }
}

/**
 * Leaflet base zoom for the in-app map that frames POIs fetched within
 * [radiusMeters]. The zoom is chosen so the full search diameter (2×radius)
 * fits the ~300 px map height at the equator; at higher latitudes the same
 * zoom shows even more ground, so the fit is conservative. The 500 m default
 * still maps to zoom 15, the historical default view.
 */
fun baseZoomForRadius(radiusMeters: Int): Int = when {
    radiusMeters <= 500 -> 15
    radiusMeters <= 1000 -> 14
    radiusMeters <= 2000 -> 13
    radiusMeters <= 4000 -> 12
    else -> 11
}

/** Label/value rows for the POI detail bottom sheet; always includes decimal AND DMS coordinates. */
fun poiDetailRows(poi: NearbyPoi): List<Pair<String, String>> = buildList {
    poi.phone?.let { add("Phone" to it) }
    poi.website?.let { add("Website" to it) }
    poi.openingHours?.let { add("Opening hours" to it) }
    poi.cuisine?.let { add("Cuisine" to it) }
    poi.wheelchair?.let { add("Wheelchair access" to it) }
    add(
        "Coordinates" to
            formatCoordinate(poi.latitude, poi.longitude, CoordinateFormat.DECIMAL)
    )
    add(
        "Coordinates (DMS)" to
            formatCoordinate(poi.latitude, poi.longitude, CoordinateFormat.DMS)
    )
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

/**
 * Filter bookmarks by name, category, or coordinates. Empty query returns all
 * items. [category] optionally restricts the result to bookmarks whose category
 * matches (case-insensitive); when set, bookmarks without a category are excluded.
 * Result is always newest-first.
 */
fun filterBookmarks(
    bookmarks: List<BookmarkedPlace>,
    query: String,
    category: String? = null
): List<BookmarkedPlace> {
    val normalized = query.trim().lowercase(Locale.US)
    val filtered = bookmarks.filter { bookmark ->
        val categoryMatches = category == null ||
            (bookmark.category?.equals(category, ignoreCase = true) ?: false)
        if (!categoryMatches) return@filter false
        if (normalized.isBlank()) return@filter true
        buildString {
            bookmark.name?.let { append(it).append(' ') }
            bookmark.category?.let { append(it).append(' ') }
            append(String.format(Locale.US, "%.6f, %.6f", bookmark.latitude, bookmark.longitude))
        }.lowercase(Locale.US).contains(normalized)
    }
    return filtered.sortedByDescending { it.savedAt }
}
