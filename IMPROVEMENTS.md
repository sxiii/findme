# Improvement Plan - Findme

## Priorities · 2027-01-02
1. Finish the interrupted NearbyUi extraction and restore compilation.
2. Give POI text full width, scroll the action strip and allow long detail sheets to scroll.
3. Encode map labels correctly and include Android geo links when sharing places, bookmarks and POIs.
4. Next: test large fonts and narrow screens with Compose, then localize the remaining POI labels and add opt-in Wikimedia photo previews.

## Completed UI/UX Enhancements
- [x] **Copy Feedback**: Add a transient 'Copied!' Toast or snackbar feedback when clicking the copy buttons in `PlaceCard`.
- [x] **Distance Unit Toggle**: Allow switching between Metric (km/m) and Imperial (mi/ft) units globally.
- [x] **Nearby POI Categorization**: Add category iconography for common POI types (Restaurant, Hospital, etc.) via `poiIconFor()` in `LocationScreen`.
- [x] **Empty States**: Display user-friendly empty states if no location data/nearby POIs are found.
- [x] **Map Style Switcher**: Toggle between Standard, Dark, and Topographic tiles directly on the map.
- [x] **Map Reload Guard**: Avoid unnecessary WebView reloads when only Compose state changes.
- [x] **POI Compass Bearing**: Show compass direction (N/NE/E/…) next to each nearby POI distance.
- [x] **Full POI List**: Show all fetched POIs instead of silently capping the list at 15.
- [x] **Map style persistence sync**: in-map Layers button now notifies `LocationScreen` via `onMapStyleChange` so DataStore persistence actually sees user toggles.
- [x] **Distance unit persistence**: Metric/Imperial preference restored from `LocationStore` on launch.
- [x] **Expanded nearby categories**: Hospital, Parking, ATM chips (scrollable row) with matching Overpass keyword sets.
- [x] **GPS permission denied feedback**: Toast when the user denies location permission.
- [x] **Dark mode system sync**: `MapStyle.AUTO` follows system `isDarkMode` for tile inversion; `Standard` stays light; legacy saved `"Standard"` migrates to `Auto`.
- [x] **Accessibility (partial)**: contentDescription on GPS button, map Layers control, and PlaceCard location icon.

