# Findme — Function Documentation

All public functions and composables in the Findme Android app, with signature,
purpose, inputs, outputs, and error behavior.

## UI Layer — `com.findme.app.ui.components`

### sortNearbyPois(pois: List<NearbyPoi>, sortBy: String): List<NearbyPoi>
**Purpose:** Sort nearby POI list by distance or name for easier browsing.
**Inputs:** `pois` list, sort criterion (`"distance"` or `"name"`).
**Outputs:** new sorted list (never mutates input).
**Errors:** none; unknown sortBy falls back to distance order.
**Side effects:** none.

### clusterNearbyPois(pois: List<NearbyPoi>, gridSizeMeters: Double = 80.0): List<MapPoiCluster>
**Purpose:** Group nearby POIs into geographic grid clusters so the embedded map stays responsive with large result sets.
**Inputs:** POIs and a positive grid-cell size in meters.
**Outputs:** stable clusters ordered by the first POI's input order; each cluster contains its member POIs and center coordinates.
**Errors:** throws `IllegalArgumentException` for a non-finite or non-positive grid size; empty input returns an empty list.
**Side effects:** none.

### bookmarkDistanceAndBearing(originLat: Double, originLon: Double, bookmark: BookmarkedPlace): Pair<Double, Double>?
**Purpose:** Compute distance (meters) and bearing (degrees) from current location to a saved bookmark.
**Inputs:** origin coordinates plus bookmark.
**Outputs:** `Pair<distanceMeters, bearingDegrees>` or null when coordinates are non-finite.
**Errors:** none; returns null for invalid input.
**Side effects:** none.

### PlaceCard(placeInfo: PlaceInfo, onBookmarkSaved: () -> Unit = {})
**Purpose:** Display place information (description, address, coordinates) in a Material3 Card, including decimal and DMS coordinate rows, source summary text, per-row copy buttons, share button, bookmark button, and an "Open in external maps" button that opens the place in Google Maps or falls back to OpenStreetMap in a browser.
**Inputs:** `placeInfo: PlaceInfo` — coordinates, address, description, displayName; `onBookmarkSaved` callback.
**Outputs:** Compose UI (no return value).
**Errors:** Share and map/browser launches catch missing handlers and runtime launch failures, showing a short Toast instead of crashing; place names are URI-encoded before building map intents.
**Side effects:** Writes to system clipboard on copy button press, saves to `BookmarkStore` on bookmark tap, launches external map intent/browser on "Open in maps".
**Touch:** All icon buttons use a 48.dp minimum touch target.

### launchTextShare(context: Context, chooserTitle: String, text: String): Boolean
**Purpose:** Safely launch a plain-text Android share chooser from the main place card.
**Inputs:** Android context, chooser title, and text payload.
**Outputs:** `true` when the chooser starts; `false` when no handler exists or launch fails.
**Errors:** Catches `ActivityNotFoundException` and other runtime launch failures; shows a short Toast.
**Side effects:** Starts an `ACTION_SEND` chooser when supported.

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

### MapView(latitude: Double, longitude: Double, isDarkMode: Boolean, modifier: Modifier, nearbyPois, focusCoordinates, initialMapStyle, onMapStyleChange, onShareMap)
**Purpose:** Embedded Leaflet map in an Android WebView, centered on the given coordinates, with a marker, optional nearby POI markers, style switcher, an "Open in Maps" FAB, and a "Share map view" button.
**Inputs:** latitude (-90..90), longitude (-180..180), isDarkMode, modifier, optional nearbyPois, optional focusCoordinates, optional initialMapStyle (Auto/Standard/Dark/Topo), optional `onMapStyleChange: (MapStyle) -> Unit` so the parent can persist style changes made via the in-map Layers button, optional `onShareMap: () -> Unit` invoked when the user taps the share button to share the current map view (coordinates + OpenStreetMap link).
**Outputs:** Compose UI.
**Errors:** WebView load errors are caught and shown as a bottom error banner; tile load errors are logged to console.
**Side effects:** Loads remote Leaflet CSS/JS from cdnjs; OpenStreetMap tiles from tile.openstreetmap.org; invokes `onMapStyleChange` when the user cycles Auto/Standard/Dark/Topo.
**Map styles:** `Auto` follows `isDarkMode` (system theme) for tile inversion without a manual Layers tap; `Standard` always uses light OSM tiles; `Dark` always uses inverted dark tiles; `Topo` uses OpenTopoMap. Legacy persisted value `"Standard"` is migrated to `Auto` on load so existing installs keep system-following behavior.
**Persistence:** Parent (`LocationScreen`) persists the selected map style via `LocationStore.saveMapStyle` / `loadMapStyle` so it survives restarts. The Layers button exposes `contentDescription = "Map style: <label>"` for TalkBack.

