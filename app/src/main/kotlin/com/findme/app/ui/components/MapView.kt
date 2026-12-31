package com.findme.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.findme.app.R
import com.findme.app.data.DistanceUnit
import com.findme.app.data.LocationCoordinates
import com.findme.app.data.NearbyPoi
import com.findme.app.data.formatDistance
import com.findme.app.data.baseZoomForRadius
import com.findme.app.data.escapeForHtml
import com.findme.app.data.escapeForJsString
import java.util.Locale

enum class MapStyle(val label: String) {
    AUTO("Auto"),
    STANDARD("Standard"),
    DARK("Dark"),
    TOPO("Topo")
}

/**
 * Light/dark chrome palette for the generated Leaflet page. The tile theme
 * (Dark style, or Auto + dark system theme) dictates the UI chrome: popups,
 * zoom controls, attribution bar and the WebView/map background. Light
 * Standard/Topo tiles get light chrome so an empty map pane does not read
 * as a dark placeholder over a light map.
 */
private data class MapChrome(
    val webViewBackground: String,
    val mapBackground: String,
    val popupBackground: String,
    val popupText: String,
    val zoomButton: String,
    val zoomText: String,
    val zoomBorder: String,
    val zoomButtonHover: String,
    val zoomTextHover: String,
    val attributionBackground: String,
    val attributionText: String,
    val attributionLink: String
)

private fun mapChrome(dark: Boolean) =
    if (dark) MapChrome(
        webViewBackground = "#121212",
        mapBackground = "#121212",
        popupBackground = "#242424",
        popupText = "#e0e0e0",
        zoomButton = "#242424",
        zoomText = "#e0e0e0",
        zoomBorder = "#383838",
        zoomButtonHover = "#333333",
        zoomTextHover = "#ffffff",
        attributionBackground = "rgba(18, 18, 18, 0.7)",
        attributionText = "#888888",
        attributionLink = "#aaaaaa"
    ) else MapChrome(
        webViewBackground = "#e8e6e1",
        mapBackground = "#e8e6e1",
        popupBackground = "#ffffff",
        popupText = "#1a1a1a",
        zoomButton = "#ffffff",
        zoomText = "#1a1a1a",
        zoomBorder = "#c8c8c8",
        zoomButtonHover = "#f0f0f0",
        zoomTextHover = "#000000",
        attributionBackground = "rgba(255, 255, 255, 0.8)",
        attributionText = "#555555",
        attributionLink = "#333333"
    )

