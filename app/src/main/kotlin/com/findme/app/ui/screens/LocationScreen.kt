package com.findme.app.ui.screens

import android.Manifest
import android.content.ClipboardManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Atm
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.findme.app.R
import com.findme.app.data.ErrorMessages
import com.findme.app.data.GeoHackPageExtractor
import com.findme.app.data.GeoHackProviderLinks
import com.findme.app.data.GeoHackReliability
import com.findme.app.data.LocationCoordinates
import com.findme.app.data.LocationRepository
import com.findme.app.data.LocationRepository.PlaceSuggestion
import com.findme.app.data.LocationStore
import com.findme.app.data.SearchHistoryStore
import com.findme.app.data.SearchHistoryEntry
import com.findme.app.data.NearbyPoi
import com.findme.app.data.nearbyCacheMatches
import com.findme.app.data.PlaceInfo
import com.findme.app.data.BookmarkStore
import com.findme.app.data.BookmarkMergeOutcome
import com.findme.app.data.BookmarkedPlace
import com.findme.app.data.DistanceUnit
import com.findme.app.data.filterBookmarks
import com.findme.app.data.formatDistance
import com.findme.app.data.formatPoiRating
import com.findme.app.data.formatSnapshotAge
import com.findme.app.data.googleMapsDirectionsUrl
import com.findme.app.data.isFixStale
import com.findme.app.data.poiDetailRows
import com.findme.app.data.poiDirectionsUrl
import com.findme.app.data.OverpassCenter
import com.findme.app.data.bearingDegrees
import com.findme.app.data.compassDirection
import com.findme.app.data.sortNearbyPois
import com.findme.app.data.bookmarkDistanceAndBearing
import com.findme.app.ui.components.MapView
import com.findme.app.ui.components.PlaceCard
import com.findme.app.ui.components.MapStyle
import com.google.android.gms.location.LocationListener
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlin.coroutines.resume

private val MIN_TOUCH_TARGET = 48.dp

