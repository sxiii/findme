package com.findme.app.ui.screens

import android.Manifest
import android.content.ClipboardManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flag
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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.findme.app.data.ErrorMessages
import com.findme.app.data.GeoHackPageExtractor
import com.findme.app.data.GeoHackProviderLinks
import com.findme.app.data.GeoHackReliability
import com.findme.app.data.LocationCoordinates
import com.findme.app.data.LocationRepository
import com.findme.app.data.LocationStore
import com.findme.app.data.SearchHistoryStore
import com.findme.app.data.SearchHistoryEntry
import com.findme.app.data.NearbyPoi
import com.findme.app.data.nearbyCacheMatches
import com.findme.app.data.PlaceInfo
import com.findme.app.data.BookmarkStore
import com.findme.app.data.BookmarkedPlace
import com.findme.app.data.DistanceUnit
import com.findme.app.data.filterBookmarks
import com.findme.app.data.formatDistance
import com.findme.app.data.formatCacheAge
import com.findme.app.data.OverpassCenter
import com.findme.app.data.bearingDegrees
import com.findme.app.data.compassDirection
import com.findme.app.data.sortNearbyPois
import com.findme.app.data.bookmarkDistanceAndBearing
import com.findme.app.data.toggleNearbyPoiBookmark
import com.findme.app.data.buildStalePoiReport
import com.findme.app.data.buildPoiShareText
import com.findme.app.data.accessibilitySummary
import com.findme.app.data.nearbyResultsAccessibilitySummary
import com.findme.app.data.formatOpeningHoursLabel
import com.findme.app.ui.components.MapView
import com.findme.app.ui.components.PlaceCard
import com.findme.app.ui.components.MapStyle
import com.google.android.gms.location.LocationServices
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val MIN_TOUCH_TARGET = 48.dp

/** Safely opens a nearby POI in Google Maps or an OpenStreetMap browser fallback. */
private fun launchPoiMap(context: Context, poi: NearbyPoi): Boolean {
    val geoUri = Uri.parse(
        "geo:${poi.latitude},${poi.longitude}?q=${poi.latitude},${poi.longitude}(${Uri.encode(poi.name)})"
    )
    val mapIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
        setPackage("com.google.android.apps.maps")
    }
    return runCatching {
        if (mapIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(mapIntent)
            true
        } else {
            val browserIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(
                    "https://www.openstreetmap.org/?mlat=${poi.latitude}&mlon=${poi.longitude}" +
                        "#map=16/${poi.latitude}/${poi.longitude}"
                )
            )
            if (browserIntent.resolveActivity(context.packageManager) == null) {
                Toast.makeText(context, "No map application available", Toast.LENGTH_SHORT).show()
                false
            } else {
                context.startActivity(browserIntent)
                true
            }
        }
    }.getOrElse {
        Toast.makeText(context, "Unable to open maps", Toast.LENGTH_SHORT).show()
        false
    }
}