@Composable
fun MapView(
    latitude: Double,
    longitude: Double,
    isDarkMode: Boolean,
    modifier: Modifier = Modifier,
    nearbyPois: List<NearbyPoi> = emptyList(),
    /** Search radius the [nearbyPois] were fetched with; the base zoom adapts so the POI field stays in view. */
    nearbyRadiusMeters: Int = 500,
    focusCoordinates: LocationCoordinates? = null,
    initialMapStyle: MapStyle = MapStyle.AUTO,
    onMapStyleChange: (MapStyle) -> Unit = {},
    onShareMap: (() -> Unit)? = null,
    distanceUnit: DistanceUnit = DistanceUnit.METRIC
) {
    val context = LocalContext.current
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var mapStyle by remember { mutableStateOf(initialMapStyle) }
    // Keep local style in sync when the parent restores a persisted value.
    LaunchedEffect(initialMapStyle) {
        if (mapStyle != initialMapStyle) {
            mapStyle = initialMapStyle
        }
    }
    var reloadKey by remember { mutableIntStateOf(0) } // used to force reload on retry
    var lastReloadKey by remember { mutableIntStateOf(0) } // last reloadKey applied to the WebView

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                val darkChrome = mapStyle == MapStyle.DARK || (mapStyle == MapStyle.AUTO && isDarkMode)
                WebView(context).apply {
                    // Match the WebView background to the tile-theme chrome so the
                    // pre-tile pane is not a dark placeholder over a light map.
                    setBackgroundColor(android.graphics.Color.parseColor(mapChrome(darkChrome).webViewBackground))
                    webViewClient = object : WebViewClient() {
                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            super.onReceivedError(view, request, error)
                            val url = request?.url?.toString().orEmpty()
                            if (url.contains("favicon.ico")) return
                            errorMessage = if (request?.isForMainFrame == true) {
                                context.getString(R.string.map_failed_to_load, error?.description ?: "unknown error")
                            } else {
                                context.getString(R.string.map_resource_load_failed)
                            }
                        }

                        override fun onReceivedHttpError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            errorResponse: android.webkit.WebResourceResponse?
                        ) {
                            super.onReceivedHttpError(view, request, errorResponse)
                            val status = errorResponse?.statusCode ?: 0
                            // Tile sub-resource 4xx are transient data gaps
                            // (e.g. a tile provider returning 404 for an area
                            // it has no data for) — pinning a banner for them
                            // permanently clutters the map. Only hard
                            // main-frame failures raise the banner.
                            if (status >= 400 && request?.isForMainFrame == true) {
                                errorMessage = context.getString(R.string.map_tiles_http_error, status)
                            }
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                            consoleMessage?.let { msg ->
                                // Surface hard script/init failures only. Transient
                                // tile or CDN hiccups also log console errors (the
                                // tileerror handler logs "Tile error: …") and must
                                // not pin a permanent banner over the map.
                                val text = msg.message()
                                if (msg.messageLevel() == ConsoleMessage.MessageLevel.ERROR &&
                                    (text.startsWith("JS_ERR") || text.startsWith("Leaflet Init Exception"))
                                ) {
                                    errorMessage = context.getString(R.string.map_rendering_warning)
                                }
                            }
                            return super.onConsoleMessage(consoleMessage)
                        }
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW

                    val htmlContent = generateMapHtml(
                        latitude = latitude,
                        longitude = longitude,
                        isDarkMode = isDarkMode,
                        style = mapStyle,
                        nearbyPois = nearbyPois,
                        nearbyRadiusMeters = nearbyRadiusMeters,
                        focusCoordinates = focusCoordinates,
                        distanceUnit = distanceUnit
                    )
                    tag = htmlContent
                    loadDataWithBaseURL("https://app.local", htmlContent, "text/html", "utf-8", null)
                }
            },
            update = { webView ->
                // Keep the WebView background in sync with the chrome of the
                // (possibly style-changed) HTML being reloaded.
                val darkChrome = mapStyle == MapStyle.DARK || (mapStyle == MapStyle.AUTO && isDarkMode)
                webView.setBackgroundColor(android.graphics.Color.parseColor(mapChrome(darkChrome).webViewBackground))
                // distanceUnit must be passed here as well — a reload through
                // this path (e.g. Retry) used to regenerate the POI popups
                // with the default metric unit.
                val htmlContent = generateMapHtml(
                    latitude = latitude,
                    longitude = longitude,
                    isDarkMode = isDarkMode,
                    style = mapStyle,
                    nearbyPois = nearbyPois,
                    nearbyRadiusMeters = nearbyRadiusMeters,
                    focusCoordinates = focusCoordinates,
                    distanceUnit = distanceUnit
                )
                // A Retry press bumps lastReloadKey so the update block reloads even
                // if the HTML is unchanged; a nonzero reloadKey alone must NOT keep
                // re-triggering every recomposition (that caused a reload loop).
                if (webView.tag != htmlContent || lastReloadKey != reloadKey) {
                    lastReloadKey = reloadKey
                    webView.tag = htmlContent
                    webView.loadDataWithBaseURL("https://app.local", htmlContent, "text/html", "utf-8", null)
                }
            }
        )

        errorMessage?.let { err ->
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(8.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small
            ) {
                Row(
                    modifier = Modifier.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            errorMessage = null
                            reloadKey++ // triggers reload
                        }
                    ) {
                        Text(stringResource(R.string.retry), color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        FilledTonalButton(
            onClick = {
                val next = when (mapStyle) {
                    MapStyle.AUTO -> MapStyle.STANDARD
                    MapStyle.STANDARD -> MapStyle.DARK
                    MapStyle.DARK -> MapStyle.TOPO
                    MapStyle.TOPO -> MapStyle.AUTO
                }
                mapStyle = next
                onMapStyleChange(next)
                errorMessage = null
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Icon(
                Icons.Filled.Layers,
                contentDescription = stringResource(R.string.map_style_desc, mapStyle.label),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(mapStyle.label, style = MaterialTheme.typography.labelSmall)
        }

        ShareButton(onShareMap = onShareMap)

        SmallFloatingActionButton(
            onClick = {
                val coordinates = focusCoordinates ?: LocationCoordinates(latitude, longitude)
                val mapUri = Uri.parse("geo:${coordinates.latitude},${coordinates.longitude}?q=${coordinates.latitude},${coordinates.longitude}(Location)")
                val mapIntent = Intent(Intent.ACTION_VIEW, mapUri).apply {
                    setPackage("com.google.android.apps.maps")
                }
                val canLaunchMap = mapIntent.resolveActivity(context.packageManager) != null
                if (canLaunchMap) {
                    try {
                        context.startActivity(mapIntent)
                    } catch (e: Exception) {
                        openInBrowser(context, coordinates.latitude, coordinates.longitude)
                    }
                } else {
                    openInBrowser(context, coordinates.latitude, coordinates.longitude)
                }
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Icon(
                imageVector = Icons.Filled.OpenInNew,
                contentDescription = stringResource(R.string.open_in_maps)
            )
        }
    }
}

private fun generateMapHtml(
    latitude: Double,
    longitude: Double,
    isDarkMode: Boolean,
    style: MapStyle,
    nearbyPois: List<NearbyPoi> = emptyList(),
    nearbyRadiusMeters: Int = 500,
    focusCoordinates: LocationCoordinates? = null,
    distanceUnit: DistanceUnit = DistanceUnit.METRIC
): String {
    // CartoDB dark_all tiles are rendered natively dark — no CSS filter applied.
    // CSS invert+filter is only used when darkening the standard OSM tiles (AUTO
    // in dark system theme). Standard and Topo stay light. The chrome palette
    // (popups, zoom buttons, attribution, empty-pane background) follows the
    // tile theme so light maps never sit on a dark placeholder.
    val darkTiles = style == MapStyle.AUTO && isDarkMode
    val darkChrome = style == MapStyle.DARK || darkTiles
    val chrome = mapChrome(darkChrome)
    val tileFilter = if (darkTiles) {
        "filter: invert(100%) hue-rotate(180deg) brightness(95%) contrast(90%);"
    } else {
        ""
    }
    val tileUrl = when (style) {
        MapStyle.TOPO -> "https://{s}.tile.opentopomap.org/{z}/{x}/{y}.png"
        MapStyle.DARK -> "https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png"
        else -> "https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
    }
    val attribution = if (style == MapStyle.TOPO) {
        "&copy; OpenStreetMap contributors, SRTM | &copy; OpenTopoMap"
    } else if (style == MapStyle.DARK) {
        "&copy; <a href=\"https://www.openstreetmap.org/copyright\">OpenStreetMap</a> contributors &copy; <a href=\"https://carto.com/attributions\">CARTO</a>"
    } else {
        "&copy; OpenStreetMap contributors"
    }
    val maxZoom = if (style == MapStyle.TOPO) 17 else 19
    val centerLat = focusCoordinates?.latitude ?: latitude
    val centerLon = focusCoordinates?.longitude ?: longitude
    val centerZoom = if (focusCoordinates != null) 17 else baseZoomForRadius(nearbyRadiusMeters)
    val poiMarkersJs = buildPoiMarkersJs(nearbyPois, distanceUnit)

    return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8" />
            <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
            <link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.css" />
            <script src="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.min.js"></script>
            <style>
                html, body {
                    margin: 0;
                    padding: 0;
                    height: 300px;
                    width: 100%;
                    background-color: ${chrome.mapBackground};
                    overflow: hidden;
                }
                #map {
                    width: 100%;
                    height: 300px;
                    background-color: ${chrome.mapBackground};
                }
                .leaflet-container {
                    background-color: ${chrome.mapBackground};
                    width: 100%;
                    height: 300px;
                }
                .leaflet-tile-pane {
                    $tileFilter
                }
                .leaflet-bar a {
                    background-color: ${chrome.zoomButton} !important;
                    color: ${chrome.zoomText} !important;
                    border-bottom: 1px solid ${chrome.zoomBorder} !important;
                }
                .leaflet-bar a:hover {
                    background-color: ${chrome.zoomButtonHover} !important;
                    color: ${chrome.zoomTextHover} !important;
                }
                .leaflet-popup-content-wrapper, .leaflet-popup-tip {
                    background-color: ${chrome.popupBackground} !important;
                    color: ${chrome.popupText} !important;
                    box-shadow: 0 3px 14px rgba(0,0,0,${if (darkChrome) "0.8" else "0.3"}) !important;
                }
                .leaflet-control-attribution {
                    background-color: ${chrome.attributionBackground} !important;
                    color: ${chrome.attributionText} !important;
                }
                .leaflet-control-attribution a {
                    color: ${chrome.attributionLink} !important;
                }
            </style>
        </head>
        <body>
            <div id="map"></div>
            <script>
                window.onerror = function(msg, url, line, col, error) {
                    console.error("JS_ERR: " + msg + " at " + (url || "inline") + ":" + line + ":" + col);
                };
                try {
                    var map = L.map('map').setView([$centerLat, $centerLon], $centerZoom);

                    var tileLayer = L.tileLayer('$tileUrl', {
                        attribution: '$attribution',
                        maxZoom: $maxZoom
                    });

                    tileLayer.on('tileerror', function(e) {
                        console.error("Tile error: " + JSON.stringify(e));
                    });

                    tileLayer.addTo(map);
                    // Search-radius circle so the radius chips and the POI
                    // markers read against the same ground area. Dashed and
                    // faint on purpose — the POI markers stay the focus.
                    if ($nearbyRadiusMeters > 0) {
                        L.circle([$latitude, $longitude], {
                            radius: $nearbyRadiusMeters,
                            color: '#72e0c1',
                            weight: 1.5,
                            opacity: 0.55,
                            dashArray: '6 6',
                            fillColor: '#72e0c1',
                            fillOpacity: 0.05
                        }).addTo(map);
                    }
                    L.marker([$latitude, $longitude]).addTo(map).bindPopup('Location: $latitude, $longitude');
                    $poiMarkersJs

                    setTimeout(function() {
                        map.invalidateSize(true);
                    }, 300);
                } catch (e) {
                    console.error("Leaflet Init Exception: " + e.message);
                }
            </script>
        </body>
        </html>
    """.trimIndent()
}

/**
 * Builds the Leaflet marker JS for the given POIs.
 *
 * Dynamic values pass through two escape layers (see [escapeForJsString] /
 * [escapeForHtml]):
 *  - the marker `title` needs only JS-string escaping — feeding it HTML
 *    entities would display `&amp;` literally in the tooltip;
 *  - the popup body is HTML rendered by Leaflet, so it needs HTML escaping
 *    FIRST, then JS-string escaping for the wrapping literal.
 * The previous single-pass escape mixed the layers up, so a name like
 * `O'Brien & Sons` rendered its entities verbatim in the marker tooltip.
 */
private fun buildPoiMarkersJs(
    pois: List<NearbyPoi>,
    distanceUnit: DistanceUnit = DistanceUnit.METRIC
): String {
    if (pois.isEmpty()) return ""
    return pois.joinToString("\n") { poi ->
        val lat = poi.latitude
        val lon = poi.longitude
        val ratingHtml = poi.rating?.let { r ->
            val count = poi.reviewCount ?: 0
            "<br/>${"★ " + String.format(Locale.US, "%.1f", r)}${(if (count > 0) " ($count)" else "")}"
        } ?: ""
        val hoursHtml = poi.openingHours?.let { h ->
            "<br/>🕒 $h"
        } ?: ""
        val distanceHtml = if (poi.distanceMeters > 0) {
            "<br/>${formatDistance(poi.distanceMeters, distanceUnit, Locale.US)} away"
        } else ""
        val osmLinkHtml = poi.osmUrl?.let { url ->
            "<br/><a href=\"$url\" target=\"_blank\" style=\"color:#72e0c1; text-decoration:none;\">OSM source</a>"
        } ?: ""
        val popupHtml = "<strong>${poi.name}</strong><br/>${poi.category}$ratingHtml$hoursHtml$distanceHtml<br/>$lat, $lon$osmLinkHtml"
        "L.marker([$lat, $lon], { title: '${escapeForJsString(poi.name)}' }).addTo(map)" +
            ".bindPopup('${escapeForJsString(escapeForHtml(popupHtml))}');"
    }
}

private fun openInBrowser(context: Context, lat: Double, lon: Double) {
    val uri = Uri.parse("https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=16/$lat/$lon")
    val browserIntent = Intent(Intent.ACTION_VIEW, uri)
    context.startActivity(browserIntent)
}

/** One-tap share of the current map view: coordinates plus an OpenStreetMap link. */
@Composable
private fun BoxScope.ShareButton(onShareMap: (() -> Unit)?) {
    if (onShareMap == null) return@ShareButton
    IconButton(
        onClick = onShareMap,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(8.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Share,
            contentDescription = stringResource(R.string.share_map_view),
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}