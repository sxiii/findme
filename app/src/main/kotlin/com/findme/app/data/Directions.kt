package com.findme.app.data

import java.net.URLEncoder
import java.util.Locale

fun geoUri(latitude: Double, longitude: Double, label: String? = null): String {
    val point = "${coordinateForUrl(latitude)},${coordinateForUrl(longitude)}"
    val suffix = label?.takeIf { it.isNotBlank() }?.let {
        "(${URLEncoder.encode(it, "UTF-8").replace("+", "%20")})"
    }.orEmpty()
    return "geo:$point?q=$point$suffix"
}

/** Travel modes accepted by the Google Maps `dir` API; anything else falls back to driving. */
private val VALID_TRAVEL_MODES = setOf("driving", "walking", "bicycling", "transit")

/** Formats one coordinate for URL use: 6 decimals with a dot decimal separator. */
fun coordinateForUrl(value: Double): String =
    String.format(Locale.US, "%.6f", value)

/**
 * OpenStreetMap directions URL from [origin] (when supplied) to the [poi].
 * Always opens in a browser — used as the fallback when no maps app is
 * installed on the device.
 */
fun poiDirectionsUrl(poi: NearbyPoi, origin: Pair<Double, Double>? = null): String {
    val to = "${coordinateForUrl(poi.latitude)},${coordinateForUrl(poi.longitude)}"
    return if (origin != null) {
        "https://www.openstreetmap.org/directions/osm?from=${coordinateForUrl(origin.first)},${coordinateForUrl(origin.second)}&to=$to"
    } else {
        "https://www.openstreetmap.org/directions/osm?to=$to"
    }
}

/**
 * Google Maps directions deep link for [destinationLat]/[destinationLon].
 * Works both in the Google Maps app (via an ACTION_VIEW intent pinned to
 * its package) and in any browser. [origin] and [travelMode] are optional;
 * unknown travel modes fall back to `"driving"` so the link stays valid.
 */
fun googleMapsDirectionsUrl(
    destinationLat: Double,
    destinationLon: Double,
    origin: Pair<Double, Double>? = null,
    travelMode: String = "driving"
): String {
    val mode = if (travelMode in VALID_TRAVEL_MODES) travelMode else "driving"
    val destination = "${coordinateForUrl(destinationLat)},${coordinateForUrl(destinationLon)}"
    val originParam = origin?.let { "origin=${coordinateForUrl(it.first)},${coordinateForUrl(it.second)}&" } ?: ""
    return "https://www.google.com/maps/dir/?api=1&${originParam}destination=$destination&travelmode=$mode"
}
