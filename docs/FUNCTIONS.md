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
**Errors:** None; copy actions are wrapped in `ClipboardManager.setPrimaryClip` which never throws on valid input; map intent launch falls back to an OpenStreetMap browser URL if Google Maps is unavailable.
**Side effects:** Writes to system clipboard on copy button press, saves to `BookmarkStore` on bookmark tap, launches external map intent/browser on "Open in maps".
**Touch:** All icon buttons use a 48.dp minimum touch target.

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

### MapView(latitude: Double, longitude: Double, isDarkMode: Boolean, modifier: Modifier, nearbyPois, focusCoordinates, initialMapStyle, onMapStyleChange, onShareMap, distanceUnit)
**Purpose:** Embedded Leaflet map in an Android WebView, centered on the given coordinates, with a marker, optional nearby POI markers, style switcher, an "Open in Maps" FAB, and a "Share map view" button.
**Inputs:** latitude (-90..90), longitude (-180..180), isDarkMode, modifier, optional nearbyPois, optional focusCoordinates, optional initialMapStyle (Auto/Standard/Dark/Topo), optional `onMapStyleChange: (MapStyle) -> Unit` so the parent can persist style changes made via the in-map Layers button, optional `onShareMap: () -> Unit` invoked when the user taps the share button to share the current map view (coordinates + OpenStreetMap link), optional `distanceUnit: DistanceUnit` (default METRIC) used to format the distance shown in POI popups.
**Outputs:** Compose UI.
**Errors:** WebView load errors are caught and shown as a bottom error banner; tile load errors are logged to console. Since the 2026-12-30 fix, only hard main-frame failures pin the banner — tile sub-resource 4xx (a tile provider with no data for an area/zoom) no longer permanently clutters the map.
**Marker escaping:** POI marker titles are JS-string-escaped only (`escapeForJsString`), while popup HTML is HTML-escaped first, then JS-string-escaped (`escapeForJsString(escapeForHtml(...))`). Feeding HTML entities to the `title` attribute would render `&amp;` literally in the tooltip.
**Side effects:** Loads remote Leaflet CSS/JS from cdnjs; OpenStreetMap tiles from tile.openstreetmap.org; invokes `onMapStyleChange` when the user cycles Auto/Standard/Dark/Topo.
**Radius circle:** the generated HTML also draws a dashed `L.circle` around the searched center with `radius = nearbyRadiusMeters` so the radius chips, POI markers, and map view read against the same ground area.
**Unit consistency:** `distanceUnit` is applied on BOTH the AndroidView factory and the `update` reload path (a 2026-12-31 fix — the update path used to drop it, so a Retry reload silently reset imperial popup distances to metric).
**Map styles:** `Auto` follows `isDarkMode` (system theme) for OSM tile inversion via CSS filter; `Standard` always uses light OSM tiles; `Dark` always uses CartoDB `dark_all` tiles (natively dark — no CSS filter, since the 2026-12-30 change); `Topo` uses OpenTopoMap. The persisted style label round-trips 1:1 through `LocationStore` — the legacy `"Standard" → Auto` migration was removed on 2026-12-31 (run 2) because it silently rewrote an explicitly chosen Standard back to Auto on restart.
**Chrome palette:** the generated page's UI chrome (WebView background, map placeholder, popups, zoom controls, attribution bar) follows the tile theme — dark chrome for `Dark` style or `Auto` + dark system theme, light chrome for Standard/Topo — so a light map never sits on a dark placeholder while tiles load (`MapChrome` / `mapChrome(darkChrome)` in `MapView.kt`; the WebView `setBackgroundColor` is kept in sync on the factory AND the update/reload path).
**Persistence:** Parent (`LocationScreen`) persists the selected map style via `LocationStore.saveMapStyle` / `loadMapStyle` so it survives restarts. The Layers button exposes `contentDescription = "Map style: <label>"` for TalkBack.

### ProviderCard(provider: GeoHackProviderLinks, context: Context)
**Purpose:** Card listing external map links for one GeoHack provider, grouped into map/satellite/other sections.
**Inputs:** provider links, Android context for launching intents.
**Outputs:** Compose UI.
**Errors:** Invalid URLs are caught by `runCatching` and silently skipped.
**Side effects:** Launches `Intent.ACTION_VIEW` with the link URL when a link button is tapped.

## UI Layer — `com.findme.app.ui.screens`

