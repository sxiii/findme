package com.findme.app.ui.screens

import android.Manifest
import android.content.ClipboardManager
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
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Atm
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.findme.app.data.GeoHackPageExtractor
import com.findme.app.data.GeoHackProviderLinks
import com.findme.app.data.GeoHackReliability
import com.findme.app.data.LocationCoordinates
import com.findme.app.data.LocationRepository
import com.findme.app.data.LocationStore
import com.findme.app.data.NearbyPoi
import com.findme.app.data.PlaceInfo
import com.findme.app.data.BookmarkStore
import com.findme.app.data.BookmarkedPlace
import com.findme.app.data.DistanceUnit
import com.findme.app.data.filterBookmarks
import com.findme.app.data.formatDistance
import com.findme.app.data.OverpassCenter
import com.findme.app.ui.components.MapView
import com.findme.app.ui.components.PlaceCard
import com.google.android.gms.location.LocationServices
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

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
    var isPlaceLoading by remember { mutableStateOf(false) }
    var isNearbyLoading by remember { mutableStateOf(false) }
    var placeError by remember { mutableStateOf<String?>(null) }
    var nearbyError by remember { mutableStateOf<String?>(null) }
    var permissionGranted by remember { mutableStateOf(false) }
    /** Tracks the in-flight search job so successive searches cancel the previous one. */
    var searchJob by remember { mutableStateOf<Job?>(null) }

    var latInput by remember { mutableStateOf("40.7128") }
    var lonInput by remember { mutableStateOf("-74.0060") }
    var geoHackProviders by remember { mutableStateOf<List<GeoHackProviderLinks>>(emptyList()) }
    var isGeoHackLoading by remember { mutableStateOf(false) }
    var geoHackError by remember { mutableStateOf<String?>(null) }

    var bookmarks by remember { mutableStateOf<List<BookmarkedPlace>>(emptyList()) }
    var bookmarkQuery by remember { mutableStateOf("") }
    var distanceUnit by remember { mutableStateOf(DistanceUnit.METRIC) }
    var nearbyRadius by remember { mutableStateOf(500) }
    var nearbyCategory by remember { mutableStateOf("all") }

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Location & Map", "GeoHack DB", "Saved")

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        permissionGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (permissionGranted) {
            requestLocationUpdate(context, scope) { lat, lon ->
                location = LocationCoordinates(lat, lon)
                latInput = String.format(Locale.US, "%.6f", lat)
                lonInput = String.format(Locale.US, "%.6f", lon)
                scope.launch {
                    LocationStore.saveLastLocation(lat, lon)
                }
                fetchPlaceInfo(scope, repository, lat, lon) { info, err ->
                    if (info != null) {
                        placeInfo = info
                        placeError = null
                    } else {
                        placeError = err
                    }
                    isPlaceLoading = false
                }
                scope.launch {
                    repository.getNearbyPois(lat, lon, radiusMeters = nearbyRadius, category = nearbyCategory).onSuccess { pois ->
                        nearbyPois = pois
                        nearbyError = null
                    }.onFailure { err ->
                        nearbyError = err.message ?: "Failed to load nearby places"
                    }
                    isNearbyLoading = false
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        permissionGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        // Restore last searched coordinate from persistent storage
        LocationStore.init(context)
        val saved = LocationStore.loadLastLocation()
        if (saved != null && placeInfo == null) {
            val lat = saved.first
            val lon = saved.second
            latInput = String.format(Locale.US, "%.6f", lat)
            lonInput = String.format(Locale.US, "%.6f", lon)
            scope.launch {
                searchJob = scope.launch {
                    location = LocationCoordinates(lat, lon)
                    scope.launch {
                        LocationStore.saveLastLocation(lat, lon)
                    }
                    fetchPlaceInfo(scope, repository, lat, lon) { info, err ->
                        if (info != null) {
                            placeInfo = info
                            placeError = null
                        } else {
                            placeError = err
                        }
                        isPlaceLoading = false
                    }
                    repository.getNearbyPois(lat, lon, radiusMeters = nearbyRadius, category = nearbyCategory).onSuccess { pois ->
                        nearbyPois = pois
                        nearbyError = null
                    }.onFailure { err ->
                        nearbyError = err.message ?: "Failed to load nearby places"
                    }
                    isNearbyLoading = false
                    runCatching {
                        geoHackProviders = GeoHackPageExtractor.extract(lat, lon)
                    }
                }
            }
        }
        BookmarkStore.init(context)
        // initial load
        bookmarks = BookmarkStore.loadBookmarks()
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
                    text = { Text(title) }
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
                            searchJob?.cancel()
                            isPlaceLoading = true
                            isNearbyLoading = true
                            placeError = null
                            nearbyError = null
                            if (permissionGranted) {
                                searchJob = scope.launch {
                                    requestLocationUpdate(context, scope) { lat, lon ->
                                        location = LocationCoordinates(lat, lon)
                                        latInput = String.format(Locale.US, "%.6f", lat)
                                        lonInput = String.format(Locale.US, "%.6f", lon)
                                        scope.launch {
                                            LocationStore.saveLastLocation(lat, lon)
                                        }
                                        fetchPlaceInfo(scope, repository, lat, lon) { info, err ->
                                            if (info != null) {
                                                placeInfo = info
                                                placeError = null
                                            } else {
                                                placeError = err
                                            }
                                            isPlaceLoading = false
                                        }
                                        scope.launch {
                                            repository.getNearbyPois(lat, lon, radiusMeters = nearbyRadius, category = nearbyCategory).onSuccess { pois ->
                                                nearbyPois = pois
                                                nearbyError = null
                                            }.onFailure { err ->
                                                nearbyError = err.message ?: "Failed to load nearby places"
                                            }
                                            isNearbyLoading = false
                                        }
                                    }
                                }
                            } else {
                                // Permission not granted: don't leave the screen stuck in loading.
                                isPlaceLoading = false
                                isNearbyLoading = false
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        enabled = !isPlaceLoading && !isNearbyLoading
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isPlaceLoading || isNearbyLoading) "Locating..." else "Get GPS Location")
                    }

                    // Manual Coordinate Search Card
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Or Search Custom Coordinates",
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
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = lonInput,
                                    onValueChange = { lonInput = it },
                                    label = { Text("Lon") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                            Button(
                                onClick = {
                                    searchJob?.cancel()
                                    scope.launch {
                                        searchJob = scope.launch {
                                        isPlaceLoading = true
                                        isNearbyLoading = true
                                        placeError = null
                                        nearbyError = null
                                        try {
                                            val lat = latInput.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid latitude")
                                            val lon = lonInput.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid longitude")
                                            require(lat in -90.0..90.0) { "Latitude must be between -90 and 90 degrees." }
                                            require(lon in -180.0..180.0) { "Longitude must be between -180 and 180 degrees." }
                                            location = LocationCoordinates(lat, lon)
                                            scope.launch {
                                                LocationStore.saveLastLocation(lat, lon)
                                            }
                                            fetchPlaceInfo(scope, repository, lat, lon) { info, err ->
                                                if (info != null) {
                                                    placeInfo = info
                                                    placeError = null
                                                } else {
                                                    placeError = err
                                                }
                                                isPlaceLoading = false
                                            }
                                            repository.getNearbyPois(lat, lon, radiusMeters = nearbyRadius, category = nearbyCategory).onSuccess { pois ->
                                                nearbyPois = pois
                                                nearbyError = null
                                            }.onFailure { err ->
                                                nearbyError = err.message ?: "Failed to load nearby places"
                                            }
                                            isNearbyLoading = false
                                            runCatching {
                                                geoHackProviders = GeoHackPageExtractor.extract(lat, lon)
                                            }
                                        } catch (e: Exception) {
                                            placeError = e.message ?: "Invalid coordinates"
                                            nearbyError = null
                                            isPlaceLoading = false
                                            isNearbyLoading = false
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

                    if (isPlaceLoading || isNearbyLoading) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(100.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    placeError?.let { err ->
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
                                    "Place lookup error",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    nearbyError?.let { err ->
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
                                    "Nearby POIs error",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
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
                                .requiredHeight(300.dp)
                        )

                        val nearbyCategories = listOf(
                            "all" to "All",
                            "food" to "Food",
                            "transit" to "Transit",
                            "pharmacy" to "Pharmacy",
                            "grocery" to "Grocery"
                        )
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Nearby Objects & POIs (OpenStreetMap)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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
                                        FilterChip(
                                            selected = nearbyRadius == radius,
                                            onClick = {
                                                searchJob?.cancel()
                                                nearbyRadius = radius
                                                val current = location
                                                if (current != null) {
                                                    searchJob = scope.launch {
                                                        isNearbyLoading = true
                                                        nearbyError = null
                                                        repository.getNearbyPois(
                                                            current.latitude,
                                                            current.longitude,
                                                            radiusMeters = nearbyRadius,
                                                            category = nearbyCategory
                                                        ).onSuccess { pois ->
                                                            nearbyPois = pois
                                                        }.onFailure { err ->
                                                            nearbyError = err.message ?: "Failed to load nearby places"
                                                        }
                                                        isNearbyLoading = false
                                                    }
                                                }
                                            },
                                            label = { Text(if (radius >= 1000) "${radius / 1000} km" else "${radius} m") }
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    nearbyCategories.forEach { (value, label) ->
                                        FilterChip(
                                            selected = nearbyCategory == value,
                                            onClick = {
                                                searchJob?.cancel()
                                                nearbyCategory = value
                                                val current = location
                                                if (current != null) {
                                                    searchJob = scope.launch {
                                                        isNearbyLoading = true
                                                        nearbyError = null
                                                        repository.getNearbyPois(
                                                            current.latitude,
                                                            current.longitude,
                                                            radiusMeters = nearbyRadius,
                                                            category = nearbyCategory
                                                        ).onSuccess { pois ->
                                                            nearbyPois = pois
                                                        }.onFailure { err ->
                                                            nearbyError = err.message ?: "Failed to load nearby places"
                                                        }
                                                        isNearbyLoading = false
                                                    }
                                                }
                                            },
                                            label = { Text(label) }
                                        )
                                    }
                                }
                                if (nearbyPois.isEmpty() && !isNearbyLoading) {
                                    Text(
                                        text = "No nearby POIs found for this radius and category.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                } else {
                                    nearbyPois.take(15).forEach { poi ->
                                        PoiRow(
                                            poi = poi,
                                            context = context,
                                            distanceUnit = distanceUnit,
                                            onPoiClick = {
                                                runCatching {
                                                    val gmmIntentUri = Uri.parse("geo:${poi.latitude},${poi.longitude}?q=${poi.latitude},${poi.longitude}(${poi.name})")
                                                    val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                                                        setPackage("com.google.android.apps.maps")
                                                    }
                                                    context.startActivity(mapIntent)
                                                }.onFailure {
                                                    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/?mlat=${poi.latitude}&mlon=${poi.longitude}#map=16/${poi.latitude}/${poi.longitude}"))
                                                    context.startActivity(browserIntent)
                                                }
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
                                                val shareText = buildString {
                                                    appendLine(poi.name)
                                                    appendLine(poi.category)
                                                    appendLine("${String.format(Locale.US, "%.6f", poi.latitude)}, ${String.format(Locale.US, "%.6f", poi.longitude)}")
                                                    appendLine("${formatDistance(poi.distanceMeters, distanceUnit, Locale.US)} away")
                                                }
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                                }
                                                context.startActivity(Intent.createChooser(intent, "Share ${poi.name}"))
                                            },
                                            onBookmarkPoi = {
                                                scope.launch {
                                                    BookmarkStore.saveBookmark(poi.latitude, poi.longitude, poi.name, poi.category)
                                                    Toast.makeText(context, "Bookmarked ${poi.name}", Toast.LENGTH_SHORT).show()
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
                                            val lat = latInput.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid latitude value")
                                            val lon = lonInput.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid longitude value")
                                            require(lat in -90.0..90.0) { "Latitude must be between -90 and 90 degrees." }
                                            require(lon in -180.0..180.0) { "Longitude must be between -180 and 180 degrees." }
                                            geoHackProviders = GeoHackPageExtractor.extract(lat, lon)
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
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Box(
                                modifier = Modifier.padding(32.dp).fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "No bookmarks saved yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    } else {
                        val visibleBookmarks = filterBookmarks(bookmarks, bookmarkQuery)
                        Text(
                            "Saved Places (${visibleBookmarks.size}/${bookmarks.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = bookmarkQuery,
                            onValueChange = { bookmarkQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Filter saved places") },
                            singleLine = true,
                            trailingIcon = {
                                if (bookmarkQuery.isNotBlank()) {
                                    TextButton(onClick = { bookmarkQuery = "" }) { Text("Clear") }
                                }
                            }
                        )
                        if (visibleBookmarks.isEmpty()) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier.padding(24.dp).fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (bookmarkQuery.isBlank()) "No bookmarks saved yet." else "No saved places match your filter.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        } else {
                            visibleBookmarks.forEach { bookmark ->
                                BookmarkRow(
                                    bookmark = bookmark,
                                    context = context,
                                    onBookmarkClick = {
                                        // Set coordinates and switch to Location tab? Or just open map?
                                        latInput = String.format(Locale.US, "%.6f", bookmark.latitude)
                                        lonInput = String.format(Locale.US, "%.6f", bookmark.longitude)
                                        selectedTab = 0 // switch to Location tab to show
                                        // Optionally trigger search? We'll just set coords; user can click search.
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
                                        context.startActivity(Intent.createChooser(intent, "Share bookmark"))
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

private fun requestLocationUpdate(
    context: Context,
    scope: CoroutineScope,
    onLocation: (Double, Double) -> Unit
) {
    scope.launch {
        try {
            val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                    if (location != null) {
                        onLocation(location.latitude, location.longitude)
                    } else {
                        // No last location known — fall back to a default so the
                        // screen never stays stuck in a loading state.
                        onLocation(40.7128, -74.0060) // Fallback to NYC for demo
                    }
                }.addOnFailureListener {
                    onLocation(40.7128, -74.0060) // Fallback
                }
            } else {
                onLocation(40.7128, -74.0060) // Permission not granted: fallback
            }
        } catch (e: Exception) {
            onLocation(40.7128, -74.0060) // Fallback
        }
    }
}

private fun fetchPlaceInfo(
    scope: CoroutineScope,
    repository: LocationRepository,
    latitude: Double,
    longitude: Double,
    onResult: (PlaceInfo?, String?) -> Unit
) {
    scope.launch {
        val result = repository.reverseGeocode(latitude, longitude)
        result.onSuccess { info ->
            onResult(info, null)
        }.onFailure { error ->
            onResult(null, error.message ?: "Unknown error")
        }
    }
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
            contentDescription = "Category ${bookmark.category ?: "Place"}",
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bookmark.name ?: "Unnamed place",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Source: Cached bookmark",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            val subtitle = buildString {
                append(String.format(Locale.US, "%.6f, %.6f", bookmark.latitude, bookmark.longitude))
                bookmark.category?.let { append("  •  $it") }
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
        }
        IconButton(onClick = onCopyCoordinates, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy coordinates", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Share, contentDescription = "Share bookmark", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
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
    onPoiClick: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onSharePoi: () -> Unit,
    onBookmarkPoi: () -> Unit
) {
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPoiClick),
    ) {
        Column(modifier = Modifier.weight(1f)) {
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
            }
            Text(
                text = "${poi.category}  •  ${formatDistance(poi.distanceMeters, distanceUnit, Locale.US)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Row(
            modifier = Modifier.wrapContentSize(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBookmarkPoi,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.BookmarkBorder,
                    contentDescription = "Bookmark ${poi.name}",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onCopyCoordinates,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Copy coordinates",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onSharePoi,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = "Share ${poi.name}",
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