### ProviderCard(provider: GeoHackProviderLinks, context: Context)
**Purpose:** Card listing external map links for one GeoHack provider, grouped into map/satellite/other sections.
**Inputs:** provider links, Android context for launching intents.
**Outputs:** Compose UI.
**Errors:** Invalid URLs are caught by `runCatching` and silently skipped.
**Side effects:** Launches `Intent.ACTION_VIEW` with the link URL when a link button is tapped.

## UI Layer — `com.findme.app.ui.screens`

### formatCacheAge(cachedAt: Long, now: Long = System.currentTimeMillis()): String
**Purpose:** Format the age of a cached nearby-POI snapshot for an offline-status label.
**Inputs:** Snapshot timestamp and optional current timestamp in epoch milliseconds.
**Outputs:** Human-readable age such as `just now`, `5 min ago`, or `2 h ago`.
**Errors:** None; future timestamps are treated as `just now`.
**Side effects:** None.

### toggleNearbyPoiBookmark(poi: NearbyPoi, bookmarks: List<BookmarkedPlace>): Boolean
**Purpose:** Decide whether the nearby-POI bookmark action should add or remove the POI.
**Inputs:** POI coordinates and the current bookmark list.
**Outputs:** `true` when the POI is already bookmarked and should be removed; `false` when it should be saved.
**Errors:** None.
**Side effects:** None.

### buildStalePoiReport(poi: NearbyPoi): String
**Purpose:** Build a shareable stale-data report containing the POI identity, coordinates, and exact OpenStreetMap source URL when available.
**Inputs:** A nearby POI.
**Outputs:** Plain-text report suitable for `Intent.EXTRA_TEXT`.
**Errors:** None; reports without a source URL when the POI has no OSM link.
**Side effects:** None.

### formatOpeningHoursLabel(openingHours: String): String
**Purpose:** Turn an OSM `opening_hours` value into a compact, user-facing label for nearby POI rows.
**Inputs:** Raw opening-hours text.
**Outputs:** `Open 24/7` for `24/7`, `Closed` for `off`, otherwise `Hours: <value>`; surrounding whitespace is trimmed.
**Errors:** None; blank values return an empty string.
**Side effects:** None.

### buildPoiShareText(poi: NearbyPoi, distanceUnit: DistanceUnit, locale: Locale? = null): String
**Purpose:** Build complete share text for a nearby POI, including category, coordinates, formatted distance, opening hours when present, and the exact OSM source URL when available.
**Inputs:** POI, selected distance unit, and optional formatting locale.
**Outputs:** Plain-text content suitable for `Intent.EXTRA_TEXT`.
**Errors:** None; omits optional opening-hours and source lines when absent.
**Side effects:** None.

### Nearby filter accessibilitySummary(radiusMeters: Int, category: String, sortBy: String): String
**Purpose:** Build the concise accessibility announcement for the active nearby-POI filters.
**Inputs:** radius in meters, category key, and sort key (`distance` or `name`).
**Outputs:** Human-readable summary such as `Nearby filters: 500 m radius, Food category, sorted by distance`.
**Errors:** None; unknown keys fall back to their raw values.
**Side effects:** None.

### nearbyResultsAccessibilitySummary(resultCount: Int, radiusMeters: Int, category: String, fromCache: Boolean): String
**Purpose:** Build a concise TalkBack announcement for the nearby-results section, including result count, active filter scope, and whether the data is cached.
**Inputs:** visible result count, radius in meters, category key, and cached-result flag.
**Outputs:** Human-readable summary suitable for a Compose `contentDescription`.
**Errors:** None; negative counts are treated as zero and unknown categories fall back to their key.
**Side effects:** None.

### Saved bookmark filter clear control (inside `LocationScreen`)
**Purpose:** Let users quickly reset the Saved-tab text filter without selecting text manually.
**Behavior:** A clear icon appears while the bookmark filter is non-empty and clears only the filter value.
**Errors:** None.

