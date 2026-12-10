# Findme — Function Documentation

All public functions and composables in the Findme Android app, with signature,
purpose, inputs, outputs, and error behavior.

## UI Layer — `com.findme.app.ui.components`

### PlaceCard(placeInfo: PlaceInfo)
**Purpose:** Display place information (description, address, coordinates) in a Material3 Card, including decimal and DMS coordinate rows, source summary text, and per-row copy buttons.
**Inputs:** `placeInfo: PlaceInfo` — coordinates, address, description, displayName.
**Outputs:** Compose UI (no return value).
**Errors:** None; copy actions are wrapped in `ClipboardManager.setPrimaryClip` which never throws on valid input.
**Side effects:** Writes to system clipboard on copy button press.

### InfoRowWithCopy(label: String, value: String, onCopy: () -> Unit)
**Purpose:** Reusable row: label text, value text, trailing copy icon button.
**Inputs:** label, value, onCopy callback.
**Outputs:** Compose UI.
**Errors:** None.
**Side effects:** Invokes `onCopy` when the copy icon is tapped.

### InfoRow(label: String, value: String)
**Purpose:** Simple label/value row without copy button.
**Inputs:** label, value.
**Outputs:** Compose UI.
**Errors:** None.

### MapView(latitude: Double, longitude: Double, isDarkMode: Boolean, modifier: Modifier)
**Purpose:** Embedded Leaflet map in an Android WebView, centered on the given coordinates, with a marker and an "Open in Maps" FAB.
**Inputs:** latitude (-90..90), longitude (-180..180), isDarkMode, modifier.
**Outputs:** Compose UI.
**Errors:** WebView load errors are caught and shown as a bottom error banner; tile load errors are logged to console.
**Side effects:** Loads remote Leaflet CSS/JS from cdnjs; OpenStreetMap tiles from tile.openstreetmap.org.

### ProviderCard(provider: GeoHackProviderLinks, context: Context)
**Purpose:** Card listing external map links for one GeoHack provider, grouped into map/satellite/other sections.
**Inputs:** provider links, Android context for launching intents.
**Outputs:** Compose UI.
**Errors:** Invalid URLs are caught by `runCatching` and silently skipped.
**Side effects:** Launches `Intent.ACTION_VIEW` with the link URL when a link button is tapped.

## UI Layer — `com.findme.app.ui.screens`

### LocationScreen(isDarkMode: Boolean)
**Purpose:** Main screen: GPS location button, manual coordinate search, place info card, map, nearby POI list, GeoHack DB tab.
**Inputs:** isDarkMode flag.
**Outputs:** Compose UI.
**Errors:** Location permission denied → permission dialog; invalid coordinates → error card; API failures → error text.
**Side effects:** Requests location permissions, calls Nominatim/Overpass/GeoHack over the network, launches map intents.

### requestLocationUpdate(context, scope, onLocation)
**Purpose:** Fetch last known location via FusedLocationProviderClient; fall back to NYC (40.7128, -74.0060) on failure.
**Inputs:** Android context, coroutine scope, location callback.
**Outputs:** Invokes `onLocation(lat, lon)` on success or fallback.
**Errors:** Catches all exceptions and falls back to NYC.
**Side effects:** May trigger location system dialog.

### fetchPlaceInfo(scope, repository, latitude, longitude, onResult)
**Purpose:** Call `repository.reverseGeocode(lat, lon)` and deliver `PlaceInfo` or error string to callback.
**Inputs:** scope, repository, lat, lon, result callback.
**Outputs:** Invokes `onResult(PlaceInfo?, error?)`.
**Errors:** Network/parse failures delivered as error string.
**Side effects:** Network I/O on Dispatchers.IO.

## Data Layer — `com.findme.app.data`

