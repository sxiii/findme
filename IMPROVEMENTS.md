# Improvement Plan - Findme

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
- [x] **Manual \"Retry\" button** on map and network error cards.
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
- [x] **\"Clear All\" for recent searches**: \"Clear All\" button next to the Recent Searches chip row wipes the search history from DataStore and clears the chip row.
- [x] **Category filtering fixed (Overpass)**: `getNearbyPois()` now fetches all named POIs server-side (`[name]`) and filters categories client-side via `poiCategory.matches()`, replacing the old ANDed bracketed keyword list that returned empty results for food/transit/pharmacy/grocery searches. Regression test added in `BookmarkStoreTest` (newest-first ordering) and query comments document the Overpass semantics.
- [x] **Bookmark order fixed**: `BookmarkStore.loadBookmarks()` now sorts by `savedAt` descending, matching `filterBookmarks()` and the documented newest-first contract.
- [x] **Forward geocode / place-name search**: `LocationRepository.searchPlace` + place-name field on Location tab (Nominatim search API).
- [x] **Recent search labels**: `SearchHistoryEntry.label` persisted; chips prefer short place names over raw coordinates.
- [x] **GPS fallback transparency**: toast when FusedLocation falls back to NYC so users know the pin is not their real location.
- [x] **Accessibility (remaining)**: TalkBack traversal order / semantics for POI action icon row and tab pager.
- [x] **Share current map view**: one-tap share of lat/lon + place name + OpenStreetMap link from the map FAB area.
- [x] **POI open-hours badge**: when Overpass tags include `opening_hours`, show a compact open/closed hint on the POI row.

## Current run plan
- [x] **Offline filter safety**: keep radius/category changes offline when Offline mode is enabled instead of unexpectedly contacting Overpass.
- [x] **Map-intent safety**: encode place names and guard external map launches so malformed names or missing handlers cannot crash the screen.
- [x] **TalkBack POI actions**: keep every nearby-POI action independently discoverable instead of merging the action row into one inaccessible semantic node.
- [x] **Opening-hours clarity**: normalize common OSM values (`24/7`, `off`) and add an explicit `Hours:` label to nearby rows.
- [x] **POI action specificity**: include the POI name in every nearby action label so TalkBack users can distinguish actions in long lists.
- [x] **Nearby filter announcements**: expose selected radius, category, and sort order in one concise accessibility summary.

## Suggested next improvements
- [x] **Nearby filter refresh correctness**: Pass the selected radius/category into the refresh request so Compose state changes cannot trigger a query with stale filters.
- [x] **Destructive-action safety**: Confirm before clearing all saved bookmarks to prevent accidental data loss.
- [x] **Accessibility (TalkBack)**: Tab descriptions now announce the tab title and selected state; cached/offline POI status has an explicit announcement.
- [x] **Battery/Data usage**: Implement a manual \"Refresh\" button for POIs that doesn't trigger a full reverse-geocode lookup, only re-fetches Overpass POIs for the current coordinates.
- [x] **Empty State Illustration**: Add simple iconography/vector graphics for the empty state on the Saved/Location tabs to make it feel less bare.
- [x] **POI distance formatting**: Ensure the distance formatter handles very small (< 1m) distances without breaking the UI.
- [x] **POI action overflow**: Keep the POI action buttons horizontally scrollable on narrow screens so source, share, and bookmark actions remain reachable.
- [x] **Share intent safety**: Handle devices without a share target gracefully instead of allowing an ActivityNotFoundException to interrupt the screen.
- [x] **Cached refresh correctness**: Nearby refresh fallback now matches the requested radius/category rather than stale Compose state.
- [x] **Offline nearby mode**: Add a visible toggle that serves matching persisted POI snapshots without contacting Overpass.
- [x] **Map performance**: Cluster POI markers into 80m grid cells before generating WebView marker JavaScript; cluster popups show the grouped count.
- [x] **Source controls**: Let users open the exact OSM/Overpass source record for a POI and report stale data.
- [x] **Search usability**: Add one-tap deletion for individual recent places; coordinate fields retain centralized validation feedback.
- [x] **Offline cache age**: Cached nearby POI results show when they were saved so users can judge freshness during Overpass outages.
- [ ] **Testing**: Add Compose UI tests for tab navigation, destructive actions, and TalkBack semantics.
- [x] **POI source links**: Nearby results expose a direct OpenStreetMap object link for provenance and stale-data checking.
- [x] **Map URI safety**: POI names are URI-encoded before building external map intents.
- [x] **POI bookmark toggle**: Let users remove a nearby POI bookmark from the same action instead of requiring the Saved tab.
- [x] **Stale-data reporting**: Add a shareable report action containing the POI name, coordinates, and exact OSM source URL.
- [x] **Offline preference persistence**: Remember the user's Offline mode choice across app restarts.
- [x] **Approximate-location support**: Accept Android's coarse location permission instead of requiring precise location.
- [x] **Search field ergonomics**: Add a one-tap clear action to the place-name query field.
- [x] **POI share completeness**: Shared nearby-POI text now includes opening hours and the exact OpenStreetMap source URL when available.
- [ ] **Testing**: Add Compose UI tests for tab navigation, destructive actions, and TalkBack semantics.