### Safe share chooser feedback (inside `LocationScreen`)
**Purpose:** Make unavailable share handlers visible instead of failing silently.
**Behavior:** The chooser is launched when supported; otherwise a short Toast explains that no share target is available.
**Errors:** Catches missing handlers and runtime launch failures.

### LocationScreen coordinate clear controls
**Purpose:** Let users quickly replace the default latitude or longitude value without long-press selection.
**Behavior:** Each non-empty coordinate field shows a clear button; tapping it empties only that field. The button exposes `Clear latitude` or `Clear longitude` to TalkBack.
**Errors:** None; normal centralized coordinate validation still handles an empty field when search is submitted.

### Nearby radius and category chip semantics
**Purpose:** Make nearby filter choices understandable to TalkBack users.
**Behavior:** Each radius and category chip announces its option and whether it is selected, while retaining the existing click-to-refresh behavior.
**Errors:** None.
### Recent-search clear confirmation (inside `LocationScreen`)
**Purpose:** Prevent accidental deletion of the user's recent-search history.
**Behavior:** The Recent Searches `Clear All` action opens a confirmation dialog; history is cleared only after the user confirms, while Cancel leaves it unchanged.
**Errors:** None; DataStore failures remain contained by the existing coroutine lifecycle.

### Nearby filter changes (inside `LocationScreen`)
**Purpose:** Apply radius and category changes to the nearby-POI view.
**Behavior:** When Offline mode is enabled, the selected filter loads only a matching persisted snapshot and never contacts Overpass. When Offline mode is disabled, the change refreshes nearby POIs from the network.
**Errors:** A missing offline snapshot is shown as an inline nearby error; network failures follow the existing cached-result fallback.

### Nearby POI external-map action (inside `LocationScreen`)
**Purpose:** Open a POI in Google Maps, falling back to its OpenStreetMap URL.
**Behavior:** POI names are URI-encoded before constructing the `geo:` URI; both external launches are guarded with `runCatching` so unavailable or malformed handlers do not crash the screen.
**Errors:** A launch failure is contained and leaves the current screen usable.

### launchShareIntent(context: Context, chooserTitle: String, text: String): Boolean
**Purpose:** Safely launch the Android share chooser for plain text.
**Inputs:** Android context, chooser title, and share text.
**Outputs:** `true` when the chooser was launched; `false` when no share activity is available or launch fails.
**Errors:** Catches `ActivityNotFoundException` and other launch failures so sharing cannot crash the screen.
**Side effects:** Starts an `ACTION_SEND` chooser when supported.

### Nearby POI action-row layout (inside `LocationScreen`)
**Purpose:** Keep the descriptive POI summary and its action controls independently usable on narrow screens and with TalkBack.
**Behavior:** The summary is a separate clickable row; the horizontally scrollable action row is placed below it so action buttons are not compressed beside long POI names. The summary uses a single clear semantics node so TalkBack does not repeat its child text.
**Errors:** None; actions retain their existing guarded launch behavior.

### launchPoiMap(context: Context, poi: NearbyPoi): Boolean [local to `LocationScreen`]
**Purpose:** Open a nearby POI in the installed Google Maps app or an OpenStreetMap browser fallback.
**Inputs:** Android context and POI coordinates/name.
**Outputs:** `true` when a map or browser activity starts; `false` when no handler exists or launch fails.
**Errors:** Catches missing handlers and runtime launch failures; shows a short Toast instead of crashing or failing silently.
**Side effects:** Starts an external `ACTION_VIEW` activity; URI-encodes the POI name in the `geo:` query.

### launchPoiSource(context: Context, osmUrl: String): Boolean [local to `PoiRow`]
**Purpose:** Open a POI's exact OpenStreetMap source record safely.
**Inputs:** Android context and source URL returned by Overpass.
**Outputs:** `true` when the browser activity starts; `false` for malformed URLs, missing handlers, or launch failures.
**Errors:** Catches runtime launch failures and shows a short Toast.
**Side effects:** Starts an external `ACTION_VIEW` activity.

### MapView browser fallback (inside `MapView`)
**Purpose:** Open the current map location in OpenStreetMap when the Google Maps handler is unavailable.
**Behavior:** Browser launch failures are caught and reported with a short Toast instead of propagating out of the map FAB callback.
**Errors:** Handles missing activity handlers and other runtime launch failures.