/** Safely opens the exact OpenStreetMap source record for a nearby POI. */
private fun launchPoiSource(context: Context, osmUrl: String): Boolean = runCatching {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(osmUrl))
    if (intent.resolveActivity(context.packageManager) == null) {
        Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show()
        false
    } else {
        context.startActivity(intent)
        true
    }
}.getOrElse {
    Toast.makeText(context, "Unable to open source", Toast.LENGTH_SHORT).show()
    false
}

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
    var isPlaceLoading by remember { mutableStateOf(false) }
    var isNearbyLoading by remember { mutableStateOf(false) }
    var focusCoordinates by remember { mutableStateOf<LocationCoordinates?>(null) }
    var placeError by remember { mutableStateOf<String?>(null) }
    var nearbyError by remember { mutableStateOf<String?>(null) }
    var permissionGranted by remember { mutableStateOf(false) }
    /** Tracks the in-flight search job so successive searches cancel the previous one. */
    var searchJob by remember { mutableStateOf<Job?>(null) }

    var latInput by remember { mutableStateOf("40.7128") }
    var lonInput by remember { mutableStateOf("-74.0060") }
    var placeQuery by remember { mutableStateOf("") }
    var geoHackProviders by remember { mutableStateOf<List<GeoHackProviderLinks>>(emptyList()) }
    var isGeoHackLoading by remember { mutableStateOf(false) }
    var geoHackError by remember { mutableStateOf<String?>(null) }

    var bookmarks by remember { mutableStateOf<List<BookmarkedPlace>>(emptyList()) }
    var bookmarkQuery by remember { mutableStateOf("") }
    var distanceUnit by remember { mutableStateOf(DistanceUnit.METRIC) }
    var nearbyRadius by remember { mutableStateOf(500) }
    var nearbyCategory by remember { mutableStateOf("all") }
    var nearbySort by remember { mutableStateOf("distance") } // "distance" or "name"
    var offlineOnly by remember { mutableStateOf(false) }
    var mapStyle by remember { mutableStateOf(MapStyle.AUTO) }
    /** Gates preference writes until launch restore finishes (avoids overwriting saved values with defaults). */
    var prefsRestored by remember { mutableStateOf(false) }
    var showClearBookmarksDialog by remember { mutableStateOf(false) }
    var showClearRecentSearchesDialog by remember { mutableStateOf(false) }

    var recentSearches by remember { mutableStateOf<List<SearchHistoryEntry>>(emptyList()) }

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Location & Map", "GeoHack DB", "Saved")

    /**
     * Performs the actual place info, nearby POIs, and GeoHack fetch for the given coordinates.
     * Runs in the caller's coroutine context (should be inside `searchJob`).
     */
    suspend fun performSearchForCoordinates(lat: Double, lon: Double, forceReload: Boolean = false) {
        // Reset states
        isPlaceLoading = true
        isNearbyLoading = true
        focusCoordinates = null
        isGeoHackLoading = true
        placeError = null
        nearbyError = null
        geoHackError = null

        // Await reverse-geocode so history labels and UI stay in sync with the result.
        repository.reverseGeocode(lat, lon, forceReload = forceReload).onSuccess { info ->
            placeInfo = info
        }.onFailure { err ->
            placeError = err.message ?: "Failed to look up this place"
        }
        isPlaceLoading = false

        // Fetch nearby POIs (falls back to in-memory / DataStore snapshot when Overpass fails)
        nearbyFromCache = false
        repository.getNearbyPois(lat, lon, radiusMeters = nearbyRadius, category = nearbyCategory).onSuccess { result ->
            nearbyPois = result.pois
            nearbyFromCache = result.fromCache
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
                nearbyError = null
            } else {
                nearbyError = err.message ?: "Failed to load nearby places"
            }
        }
        isNearbyLoading = false

        // Fetch GeoHack providers
        runCatching {
            geoHackProviders = GeoHackPageExtractor.extract(lat, lon)
        }.onFailure { err ->
            geoHackError = err.message ?: "Failed to fetch GeoHack DB"
        }
        isGeoHackLoading = false
    }

    /**
     * Re-fetches Overpass POIs only — no Nominatim reverse-geocode or GeoHack.
     * Used by the Nearby Refresh button, nearby-error Retry, and radius/category chips.
     */
    suspend fun refreshNearbyPois(
        lat: Double,
        lon: Double,
        radiusMeters: Int = nearbyRadius,
        category: String = nearbyCategory
    ) {
        isNearbyLoading = true
        nearbyError = null
        nearbyFromCache = false
        repository.getNearbyPois(lat, lon, radiusMeters = radiusMeters, category = category).onSuccess { result ->
            nearbyPois = result.pois
            nearbyFromCache = result.fromCache
            if (!result.fromCache) {
                val snapshot = repository.peekNearbySnapshot()
                if (snapshot != null) {
                    LocationStore.saveNearbySnapshot(snapshot)
                }
            }
        }.onFailure { err ->
            val persisted = LocationStore.loadNearbySnapshot()
            if (persisted != null && nearbyCacheMatches(persisted, lat, lon, radiusMeters, category)) {
                repository.seedNearbySnapshot(persisted)
                nearbyPois = persisted.pois
                nearbyFromCache = true
                nearbyError = null
            } else {
                nearbyError = err.message ?: "Failed to load nearby places"
            }
        }
        isNearbyLoading = false
    }

    /** Loads a matching saved POI snapshot without making any network request. */
    suspend fun loadNearbyOfflineOnly(
        lat: Double,
        lon: Double,
        radiusMeters: Int = nearbyRadius,
        category: String = nearbyCategory
    ) {
        isNearbyLoading = true
        nearbyError = null
        val snapshot = LocationStore.loadNearbySnapshot()
        if (snapshot != null && nearbyCacheMatches(snapshot, lat, lon, radiusMeters, category)) {
            repository.seedNearbySnapshot(snapshot)
            nearbyPois = snapshot.pois
            nearbyFromCache = true
        } else {
            nearbyPois = emptyList()
            nearbyFromCache = false
            nearbyError = "No offline results saved for this location, radius, and category."
        }
        isNearbyLoading = false
    }

    /** Cancels any in-flight search and refreshes Overpass POIs for the current location. */
    fun refreshNearbyOnly(radiusMeters: Int = nearbyRadius, category: String = nearbyCategory) {
        val current = location ?: return
        searchJob?.cancel()
        searchJob = scope.launch {
            if (offlineOnly) {
                loadNearbyOfflineOnly(current.latitude, current.longitude, radiusMeters, category)
            } else {
                refreshNearbyPois(current.latitude, current.longitude, radiusMeters, category)
            }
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
        searchJob = scope.launch {
            if (useGPS) {
                // Request GPS and then search with those coordinates
                requestLocationUpdate(context, scope) { glat, glon, usedFallback ->
                    if (usedFallback) {
                        Toast.makeText(
                            context,
                            "GPS unavailable — showing New York City as a demo location.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    scope.launch {
                        location = LocationCoordinates(glat, glon)
                        latInput = String.format(Locale.US, "%.6f", glat)
                        lonInput = String.format(Locale.US, "%.6f", glon)
                        LocationStore.saveLastLocation(glat, glon)
                        performSearchForCoordinates(glat, glon, forceReload)
                    }
                }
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
                "Location permission denied. Enable it in Settings or search coordinates manually.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        permissionGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        // Restore last searched coordinate from persistent storage
        LocationStore.init(context)
        val saved = LocationStore.loadLastLocation()
        if (saved != null && placeInfo == null) {
            val lat = saved.first
            val lon = saved.second
            latInput = String.format(Locale.US, "%.6f", lat)
            lonInput = String.format(Locale.US, "%.6f", lon)
            performSearch(lat = lat, lon = lon)
        }
        BookmarkStore.init(context)
        SearchHistoryStore.init(context)
        // initial load
        bookmarks = BookmarkStore.loadBookmarks()
        recentSearches = SearchHistoryStore.loadSearchHistory()
        // Restore persisted map style and distance unit before enabling preference writes.
        // Legacy "Standard" followed system dark tiles; migrate those installs to Auto.
        scope.launch {
            val savedStyle = LocationStore.loadMapStyle()
            mapStyle = when (savedStyle) {
                "Standard" -> MapStyle.AUTO
                else -> MapStyle.values().firstOrNull { it.label == savedStyle } ?: MapStyle.AUTO
            }
            val savedUnit = LocationStore.loadDistanceUnit()
            distanceUnit = DistanceUnit.values().firstOrNull { it.name == savedUnit } ?: DistanceUnit.METRIC
            offlineOnly = LocationStore.loadOfflineOnly()
            LocationStore.loadNearbySnapshot()?.let { repository.seedNearbySnapshot(it) }
            prefsRestored = true
        }
    }

    // Persist map style changes across restarts (after restore only)
    LaunchedEffect(mapStyle, prefsRestored) {
        if (!prefsRestored) return@LaunchedEffect
        scope.launch {
            LocationStore.saveMapStyle(mapStyle.label)
        }
    }

    // Persist distance unit preference across restarts
    LaunchedEffect(distanceUnit, prefsRestored) {
        if (!prefsRestored) return@LaunchedEffect
        scope.launch {
            LocationStore.saveDistanceUnit(distanceUnit.name)
        }
    }

    // Persist offline mode preference across restarts
    LaunchedEffect(offlineOnly, prefsRestored) {
        if (!prefsRestored) return@LaunchedEffect
        scope.launch {
            LocationStore.saveOfflineOnly(offlineOnly)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title) },
                    modifier = Modifier.semantics {
                        contentDescription = "$title tab, ${if (selectedTab == index) "selected" else "not selected"}"
                    }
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
                            if (
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                ) != PackageManager.PERMISSION_GRANTED &&
                                ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                ) != PackageManager.PERMISSION_GRANTED
                            ) {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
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
                        Icon(Icons.Filled.MyLocation, contentDescription = "Get GPS location")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isPlaceLoading || isNearbyLoading) "Locating..." else "Get GPS Location")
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
                                "Search by place name",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedTextField(
                                value = placeQuery,
                                onValueChange = { placeQuery = it },
                                label = { Text("Place or address") },
                                placeholder = { Text("e.g. Times Square") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                trailingIcon = {
                                    if (placeQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { placeQuery = "" },
                                            modifier = Modifier.semantics {
                                                contentDescription = "Clear place search"
                                            }
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = null)
                                        }
                                    }
                                }
                            )
                            Button(
                                onClick = {
                                    val query = placeQuery.trim()
                                    if (query.length < 3) {
                                        placeError = "Enter at least 3 characters to search by place name."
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
                                            placeError = err.message ?: "Place search failed"
                                            isPlaceLoading = false
                                            isNearbyLoading = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isPlaceLoading && !isNearbyLoading
                            ) {
                                Text("Search Place")
                            }

                            HorizontalDivider()

                            Text(
                                "Or search custom coordinates",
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
                                    label = { Text("Lat") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    trailingIcon = {
                                        if (latInput.isNotEmpty()) {
                                            IconButton(
                                                onClick = { latInput = "" },
                                                modifier = Modifier.semantics {
                                                    contentDescription = "Clear latitude"
                                                }
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = null)
                                            }
                                        }
                                    }
                                )
                                OutlinedTextField(
                                    value = lonInput,
                                    onValueChange = { lonInput = it },
                                    label = { Text("Lon") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    trailingIcon = {
                                        if (lonInput.isNotEmpty()) {
                                            IconButton(
                                                onClick = { lonInput = "" },
                                                modifier = Modifier.semantics {
                                                    contentDescription = "Clear longitude"
                                                }
                                            ) {
                                                Icon(Icons.Filled.Delete, contentDescription = null)
                                            }
                                        }
                                    }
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
                                Text("Search Coordinates & Load POIs")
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
                                        "Recent Searches",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    TextButton(
                                        onClick = { showClearRecentSearchesDialog = true },
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier.height(24.dp).semantics {
                                            contentDescription = "Clear all recent searches"
                                        }
                                    ) {
                                        Text("Clear All", style = MaterialTheme.typography.labelSmall)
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
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = {
                                                        scope.launch {
                                                            SearchHistoryStore.removeSearch(entry.latitude, entry.longitude)
                                                            recentSearches = SearchHistoryStore.loadSearchHistory()
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .semantics {
                                                            contentDescription = "Remove recent search $label"
                                                        }
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Delete,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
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
                            title = "Place lookup error",
                            message = err,
                            onRetry = {
                                performSearch(forceReload = true)
                            }
                        )
                    }

                    nearbyError?.let { err ->
                        ErrorCard(
                            title = "Nearby POIs error",
                            message = err,
                            onRetry = { refreshNearbyOnly() }
                        )
                    }

                    placeInfo?.let { info ->
                        PlaceCard(placeInfo = info, onBookmarkSaved = {
                            scope.launch {
                                bookmarks = BookmarkStore.loadBookmarks()
                            }
                        })
                        MapView(
                            latitude = info.coordinates.latitude,
                            longitude = info.coordinates.longitude,
                            isDarkMode = isDarkMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .requiredHeight(300.dp),
                            nearbyPois = nearbyPois,
                            focusCoordinates = focusCoordinates,
                            initialMapStyle = mapStyle,
                            onMapStyleChange = { mapStyle = it },
                            onShareMap = {
                                val lat = info.coordinates.latitude
                                val lon = info.coordinates.longitude
                                val shareText = buildString {
                                    appendLine(info.displayName)
                                    appendLine("Decimal: ${String.format(Locale.US, "%.6f", lat)}, ${String.format(Locale.US, "%.6f", lon)}")
                                    appendLine("https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=16/$lat/$lon")
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                launchShareIntent(context, "Share map view", shareText)
                            }
                        )

                        val nearbyCategories = listOf(
                            "all" to "All",
                            "food" to "Food",
                            "transit" to "Transit",
                            "pharmacy" to "Pharmacy",
                            "grocery" to "Grocery",
                            "hospital" to "Hospital",
                            "parking" to "Parking",
                            "atm" to "ATM",
                            "leisure" to "Leisure"
                        )
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics {
                                    contentDescription = nearbyResultsAccessibilitySummary(
                                        nearbyPois.size,
                                        nearbyRadius,
                                        nearbyCategory,
                                        nearbyFromCache
                                    )
                                },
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
                                        "Nearby Objects & POIs (OpenStreetMap)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { refreshNearbyOnly() },
                                        enabled = location != null && !isNearbyLoading && !offlineOnly,
                                        modifier = Modifier.size(MIN_TOUCH_TARGET)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = "Refresh nearby places from the network",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Offline mode", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            if (offlineOnly) "Use the saved POI snapshot only"
                                            else "Allow network refresh when needed",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = offlineOnly,
                                        onCheckedChange = { enabled ->
                                            offlineOnly = enabled
                                            val current = location
                                            if (current != null) {
                                                searchJob?.cancel()
                                                searchJob = scope.launch {
                                                    if (enabled) {
                                                        loadNearbyOfflineOnly(current.latitude, current.longitude)
                                                    } else {
                                                        refreshNearbyPois(current.latitude, current.longitude)
                                                    }
                                                }
                                            }
                                        },
                                        enabled = location != null,
                                        modifier = Modifier.semantics {
                                            contentDescription = "Offline mode, ${if (offlineOnly) "on" else "off"}"
                                        }
                                    )
                                }
                                if (nearbyFromCache) {
                                    val cachedAt = repository.peekNearbySnapshot()?.cachedAt
                                    val age = cachedAt?.let { formatCacheAge(it) } ?: "unknown age"
                                    Text(
                                        "Offline mode: showing cached results ($age) — Overpass unreachable",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.semantics {
                                            contentDescription = "Offline mode. Showing cached nearby results, $age, because the map service is unreachable."
                                        }
                                    )
                                }
                                DistanceUnitToggle(
                                    selected = distanceUnit,
                                    onSelect = { distanceUnit = it }
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val radiusOptions = listOf(250, 500, 1000, 2000)
                                    radiusOptions.forEach { radius ->
                                        val radiusLabel = if (radius >= 1000) "${radius / 1000} km" else "${radius} m"
                                        FilterChip(
                                            selected = nearbyRadius == radius,
                                            onClick = {
                                                nearbyRadius = radius
                                                refreshNearbyOnly(
                                                    radiusMeters = radius,
                                                    category = nearbyCategory
                                                )
                                            },
                                            modifier = Modifier.semantics {
                                                contentDescription = "Search radius $radiusLabel, ${if (nearbyRadius == radius) "selected" else "not selected"}"
                                            },
                                            label = { Text(radiusLabel) }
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
                                                refreshNearbyOnly(
                                                    radiusMeters = nearbyRadius,
                                                    category = value
                                                )
                                            },
                                            modifier = Modifier.semantics {
                                                contentDescription = "Nearby category $label, ${if (nearbyCategory == value) "selected" else "not selected"}"
                                            },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .semantics {
                                            contentDescription = accessibilitySummary(nearbyRadius, nearbyCategory, nearbySort)
                                        },
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf("distance" to "By distance", "name" to "By name").forEach { (value, label) ->
                                        FilterChip(
                                            selected = nearbySort == value,
                                            onClick = { nearbySort = value },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                                if (nearbyPois.isEmpty() && !isNearbyLoading) {
                                    EmptyStateCard(
                                        message = "No nearby POIs found for this radius and category.",
                                        icon = Icons.Filled.Place,
                                        contentDescription = "No nearby places"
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
                                            bookmarks = bookmarks,
                                            nearbyFromCache = nearbyFromCache,
                                            onPoiClick = {
                                                // Re-center the in-app map on the tapped POI.
                                                // External maps open only via the dedicated map-open action.
                                                focusCoordinates = LocationCoordinates(poi.latitude, poi.longitude)
                                            },
                                            onOpenInMaps = {
                                                launchPoiMap(context, poi)
                                            },
                                            onCopyCoordinates = {
                                                val clip = ClipData.newPlainText(
                                                    "Coordinates ${poi.name}",
                                                    "${String.format(Locale.US, "%.6f", poi.latitude)}, ${String.format(Locale.US, "%.6f", poi.longitude)}"
                                                )
                                                clipboardManager.setPrimaryClip(clip)
                                                Toast.makeText(context, "Copied coordinates", Toast.LENGTH_SHORT).show()
                                            },
                                            onSharePoi = {
                                                val shareText = buildPoiShareText(poi, distanceUnit, Locale.US)
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                                }
                                                launchShareIntent(context, "Share ${poi.name}", shareText)
                                            },
                                            onReportPoi = {
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, buildStalePoiReport(poi))
                                                }
                                                launchShareIntent(context, "Report ${poi.name}", buildStalePoiReport(poi))
                                            },
                                            onBookmarkPoi = {
                                                scope.launch {
                                                    if (toggleNearbyPoiBookmark(poi, bookmarks)) {
                                                        BookmarkStore.removeBookmark(poi.latitude, poi.longitude)
                                                        Toast.makeText(context, "Removed ${poi.name} bookmark", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        BookmarkStore.saveBookmark(poi.latitude, poi.longitude, poi.name, poi.category)
                                                        Toast.makeText(context, "Bookmarked ${poi.name}", Toast.LENGTH_SHORT).show()
                                                    }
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
                                "GeoHack DB Coordinate Query",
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
                                    label = { Text("Latitude") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = lonInput,
                                    onValueChange = { lonInput = it },
                                    label = { Text("Longitude") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        isGeoHackLoading = true
                                        geoHackError = null
                                        try {
                                            val validationError = ErrorMessages.validateCoordinates(latInput, lonInput)
                                            if (validationError != null) {
                                                geoHackError = validationError
                                            } else {
                                                val lat = latInput.toDoubleOrNull()!!
                                                val lon = lonInput.toDoubleOrNull()!!
                                                geoHackProviders = GeoHackPageExtractor.extract(lat, lon)
                                            }
                                        } catch (e: Exception) {
                                            geoHackError = e.message ?: "Failed to fetch GeoHack DB"
                                        } finally {
                                            isGeoHackLoading = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isGeoHackLoading
                            ) {
                                Text(if (isGeoHackLoading) "Querying GeoHack DB..." else "Fetch GeoHack DB")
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
                                    "Tap 'Fetch GeoHack DB' above to load map links.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    } else {
                        Text(
                            "GeoHack DB (${geoHackProviders.size} Providers)",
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
                            message = "No bookmarks saved yet.\nTap the bookmark icon on a place to save it here.",
                            icon = Icons.Filled.BookmarkBorder,
                            contentDescription = "No saved bookmarks"
                        )
                    } else {
                        val visibleBookmarks = filterBookmarks(bookmarks, bookmarkQuery)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Saved Places (${visibleBookmarks.size}/${bookmarks.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (bookmarks.isNotEmpty()) {
                                TextButton(
                                    onClick = { showClearBookmarksDialog = true },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.height(24.dp).semantics {
                                        contentDescription = "Clear all saved bookmarks"
                                    }
                                ) {
                                    Text("Clear All", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = bookmarkQuery,
                            onValueChange = { bookmarkQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Filter saved places") },
                            singleLine = true,
                            trailingIcon = {
                                if (bookmarkQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = { bookmarkQuery = "" },
                                        modifier = Modifier.semantics {
                                            contentDescription = "Clear saved places filter"
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = null
                                        )
                                    }
                                }
                            }
                        )
                        if (visibleBookmarks.isEmpty()) {
                            EmptyStateCard(
                                message = if (bookmarkQuery.isBlank()) {
                                    "No bookmarks saved yet."
                                } else {
                                    "No saved places match your filter."
                                },
                                icon = Icons.Filled.BookmarkBorder,
                                contentDescription = "No matching bookmarks"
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
                                        Toast.makeText(context, "Copied coordinates", Toast.LENGTH_SHORT).show()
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
                                        launchShareIntent(context, "Share bookmark", shareText)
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

    if (showClearRecentSearchesDialog) {
        AlertDialog(
            onDismissRequest = { showClearRecentSearchesDialog = false },
            title = { Text("Clear recent searches?") },
            text = { Text("This will permanently remove all recent search locations.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearRecentSearchesDialog = false
                        scope.launch {
                            SearchHistoryStore.clearSearchHistory()
                            recentSearches = emptyList()
                        }
                    }
                ) { Text("Clear all") }
            },
            dismissButton = {
                TextButton(onClick = { showClearRecentSearchesDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showClearBookmarksDialog = false },
            title = { Text("Clear saved places?") },
            text = { Text("This will permanently remove all saved bookmarks.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearBookmarksDialog = false
                        scope.launch {
                            BookmarkStore.clearAll()
                            bookmarks = BookmarkStore.loadBookmarks()
                        }
                    }
                ) { Text("Clear all") }
            },
            dismissButton = {
                TextButton(onClick = { showClearBookmarksDialog = false }) { Text("Cancel") }
            }
        )
    }
}

/** Safely opens the Android text-share chooser when a target app is available. */
private fun launchShareIntent(context: Context, chooserTitle: String, text: String): Boolean {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    return try {
        if (intent.resolveActivity(context.packageManager) == null) {
            Toast.makeText(context, "No app available to share this", Toast.LENGTH_SHORT).show()
            return false
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
        true
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app available to share this", Toast.LENGTH_SHORT).show()
        false
    } catch (_: RuntimeException) {
        Toast.makeText(context, "Unable to open sharing", Toast.LENGTH_SHORT).show()
        false
    }
}

@Composable
private fun EmptyStateCard(
    message: String,
    icon: ImageVector,
    contentDescription: String,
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
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.outline
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center
            )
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
                Text("Retry")
            }
        }
    }
}

private fun requestLocationUpdate(
    context: Context,
    scope: CoroutineScope,
    onLocation: (Double, Double, Boolean) -> Unit
) {
    scope.launch {
        try {
            val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
            val hasLocationPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            if (hasLocationPermission) {
                fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                    if (location != null) {
                        onLocation(location.latitude, location.longitude, false)
                    } else {
                        // No last location known — fall back to a default so the
                        // screen never stays stuck in a loading state.
                        onLocation(40.7128, -74.0060, true) // Fallback to NYC for demo
                    }
                }.addOnFailureListener {
                    onLocation(40.7128, -74.0060, true) // Fallback
                }
            } else {
                onLocation(40.7128, -74.0060, true) // Permission not granted: fallback
            }
        } catch (e: Exception) {
            onLocation(40.7128, -74.0060, true) // Fallback
        }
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

/** Returns a category icon for common OSM POI amenity/shop/tourism/leisure values. */
private fun poiIconFor(category: String): androidx.compose.ui.graphics.vector.ImageVector = when (category.lowercase()) {
    "restaurant", "fast_food", "cafe", "bar", "pub" -> Icons.Filled.Restaurant
    "hospital", "clinic", "doctors", "pharmacy" -> Icons.Filled.LocalHospital
    "parking" -> Icons.Filled.LocalParking
    "fuel", "gas" -> Icons.Filled.LocalGasStation
    "atm", "bank" -> Icons.Filled.Atm
    "school", "university", "college" -> Icons.Filled.School
    "shop", "supermarket", "convenience" -> Icons.Filled.ShoppingBag
    "park", "playground", "cinema", "theatre", "gym", "stadium" -> Icons.Filled.Place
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
    val bookmarkDescription = buildString {
        append("Bookmark: ${bookmark.name ?: "Unnamed place"}. ")
        append(bookmark.category?.let { "Category $it. " } ?: "")
        origin?.let { (oLat, oLon) -> 
            bookmarkDistanceAndBearing(oLat, oLon, bookmark)?.let { (d, b) -> 
                append("${formatDistance(d, distanceUnit, Locale.US)} away, bearing ${compassDirection(b)}. ")
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onBookmarkClick).padding(vertical = 8.dp)
            .semantics { contentDescription = bookmarkDescription },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (bookmark.category != null) poiIconFor(bookmark.category) else Icons.Filled.Place,
            contentDescription = "Category ${bookmark.category ?: "Place"}",
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = bookmark.name ?: "Unnamed place",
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
                        text = "${formatDistance(distance, distanceUnit, Locale.US)} away • ${compassDirection(bearing)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        IconButton(onClick = onCopyCoordinates, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy coordinates", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onShare, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
            Icon(Icons.Filled.Share, contentDescription = "Share bookmark", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
            Icon(Icons.Filled.Delete, contentDescription = "Delete bookmark", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun DistanceUnitToggle(selected: DistanceUnit, onSelect: (DistanceUnit) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Distances", style = MaterialTheme.typography.labelSmall,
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
                Text("Metric")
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
                Text("Imperial")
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
    bookmarks: List<BookmarkedPlace>,
    nearbyFromCache: Boolean,
    onPoiClick: () -> Unit,
    onOpenInMaps: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onSharePoi: () -> Unit,
    onReportPoi: () -> Unit,
    onBookmarkPoi: () -> Unit
) {
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val bearing = bearingDegrees(originLatitude, originLongitude, poi.latitude, poi.longitude)
    val isBookmarked = bookmarks.any { it.latitude == poi.latitude && it.longitude == poi.longitude }
    val poiDescription = buildString {
        append("Nearby place: ${poi.name}. ")
        append("${poi.category}. ")
        append("${formatDistance(poi.distanceMeters, distanceUnit, Locale.US)} away, bearing ${compassDirection(bearing)}. ")
        poi.openingHours?.let {
            formatOpeningHoursLabel(it).takeIf(String::isNotEmpty)?.let { label -> append("$label. ") }
        }
        if (nearbyFromCache) append("Cached result — Overpass unreachable. ")
        if (isBookmarked) append("Bookmarked. ") else append("Not bookmarked. ")
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onPoiClick)
                    .clearAndSetSemantics {
                        contentDescription = poiDescription
                        onClick(label = "Focus ${poi.name} on map") {
                            onPoiClick()
                            true
                        }
                    }
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = poiIconFor(poi.category),
                    contentDescription = "Category ${poi.category}",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = poi.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.weight(1f))
                poi.openingHours?.let { hours ->
                    val hoursLabel = formatOpeningHoursLabel(hours)
                    if (hoursLabel.isNotEmpty()) {
                        Text(
                            text = hoursLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Text(
                text =
                    "${poi.category} • ${formatDistance(poi.distanceMeters, distanceUnit, Locale.US)} • ${compassDirection(bearingDegrees(originLatitude, originLongitude, poi.latitude, poi.longitude))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPoiClick,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.Place,
                    contentDescription = "Focus ${poi.name} on map",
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
                    contentDescription = "Open ${poi.name} in external maps",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onReportPoi,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.Flag,
                    contentDescription = "Report outdated data for ${poi.name}",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onBookmarkPoi,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    contentDescription = if (isBookmarked) "Remove ${poi.name} bookmark" else "Bookmark ${poi.name}",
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
                    contentDescription = "Copy ${poi.name} coordinates",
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
                    contentDescription = "Share ${poi.name}",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            poi.osmUrl?.let { osmUrl ->
                IconButton(
                    onClick = { launchPoiSource(context, osmUrl) },
                    modifier = Modifier.size(MIN_TOUCH_TARGET)
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = "Open ${poi.name} OpenStreetMap source",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}