/** NYC demo fallback used when no GPS fix can be obtained at all. */
private const val NYC_FALLBACK_LAT = 40.7128
private const val NYC_FALLBACK_LON = -74.0060

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationScreen(isDarkMode: Boolean) {
    val context = LocalContext.current
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val scope = rememberCoroutineScope()
    val repository = remember { LocationRepository() }

    var location by remember { mutableStateOf<LocationCoordinates?>(null) }
    var placeInfo by remember { mutableStateOf<PlaceInfo?>(null) }
    var nearbyPois by remember { mutableStateOf<List<NearbyPoi>>(emptyList()) }
    var nearbyFromCache by remember { mutableStateOf(false) }
    /** Distinct category-matching POIs found before the display cap; null when unknown. */
    var nearbyTotalMatches by remember { mutableStateOf<Int?>(null) }
    /** Epoch millis the shown cached snapshot was created; null for fresh fetches. */
    var nearbyCachedAtMs by remember { mutableStateOf<Long?>(null) }
    var isPlaceLoading by remember { mutableStateOf(false) }
    var isNearbyLoading by remember { mutableStateOf(false) }
    var focusCoordinates by remember { mutableStateOf<LocationCoordinates?>(null) }
    var placeError by remember { mutableStateOf<String?>(null) }
    var nearbyError by remember { mutableStateOf<String?>(null) }
    var permissionGranted by remember { mutableStateOf(false) }
    /** Tracks the in-flight search job so successive searches cancel the previous one. */
    var searchJob by remember { mutableStateOf<Job?>(null) }
    /** Tracks the in-flight GeoHack-tab fetch job; a newer search cancels it so its (blocking)
     *  result cannot overwrite the providers/loading state of the fresher search. */
    var geoHackJob by remember { mutableStateOf<Job?>(null) }

    var latInput by remember { mutableStateOf("40.7128") }
    var lonInput by remember { mutableStateOf("-74.0060") }
    var placeQuery by remember { mutableStateOf("") }
    var geoHackProviders by remember { mutableStateOf<List<GeoHackProviderLinks>>(emptyList()) }
    var isGeoHackLoading by remember { mutableStateOf(false) }
    var geoHackError by remember { mutableStateOf<String?>(null) }

    var bookmarks by remember { mutableStateOf<List<BookmarkedPlace>>(emptyList()) }
    var bookmarkQuery by remember { mutableStateOf("") }
    /** Active category filter on the Saved tab; "all" means no category filter. */
    var bookmarkCategory by remember { mutableStateOf("all") }
    var distanceUnit by remember { mutableStateOf(DistanceUnit.METRIC) }
    var nearbyRadius by remember { mutableStateOf(500) }
    var nearbyCategory by remember { mutableStateOf("all") }
    var nearbySort by remember { mutableStateOf("distance") } // "distance" or "name"
    var mapStyle by remember { mutableStateOf(MapStyle.AUTO) }
    /** Gates preference writes until launch restore finishes (avoids overwriting saved values with defaults). */
    var prefsRestored by remember { mutableStateOf(false) }
    /** POI whose detail bottom sheet is currently open; null when the sheet is dismissed. */
    var selectedPoi by remember { mutableStateOf<NearbyPoi?>(null) }

    var recentSearches by remember { mutableStateOf<List<SearchHistoryEntry>>(emptyList()) }

    /** Live Nominatim typeahead suggestions for the current place query. */
    var placeSuggestions by remember { mutableStateOf<List<PlaceSuggestion>>(emptyList()) }
    var isSuggestingPlaces by remember { mutableStateOf(false) }

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.tab_location_map),
        stringResource(R.string.tab_geohack),
        stringResource(R.string.tab_saved)
    )

    /**
     * Performs the actual place info, nearby POIs, and GeoHack fetch for the given coordinates.
     * Runs in the caller's coroutine context (should be inside `searchJob`).
     */
    suspend fun performSearchForCoordinates(lat: Double, lon: Double, forceReload: Boolean = false) {
        // Reset states — placeInfo must be cleared so a failed reverse-geocode
        // does not leave a stale place name visible to the user.
        placeInfo = null
        isPlaceLoading = true
        isNearbyLoading = true
        focusCoordinates = null
        isGeoHackLoading = true
        placeError = null
        nearbyError = null
        geoHackError = null
        nearbyTotalMatches = null
        nearbyCachedAtMs = null

        // Await reverse-geocode so history labels and UI stay in sync with the result.
        repository.reverseGeocode(lat, lon, forceReload = forceReload).onSuccess { info ->
            placeInfo = info
        }.onFailure { err ->
            placeError = err.message ?: context.getString(R.string.failed_to_lookup_place)
        }
        isPlaceLoading = false

        // Fetch nearby POIs (falls back to in-memory / DataStore snapshot when Overpass fails)
        nearbyFromCache = false
        repository.getNearbyPois(lat, lon, radiusMeters = nearbyRadius, category = nearbyCategory).onSuccess { result ->
            nearbyPois = result.pois
            nearbyFromCache = result.fromCache
            nearbyTotalMatches = result.totalMatches ?: result.pois.size
            nearbyCachedAtMs = result.cachedAt
            if (!result.fromCache) {
                val snapshot = repository.peekNearbySnapshot()
                if (snapshot != null) {
                    LocationStore.saveNearbySnapshot(snapshot)
                }
            }
        }.onFailure { err ->
            val persisted = LocationStore.loadNearbySnapshot()
            if (persisted != null && nearbyCacheMatches(persisted, lat, lon, nearbyRadius, nearbyCategory)) {
                repository.seedNearbySnapshot(persisted)
                nearbyPois = persisted.pois
                nearbyFromCache = true
                // Replay the fetch-time count when the snapshot carried one;
                // legacy snapshots fall back to the list size.
                nearbyTotalMatches = persisted.totalMatches ?: persisted.pois.size
                nearbyCachedAtMs = persisted.cachedAt
                nearbyError = null
            } else {
                nearbyError = err.message ?: context.getString(R.string.failed_to_load_nearby)
            }
        }
        isNearbyLoading = false

        // Fetch GeoHack providers
        runCatching {
            geoHackProviders = GeoHackPageExtractor.extract(lat, lon)
        }.onFailure { err ->
            geoHackError = err.message ?: context.getString(R.string.failed_to_fetch_geohack)
        }
        isGeoHackLoading = false
    }

    /**
     * Re-fetches Overpass POIs only — no Nominatim reverse-geocode or GeoHack.
     * Used by the Nearby Refresh button, nearby-error Retry, and radius/category chips.
     */
    suspend fun refreshNearbyPois(lat: Double, lon: Double) {
        isNearbyLoading = true
        nearbyError = null
        nearbyFromCache = false
        nearbyTotalMatches = null
        nearbyCachedAtMs = null
        repository.getNearbyPois(lat, lon, radiusMeters = nearbyRadius, category = nearbyCategory).onSuccess { result ->
            nearbyPois = result.pois
            nearbyFromCache = result.fromCache
            nearbyTotalMatches = result.totalMatches ?: result.pois.size
            nearbyCachedAtMs = result.cachedAt
            if (!result.fromCache) {
                val snapshot = repository.peekNearbySnapshot()
                if (snapshot != null) {
                    LocationStore.saveNearbySnapshot(snapshot)
                }
            }
        }.onFailure { err ->
            val persisted = LocationStore.loadNearbySnapshot()
            if (persisted != null && nearbyCacheMatches(persisted, lat, lon, nearbyRadius, nearbyCategory)) {
                repository.seedNearbySnapshot(persisted)
                nearbyPois = persisted.pois
                nearbyFromCache = true
                // Replay the fetch-time count when the snapshot carried one;
                // legacy snapshots fall back to the list size.
                nearbyTotalMatches = persisted.totalMatches ?: persisted.pois.size
                nearbyCachedAtMs = persisted.cachedAt
                nearbyError = null
            } else {
                nearbyError = err.message ?: context.getString(R.string.failed_to_load_nearby)
            }
        }
        isNearbyLoading = false
    }

    /** Cancels any in-flight search and refreshes Overpass POIs for the current location. */
    fun refreshNearbyOnly() {
        val current = location ?: return
        searchJob?.cancel()
        searchJob = scope.launch {
            refreshNearbyPois(current.latitude, current.longitude)
        }
    }

    /** Re-centers the in-app Leaflet map on the given POI. */
    fun focusPoiOnMap(poi: NearbyPoi) {
        focusCoordinates = LocationCoordinates(poi.latitude, poi.longitude)
    }

    /** Opens [poi] in Google Maps when installed, falling back to the OSM browser page. */
    fun openPoiInMaps(poi: NearbyPoi) {
        val geoUri = Uri.parse(
            "geo:${poi.latitude},${poi.longitude}?q=${poi.latitude},${poi.longitude}(${poi.name})"
        )
        val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
        mapIntent.setPackage("com.google.android.apps.maps")
        if (mapIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(mapIntent)
        } else {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(
                        "https://www.openstreetmap.org/?mlat=${poi.latitude}&mlon=${poi.longitude}#map=16/${poi.latitude}/${poi.longitude}"
                    )
                )
            )
        }
    }

    /** Copies the POI coordinates to the clipboard and gives toast feedback. */
    fun copyPoiCoordinates(poi: NearbyPoi) {
        val clip = ClipData.newPlainText(
            "Coordinates ${poi.name}",
            "${String.format(Locale.US, "%.6f", poi.latitude)}, ${String.format(Locale.US, "%.6f", poi.longitude)}"
        )
        clipboardManager.setPrimaryClip(clip)
        Toast.makeText(context, context.getString(R.string.copied_coordinates), Toast.LENGTH_SHORT).show()
    }

    /** Shares the POI details (including OSM source when present) via the system share sheet. */
    fun sharePoi(poi: NearbyPoi) {
        val shareText = buildString {
            appendLine(poi.name)
            appendLine(poi.category)
            appendLine("${String.format(Locale.US, "%.6f", poi.latitude)}, ${String.format(Locale.US, "%.6f", poi.longitude)}")
            appendLine("${formatDistance(poi.distanceMeters, distanceUnit, Locale.US)} away")
            formatPoiRating(poi)?.let { appendLine("Rating: $it") }
            poi.osmUrl?.let { appendLine("OpenStreetMap source: $it") }
            poi.website?.let { appendLine("Website: $it") }
            poi.phone?.let { appendLine("Phone: $it") }
            poi.openingHours?.let { appendLine("Opening hours: $it") }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_poi_title, poi.name)))
    }

    /** Bookmarks the POI and refreshes the Saved tab list. Distinguishes a fresh save from re-saving an already-bookmarked coordinate. */
    fun bookmarkPoi(poi: NearbyPoi) {
        scope.launch {
            val outcome = BookmarkStore.saveBookmark(poi.latitude, poi.longitude, poi.name, poi.category)
            val message = when (outcome) {
                BookmarkMergeOutcome.ADDED -> context.getString(R.string.bookmarked, poi.name)
                BookmarkMergeOutcome.REPLACED_EXISTING -> context.getString(R.string.already_bookmarked, poi.name)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            bookmarks = BookmarkStore.loadBookmarks()
        }
    }

    /** Opens the OSM source page in a browser when [poi] has one. */
    fun openOsmSource(poi: NearbyPoi) {
        poi.osmUrl?.let { url ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    }

    /** Opens the POI's website in a browser when present. */
    fun openPoiWebsite(poi: NearbyPoi) {
        poi.website?.let { url ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    }

    /**
     * Opens turn-by-turn directions to [poi]. Prefers the Google Maps app
     * (deep link pinned to its package, with the current location as origin
     * when known); falls back to the OpenStreetMap directions page in a
     * browser when no maps app is installed.
     */
    fun openPoiDirections(poi: NearbyPoi) {
        val origin = location?.let { it.latitude to it.longitude }
        val gmapsIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse(googleMapsDirectionsUrl(poi.latitude, poi.longitude, origin))
        ).apply { setPackage("com.google.android.apps.maps") }
        if (gmapsIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(gmapsIntent)
        } else {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(poiDirectionsUrl(poi, origin))))
        }
    }

    /**
     * Launches a new search for the given coordinates.
     * If [useGPS] is true, it will request a GPS location and then perform the search with those coordinates.
     * Otherwise, if [lat] and [lon] are provided they will be used; if not, the current `location` state is used.
     * The function ensures the previous `searchJob` is cancelled before starting a new one, and manages the loading/error states.
     */
    fun performSearch(
        useGPS: Boolean = false,
        lat: Double? = null,
        lon: Double? = null,
        forceReload: Boolean = false,
        recordHistory: Boolean = true,
        onDone: (() -> Unit)? = null
    ) {
        searchJob?.cancel()
        // A new search re-fetches GeoHack providers itself; cancel the tab's
        // independent fetch so its stale result cannot overwrite the new one.
        geoHackJob?.cancel()
        searchJob = scope.launch {
            if (useGPS) {
                // Await the GPS fix INSIDE this job so cancelling searchJob also
                // cancels the pending acquisition; a late fix cannot overwrite a
                // newer manual search (regression fixed 2026-12-27).
                val resolution = awaitLocationUpdate(context)
                when (resolution.fallback) {
                    LocationFallback.NONE -> Unit
                    LocationFallback.STALE_LAST_FIX -> Toast.makeText(
                        context,
                        context.getString(R.string.stale_location_toast),
                        Toast.LENGTH_LONG
                    ).show()
                    LocationFallback.DEMO_LOCATION -> Toast.makeText(
                        context,
                        context.getString(R.string.gps_unavailable_toast),
                        Toast.LENGTH_LONG
                    ).show()
                }
                location = LocationCoordinates(resolution.latitude, resolution.longitude)
                latInput = String.format(Locale.US, "%.6f", resolution.latitude)
                lonInput = String.format(Locale.US, "%.6f", resolution.longitude)
                // Persist only real device positions — the NYC demo fallback
                // must not become the user's restored last location on next
                // launch. A flagged-but-stale last fix IS real data: persist
                // it so the next launch at least starts nearby.
                if (resolution.fallback != LocationFallback.DEMO_LOCATION) {
                    LocationStore.saveLastLocation(resolution.latitude, resolution.longitude)
                }
                performSearchForCoordinates(resolution.latitude, resolution.longitude, forceReload)
            } else {
                val targetLat = lat ?: location?.latitude
                val targetLon = lon ?: location?.longitude
                if (targetLat != null && targetLon != null) {
                    // When explicit coordinates are supplied (manual input, bookmark tap,
                    // launch restore), keep the shared `location` state in sync so
                    // radius/category chip changes always use the coordinates currently
                    // displayed instead of a stale previous location.
                    if (lat != null && lon != null) {
                        location = LocationCoordinates(targetLat, targetLon)
                        latInput = String.format(Locale.US, "%.6f", targetLat)
                        lonInput = String.format(Locale.US, "%.6f", targetLon)
                        LocationStore.saveLastLocation(targetLat, targetLon)
                    }
                    // Use provided or current location
                    performSearchForCoordinates(targetLat, targetLon, forceReload)
                    // Persist history after reverse-geocode so chips can show place names.
                    if (recordHistory && lat != null && lon != null) {
                        val label = placeInfo?.displayName
                        SearchHistoryStore.saveSearch(targetLat, targetLon, label = label)
                        recentSearches = SearchHistoryStore.loadSearchHistory()
                    }
                } else {
                    // If no location available, try to parse manual inputs as fallback
                    try {
                        val manualLat = latInput.toDoubleOrNull()
                        val manualLon = lonInput.toDoubleOrNull()
                        if (manualLat != null && manualLon != null) {
                            performSearchForCoordinates(manualLat, manualLon, forceReload)
                        } else {
                            // Show error? Should not be called without valid coordinates.
                        }
                    } catch (e: Exception) {
                        placeError = e.message
                        isPlaceLoading = false
                        isNearbyLoading = false
                    }
                }
            }
        }
    }

    /**
     * Jumps to a live typeahead suggestion: prefills the coordinate fields,
     * records the search in history, and runs the standard follow-up fetch
     * (reverse-geocode + nearby POIs + GeoHack). No second Nominatim name
     * lookup — the suggestion already carries coordinates.
     */
    fun openPlaceSuggestion(suggestion: PlaceSuggestion) {
        val lat = suggestion.lat?.toDoubleOrNull() ?: return
        val lon = suggestion.lon?.toDoubleOrNull() ?: return
        placeSuggestions = emptyList()
        val label = suggestion.displayName?.takeIf { it.isNotBlank() }
        placeQuery = label?.substringBefore(",")?.trim() ?: placeQuery
        searchJob?.cancel()
        geoHackJob?.cancel()
        searchJob = scope.launch {
            isPlaceLoading = true
            isNearbyLoading = true
            placeError = null
            nearbyError = null
            location = LocationCoordinates(lat, lon)
            latInput = String.format(Locale.US, "%.6f", lat)
            lonInput = String.format(Locale.US, "%.6f", lon)
            LocationStore.saveLastLocation(lat, lon)
            SearchHistoryStore.saveSearch(lat, lon, label = label)
            recentSearches = SearchHistoryStore.loadSearchHistory()
            performSearchForCoordinates(lat, lon)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        permissionGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (permissionGranted) {
            performSearch(useGPS = true, forceReload = true)
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.location_permission_denied),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        permissionGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        LocationStore.init(context)
        BookmarkStore.init(context)
        SearchHistoryStore.init(context)

        // Restore persisted preferences and cached snapshot BEFORE the initial
        // search so the very first Overpass fetch uses the user's saved radius,
        // category, sort mode, distance unit, and map style.
        val savedStyle = LocationStore.loadMapStyle()
        // No special cases: every MapStyle label round-trips through the store.
        // loadMapStyle defaults to "Auto" (the app default) when nothing was
        // saved, so an explicitly chosen Standard survives restarts untouched.
        mapStyle = MapStyle.values().firstOrNull { it.label == savedStyle } ?: MapStyle.AUTO
        val savedUnit = LocationStore.loadDistanceUnit()
        distanceUnit = DistanceUnit.values().firstOrNull { it.name == savedUnit } ?: DistanceUnit.METRIC
        nearbyRadius = LocationStore.loadNearbyRadius()
        nearbyCategory = LocationStore.loadNearbyCategory()
        nearbySort = LocationStore.loadNearbySortMode()
        LocationStore.loadNearbySnapshot()?.let { repository.seedNearbySnapshot(it) }
        prefsRestored = true

        // Initial load of bookmarks and search history
        bookmarks = BookmarkStore.loadBookmarks()
        recentSearches = SearchHistoryStore.loadSearchHistory()

        // Restore last searched coordinate from persistent storage
        val saved = LocationStore.loadLastLocation()
        if (saved != null && placeInfo == null) {
            val lat = saved.first
            val lon = saved.second
            latInput = String.format(Locale.US, "%.6f", lat)
            lonInput = String.format(Locale.US, "%.6f", lon)
            performSearch(lat = lat, lon = lon)
        }
    }

    // Persist map style changes across restarts (after restore only)
    LaunchedEffect(mapStyle, prefsRestored) {
        if (!prefsRestored) return@LaunchedEffect
        scope.launch {
            LocationStore.saveMapStyle(mapStyle.label)
        }
    }

    // Persist distance unit preference across restarts (after restore only)
    LaunchedEffect(distanceUnit, prefsRestored) {
        if (!prefsRestored) return@LaunchedEffect
        scope.launch {
            LocationStore.saveDistanceUnit(distanceUnit.name)
        }
    }

    // Persist nearby preferences across restarts (after restore only)
    LaunchedEffect(nearbyRadius, nearbyCategory, nearbySort, prefsRestored) {
        if (!prefsRestored) return@LaunchedEffect
        scope.launch {
            LocationStore.saveNearbyRadius(nearbyRadius)
            LocationStore.saveNearbyCategory(nearbyCategory)
            LocationStore.saveNearbySortMode(nearbySort)
        }
    }

    // Live typeahead: re-run on every keystroke (the previous effect cancels,
    // which also cancels the in-flight Nominatim request). Debounce 450 ms;
    // Nominatim requests are additionally throttled to its 1 req/s ToS inside
    // the repository. Failures are silent — typeahead never raises an error
    // card.
    LaunchedEffect(placeQuery) {
        val query = placeQuery.trim()
        if (query.length < 3) {
            placeSuggestions = emptyList()
            isSuggestingPlaces = false
            return@LaunchedEffect
        }
        delay(450)
        isSuggestingPlaces = true
        placeSuggestions = emptyList()
        repository.searchPlaceSuggestions(query).onSuccess { suggestions ->
            placeSuggestions = suggestions
        }
        isSuggestingPlaces = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                val tabA11y = stringResource(R.string.tab_a11y, title)
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) },
                    modifier = Modifier.semantics { contentDescription = tabA11y }
                )
            }
        }

        when (selectedTab) {
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Button(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                locationPermissionLauncher.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
                                )
                            } else {
                                performSearch(useGPS = true)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        enabled = !isPlaceLoading && !isNearbyLoading
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = stringResource(R.string.get_gps_location_desc))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isPlaceLoading || isNearbyLoading) stringResource(R.string.locating) else stringResource(R.string.get_gps_location))
                    }

                    // Place-name + manual coordinate search
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                stringResource(R.string.search_by_place_name),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedTextField(
                                value = placeQuery,
                                onValueChange = { placeQuery = it },
                                label = { Text(stringResource(R.string.place_or_address)) },
                                placeholder = { Text(stringResource(R.string.place_example)) },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    val query = placeQuery.trim()
                                    if (query.length < 3) {
                                        placeError = context.getString(R.string.place_search_too_short)
                                        nearbyError = null
                                        return@Button
                                    }
                                    searchJob?.cancel()
                                    searchJob = scope.launch {
                                        isPlaceLoading = true
                                        isNearbyLoading = true
                                        placeError = null
                                        nearbyError = null
                                        repository.searchPlace(query).onSuccess { info ->
                                            placeInfo = info
                                            location = info.coordinates
                                            latInput = String.format(Locale.US, "%.6f", info.coordinates.latitude)
                                            lonInput = String.format(Locale.US, "%.6f", info.coordinates.longitude)
                                            LocationStore.saveLastLocation(
                                                info.coordinates.latitude,
                                                info.coordinates.longitude
                                            )
                                            SearchHistoryStore.saveSearch(
                                                info.coordinates.latitude,
                                                info.coordinates.longitude,
                                                label = info.displayName
                                            )
                                            recentSearches = SearchHistoryStore.loadSearchHistory()
                                            performSearchForCoordinates(
                                                info.coordinates.latitude,
                                                info.coordinates.longitude
                                            )
                                        }.onFailure { err ->
                                            placeError = err.message ?: context.getString(R.string.place_search_failed)
                                            isPlaceLoading = false
                                            isNearbyLoading = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isPlaceLoading && !isNearbyLoading
                            ) {
                                Text(stringResource(R.string.search_place))
                            }

                            // Live typeahead suggestions: tap one to jump there
                            // directly (coordinates already known, no re-lookup).
                            if (placeSuggestions.isNotEmpty() || isSuggestingPlaces) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        stringResource(R.string.suggestions),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                    if (isSuggestingPlaces) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                placeSuggestions.forEach { suggestion ->
                                    val label = suggestion.displayName?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.unknown_place)
                                    val suggestionA11y = stringResource(R.string.search_suggestion, label)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp)
                                            .clickable { openPlaceSuggestion(suggestion) }
                                            .padding(vertical = 4.dp)
                                            .semantics {
                                                contentDescription = suggestionA11y
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Place,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            suggestion.type?.takeIf { it.isNotBlank() }?.let { type ->
                                                Text(
                                                    text = type.replace('_', ' '),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.outline
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()

                            Text(
                                stringResource(R.string.or_search_custom_coordinates),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = latInput,
                                    onValueChange = { latInput = it },
                                    label = { Text(stringResource(R.string.lat_label)) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = lonInput,
                                    onValueChange = { lonInput = it },
                                    label = { Text(stringResource(R.string.lon_label)) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                            Button(
                                onClick = {
                                    val validationError = ErrorMessages.validateCoordinates(latInput, lonInput)
                                    if (validationError != null) {
                                        placeError = validationError
                                        nearbyError = null
                                        isPlaceLoading = false
                                        isNearbyLoading = false
                                    } else {
                                        val lat = latInput.toDoubleOrNull()
                                        val lon = lonInput.toDoubleOrNull()
                                        if (lat != null && lon != null) {
                                            performSearch(lat = lat, lon = lon)
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isPlaceLoading && !isNearbyLoading
                            ) {
                                Text(stringResource(R.string.search_coordinates_load_pois))
                            }
                        }
                    }

                    // Recent Searches — tap a chip to re-search those coordinates.
                    if (recentSearches.isNotEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        stringResource(R.string.recent_searches),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    val clearAllA11y = stringResource(R.string.clear_recent_searches)
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                SearchHistoryStore.clearSearchHistory()
                                                recentSearches = emptyList()
                                            }
                                        },
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier.height(24.dp).semantics {
                                            contentDescription = clearAllA11y
                                        }
                                    ) {
                                        Text(stringResource(R.string.clear_all), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    recentSearches.forEach { entry ->
                                        val lat = String.format(Locale.US, "%.6f", entry.latitude)
                                        val lon = String.format(Locale.US, "%.6f", entry.longitude)
                                        val label = recentSearchChipLabel(entry)
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                latInput = lat
                                                lonInput = lon
                                                performSearch(lat = entry.latitude, lon = entry.longitude)
                                            },
                                            label = {
                                                Text(
                                                    label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isPlaceLoading || isNearbyLoading) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(100.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    placeError?.let { err ->
                        ErrorCard(
                            title = stringResource(R.string.place_lookup_error),
                            message = err,
                            onRetry = {
                                performSearch(forceReload = true)
                            }
                        )
                    }

                    nearbyError?.let { err ->
                        ErrorCard(
                            title = stringResource(R.string.nearby_pois_error),
                            message = err,
                            onRetry = { refreshNearbyOnly() }
                        )
                    }

                    // Anchor on `location` rather than `placeInfo` so a Nominatim
                    // hiccup (reverse-geocode failed or still loading) cannot
                    // hide the map and the POI list that Overpass just fetched.
                    val mapCenter = placeInfo?.coordinates ?: location
                    if (mapCenter != null) {
                    placeInfo?.let { info ->
                        PlaceCard(placeInfo = info, onBookmarkSaved = {
                            scope.launch {
                                bookmarks = BookmarkStore.loadBookmarks()
                            }
                        })
                        }
                        MapView(
                            latitude = mapCenter.latitude,
                            longitude = mapCenter.longitude,
                            isDarkMode = isDarkMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .requiredHeight(300.dp),
                            nearbyPois = nearbyPois,
                            nearbyRadiusMeters = nearbyRadius,
                            focusCoordinates = focusCoordinates,
                            initialMapStyle = mapStyle,
                            onMapStyleChange = { mapStyle = it },
                            distanceUnit = distanceUnit,
                            onShareMap = {
                                val lat = mapCenter.latitude
                                val lon = mapCenter.longitude
                                val shareText = buildString {
                                    placeInfo?.displayName?.let { appendLine(it) }
                                    appendLine("Decimal: ${String.format(Locale.US, "%.6f", lat)}, ${String.format(Locale.US, "%.6f", lon)}")
                                    appendLine("https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=16/$lat/$lon")
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_map_view)))
                            }
                        )

                        val nearbyCategories = listOf(
                            "all" to stringResource(R.string.category_all),
                            "food" to stringResource(R.string.category_food),
                            "transit" to stringResource(R.string.category_transit),
                            "pharmacy" to stringResource(R.string.category_pharmacy),
                            "grocery" to stringResource(R.string.category_grocery),
                            "hospital" to stringResource(R.string.category_hospital),
                            "parking" to stringResource(R.string.category_parking),
                            "atm" to stringResource(R.string.category_atm),
                            "leisure" to stringResource(R.string.category_leisure)
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        stringResource(R.string.nearby_objects_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { refreshNearbyOnly() },
                                        enabled = location != null && !isNearbyLoading,
                                        modifier = Modifier.size(MIN_TOUCH_TARGET)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = stringResource(R.string.refresh_nearby),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                if (nearbyFromCache) {
                                    Text(
                                        // Age comes from the snapshot's own timestamp; fall
                                        // back to the plain banner when it is somehow missing.
                                        nearbyCachedAtMs?.let { cachedAt ->
                                            stringResource(
                                                R.string.cached_results_banner_age,
                                                formatSnapshotAge(cachedAt, System.currentTimeMillis())
                                            )
                                        } ?: stringResource(R.string.cached_results_banner),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                                val totalMatches = nearbyTotalMatches
                                if (nearbyPois.isNotEmpty() && totalMatches != null &&
                                    totalMatches >= nearbyPois.size
                                ) {
                                    Text(
                                        if (totalMatches > nearbyPois.size) {
                                            stringResource(
                                                R.string.nearby_results_truncated,
                                                nearbyPois.size,
                                                totalMatches
                                            )
                                        } else {
                                            stringResource(R.string.nearby_results_total, totalMatches)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                DistanceUnitToggle(
                                    selected = distanceUnit,
                                    onSelect = { distanceUnit = it }
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Rural-friendly presets included (4 km / 10 km);
                                    // the repository caps radii at 50..10000 m.
                                    NEARBY_RADIUS_PRESETS.forEach { radius ->
                                        FilterChip(
                                            selected = nearbyRadius == radius,
                                            onClick = {
                                                nearbyRadius = radius
                                                refreshNearbyOnly()
                                            },
                                            label = {
                                                Text(
                                                    if (radius >= 1000) {
                                                        stringResource(R.string.radius_km, radius / 1000)
                                                    } else {
                                                        stringResource(R.string.radius_m, radius)
                                                    }
                                                )
                                            }
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        stringResource(R.string.sort_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    listOf(
                                        "distance" to stringResource(R.string.sort_by_distance),
                                        "name" to stringResource(R.string.sort_by_name),
                                        "rating" to stringResource(R.string.sort_by_rating)
                                    ).forEach { (value, label) ->
                                        FilterChip(
                                            selected = nearbySort == value,
                                            onClick = {
                                                nearbySort = value
                                            },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    nearbyCategories.forEach { (value, label) ->
                                        FilterChip(
                                            selected = nearbyCategory == value,
                                            onClick = {
                                                nearbyCategory = value
                                                refreshNearbyOnly()
                                            },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                                if (nearbyPois.isEmpty() && !isNearbyLoading && nearbyError == null) {
                                    // One-tap recovery: step the radius to the next preset, or —
                                    // at the maximum radius — clear the category filter instead.
                                    val widerRadius = NEARBY_RADIUS_PRESETS.firstOrNull { it > nearbyRadius }
                                    val (actionLabel, onAction) = when {
                                        widerRadius != null ->
                                            stringResource(R.string.try_wider_radius) to {
                                                nearbyRadius = widerRadius
                                                refreshNearbyOnly()
                                            }
                                        nearbyCategory != "all" ->
                                            stringResource(R.string.try_all_categories) to {
                                                nearbyCategory = "all"
                                                refreshNearbyOnly()
                                            }
                                        else -> null to null
                                    }
                                    EmptyStateCard(
                                        title = stringResource(R.string.no_nearby_places_found),
                                        message = stringResource(R.string.no_nearby_places_hint),
                                        icon = Icons.Filled.Place,
                                        contentDescription = stringResource(R.string.no_nearby_places_found),
                                        actionLabel = actionLabel,
                                        onAction = onAction
                                    )
                                } else {
                                    val originLat = location?.latitude ?: 0.0
                                    val originLon = location?.longitude ?: 0.0
                                    val sortedPois = sortNearbyPois(nearbyPois, nearbySort)
                                    sortedPois.forEach { poi ->
                                        PoiRow(
                                            poi = poi,
                                            context = context,
                                            distanceUnit = distanceUnit,
                                            originLatitude = originLat,
                                            originLongitude = originLon,
                                            onPoiClick = {
                                                focusPoiOnMap(poi)
                                            },
                                            onDetailsClick = {
                                                selectedPoi = poi
                                            },
                                            onOpenInMaps = {
                                                openPoiInMaps(poi)
                                            },
                                            onCopyCoordinates = {
                                                copyPoiCoordinates(poi)
                                            },
                                            onSharePoi = {
                                                sharePoi(poi)
                                            },
                                            onBookmarkPoi = {
                                                bookmarkPoi(poi)
                                            },
                                            onOpenOsmSource = if (poi.osmUrl != null) {
                                                { openOsmSource(poi) }
                                            } else {
                                                null
                                            },
                                            onOpenWebsite = if (poi.website != null) {
                                                { openPoiWebsite(poi) }
                                            } else {
                                                null
                                            }
                                        )
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                    }
                                }
                            }
                        }
                    }
                    selectedPoi?.let { poi ->
                        PoiDetailBottomSheet(
                            poi = poi,
                            distanceUnit = distanceUnit,
                            origin = location?.let { it.latitude to it.longitude },
                            onDismiss = { selectedPoi = null },
                            onFocusOnMap = { focusPoiOnMap(poi) },
                            onOpenInMaps = { openPoiInMaps(poi) },
                            onDirections = { openPoiDirections(poi) },
                            onCopyCoordinates = { copyPoiCoordinates(poi) },
                            onSharePoi = { sharePoi(poi) },
                            onBookmarkPoi = { bookmarkPoi(poi) },
                            onOpenWebsite = if (poi.website != null) {
                                { openPoiWebsite(poi) }
                            } else {
                                null
                            },
                            onOpenOsmSource = if (poi.osmUrl != null) {
                                { openOsmSource(poi) }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
            1 -> {
                // GeoHack DB Tab - Crash-Proof Masonry Tiled Grid with Fetch Button Requirement
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                stringResource(R.string.geohack_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = latInput,
                                    onValueChange = { latInput = it },
                                    label = { Text(stringResource(R.string.latitude_label)) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = lonInput,
                                    onValueChange = { lonInput = it },
                                    label = { Text(stringResource(R.string.longitude_label)) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                            Button(
                                onClick = {
                                    // Each tap starts a fresh fetch and cancels the previous one.
                                    // `extract` blocks on OkHttp until done even after cancellation,
                                    // so stale results are suppressed with isActive checks below.
                                    geoHackJob?.cancel()
                                    geoHackJob = scope.launch {
                                        isGeoHackLoading = true
                                        geoHackError = null
                                        try {
                                            val validationError = ErrorMessages.validateCoordinates(latInput, lonInput)
                                            if (validationError != null) {
                                                if (currentCoroutineContext().isActive) {
                                                    geoHackError = validationError
                                                }
                                            } else {
                                                val lat = latInput.toDoubleOrNull()!!
                                                val lon = lonInput.toDoubleOrNull()!!
                                                val providers = GeoHackPageExtractor.extract(lat, lon)
                                                // A newer search may have superseded this request while the
                                                // blocking HTTP call ran — never overwrite its state.
                                                if (!currentCoroutineContext().isActive) return@launch
                                                geoHackProviders = providers
                                            }
                                        } catch (e: Exception) {
                                            if (!currentCoroutineContext().isActive) return@launch
                                            geoHackError = e.message ?: context.getString(R.string.failed_to_fetch_geohack)
                                        } finally {
                                            if (currentCoroutineContext().isActive) isGeoHackLoading = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isGeoHackLoading
                            ) {
                                Text(if (isGeoHackLoading) stringResource(R.string.querying_geohack) else stringResource(R.string.fetch_geohack))
                            }
                            geoHackError?.let {
                                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (geoHackProviders.isEmpty()) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Box(modifier = Modifier.padding(32.dp).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(
                                    stringResource(R.string.geohack_empty_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    } else {
                        Text(
                            stringResource(R.string.geohack_providers_count, geoHackProviders.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )

                        // Distribute providers into 3 masonry columns
                        val col0 = mutableListOf<GeoHackProviderLinks>()
                        val col1 = mutableListOf<GeoHackProviderLinks>()
                        val col2 = mutableListOf<GeoHackProviderLinks>()
                        val colHeights = intArrayOf(0, 0, 0)

                        geoHackProviders.forEach { provider ->
                            val weight = 1 + provider.map.size + provider.satellite.size + provider.other.size
                            val minCol = colHeights.indices.minByOrNull { colHeights[it] } ?: 0
                            colHeights[minCol] += weight
                            when (minCol) {
                                0 -> col0.add(provider)
                                1 -> col1.add(provider)
                                else -> col2.add(provider)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                col0.forEach { provider ->
                                    ProviderCard(provider, context)
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                col1.forEach { provider ->
                                    ProviderCard(provider, context)
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                col2.forEach { provider ->
                                    ProviderCard(provider, context)
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(32.dp))
                }
            }
            2 -> {
                // Saved Bookmarks Tab
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (bookmarks.isEmpty()) {
                        EmptyStateCard(
                            title = stringResource(R.string.no_saved_places_yet),
                            message = stringResource(R.string.no_saved_places_yet_hint),
                            icon = Icons.Filled.BookmarkBorder,
                            contentDescription = stringResource(R.string.no_saved_places),
                            actionLabel = stringResource(R.string.search_a_place),
                            onAction = { selectedTab = 0 }
                        )
                    } else {
                        val bookmarkCategories = remember(bookmarks) {
                            bookmarks.mapNotNull { it.category?.trim() }
                                .filter { it.isNotEmpty() }
                                .distinct()
                                .sortedBy { it.lowercase(Locale.US) }
                        }
                        // A deleted bookmark can make the selected filter vanish; reset to "all".
                        LaunchedEffect(bookmarkCategories) {
                            if (bookmarkCategory != "all" && bookmarkCategory !in bookmarkCategories) {
                                bookmarkCategory = "all"
                            }
                        }
                        val visibleBookmarks = filterBookmarks(
                            bookmarks,
                            bookmarkQuery,
                            category = if (bookmarkCategory == "all") null else bookmarkCategory
                        )
                        Text(
                            stringResource(R.string.saved_places_count, visibleBookmarks.size, bookmarks.size),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = bookmarkQuery,
                            onValueChange = { bookmarkQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.filter_saved_places)) },
                            singleLine = true,
                            trailingIcon = {
                                if (bookmarkQuery.isNotBlank()) {
                                    TextButton(onClick = { bookmarkQuery = "" }) { Text(stringResource(R.string.clear)) }
                                }
                            }
                        )
                        if (bookmarkCategories.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = bookmarkCategory == "all",
                                    onClick = { bookmarkCategory = "all" },
                                    label = { Text(stringResource(R.string.category_all)) }
                                )
                                bookmarkCategories.forEach { category ->
                                    FilterChip(
                                        selected = bookmarkCategory == category,
                                        onClick = { bookmarkCategory = category },
                                        label = { Text(category) }
                                    )
                                }
                            }
                        }
                        if (visibleBookmarks.isEmpty()) {
                            EmptyStateCard(
                                title = if (bookmarkQuery.isBlank() && bookmarkCategory == "all") {
                                    stringResource(R.string.no_saved_places)
                                } else {
                                    stringResource(R.string.no_matches)
                                },
                                message = when {
                                    bookmarkQuery.isBlank() ->
                                        stringResource(R.string.no_bookmarks_hint)
                                    bookmarkCategory == "all" -> stringResource(R.string.no_places_match_filter)
                                    else -> stringResource(R.string.no_places_match_category, bookmarkCategory)
                                },
                                icon = Icons.Filled.BookmarkBorder,
                                contentDescription = stringResource(R.string.no_matching_bookmarks)
                            )
                        } else {
                            visibleBookmarks.forEach { bookmark ->
                                BookmarkRow(
                                    bookmark = bookmark,
                                    context = context,
                                    distanceUnit = distanceUnit,
                                    origin = location?.let { it.latitude to it.longitude },
                                    onBookmarkClick = {
                                        // Fill fields, switch to Location tab, and search immediately.
                                        latInput = String.format(Locale.US, "%.6f", bookmark.latitude)
                                        lonInput = String.format(Locale.US, "%.6f", bookmark.longitude)
                                        location = LocationCoordinates(bookmark.latitude, bookmark.longitude)
                                        selectedTab = 0
                                        performSearch(lat = bookmark.latitude, lon = bookmark.longitude)
                                    },
                                    onCopyCoordinates = {
                                        val coords = "${String.format(Locale.US, "%.6f", bookmark.latitude)}, ${String.format(Locale.US, "%.6f", bookmark.longitude)}"
                                        val clip = ClipData.newPlainText("Coordinates", coords)
                                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
                                        Toast.makeText(context, context.getString(R.string.copied_coordinates), Toast.LENGTH_SHORT).show()
                                    },
                                    onShare = {
                                        val shareText = buildString {
                                            bookmark.name?.let { appendLine(it) }
                                            appendLine("Coordinates: ${String.format(Locale.US, "%.6f", bookmark.latitude)}, ${String.format(Locale.US, "%.6f", bookmark.longitude)}")
                                            bookmark.category?.let { appendLine("Category: $it") }
                                        }
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_bookmark)))
                                    },
                                    onDelete = {
                                        scope.launch {
                                            BookmarkStore.removeBookmark(bookmark.latitude, bookmark.longitude)
                                            bookmarks = BookmarkStore.loadBookmarks()
                                        }
                                    }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Nearby-radius presets offered by the radius chips, ascending. The empty
 * state's "try a wider radius" action steps to the next entry in this list
 * (falling back to a category reset once the maximum is reached).
 */
private val NEARBY_RADIUS_PRESETS = listOf(250, 500, 1000, 2000, 4000, 10000)

/**
 * Visually-rich empty-state card: soft circular icon background, bold title,
 * supporting message, and an optional call-to-action button.
 */
@Composable
private fun EmptyStateCard(
    title: String,
    message: String,
    icon: ImageVector,
    contentDescription: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Soft circular background behind the icon
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f), CircleShape)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

/**
 * A composable that shows an error card with a retry button.
 */
@Composable
private fun ErrorCard(title: String, message: String, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Button(
                onClick = onRetry,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(stringResource(R.string.retry))
            }
        }
    }
}

/**
 * How [LocationResolution] arrived at its coordinates; drives caller toasts
 * and persistence:
 *  - [NONE] — genuine fresh or still-current fix; persist it as last location.
 *  - [STALE_LAST_FIX] — a real last-known fix older than [GPS_FIX_STALE_MS]
 *    was reused because a fresh acquisition failed; toast that the position
 *    may be outdated, but it IS real device data, so persist it.
 *  - [DEMO_LOCATION] — the NYC demo fallback; toast transparency and never
 *    persist (the fake location must not restore on next launch).
 */
private enum class LocationFallback { NONE, STALE_LAST_FIX, DEMO_LOCATION }

private data class LocationResolution(
    val latitude: Double,
    val longitude: Double,
    val fallback: LocationFallback = LocationFallback.NONE
)

/**
 * Awaits a location fix via FusedLocationProviderClient, staying INSIDE the
 * caller's coroutine so cancelling `searchJob` also cancels a pending GPS
 * acquisition — a late fix can no longer overwrite a newer manual search.
 *
 * Resolution order (the screen never stays stuck loading):
 *  1. Last known location (8 s budget) — instant on most devices. A fix
 *     older than [GPS_FIX_STALE_MS] is not trusted as "current" (it could be
 *     from another city/timezone), so a fresh acquisition is attempted.
 *  2. A freshly requested high-accuracy fix (10 s budget) — covers first
 *     launch / cleared location data when `lastLocation` is null. Updates
 *     are removed on timeout or cancellation so they never leak.
 *  3. If a stale last-known fix exists and the fresh acquisition fails, the
 *     stale fix is returned flagged [LocationFallback.STALE_LAST_FIX] — a
 *     slightly old real position beats the NYC demo. Only when no last fix
 *     exists at all does the [LocationFallback.DEMO_LOCATION] fallback
 *     apply, so the caller can toast and skip persisting the fake location.
 */
private suspend fun awaitLocationUpdate(
    context: Context
): LocationResolution {
    if (ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) != PackageManager.PERMISSION_GRANTED
    ) {
        return LocationResolution(NYC_FALLBACK_LAT, NYC_FALLBACK_LON, LocationFallback.DEMO_LOCATION)
    }
    val fused = LocationServices.getFusedLocationProviderClient(context)

    // 1) Last-known location — the fast path.
    val last = withTimeoutOrNull(8_000L) {
        suspendCancellableCoroutine<Location?> { continuation ->
            fused.lastLocation
                .addOnSuccessListener { continuation.resume(it) }
                .addOnFailureListener { continuation.resume(null) }
        }
    }
    if (last != null) {
        val ageMs = System.currentTimeMillis() - last.time
        if (!isFixStale(ageMs)) {
            return LocationResolution(last.latitude, last.longitude, LocationFallback.NONE)
        }
        // Stale cached fix (e.g. from another city/timezone) — try a fresh
        // high-accuracy acquisition first; the stale fix stays in scope as
        // the fallback below if that acquisition fails.
    }

    // 2) No usable last fix (or it is stale) — actively request a fresh one
    //    instead of falling back to the demo location immediately.
    val fresh = try {
        withTimeoutOrNull(10_000L) {
            suspendCancellableCoroutine<Location?> { continuation ->
                var resumed = false
                val request = LocationRequest.create()
                    .setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY)
                    .setInterval(1_000L)
                // Holder so the listener can deregister itself without a
                // forward reference to itself.
                var listener: LocationListener? = null
                listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        if (resumed) return
                        resumed = true
                        // First fix is enough — stop the stream.
                        runCatching { listener?.let { fused.removeLocationUpdates(it) } }
                        continuation.resume(location)
                    }
                }
                val registered = runCatching {
                    fused.requestLocationUpdates(request, listener, null)
                }
                if (registered.isSuccess) {
                    continuation.invokeOnCancellation {
                        runCatching { listener?.let { fused.removeLocationUpdates(it) } }
                    }
                } else {
                    // Could not register updates (e.g. play services missing) —
                    // bail out of the wait now instead of stalling to timeout.
                    if (!resumed) continuation.resume(null)
                }
            }
        }
    } catch (e: Exception) {
        null // Play-services failure mid-acquisition: degrade, never crash.
    }
    if (fresh != null) return LocationResolution(fresh.latitude, fresh.longitude, LocationFallback.NONE)

    // 3) No fresh fix — reuse the stale last-known fix when one exists
    //    (real device data, flagged so the UI can say "may be outdated"),
    //    otherwise the demo location so loading never hangs.
    return if (last != null) {
        LocationResolution(last.latitude, last.longitude, LocationFallback.STALE_LAST_FIX)
    } else {
        LocationResolution(NYC_FALLBACK_LAT, NYC_FALLBACK_LON, LocationFallback.DEMO_LOCATION)
    }
}

/** Prefer a short place label on recent-search chips; fall back to coordinates. */
private fun recentSearchChipLabel(entry: SearchHistoryEntry): String {
    val named = entry.label?.trim().orEmpty()
    if (named.isNotEmpty()) {
        val short = named.substringBefore(',').trim().ifEmpty { named }
        return if (short.length <= 28) short else short.take(27) + "…"
    }
    return String.format(Locale.US, "%.4f, %.4f", entry.latitude, entry.longitude)
}

/** Returns a category icon for common OSM POI amenity/shop/tourism values. */
private fun poiIconFor(category: String): androidx.compose.ui.graphics.vector.ImageVector = when (category.lowercase()) {
    "restaurant", "fast_food", "cafe", "bar", "pub" -> Icons.Filled.Restaurant
    "hospital", "clinic", "doctors", "pharmacy" -> Icons.Filled.LocalHospital
    "parking" -> Icons.Filled.LocalParking
    "fuel", "gas" -> Icons.Filled.LocalGasStation
    "atm", "bank" -> Icons.Filled.Atm
    "school", "university", "college" -> Icons.Filled.School
    "shop", "supermarket", "convenience" -> Icons.Filled.ShoppingBag
    else -> Icons.Filled.Place
}

@Composable
private fun ProviderCard(provider: GeoHackProviderLinks, context: Context) {
    val reliabilityColor = when (provider.reliability) {
        GeoHackReliability.HIGH -> Color(0xFF4CAF50)  // green
        GeoHackReliability.MEDIUM -> Color(0xFFFFC107) // amber
        GeoHackReliability.LOW -> Color(0xFFF44336) // red
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = provider.provider,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                // Reliability chip
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(reliabilityColor)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = provider.reliability.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            // Source name if different from provider? we already used provider name, but can add if needed
            if (provider.sourceName != provider.provider) {
                Text(
                    text = provider.sourceName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val allLinks = provider.map + provider.satellite + provider.other
            allLinks.forEach { link ->
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url))
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = link.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarkRow(
    bookmark: BookmarkedPlace,
    context: Context,
    distanceUnit: DistanceUnit,
    /** Current location used to show distance + compass bearing to the bookmark; null hides the line. */
    origin: Pair<Double, Double>?,
    onBookmarkClick: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onBookmarkClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (bookmark.category != null) poiIconFor(bookmark.category) else Icons.Filled.Place,
            contentDescription = stringResource(
                R.string.category_label,
                bookmark.category ?: stringResource(R.string.category_placeholder)
            ),
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        // Built in the composable context because a plain `semantics {}`
        // block cannot call stringResource.
        val bookmarkA11y = stringResource(
            R.string.bookmark_a11y_prefix,
            bookmark.name ?: stringResource(R.string.unnamed_place)
        ) +
            (bookmark.category?.let { stringResource(R.string.category_a11y, it) } ?: "") +
            (origin?.let { (oLat, oLon) ->
                bookmarkDistanceAndBearing(oLat, oLon, bookmark)?.let { (d, b) ->
                    stringResource(
                        R.string.distance_bearing_a11y,
                        formatDistance(d, distanceUnit, Locale.US),
                        compassDirection(b)
                    )
                } ?: ""
            } ?: "")
        Column(
            modifier = Modifier.weight(1f).semantics {
                contentDescription = bookmarkA11y
            }
        ) {
            Text(
                text = bookmark.name ?: stringResource(R.string.unnamed_place),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                append(String.format(Locale.US, "%.6f, %.6f", bookmark.latitude, bookmark.longitude))
                bookmark.category?.let { append(" • $it") }
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            origin?.let { (originLat, originLon) ->
                bookmarkDistanceAndBearing(originLat, originLon, bookmark)?.let { (distance, bearing) ->
                    Text(
                        text = stringResource(
                            R.string.away_bearing,
                            formatDistance(distance, distanceUnit, Locale.US),
                            compassDirection(bearing)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        IconButton(onClick = onCopyCoordinates, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
            Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy_coordinates), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onShare, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
            Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share_bookmark), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_bookmark), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun DistanceUnitToggle(selected: DistanceUnit, onSelect: (DistanceUnit) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.distances_label), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(8.dp))
        Row(modifier = Modifier.width(150.dp)) {
            Button(
                onClick = { onSelect(DistanceUnit.METRIC) },
                modifier = Modifier.weight(1f),
                colors = if (selected == DistanceUnit.METRIC) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else ButtonDefaults.buttonColors()
            ) {
                Text(stringResource(R.string.metric))
            }
            Spacer(modifier = Modifier.width(4.dp))
            Button(
                onClick = { onSelect(DistanceUnit.IMPERIAL) },
                modifier = Modifier.weight(1f),
                colors = if (selected == DistanceUnit.IMPERIAL) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else ButtonDefaults.buttonColors()
            ) {
                Text(stringResource(R.string.imperial))
            }
        }
    }
}

@Composable
private fun PoiRow(
    poi: NearbyPoi,
    context: Context,
    distanceUnit: DistanceUnit,
    originLatitude: Double,
    originLongitude: Double,
    onPoiClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onOpenInMaps: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onSharePoi: () -> Unit,
    onBookmarkPoi: () -> Unit,
    onOpenOsmSource: (() -> Unit)? = null,
    /** Opens the POI's website; present only when the POI carries a website tag. */
    onOpenWebsite: (() -> Unit)? = null
) {
    val rowA11y = stringResource(R.string.open_details_for, poi.name)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onDetailsClick)
            .semantics { contentDescription = rowA11y },
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = poiIconFor(poi.category),
                    contentDescription = stringResource(R.string.category_label, poi.category),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = poi.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.weight(1f))
                formatPoiRating(poi)?.let { ratingLabel ->
                    Text(
                        text = ratingLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                poi.openingHours?.let {
                    Text(
                        text = "• $it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text =
                    "${poi.category} • ${formatDistance(poi.distanceMeters, distanceUnit, Locale.US)} • ${compassDirection(bearingDegrees(originLatitude, originLongitude, poi.latitude, poi.longitude))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            // Extended POI details pulled from OSM tags (phone, wheelchair, cuisine).
            // The website is shown as a tappable button below, not plain text.
            val extraDetails = buildString {
                poi.phone?.let { append("Phone: $it • ") }
                poi.wheelchair?.let { append("Wheelchair: $it • ") }
                poi.cuisine?.let { append("Cuisine: $it") }
            }.trimEnd(' ', '•')
            if (extraDetails.isNotEmpty()) {
                Text(
                    text = extraDetails,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Clickable source/website links (only when the POI carries them).
            if (onOpenOsmSource != null || onOpenWebsite != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    onOpenOsmSource?.let {
                        TextButton(
                            onClick = it,
                            contentPadding = PaddingValues(start = 4.dp, top = 0.dp, end = 8.dp, bottom = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text(
                                stringResource(R.string.osm_source),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    onOpenWebsite?.let {
                        TextButton(
                            onClick = it,
                            contentPadding = PaddingValues(start = 4.dp, top = 0.dp, end = 8.dp, bottom = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text(
                                stringResource(R.string.website),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
        Row(
            // NOTE: do NOT merge this row's descendants into an empty semantics node —
            // that erases each button's contentDescription from TalkBack traversal.
            // Each IconButton carries its own label (Focus on map / Open in external
            // maps / Bookmark <name> / Copy coordinates / Share <name>).
            modifier = Modifier
                .wrapContentSize(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPoiClick,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.Place,
                    contentDescription = stringResource(R.string.focus_on_map),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onOpenInMaps,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInNew,
                    contentDescription = stringResource(R.string.open_in_external_maps),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onBookmarkPoi,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.BookmarkBorder,
                    contentDescription = stringResource(R.string.bookmark_desc, poi.name),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onCopyCoordinates,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.copy_coordinates),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onSharePoi,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.share_desc, poi.name),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun PoiDetailBottomSheet(
    poi: NearbyPoi,
    distanceUnit: DistanceUnit,
    origin: Pair<Double, Double>?,
    onDismiss: () -> Unit,
    onFocusOnMap: () -> Unit,
    onOpenInMaps: () -> Unit,
    /** Opens turn-by-turn directions to this POI (Google Maps app, OSM fallback). */
    onDirections: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onSharePoi: () -> Unit,
    onBookmarkPoi: () -> Unit,
    onOpenWebsite: (() -> Unit)? = null,
    onOpenOsmSource: (() -> Unit)? = null
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = poiIconFor(poi.category),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = poi.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = poi.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                IconButton(onClick = onFocusOnMap, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
                    Icon(
                        imageVector = Icons.Filled.Place,
                        contentDescription = stringResource(R.string.focus_on_map_desc, poi.name),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            origin?.let { (originLat, originLon) ->
                Text(
                    text = stringResource(
                        R.string.away_bearing,
                        formatDistance(poi.distanceMeters, distanceUnit, Locale.US),
                        compassDirection(
                            bearingDegrees(
                                originLat,
                                originLon,
                                poi.latitude,
                                poi.longitude
                            )
                        )
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            formatPoiRating(poi)?.let { ratingLabel ->
                Text(
                    text = stringResource(R.string.rating_label, ratingLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val details = poiDetailRows(poi)
            details.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(120.dp)
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (onOpenWebsite != null || onOpenOsmSource != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    onOpenWebsite?.let {
                        OutlinedButton(onClick = it, modifier = Modifier.height(40.dp)) {
                            Text(stringResource(R.string.open_website))
                        }
                    }
                    onOpenOsmSource?.let {
                        OutlinedButton(onClick = it, modifier = Modifier.height(40.dp)) {
                            Text(stringResource(R.string.osm_source))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onFocusOnMap, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.focus_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onOpenInMaps, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.maps_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onDirections, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.directions_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onBookmarkPoi, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.BookmarkBorder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.bookmark_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onCopyCoordinates, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.copy_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onSharePoi, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.share_button), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