**Purpose:** Main screen: GPS location button, place-name search, manual coordinate search, place info card, map, nearby POI list, GeoHack DB tab. Restores the user's Offline mode preference on launch and persists changes; the GPS action accepts either precise or approximate Android location permission; the place-name query includes a clear action.
**Inputs:** isDarkMode flag.
**Outputs:** Compose UI.
**Errors:** Location permission denied → permission dialog; invalid coordinates / empty place query → error card; API failures → error text.
**Side effects:** Requests location permissions, calls Nominatim (search + reverse)/Overpass/GeoHack over the network, launches map intents. Recent-search chips prefer a stored place label when present.

### performSearchForCoordinates(lat: Double, lon: Double, forceReload: Boolean = false) [suspend, local to LocationScreen]
**Purpose:** Fetch place info (reverse geocode), nearby POIs, and GeoHack provider links for the given coordinates, updating the place/nearby/GeoHack loading and error states.
**Inputs:** latitude, longitude, forceReload flag (reserved for cache bypass).
**Outputs:** None; results are written to screen state.
**Errors:** Per-section failures are written to `placeError` / `nearbyError` / `geoHackError` and shown as error cards with Retry.
**Side effects:** Network I/O via `LocationRepository` and `GeoHackPageExtractor`. Must be called from inside the `searchJob` coroutine so cancellation propagates.

### refreshNearbyPois(lat: Double, lon: Double) [suspend, local to LocationScreen]
**Purpose:** Re-fetch Overpass nearby POIs for the current coordinates/radius/category without calling Nominatim reverse-geocode or GeoHack. Used by the Nearby "Refresh" button, nearby-error Retry, and radius/category chip changes to save battery and Nominatim quota.
**Inputs:** latitude, longitude (current search point).
**Outputs:** None; updates `nearbyPois`, `nearbyFromCache`, `nearbyError`, `isNearbyLoading`.
**Errors:** Overpass failures fall back to matching in-memory/DataStore snapshot when present; otherwise set `nearbyError`.
**Side effects:** Network I/O via `LocationRepository.getNearbyPois`; may persist a successful snapshot via `LocationStore.saveNearbySnapshot`.

### loadNearbyOfflineOnly(lat: Double, lon: Double, radiusMeters: Int, category: String) [local to LocationScreen]
**Purpose:** Load a matching persisted nearby-POI snapshot without contacting Overpass, for user-controlled offline browsing.
**Inputs:** Current coordinates, selected radius, and category.
**Outputs:** None; updates the nearby list and cache status.
**Errors:** Shows a clear message when no matching snapshot exists.
**Side effects:** Reads `LocationStore` and seeds the repository cache; performs no network I/O.

### refreshNearbyOnly() [local to LocationScreen]
**Purpose:** Cancel any in-flight `searchJob` and launch `refreshNearbyPois` for the current `location`. No-op when no location is set.
**Inputs:** None (reads `location`, `nearbyRadius`, `nearbyCategory` from screen state).
**Outputs:** None.
**Errors:** None at launch; failures surface via `nearbyError`.
**Side effects:** Cancels previous search job; starts a coroutine that hits Overpass only.

### EmptyStateCard(message: String, icon: ImageVector, contentDescription: String) [local to LocationScreen]
**Purpose:** Shared empty-state card with a large outline-tinted icon and supporting message for Saved / filter / nearby empty lists.
**Inputs:** message text, Material icon, TalkBack contentDescription.
**Outputs:** Compose UI.
**Errors:** None.
**Side effects:** None.

### performSearch(useGPS: Boolean = false, lat: Double? = null, lon: Double? = null, forceReload: Boolean = false, recordHistory: Boolean = true, onDone: (() -> Unit)? = null) [local to LocationScreen]
**Purpose:** Entry point for all searches. Cancels any in-flight `searchJob`, then either requests a GPS fix (`useGPS = true`) or searches the given coordinates / current location / manual input fields, delegating to `performSearchForCoordinates`. When `recordHistory` is false (radius/category chip changes), the search is not written to recent-search history.
**Inputs:** optional GPS flag, optional explicit coordinates, forceReload flag, recordHistory flag, optional completion callback.
**Outputs:** None; results are written to screen state.
**Errors:** Manual-input parse failures set `placeError` and clear loading states.
**Side effects:** Cancels the previous search job; on GPS success saves the coordinate to `LocationStore`. Tapping a bookmark in the Saved tab calls `performSearch(lat, lon)` and switches to the Location tab.

