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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Atm
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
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
import com.findme.app.data.LocationCoordinates
import com.findme.app.data.LocationRepository
import com.findme.app.data.LocationStore
import com.findme.app.data.NearbyPoi
import com.findme.app.data.PlaceInfo
import com.findme.app.ui.components.MapView
import com.findme.app.ui.components.PlaceCard
import com.google.android.gms.location.LocationServices
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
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
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var permissionGranted by remember { mutableStateOf(false) }

    var latInput by remember { mutableStateOf("40.7128") }
    var lonInput by remember { mutableStateOf("-74.0060") }
    var geoHackProviders by remember { mutableStateOf<List<GeoHackProviderLinks>>(emptyList()) }
    var isGeoHackLoading by remember { mutableStateOf(false) }
    var geoHackError by remember { mutableStateOf<String?>(null) }

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Location & Map", "GeoHack DB")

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
                        error = null
                    } else {
                        error = err
                    }
                    isLoading = false
                }
                scope.launch {
                    repository.getNearbyPois(lat, lon).onSuccess { pois ->
                        nearbyPois = pois
                    }
                    runCatching {
                        geoHackProviders = GeoHackPageExtractor.extract(lat, lon)
                    }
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
        if (saved != null) {
            latInput = String.format(Locale.US, "%.6f", saved.first)
            lonInput = String.format(Locale.US, "%.6f", saved.second)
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
                            isLoading = true
                            error = null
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
                                            error = null
                                        } else {
                                            error = err
                                        }
                                        isLoading = false
                                    }
                                    scope.launch {
                                        repository.getNearbyPois(lat, lon).onSuccess { pois ->
                                            nearbyPois = pois
                                        }
                                        runCatching {
                                            geoHackProviders = GeoHackPageExtractor.extract(lat, lon)
                                        }
                                    }
                                }
                            } else {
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
                        enabled = !isLoading
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (isLoading) "Locating..." else "Get GPS Location")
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
                                    scope.launch {
                                        isLoading = true
                                        error = null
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
                                                    error = null
                                                } else {
                                                    error = err
                                                }
                                                isLoading = false
                                            }
                                            repository.getNearbyPois(lat, lon).onSuccess { pois ->
                                                nearbyPois = pois
                                            }
                                            runCatching {
                                                geoHackProviders = GeoHackPageExtractor.extract(lat, lon)
                                            }
                                        } catch (e: Exception) {
                                            error = e.message ?: "Invalid coordinates"
                                            isLoading = false
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isLoading
                            ) {
                                Text("Search Coordinates & Load POIs")
                            }
                        }
                    }

                    if (isLoading) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(100.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    error?.let {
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
                                    "Error",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    placeInfo?.let { info ->
                        PlaceCard(placeInfo = info)
                        MapView(
                            latitude = info.coordinates.latitude,
                            longitude = info.coordinates.longitude,
                            isDarkMode = isDarkMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .requiredHeight(300.dp)
                        )

                        if (nearbyPois.isNotEmpty()) {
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
                                    nearbyPois.take(15).forEach { poi ->
                                        PoiRow(
                                            poi = poi,
                                            context = context,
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
                                                    appendLine("${poi.distanceMeters.toInt()}m away")
                                                }
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                                }
                                                context.startActivity(Intent.createChooser(intent, "Share ${poi.name}"))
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
                    }
                }.addOnFailureListener {
                    onLocation(40.7128, -74.0060) // Fallback to NYC for demo
                }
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = provider.provider,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
private fun PoiRow(
    poi: NearbyPoi,
    context: Context,
    onPoiClick: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onSharePoi: () -> Unit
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
                text = "${poi.category}  •  ${poi.distanceMeters.toInt()}m",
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