### LocationScreen(isDarkMode: Boolean)
**Purpose:** Main screen: GPS location button, place-name search, manual coordinate search, place info card, map, nearby POI list, GeoHack DB tab.
**Inputs:** isDarkMode flag.
**Outputs:** Compose UI.
**Errors:** Location permission denied → permission dialog; invalid coordinates / empty place query → error card; API failures → error text.
**Side effects:** Requests location permissions, calls Nominatim (search + reverse)/Overpass/GeoHack over the network, launches map intents. Recent-search chips prefer a stored place label when present.
**Map anchoring (2026-12-31 run 2):** the Location tab renders `MapView` + the nearby card from `placeInfo?.coordinates ?: location`, so a Nominatim reverse-geocode failure (or an in-flight lookup) no longer hides the map and the POI list Overpass already fetched; `PlaceCard` renders only when the place-name lookup succeeded.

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

### refreshNearbyOnly() [local to LocationScreen]
**Purpose:** Cancel any in-flight `searchJob` and launch `refreshNearbyPois` for the current `location`. No-op when no location is set.
**Inputs:** None (reads `location`, `nearbyRadius`, `nearbyCategory` from screen state).
**Outputs:** None.
**Errors:** None at launch; failures surface via `nearbyError`.
**Side effects:** Cancels previous search job; starts a coroutine that hits Overpass only.

### EmptyStateCard(title: String, message: String, icon: ImageVector, contentDescription: String, actionLabel: String? = null, onAction: (() -> Unit)? = null, modifier: Modifier = Modifier) [local to LocationScreen]
**Purpose:** Shared empty-state card with a soft circular icon background, bold title, supporting message, and an optional call-to-action button — used for Saved / filter / nearby empty lists.
**Inputs:** title, message text, Material icon, TalkBack contentDescription, optional `actionLabel`/`onAction` button pair.
**Outputs:** Compose UI.
**Errors:** None.
**Side effects:** None; the optional action button invokes `onAction`.
**Nearby empty state:** when no POIs match, the card offers a one-tap recovery — "Try a wider radius" steps `nearbyRadius` to the next entry of the top-level `NEARBY_RADIUS_PRESETS` list (250 → 500 → 1000 → 2000 → 4000 → 10000 m) and re-fetches; at the maximum radius with a category filter active it offers "Try all categories" instead, and offers no action at the maximum with the "all" filter.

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

### PoiDetailBottomSheet(poi, distanceUnit, origin, onDismiss, onFocusOnMap, onOpenInMaps, onDirections, onCopyCoordinates, onSharePoi, onBookmarkPoi, onOpenWebsite, onOpenOsmSource) [local to LocationScreen]
**Purpose:** Material 3 modal bottom sheet with the rich POI detail view: distance + compass bearing from the current location, rating, detail rows (`poiDetailRows` — decimal AND DMS coordinates are always present), conditional website/OSM-source buttons, and an action row (Focus / Maps / Directions / Bookmark / Copy / Share).
**Inputs:** the selected POI, distance unit, optional origin (current location), action callbacks; `onOpenWebsite`/`onOpenOsmSource` are present only when the POI carries those tags.
**Outputs:** Compose UI.
**Errors:** None.
**Side effects:** Each action delegates to the corresponding `LocationScreen` helper (map focus, external maps, directions, clipboard, share sheet, bookmark store).

### openPoiDirections(poi: NearbyPoi) [local to LocationScreen]
**Purpose:** Opens turn-by-turn directions to the POI. Prefers the Google Maps app (deep link via `googleMapsDirectionsUrl`, origin = current location when known); falls back to the OSM directions page in a browser (`poiDirectionsUrl`) when no maps app is installed.
**Inputs:** the target POI.
**Outputs:** None.
**Errors:** None — the OSM fallback URL always opens in a browser.
**Side effects:** Launches `Intent.ACTION_VIEW` (pinned to `com.google.android.apps.maps` when installed, unstructured otherwise).

## Data Layer — `com.findme.app.data`