### requestLocationUpdate(context, scope, onLocation)
**Purpose:** Fetch last known location via FusedLocationProviderClient; fall back to NYC (40.7128, -74.0060) on failure/missing fix/denied permission.
**Inputs:** Android context, coroutine scope, location callback `(lat, lon, usedFallback)`.
**Outputs:** Invokes `onLocation(lat, lon, usedFallback)` — `usedFallback` is `false` for a real GPS fix and `true` for the NYC demo fallback.
**Errors:** Catches all exceptions and falls back to NYC with `usedFallback = true`.
**Side effects:** May trigger location system dialog. Callers should toast when `usedFallback` is true so the user knows the pin is not their real location.

### fetchPlaceInfo(scope, repository, latitude, longitude, onResult)
**Purpose:** Call `repository.reverseGeocode(lat, lon)` and deliver `PlaceInfo` or error string to callback.
**Inputs:** scope, repository, lat, lon, result callback.
**Outputs:** Invokes `onResult(PlaceInfo?, error?)`.
**Errors:** Network/parse failures delivered as error string.
**Side effects:** Network I/O on Dispatchers.IO.

## Data Layer — `com.findme.app.data`

### LocationRepository.reverseGeocode(latitude, longitude, forceReload: Boolean = false): Result<PlaceInfo>
**Purpose:** Reverse-geocode coordinates via Nominatim OpenStreetMap.
**Inputs:** latitude, longitude, optional `forceReload` (when true, bypasses and replaces any cached entry for that coordinate pair — used by Retry).
**Outputs:** `Result.success(PlaceInfo)` or `Result.failure(Exception)`.
**Errors:** Non-200 HTTP, empty body, JSON decode failure, network error, timeout.
**Side effects:** HTTP GET to nominatim.openstreetmap.org with `User-Agent: FindMe/1.0`. The OkHttp client uses a 10 s connect, 20 s read, and 30 s call timeout; the call is cancellable via coroutine cancellation. A small in-memory cache (`reverseCache`) holds results keyed by `(latitude, longitude)` so repeated lookups for the same coordinates (e.g. when only the POI radius/category changes) return instantly without re-hitting Nominatim unless `forceReload` is true.

### LocationRepository.searchPlace(query: String): Result<PlaceInfo>
**Purpose:** Forward-geocode a place name / address via the Nominatim search API and return the best match as `PlaceInfo`.
**Inputs:** free-text query (trimmed; must be at least 3 characters).
**Outputs:** `Result.success(PlaceInfo)` for the first Nominatim hit, or `Result.failure(Exception)` when empty / incomplete / HTTP / transport failure.
**Errors:** Query shorter than 3 characters → `IllegalArgumentException` mapped via `ErrorMessages.forThrowable`; HTTP errors via `ErrorMessages.forHttp`; empty result list treated as HTTP 404 semantics.
**Side effects:** HTTP GET to `nominatim.openstreetmap.org/search` with `User-Agent: FindMe/1.0`, `limit=1`, URL-encoded `q`. Cancellable like other repository calls. Does not write to `reverseCache` (caller may reverse-geocode the returned coordinates separately if needed).

### LocationRepository.getNearbyPois(latitude, longitude, radiusMeters, limit, category): Result<NearbyFetchResult>
**Purpose:** Fetch nearby named POIs within `radiusMeters` via the Overpass API, trying a mirror endpoint on failure. Results are ranked locally by Haversine distance and capped at `limit`. On network/HTTP failure, returns the last successful in-memory snapshot for the same rounded coordinate key + radius + category when available (`fromCache = true`).
**Inputs:** latitude, longitude, optional radiusMeters (default 500, range 50..10000), limit (default 20, range 1..100), category filter (all/food/transit/pharmacy/grocery/hospital/parking/atm).
**Outputs:** `Result.success(NearbyFetchResult(pois, fromCache))` sorted by distance, or `Result.failure(Exception)` when Overpass fails and no matching snapshot exists.
**Errors:** Non-200 HTTP, empty body, JSON decode failure, network error, timeout; invalid radius/limit rejected by `require`.
**Side effects:** HTTP POST to overpass-api.de/api/interpreter, falling back to overpass.kumi.systems/api/interpreter on failure, with `User-Agent: FindMe/1.0`. The OkHttp client uses a 10 s connect, 20 s read, and 30 s call timeout; the call is cancellable via coroutine cancellation. Successful fetches update the in-memory nearby snapshot.