## Completed Features
- [x] **Map Persistence**: Store last searched coordinate in Preferences (`LocationStore` DataStore) and restore on launch.
- [x] **GeoHack Detail**: Expand GeoHack DB tab to show more provider details beyond just links (e.g., source name, reliability tag).
- [x] **Performance**: Ensure repository calls are fully cancellable if the user switches tabs or triggers a new search.
- [x] **Saved/bookmarked places**: Persist favorite coordinates, view in a separate tab, share, copy, delete.
- [x] **Overpass Mirror Fallback**: Try overpass-api.de, then overpass.kumi.systems on network failure or HTTP 429/5xx.
- [x] **HTTP Timeouts**: 10s connect / 20s read / 30s call timeouts on all OkHttp clients (Nominatim, Overpass, GeoHack).
- [x] **Nearby Radius Presets**: Add one-tap radius chips so users can quickly switch between 250m / 500m / 1km / 2km without retyping.
- [x] **DMS Coordinate View**: Show decimal and DMS coordinates together with copy actions for easier cross-tool use.
- [x] **Data Source Summary**: Surface a small source badge for Nominatim, Overpass, GeoHack, and cached bookmarks to make provenance clearer.
- [x] **Bookmark Search**: Add text filtering in Saved places so long bookmark lists stay usable.
- [x] **Stuck loading fix**: Reset `isLoading` when GPS permission is denied; always invoke the location callback so loading never hangs.
- [x] **Cancellable searches**: Introduce a single `searchJob` cancelled before every GPS/manual search and on radius/category chip changes.
- [x] **Full launch restore**: Restore last location including place details and nearby POIs, not just the input fields.
- [x] **POI share respects distance unit**: ensure shared POI text uses the selected metric/imperial unit.
- [x] **Manual "Retry" button** on map and network error cards.
- [x] **Tests** for coordinate validation, permission-state transitions, Overpass parsing with missing coordinates, and stale-search cancellation.
- [x] **Reverse-geocode cache**: cache the last reverse-geocode result per coordinate pair to avoid re-hitting Nominatim on radius/category chip changes.
- [x] **Retry forceReload**: `reverseGeocode(..., forceReload=true)` clears the cache key so Retry actually re-fetches Nominatim.
- [x] **Offline / cached POI snapshot**: last successful nearby list kept in-memory + DataStore; reused when Overpass fails for the same place/radius/category; UI badges cached results.
- [x] **Merge feature branch to main**: both `feat/improvements-dms-nearby-categories` (#1) and `feat/cron-improvements` (#2) are merged into `origin/main`; CI green at commit `a121034`.
- [x] **Saved-tab tap triggers search**: tapping a bookmark now calls `performSearch(lat, lon)` directly and switches to the Location tab.
- [x] **Deduplicate Overpass results**: `distinctBy { Triple(name, latitude, longitude) }` removes duplicate node/way/relation entries before sorting and capping.
- [x] **Bounded LRU cache**: reverse-geocode cache is a 100-entry access-ordered `LinkedHashMap` with `removeEldestEntry`.
- [x] **Search history / recent searches**: `SearchHistoryStore` persists up to 10 recent searches (newest first) in DataStore; `performSearch` records each explicit-coordinate search; `SearchHistoryStore.init(context)` wired into LocationScreen.
- [x] **POI re-center map**: tapping a nearby POI only opens an external map app; add an option to re-center the in-app Leaflet map on the tapped POI.
- [x] **Map POI markers**: the map shows only the searched location marker; render nearby POIs as markers so users can see them spatially.
- [x] **Recent Searches UI**: horizontal chip row under manual search shows up-to-10 recent searches; tapping a chip re-searches those coordinates.
- [x] **Centralized coordinate validation**: manual search and GeoHack tab both route input validation through `ErrorMessages.validateCoordinates` instead of inline `require`/`toDoubleOrNull` checks.
- [x] **"Clear All" for recent searches**: "Clear All" button next to the Recent Searches chip row wipes the search history from DataStore and clears the chip row.
- [x] **Category filtering fixed (Overpass)**: `getNearbyPois()` now fetches all named POIs server-side (`[name]`) and filters categories client-side via `poiCategory.matches()`, replacing the old ANDed bracketed keyword list that returned empty results for food/transit/pharmacy/grocery searches. Regression test added in `BookmarkStoreTest` (newest-first ordering) and query comments document the Overpass semantics.
- [x] **Bookmark order fixed**: `BookmarkStore.loadBookmarks()` now sorts by `savedAt` descending, matching `filterBookmarks()` and the documented newest-first contract.
- [x] **Forward geocode / place-name search**: `LocationRepository.searchPlace` + place-name field on Location tab (Nominatim search API).
- [x] **Recent search labels**: `SearchHistoryEntry.label` persisted; chips prefer short place names over raw coordinates.
- [x] **GPS fallback transparency**: toast when FusedLocation falls back to NYC so users know the pin is not their real location.
- [x] **Accessibility (remaining)**: TalkBack traversal order / semantics for POI action icon row and tab pager.
- [x] **Share current map view**: one-tap share of lat/lon + place name + OpenStreetMap link from the map FAB area.
- [x] **POI open-hours badge**: when Overpass tags include `opening_hours`, show a compact open/closed hint on the POI row.
- [x] **Battery/Data — POI-only refresh button**: `refreshNearbyOnly()` re-fetches Overpass POIs for the current coordinates without re-running reverse-geocode or GeoHack; wired to the Refresh icon in the Nearby card and the error-card Retry.
- [x] **Empty State Illustration**: `EmptyStateCard` now renders a soft circular primary-tinted background behind a 36 dp icon, a bold `title` heading, a supporting `message` body, and an optional `TextButton` CTA. The Saved tab empty state gains a "Search a place" button that navigates back to tab 0.
- [x] **Safe POI category resolution**: `PoiCategory.fromLabel()` resolves a category string and falls back to `ALL` instead of throwing `IllegalArgumentException` on unknown labels — used in `getNearbyPois()` to prevent crashes when a persisted DataStore value is not a valid enum constant.
- [x] **Leisure category**: added `LEISURE` to `PoiCategory` with OSM leisure keywords (park, playground, cinema, theatre, nightclub, gym, swimming_pool, stadium, zoo, etc.); "Leisure" chip shown in the nearby category row.
- [x] **OSM source URL on POIs**: `OverpassElement.type` parsed; each `NearbyPoi` carries `osmUrl` (`https://www.openstreetmap.org/node|way|relation/<id>`); included in the POI share text when present.
- [x] **POI distance formatting**: `formatDistance` handles sub-metre / sub-foot values with `< 1 m` / `< 1 ft` thresholds and switches to km/mi above 999.5 m / 5279.5 ft.
- [x] **OSM source link in POI row**: clickable "OSM source" text link under each POI subtitle when `osmUrl` is present; opens the OpenStreetMap node/way/relation page in the browser.
- [x] **Nearby sort by rating/relevance**: OSM `review:rating` / `review:count` parsed in `LocationRepository`; "By rating" sort chip added (`sortNearbyPois` "rating" mode: highest rating first, unreviewed last, ties broken by review count then distance). Rating badge ("★ 4.5 (12)") shown on the POI title row and included in POI share text.
- [x] **Bookmark category filter**: Saved tab now shows a category chip row (All + distinct categories present in bookmarks); category filter combines with the text filter via `filterBookmarks(..., category=...)`; a stale category selection auto-resets to "all" when its bookmarks are deleted.
- [x] **Empty-state vs error dedupe**: the "No nearby places found" empty state is suppressed while a nearby POI error card is active, so users no longer see a contradictory error card plus empty state.

## Suggested next improvements
- [ ] **Persist nearby preferences**: radius, category, and sort-mode selections currently reset to defaults on launch; persist them in `LocationStore` like map style and distance unit.
- [x] **Leaflet POI popups with rating**: map POI markers now include OSM `review:rating`/`review:count` and an OSM source link in their popups (`buildPoiMarkersJs`).
- [x] **Map dark-mode polish**: `MapStyle.DARK` now uses CartoDB `dark_matter` tiles instead of inverting Standard tiles; proper CARTO/OSM attribution added.
- [x] **Overpass rate-limit back-off**: `executeCancellable` retries HTTP 429 with exponential back-off (1 s → 2 s → 4 s, capped 16 s) inside the same cancellable coroutine.
- [x] **GPS fixes stay inside `searchJob`**: `awaitLocationUpdate()` awaits the GPS fix inline so cancelling `searchJob` cancels pending GPS acquisition; late fixes cannot overwrite a newer manual search.
- [x] **Stale place fix**: `performSearchForCoordinates` clears `placeInfo` at start so a failed reverse-geocode cannot leave a stale place name visible.
- [x] **Nearby preference persistence**: `LocationStore` now persists/restores `nearby_radius`, `nearby_category`, `nearby_sort` across restarts.
- [x] **Place search debounce**: postponed — requires live-as-you-type triggering; current search only fires on an explicit “Search” press.
- [x] **Preference-restore race fixed**: prefs (radius/category/sort/unit/map style) are now restored synchronously in `LaunchedEffect(Unit)` before the initial search fires, instead of a fire-and-forget `scope.launch` that raced with the launch-restore search — the first Overpass fetch can no longer use default values over saved ones.
- [ ] **Live place-search suggestions**: Nominatim typeahead while the user types (needs debounce + request cancellation; currently only explicit Search).
- [x] **POI detail bottom sheet**: tapping a POI row now opens a rich Material 3 bottom sheet with phone, website, wheelchair, cuisine, opening hours, coordinates, rating, and actions (focus, maps, bookmark, copy, share, OSM source, website); detail rows are produced by the testable `poiDetailRows()` helper.
- [x] **Extended POI fields**: `NearbyPoi` now carries `phone`, `website`, `wheelchair`, and `cuisine` parsed from OSM tags; details render inline on the POI row and are included in POI share text.
- [x] **Sort chips consolidation**: distance/name/rating chips now live on the same horizontally scrollable row as the radius chips, reducing vertical UI clutter.

## Bugs fixed (2026-12-29 run)
- [x] **GPS demo fallback no longer persisted as last location**: `performSearch(useGPS=true)` saved the NYC demo coordinates via `LocationStore.saveLastLocation` even when GPS fell back to the demo location, so the next launch restored New York instead of the user's real last place. Persistence now happens only for genuine fixes.
- [x] **GPS never actively acquired a fresh fix**: when `lastLocation` was null (fresh install / cleared location data), `awaitLocationUpdate` immediately fell back to NYC without trying. It now (1) tries the last-known fix (8 s budget), (2) actively requests a fresh high-accuracy fix via `requestLocationUpdates` (10 s budget, updates removed on timeout/cancel), and only then (3) falls back to NYC, flagged so the UI can toast and skip persistence.
- [x] **Map error banner over-triggering**: `WebView.onConsoleMessage` turned every console error — including transient tile-load errors the Leaflet script itself logs — into a pinned "Map rendering warning" overlay. The banner now only appears for hard script/init failures (`JS_ERR`, `Leaflet Init Exception` prefixes).
- [x] **Clickable "Website" link on POI rows**: when a POI has a website tag, a tappable "Website" button now appears next to the "OSM source" link instead of the URL sitting as inert text in the details line.

## Features added (2026-12-29 run)
- [x] **Live place-search suggestions (Nominatim typeahead)**: typing in the place field now shows up to 6 debounced (450 ms) Nominatim suggestions with the place type; tapping one jumps straight there (history recorded, coordinates prefilled) without a second Nominatim name lookup. In-flight requests are cancelled on each keystroke. Nominatim search requests are throttled to ≥1.1 s apart (`nominatimThrottleDelay`, unit-tested) to respect the 1 req/s ToS.
- [x] **Suggestion parsing is testable**: `parsePlaceSuggestions()` drops entries without parseable coordinates, dedupes by (lat, lon), and normalizes coordinates to 6 decimals; covered by unit tests.

## Suggested next improvements (backlog)
- [x] **TalkBack deep audit**: POI row action cluster traversal order (each button keeps its own label; the row carries a merged "Open details for X" description without merging descendants), tab roles (`"<title> tab"` semantics), suggestion list announcements (`"Search <name>"` per row), bookmark row distance/bearing label. Verified in this and the 2026-12-29 runs.
- [ ] **Split LocationScreen.kt (~1900 lines)** into per-screen composables (PoiRow, BookmarkRow, search card, bottom sheet) to keep diffs small. *(Partially done 2026-12-29: PoiRow / BookmarkRow / DistanceUnitToggle / PoiDetailBottomSheet / EmptyStateCard / ErrorCard extracted as private composables; file still 2100+ lines with all three tabs.)*
- [x] **Larger radius presets** (4 km / 10 km) for rural searches. *(Done 2026-12-29 in PR #12: 4 km / 10 km chips added to the radius row.)*
- [x] **i18n**: extract user-facing strings to string resources. *(Done 2026-12-30: all user-visible text + TalkBack labels in `LocationScreen`, `PlaceCard`, and `MapView` routed through `values/strings.xml` (~120 strings). Inter-app share payloads and the data-layer `poiDetailRows` labels stay English on purpose; MapView's generated Leaflet HTML/JS internals remain untranslated.)*
- [x] **Bookmark dedupe**: warn instead of duplicating when bookmarking an already-saved coordinate. *(Done 2026-12-29 in PR #12: `BookmarkMergeOutcome`-aware toasts.)*
- [ ] **i18n leftovers**: translate data-layer detail labels (`poiDetailRows`) and inter-app share payloads when a real second locale is added; i18n of the generated Leaflet HTML/JS in `MapView`.
- [ ] **Compose UI tests**: `PoiDetailBottomSheet` / `PoiRow` interaction tests (needs `createComposeRule` + Robolectric setup).
- [ ] **POI photos**: surface OSM `photo:` tags / Wikimedia thumbnails in the detail sheet. *(Still open: commit `37445ac`'s message claims this was added, but its diff only touches `LocationStore.kt` + 4 lines in `LocationScreen.kt` — no fetch or render code exists.)*

## Bugs fixed (2026-12-30 run)
- [x] **Map error banner over-triggered on tile 4xx**: `WebViewClient.onReceivedHttpError` pinned the "Map tiles returned HTTP 4xx" banner for ANY failed sub-resource — tile providers legitimately return 404 for areas/zooms they have no data for (e.g. OpenTopoMap), leaving a permanent banner over the map. The banner now only appears for hard main-frame failures; transient tile failures are handled by Leaflet's `tileerror` path (logged, not shown).
- [x] **Leaflet marker tooltips double-escaped entities**: `buildPoiMarkersJs` applied one combined JS+HTML escape to both the marker `title` attribute and the popup body, so a name like `O'Brien & Sons` rendered `&amp;` literally in the tooltip. Escaping is now split into two tested layers (`escapeForJsString` + `escapeForHtml` in `data/MapHtml.kt`, covered by `MapHtmlTest`): the title gets JS-string escaping only; the popup HTML gets HTML escaping first, then JS-string escaping.

## Features added (2026-12-30 run)
- [x] **POI "Directions" action**: the POI detail bottom sheet gains a Directions button (Focus / Maps / **Directions** / Bookmark / Copy / Share). It prefers the Google Maps app via a `dir` deep link (`googleMapsDirectionsUrl`, origin = current location when known) and falls back to the OSM directions page in a browser (`poiDirectionsUrl`). Both URL builders are pure and unit-tested (`DirectionsTest`).
- [x] **i18n string extraction**: `strings.xml` went from a 22-string stub to ~120 strings; `LocationScreen`, `PlaceCard`, and `MapView` now use `stringResource` / `Context.getString` for all visible text and accessibility labels (see "i18n leftovers" above for what intentionally stays English).

## Bugs fixed (2026-12-31 run)
- [x] **WIP didn't compile**: the 2026-12-30 run's uncommitted GPS work used `isFixStale` in `LocationScreen.kt` without importing it (the stale test XML from a pre-WIP build masked the failure). `import com.findme.app.data.isFixStale` added; `compileDebugKotlin` verified green.
- [x] **MapView `update` reload path dropped `distanceUnit`**: the AndroidView factory honored the user's metric/imperial choice, but the `update` lambda's `generateMapHtml` call omitted the parameter, so any reload (Retry press, recomposition with changed POIs) regenerated POI popup distances with the default metric unit. Both paths now pass it.
- [x] **Stale last-known GPS fix discarded into the NYC demo fallback**: `awaitLocationUpdate`'s stale-fix branch fell through to the demo location when the fresh acquisition failed, contradicting its own comment ("the stale fix is kept as a fallback"). The function now returns `LocationResolution` with a `LocationFallback` enum (`NONE` / `STALE_LAST_FIX` / `DEMO_LOCATION`): a stale-but-real last fix is reused (toast "may be outdated", still persisted as last location); NYC is used only when no last fix exists at all.

## Features added (2026-12-31 run)
- [x] **Fresh GPS acquisition with stale-fallback** (completes the prior run's uncommitted WIP): last-known fix is checked against `GPS_FIX_STALE_MS` (120 s) via `isFixStale` before being trusted; a fresh high-accuracy `requestLocationUpdates` attempt runs when the cached fix is stale or absent; the stale fix is the last real-position fallback before the demo location. Covered by 4 `isFixStale` unit tests.
- [x] **POI popup hours + distance on the map**: `buildPoiMarkersJs` now adds an opening-hours line (`🕒 …`) and a unit-aware distance line (`1.2 km away` / `3800 ft away`) to each POI's Leaflet popup, and `LocationScreen` passes its persisted `distanceUnit` through.
- [x] **Search-radius circle on the map**: the generated Leaflet HTML draws a dashed `L.circle` (radius = `nearbyRadiusMeters`) around the searched center, tying the radius chips, POI markers, and the map view to the same ground area.
- [x] **Results-truncation indicator**: `NearbyFetchResult` gained `totalMatches` (distinct category-matching POIs before the 20-item cap) and `cachedAt` (snapshot timestamp for cache hits). The nearby card shows "42 places" normally and "Showing top 20 of 87 places" when truncated.
- [x] **Cached-results age**: the "Showing cached results" banner now renders `formatSnapshotAge(snapshot.cachedAt, now)` — "from 12 min ago" / "from 3 h ago" / "from 2 d ago" — so users know how old offline results are. `formatSnapshotAge` is pure and covered by 5 new `LocationDataTest` cases.

## Backlog (2026-12-31 update)
Still open (see "Suggested next improvements" above for details):
- POI photos (needs an image-loading dependency such as Coil; OSM `image`/`photo` tags or Wikimedia thumbnails).
- i18n leftovers (share payloads, `poiDetailRows` labels, generated Leaflet HTML/JS — "away", "OSM source", "Location:" in popups).
- Compose UI tests for `PoiRow` / `PoiDetailBottomSheet`.
- Split `LocationScreen.kt` (~2200 lines, all three tabs in one composable).
New:
- [x] Cosmetic: `generateMapHtml` hardcodes a dark `#121212` map background even for light `Standard`/`Topo` styles (dark placeholder visible while light tiles load). **Done in 2026-12-31 run 2** via the tile-theme-aware `MapChrome` palette.
- [x] Doc drift: `FUNCTIONS.md`'s MapStyle line still describes Dark as "inverted dark tiles" though it now uses native CartoDB `dark_all`. **Corrected in 2026-12-31 run 2.**

## Bugs fixed (2026-12-31 run 2)
- [x] **Map-style restore silently rewrote "Standard" to "Auto"**: `LocationStore.loadMapStyle()` defaulted a missing key to the string `"Standard"` and the screen-side restore special-cased `"Standard" -> MapStyle.AUTO`, so an explicitly chosen Standard style became Auto on the next launch (and in a dark system theme that meant filtered tiles the user never asked for). The store now defaults to `"Auto"` (the actual app default) and the restore block maps labels 1:1.
- [x] **Truncation hint lost on cached snapshots**: `NearbyPoiSnapshot` did not carry `totalMatches`, so when Overpass failed and a snapshot was replayed, `NearbyFetchResult.totalMatches` degraded to `pois.size` and the "Showing top 20 of 87 places" hint vanished. The snapshot now persists `totalMatches: Int?` (default null for backward-compatible deserialization of pre-existing saved JSON), set on fresh fetches and replayed on cache hits (repo + both screen cache-fallback paths).
- [x] **A failed reverse-geocode hid the map and the whole nearby card**: the Location tab rendered everything inside `placeInfo?.let { … }`, so a Nominatim outage (4xx / empty / transient error) that coexisted with a *successful* Overpass fetch made the user lose the map and the POI list that just loaded. The map + nearby card now anchor on `location` (`placeInfo?.coordinates ?: location`) and only `PlaceCard` is gated on the place-name lookup.
- [x] **Map chrome hardcoded dark in light themes** (previous backlog cosmetic): `generateMapHtml` always emitted `#121212` background, `#242424` popups and dark zoom/attribution bars even for light Standard/Topo. A `MapChrome` palette is now derived from the tile theme (dark for Dark style or Auto+dark-system, light otherwise) and applied to the WebView background (factory AND update/reload paths), map placeholder, popups, zoom controls and attribution bar.

## Features added (2026-12-31 run 2)
- [x] **One-tap recovery from an empty nearby list**: the empty-state card now offers a call-to-action — "Try a wider radius" steps `nearbyRadius` to the next preset (250 → 500 → 1000 → 2000 → 4000 → 10000 m, extracted to top-level `NEARBY_RADIUS_PRESETS` shared with the radius chips) and re-fetches; at the maximum radius with a category filter active it offers "Try all categories" instead, and offers no action at the maximum with the "all" filter.
- [x] **DMS coordinates in the POI detail sheet**: `poiDetailRows` now always includes both decimal and DMS coordinate rows (via the existing, unit-tested `formatCoordinate`), matching `PlaceCard`'s dual-format display so the sheet offers both human-readable and surveyor-style coordinates next to the copy buttons.

## Verification (2026-12-31 run 2)
- 123/123 unit tests green locally (`testDebugUnitTest`), up from 120: 3 new — `NearbyPoiSnapshot` serialization round-trip keeping `totalMatches`, legacy JSON (no `totalMatches`) deserializing as null, and `poiDetailRows` DMS-row assertions. `assembleDebug` APK built (~19.5 MB).
- Security scan of added lines: clean (no secrets, no injection surface, no eval/exec/shell/pickle).
- Branch `feat/nearby-polish-map-chrome`, PR, CI, merge to `main`.