### escapeForJsString(s: String): String / escapeForHtml(s: String): String [MapHtml.kt]
**Purpose:** Two-layer text escaping for the Leaflet marker JavaScript generated by `MapView.buildPoiMarkersJs`. `escapeForHtml` handles the HTML inside the popup body (escapes `&`, `<`, `>`, `"`); `escapeForJsString` handles the surrounding JS single-quoted literal (escapes `\` first, then `'`, collapses newlines). Compose as `escapeForJsString(escapeForHtml(text))`; use `escapeForJsString` alone for the marker `title` attribute.
**Inputs:** arbitrary text (typically OSM POI names/categories).
**Outputs:** the escaped string, ready for string interpolation into JS/HTML.
**Errors:** none; pure string transformation.
**Side effects:** none. Covered by `MapHtmlTest`.

### isFixStale(ageMs: Long, thresholdMs: Long = GPS_FIX_STALE_MS): Boolean [LocationData.kt]
**Purpose:** Decide whether a cached last-known GPS fix is too old to be treated as the user's current position. `awaitLocationUpdate` uses it to prefer an actively requested high-accuracy fix when the cached one is stale (a last fix from another city/timezone otherwise shows nearby POIs for the wrong place), while keeping the stale fix as a fallback so the screen never falls through to the fake NYC demo location.
**Inputs:** age of the fix in milliseconds (now − location.time); optional threshold, default `GPS_FIX_STALE_MS` (120 s).
**Outputs:** true when `ageMs > thresholdMs`; small or negative (clock-skew) ages are treated as fresh.
**Errors:** none; pure.
**Side effects:** none. Covered by `LocationDataTest`.

### formatSnapshotAge(cachedAtMs: Long, nowMs: Long): String [LocationData.kt]
**Purpose:** Human-readable relative age of a cached nearby POI snapshot ("just now", "12 min ago", "3 h ago", "2 d ago"); the Location tab's "Showing cached results" banner renders it from `NearbyPoiSnapshot.cachedAt`.
**Inputs:** the snapshot's creation time (epoch millis) and the current time (pass explicitly in tests).
**Outputs:** "just now" for ages under a minute or for non-positive (clock-skew) ages; otherwise minutes (< 1 h), hours (< 1 d), or days.
**Errors:** none; pure.
**Side effects:** none. Covered by `LocationDataTest`.

### poiDetailRows(poi: NearbyPoi): List<Pair<String, String>> [LocationData.kt]
**Purpose:** Label/value rows for the `PoiDetailBottomSheet` detail view. Optional OSM tags (Phone, Website, Opening hours, Cuisine, Wheelchair access) appear only when present; coordinate rows are always present — decimal (`formatCoordinate(..., DECIMAL)`) and, since 2026-12-31 run 2, DMS (`formatCoordinate(..., DMS)`) — so the sheet offers both human-readable and surveyor-style coordinates alongside the copy buttons.
**Inputs:** the selected `NearbyPoi`.
**Outputs:** ordered list of (label, value) pairs.
**Errors:** none; pure.
**Side effects:** none. Covered by `LocationDataTest` (label set + both coordinate formats, absent-field omission).

### awaitLocationUpdate(context: Context): LocationResolution [LocationScreen.kt]
**Purpose:** Resolves a GPS fix for the "Get GPS Location" button without ever hanging the UI: (1) last-known fix within 8 s when it is not stale per `isFixStale`; (2) otherwise a fresh high-accuracy request within 10 s; (3) when the fresh acquisition fails, the stale last-known fix — if one exists — instead of the NYC demo location, which is used only when no last fix exists at all.
**Inputs:** Android context (used for the FusedLocationProviderClient and permission check; a missing permission short-circuits to the demo location).
**Outputs:** `LocationResolution(latitude, longitude, fallback)` where `fallback` is `NONE` (fresh/current fix), `STALE_LAST_FIX` (an older real fix reused after fresh acquisition failed — toast "may be outdated", still persisted as last location), or `DEMO_LOCATION` (NYC demo — toast, never persisted).
**Errors:** play-services failures degrade to the next fallback step instead of throwing; cancellation propagates from the caller's coroutine (the screen cancels `searchJob` on newer searches).
**Side effects:** registers/deregisters `requestLocationUpdates` listeners; the caller persists `LocationStore.saveLastLocation` for everything except `DEMO_LOCATION`.

### buildPoiMarkersJs(pois: List<NearbyPoi>, distanceUnit: DistanceUnit = DistanceUnit.METRIC): String [MapView.kt]
**Purpose:** Generate the Leaflet marker JavaScript for the nearby POIs rendered by `MapView`. Each marker binds a popup showing the name, category with optional rating/count, optional opening hours, optional distance ("1.2 km away" in the selected `distanceUnit`), the coordinates, and an OSM source link. Dynamic text goes through `escapeForHtml` then `escapeForJsString`; the marker `title` gets JS-string escaping only.
**Inputs:** POI list (may be empty → empty string), unit used to format the popup distance.
**Outputs:** JavaScript source, one `L.marker(...).bindPopup(...);` statement per line.
**Errors:** none; pure string builder.
**Side effects:** none. The escape layers it relies on are covered by `MapHtmlTest`; the builder itself is private to `MapView.kt` and untested directly.

### coordinateForUrl(value: Double): String [Directions.kt]
**Purpose:** Format one coordinate for URL use: 6 decimals, `Locale.US` (dot decimal separator).
**Inputs:** any `Double`.
**Outputs:** e.g. `40.720000`.
**Errors:** none.
**Side effects:** none.

### poiDirectionsUrl(poi: NearbyPoi, origin: Pair<Double, Double>? = null): String [Directions.kt]
**Purpose:** OpenStreetMap directions URL to the POI; includes `from=` when [origin] is supplied.
**Inputs:** target POI, optional origin coordinates.
**Outputs:** `https://www.openstreetmap.org/directions/osm?to=…` (or `?from=…&to=…`).
**Errors:** none.
**Side effects:** none. Browser-only fallback used by `openPoiDirections`.

### googleMapsDirectionsUrl(destinationLat, destinationLon, origin: Pair<Double, Double>? = null, travelMode: String = "driving"): String [Directions.kt]
**Purpose:** Google Maps `dir` deep link (works in-app and in a browser). Unknown travel modes fall back to `"driving"` so the link stays valid.
**Inputs:** destination coordinates, optional origin, optional travel mode (`driving|walking|bicycling|transit`).
**Outputs:** `https://www.google.com/maps/dir/?api=1[&origin=…]&destination=…&travelmode=…`.
**Errors:** none.
**Side effects:** none.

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
**Purpose:** Load the persisted map style, defaulting to "Auto" (the app's default `MapStyle`) when none has been saved.
**Inputs:** None.
**Outputs:** Style label string ("Auto", "Standard", "Dark", "Topo").
**Errors:** None; missing key returns default "Auto".
**Side effects:** Reads from `findme_preferences` DataStore.
**Note (2026-12-31 run 2):** the old default "Standard" (plus a screen-side `"Standard" → AUTO` migration) silently rewrote an explicitly chosen Standard back to Auto on restart; labels now round-trip 1:1 through the restore block in `LocationScreen`.

### LocationStore.saveDistanceUnit(unit: String) / loadDistanceUnit(): String
**Purpose:** Persist / restore the user's Metric vs Imperial distance preference across app restarts.
**Inputs:** unit label string ("METRIC" or "IMPERIAL") for save; none for load.
**Outputs:** None for save; unit label string for load (defaults to "METRIC").
**Errors:** None; DataStore failures are non-fatal for save; missing key returns "METRIC".
**Side effects:** Reads/writes `findme_preferences` DataStore under key `distance_unit`.

### LocationStore.saveNearbySnapshot(snapshot: NearbyPoiSnapshot) / loadNearbySnapshot(): NearbyPoiSnapshot?
**Purpose:** Persist / restore the last successful nearby-POI list so Overpass outages can still show the previous result for the same place after process death.
**Inputs:** `NearbyPoiSnapshot` (lat, lon, radiusMeters, category, pois, cachedAt, totalMatches) for save; none for load. `totalMatches` (distinct POIs found before the display cap at fetch time) is optional — snapshots persisted before 2026-12-31 run 2 load with `totalMatches = null` and callers fall back to `pois.size`.
**Outputs:** None for save; snapshot or null when none stored / JSON corrupt.
**Errors:** None; encode/decode failures are non-fatal (save skipped / null returned).
**Side effects:** Reads/writes `findme_preferences` DataStore under key `nearby_snapshot` as JSON.

### nearbyCacheMatches(snapshot, latitude, longitude, radiusMeters, category): Boolean
**Purpose:** Decide whether a cached nearby snapshot may be reused for a failed Overpass request.
**Inputs:** snapshot plus the requested lat/lon/radius/category.
**Outputs:** true when coordinates match at 5 decimal places and radius/category are equal (case-insensitive category).
**Errors:** None.
**Side effects:** None.

### NearbyFetchResult(pois: List<NearbyPoi>, fromCache: Boolean = false, totalMatches: Int? = null, cachedAt: Long? = null)
**Purpose:** Wrapper returned by `getNearbyPois` so the UI can badge cached / offline results. `totalMatches` is the number of distinct category-matching POIs found before the display cap (the UI renders "Showing top N of M" when truncated) and is null when unknown; `cachedAt` is the snapshot creation time (epoch millis) when `fromCache` is true, rendered as a relative age via `formatSnapshotAge`, and null for fresh fetches.
**Inputs:** POI list, cache flag, optional pre-cap match count, optional snapshot timestamp.
**Outputs:** Data class instance.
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

### BookmarkStore.saveBookmark(latitude: Double, longitude: Double, name: String?, category: String?): BookmarkMergeOutcome
**Purpose:** Persist a bookmarked place/coordinate with optional name and category. Duplicates are merged (see `mergeBookmarks`) instead of appended.
**Inputs:** latitude, longitude, optional name, optional category.
**Outputs:** `BookmarkMergeOutcome.ADDED` when a new entry was created, `BookmarkMergeOutcome.REPLACED_EXISTING` when an existing bookmark at the same (or ≈10 m near) coordinate was replaced. Callers use the outcome to toast "Bookmarked …" vs "Already bookmarked: …".
**Errors:** None.
**Side effects:** Writes to `findme_bookmarks` DataStore.

### mergeBookmarks(existing: List<BookmarkedPlace>, new: BookmarkedPlace): Pair<List<BookmarkedPlace>, BookmarkMergeOutcome>
**Purpose:** Pure merge used by `BookmarkStore.saveBookmark`: insert `new` into `existing` without creating coordinate duplicates. Detects duplicates by exact coordinate equality AND by 5-decimal (≈10 m grid) near-match, which catches re-saves after GPS drift (e.g. 51.507401 vs 51.507402). Matched entries are removed and `new` takes their place, so fresh name/category/coordinates surface.
**Inputs:** current bookmark list and the bookmark to save.
**Outputs:** updated list (never contains two entries for the same place) plus the merge outcome.
**Errors:** None; non-finite coordinates simply skip the near-match grid key.
**Side effects:** None (pure, unit-testable).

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

## Screen extraction and map links (2027-01-02)

The existing `PoiRow`, `PoiDetailBottomSheet`, `BookmarkRow`, `DistanceUnitToggle`,
`EmptyStateCard`, `ErrorCard`, `ProviderCard`, and `poiIconFor` functions move to
`ui/screens/NearbyUi.kt` with internal visibility. Their inputs, callbacks and
behavior remain unchanged except that the detail sheet body scrolls vertically,
and nearby actions occupy a separate horizontally scrollable row so text retains
its full width on small screens. `MIN_TOUCH_TARGET` and radius presets are shared
internal constants. `ProviderCard` launches links; `BookmarkRow` delegates copy,
share, delete and selection callbacks; `poiIconFor` maps category to Material icon.
`PoiRow` delegates detail/focus/maps/bookmark/copy/share/source/website actions.
`ErrorCard(title, message, onRetry)` renders errors and delegates Retry.

### geoUri(latitude: Double, longitude: Double, label: String? = null): String [Directions.kt]
Returns an Android geo URI with six-decimal, locale-independent coordinates and an
optional percent-encoded UTF-8 label. Blank labels are omitted. Pure function with
no I/O; used by POI, place-card and map external-open actions and place shares.
This prevents punctuation in names from being interpreted as query delimiters.

### GeoUriTest
`plainCoordinates`, `encodedLabel`, `blankLabel`, and `localeIndependent` verify
coordinate precision, UTF-8 labels, omitted blank labels, and stable decimal dots.
No network or Android runtime required.

## Data Classes

| Class | Fields |
|-------|--------|
| `LocationCoordinates` | latitude: Double, longitude: Double |
| `PlaceInfo` | coordinates, address: String, description: String, displayName: String |
| `AddressInfo` | road, suburb, city, town, county, state, postcode, country, countryCode (all nullable) |
| `ReverseGeocodeResult` | address: AddressInfo, lat: String, lon: String, displayName: String |
| `NearbyPoi` | name: String, category: String, latitude: Double, longitude: Double, distanceMeters: Double, openingHours: String?, osmUrl: String?, rating: Double?, reviewCount: Int?, phone: String?, website: String?, wheelchair: String?, cuisine: String? |
| `NearbyFetchResult` | pois: List<NearbyPoi>, fromCache: Boolean, totalMatches: Int? = null, cachedAt: Long? = null |
| `NearbyPoiSnapshot` | latitude: Double, longitude: Double, radiusMeters: Int, category: String, pois: List<NearbyPoi>, cachedAt: Long, totalMatches: Int? = null |
| `OverpassResponse` | elements: List<OverpassElement> |
| `OverpassElement` | id: Long, lat: Double, lon: Double, tags: Map<String,String> |
| `GeoHackPageLink` | label: String, url: String |
| `GeoHackProviderLinks` | provider: String, map: List<GeoHackPageLink>, satellite: List<GeoHackPageLink>, other: List<GeoHackPageLink>, reliability: GeoHackReliability, sourceName: String |
| `SearchHistoryEntry` | latitude: Double, longitude: Double, searchedAt: Long, label: String? = null |
| `SearchHistoryStore` | init(context), saveSearch(latitude, longitude, label: String? = null), loadSearchHistory(), clearSearchHistory(), addSearchEntry(existing, entry, max) |