### LocationStore.saveMapStyle(style: String)
**Purpose:** Persist the user's selected map style (Standard/Dark/Topo) so it survives app restarts.
**Inputs:** style label string ("Standard", "Dark", "Topo").
**Outputs:** None.
**Errors:** None; DataStore write failures are treated as non-fatal (no throw).
**Side effects:** Writes to `findme_preferences` DataStore under key `map_style`.

### LocationStore.loadMapStyle(): String
**Purpose:** Load the persisted map style, defaulting to "Standard" when none has been saved.
**Inputs:** None.
**Outputs:** Style label string ("Standard", "Dark", "Topo").
**Errors:** None; missing key returns default "Standard".
**Side effects:** Reads from `findme_preferences` DataStore.

### LocationStore.saveDistanceUnit(unit: String) / loadDistanceUnit(): String
**Purpose:** Persist / restore the user's Metric vs Imperial distance preference across app restarts.
**Inputs:** unit label string ("METRIC" or "IMPERIAL") for save; none for load.
**Outputs:** None for save; unit label string for load (defaults to "METRIC").
**Errors:** None; DataStore failures are non-fatal for save; missing key returns "METRIC".
**Side effects:** Reads/writes `findme_preferences` DataStore under key `distance_unit`.

### LocationStore.saveOfflineOnly(offlineOnly: Boolean) / loadOfflineOnly(): Boolean
**Purpose:** Persist / restore whether nearby POI actions should use only the locally saved snapshot.
**Inputs:** Boolean for save; none for load.
**Outputs:** None for save; Boolean for load (defaults to `false`).
**Errors:** None; missing or malformed preference returns `false`.
**Side effects:** Reads/writes `findme_preferences` DataStore under key `offline_only`.

### LocationStore.saveNearbySnapshot(snapshot: NearbyPoiSnapshot) / loadNearbySnapshot(): NearbyPoiSnapshot?
**Purpose:** Persist / restore the last successful nearby-POI list so Overpass outages can still show the previous result for the same place after process death.
**Inputs:** `NearbyPoiSnapshot` (lat, lon, radiusMeters, category, pois, cachedAt) for save; none for load.
**Outputs:** None for save; snapshot or null when none stored / JSON corrupt.
**Errors:** None; encode/decode failures are non-fatal (save skipped / null returned).
**Side effects:** Reads/writes `findme_preferences` DataStore under key `nearby_snapshot` as JSON.

### nearbyCacheMatches(snapshot, latitude, longitude, radiusMeters, category): Boolean
**Purpose:** Decide whether a cached nearby snapshot may be reused for a failed Overpass request.
**Inputs:** snapshot plus the requested lat/lon/radius/category.
**Outputs:** true when coordinates match at 5 decimal places and radius/category are equal (case-insensitive category).
**Errors:** None.
**Side effects:** None.

### NearbyFetchResult(pois: List<NearbyPoi>, fromCache: Boolean = false)
**Purpose:** Wrapper returned by `getNearbyPois` so the UI can badge cached / offline results.
**Inputs:** POI list and cache flag.
**Outputs:** Data class instance.
**Errors:** None.

### MapPoiCluster(pois: List<NearbyPoi>, latitude: Double, longitude: Double)
**Purpose:** Represent POIs sharing one map-performance cluster cell and its geographic center.
**Inputs:** member POIs and center latitude/longitude.
**Outputs:** immutable cluster data used for map markers.
**Errors:** None.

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

### filterBookmarks(bookmarks: List<BookmarkedPlace>, query: String): List<BookmarkedPlace>
**Purpose:** Filter saved bookmarks by name, category, or coordinates, while keeping newest-first ordering.
**Inputs:** bookmarks list and free-text query.
**Outputs:** Filtered `List<BookmarkedPlace>`; blank query returns the full list sorted newest-first.
**Errors:** None.
**Side effects:** None.