### LocationRepository.reverseGeocode(latitude, longitude): Result<PlaceInfo>
**Purpose:** Reverse-geocode coordinates via Nominatim OpenStreetMap.
**Inputs:** latitude, longitude.
**Outputs:** `Result.success(PlaceInfo)` or `Result.failure(Exception)`.
**Errors:** Non-200 HTTP, empty body, JSON decode failure, network error.
**Side effects:** HTTP GET to nominatim.openstreetmap.org with `User-Agent: FindMe/1.0`.

### LocationRepository.getNearbyPois(latitude, longitude): Result<List<NearbyPoi>>
**Purpose:** Fetch nearby named POIs within 500m via Overpass API.
**Inputs:** latitude, longitude.
**Outputs:** `Result.success(List<NearbyPoi>)` sorted by distance, or `Result.failure(Exception)`.
**Errors:** Non-200 HTTP, empty body, JSON decode failure, network error.
**Side effects:** HTTP POST to overpass-api.de/api/interpreter with `User-Agent: FindMe/1.0`.

### LocationRepository.calculateDistanceMeters(lat1, lon1, lat2, lon2): Double
**Purpose:** Haversine great-circle distance in meters.
**Inputs:** two coordinate pairs.
**Outputs:** distance in meters (Double).
**Errors:** None; assumes valid coordinates.
**Side effects:** None.

### GeoHackPageExtractor.pageUrl(latitude, longitude): String
**Purpose:** Build a GeoHack toolforge URL for the given coordinates.
**Inputs:** latitude (-90..90), longitude (-180..180).
**Outputs:** GeoHack URL string.
**Errors:** Throws `IllegalArgumentException` if coordinates are out of range or non-finite.
**Side effects:** None.

### GeoHackPageExtractor.extract(latitude, longitude): List<GeoHackProviderLinks>
**Purpose:** Fetch GeoHack page and extract external map links grouped by provider.
**Inputs:** latitude, longitude.
**Outputs:** List of provider link groups (may be empty).
**Errors:** Throws `IOException` on non-200 or empty HTML response.
**Side effects:** HTTP GET to geohack.toolforge.org.

### GeoHackPageExtractor.parse(html, latitude?, longitude?): List<GeoHackProviderLinks>
**Purpose:** Parse GeoHack HTML, extract anchor tags, filter to coordinate-relevant map links.
**Inputs:** HTML string, optional coordinates for URL filtering.
**Outputs:** Filtered provider link groups.
**Errors:** None; malformed URLs are skipped.
**Side effects:** None.

### dms(coordinate: Double, isLatitude: Boolean): String
**Purpose:** Format a single coordinate as degrees-minutes-seconds. Seconds are rounded before splitting so the value never rolls over to 60 seconds / 60 minutes.
**Inputs:** coordinate value, `true` for latitude (N/S), `false` for longitude (E/W).
**Outputs:** e.g. "40° 42′ 46″ N"
**Errors:** None.
**Side effects:** None.

### GeoHackProviderReliability.reliabilityFor(host: String): String
**Purpose:** Assign a reliability tag (High/Medium/Low) and source name to a GeoHack provider host.
**Inputs:** provider host (e.g. "openstreetmap.org").
**Outputs:** reliability label string.
**Errors:** None; unknown hosts default to "Low".
**Side effects:** None.

### BookmarkStore.init(context: Context)
**Purpose:** Initialize the DataStore-backed bookmark store with the application context.
**Inputs:** Android context.
**Outputs:** None.
**Errors:** Throws IllegalStateException if save/load called before init.
**Side effects:** Creates `findme_bookmarks` DataStore file.

### BookmarkStore.saveBookmark(latitude: Double, longitude: Double, name: String?, category: String?)
**Purpose:** Persist a bookmarked place/coordinate with optional name and category.
**Inputs:** latitude, longitude, optional name, optional category.
**Outputs:** None.
**Errors:** None.
**Side effects:** Writes to `findme_bookmarks` DataStore.