### LocationRepository.reverseGeocode(latitude, longitude, forceReload: Boolean = false): Result<PlaceInfo> (cancellability notes)
**Purpose:** Same as the primary `reverseGeocode` entry above; cancellation propagates as `CancellationException` rather than a `Result` failure.
**Inputs:** latitude, longitude, optional `forceReload`.
**Outputs:** `Result.success(PlaceInfo)` or `Result.failure(Exception)`; cancellation throws `CancellationException` out of the enclosing coroutine.
**Errors:** HTTP errors mapped via `ErrorMessages.forHttp`; transport errors via `ErrorMessages.forThrowable`.
**Side effects:** HTTP GET to nominatim.openstreetmap.org. The OkHttp client has 10s connect and 20s read timeouts. The underlying OkHttp call is cancelled when the coroutine is cancelled.

### LocationRepository.getNearbyPois(latitude, longitude, radiusMeters: Int = 500, limit: Int = 20, category: String = "all"): Result<NearbyFetchResult>
**Purpose:** Fetch nearby named POIs within the given radius via Overpass API with mirror fallback. Cancellable like `reverseGeocode`. Uses a larger candidate limit so results are ranked locally by Haversine distance after fetch; the display limit is applied client-side. Falls back to the in-memory nearby snapshot on Overpass failure when the cache key matches.
**Inputs:** latitude, longitude, optional radiusMeters (default 500), limit (default 20), category filter (all/food/transit/pharmacy/grocery/hospital/parking/atm).
**Outputs:** `Result.success(NearbyFetchResult)` sorted by distance, or `Result.failure(Exception)` when Overpass fails and no matching snapshot exists.
**Errors:** Same mapping as `reverseGeocode`; invalid radius/limit rejected by `require`.
**Side effects:** HTTP POST to overpass-api.de/api/interpreter, falling back to overpass.kumi.systems/api/interpreter on network error or HTTP 429/5xx; updates the in-memory nearby snapshot on success.

### bearingDegrees(lat1, lon1, lat2, lon2): Double; compassDirection(degrees): String
**Purpose:** Initial great-circle bearing from point 1 to point 2 (0..360°), and its 16-wind compass label (N, NE, E, …). Shown on each nearby POI row so users can orient themselves.
**Inputs:** coordinate pairs, or a bearing in degrees.
**Outputs:** bearing degrees; compass label string.
**Errors:** None; assumes valid coordinates.
**Side effects:** None.

### formatDistance(meters: Double, unit: DistanceUnit, locale: Locale? = null): String
**Purpose:** Format a distance for display honoring the selected unit. Guards non-finite/negative inputs, shows "< 1 m" / "< 1 ft" for sub-unit distances, and switches to km/mi before `%.0f` would round up to 1000 m / 5280 ft (e.g. 999.5 m → "1.00 km", not "1000 m").
**Inputs:** distance in meters, `DistanceUnit.METRIC` or `DistanceUnit.IMPERIAL`, optional locale (defaults to `Locale.US`).
**Outputs:** e.g. "1.25 km" / "250 m" / "< 1 m", or "0.78 mi" / "820 ft" / "< 1 ft"; "—" for NaN/Infinity/negative.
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
| `NearbyPoi` | name: String, category: String, latitude: Double, longitude: Double, distanceMeters: Double, openingHours: String? |
| `NearbyFetchResult` | pois: List<NearbyPoi>, fromCache: Boolean |
| `NearbyPoiSnapshot` | latitude: Double, longitude: Double, radiusMeters: Int, category: String, pois: List<NearbyPoi>, cachedAt: Long |
| `OverpassResponse` | elements: List<OverpassElement> |
| `OverpassElement` | id: Long, lat: Double, lon: Double, tags: Map<String,String> |
| `GeoHackPageLink` | label: String, url: String |
| `GeoHackProviderLinks` | provider: String, map: List<GeoHackPageLink>, satellite: List<GeoHackPageLink>, other: List<GeoHackPageLink>, reliability: GeoHackReliability, sourceName: String |
| `SearchHistoryEntry` | latitude: Double, longitude: Double, searchedAt: Long, label: String? = null |
| `SearchHistoryStore` | init(context), saveSearch(latitude, longitude, label: String? = null), loadSearchHistory(), clearSearchHistory(), addSearchEntry(existing, entry, max) |