### BookmarkStore.loadBookmarks(): List<BookmarkedPlace>
**Purpose:** Load all saved bookmarks, newest first.
**Inputs:** None.
**Outputs:** List of `BookmarkedPlace` data objects.
**Errors:** None.
**Side effects:** Reads from `findme_bookmarks` DataStore.

### BookmarkStore.removeBookmark(latitude: Double, longitude: Double)
**Purpose:** Remove a bookmark matching the given coordinates.
**Inputs:** latitude, longitude.
**Outputs:** Boolean — true if a bookmark was removed.
**Errors:** None.
**Side effects:** Rewrites `findme_bookmarks` DataStore without the matching entry.

### LocationRepository.reverseGeocode(latitude: Double, longitude: Double): Result<PlaceInfo>
**Purpose:** Reverse-geocode coordinates via Nominatim. Cancellable: if the calling coroutine is cancelled, the OkHttp call is cancelled via `coroutineContext` cancellation callback.
**Inputs:** latitude, longitude.
**Outputs:** `Result.success(PlaceInfo)` or `Result.failure(Exception)`; cancellation throws `CancellationException` out of the enclosing coroutine.
**Errors:** HTTP errors mapped via `ErrorMessages.forHttp`; transport errors via `ErrorMessages.forThrowable`.
**Side effects:** HTTP GET to nominatim.openstreetmap.org. The underlying OkHttp call is cancelled when the coroutine is cancelled.

### LocationRepository.getNearbyPois(latitude: Double, longitude: Double, radiusMeters: Int = 500, limit: Int = 20, category: String = "all"): Result<List<NearbyPoi>>
**Purpose:** Fetch nearby named POIs within the given radius via Overpass API. Cancellable like `reverseGeocode`. Uses a larger candidate limit so results are ranked locally by Haversine distance after fetch; the display limit is applied client-side.
**Inputs:** latitude, longitude, optional radiusMeters (default 500), limit (default 20), category filter (all/food/transit/pharmacy/grocery).
**Outputs:** `Result.success(List<NearbyPoi>)` sorted by distance, or `Result.failure(Exception)`.
**Errors:** Same mapping as `reverseGeocode`; invalid radius/limit rejected by `require`.
**Side effects:** HTTP POST to overpass-api.de/api/interpreter.

### formatDistance(meters: Double, unit: DistanceUnit): String
**Purpose:** Format a distance for display honoring the selected unit.
**Inputs:** distance in meters, `DistanceUnit.METRIC` or `DistanceUnit.IMPERIAL`.
**Outputs:** e.g. "1.25 km" / "250 m", or "0.78 mi" / "820 ft".
**Errors:** None.
**Side effects:** None.

### DistanceUnitToggle(selected: DistanceUnit, onSelect: (DistanceUnit) -> Unit)
**Purpose:** Segmented toggle for Metric/Imperial distance units on the Location tab.
**Inputs:** current selection and callback.
**Outputs:** Compose UI.
**Errors:** None.
**Side effects:** Changes the distance unit used by `PoiRow` and share text.

## Data Classes

| Class | Fields |
|-------|--------|
| `LocationCoordinates` | latitude: Double, longitude: Double |
| `PlaceInfo` | coordinates, address: String, description: String, displayName: String |
| `AddressInfo` | road, suburb, city, town, county, state, postcode, country, countryCode (all nullable) |
| `ReverseGeocodeResult` | address: AddressInfo, lat: String, lon: String, displayName: String |
| `NearbyPoi` | name: String, category: String, distanceMeters: Double |
| `OverpassResponse` | elements: List<OverpassElement> |
| `OverpassElement` | id: Long, lat: Double, lon: Double, tags: Map<String,String> |
| `GeoHackPageLink` | label: String, url: String |
| `GeoHackProviderLinks` | provider: String, map: List<GeoHackPageLink>, satellite: List<GeoHackPageLink>, other: List<GeoHackPageLink> |
