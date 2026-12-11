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

## Suggested next improvements
- [ ] **Merge feature branch to main**: `feat/improvements-dms-nearby-categories` is 8+ commits ahead of `origin/main`; open a PR so CI/APK builds pick up the work.
- [ ] **Saved-tab tap triggers search**: tapping a bookmark currently only fills the coordinate fields; trigger `performSearch` directly.
- [ ] **Deduplicate Overpass results**: node, way, and relation queries can return the same physical place multiple times; deduplicate by name and coordinates before displaying.
- [ ] **Bounded LRU cache**: reverse-geocode cache is currently unbounded; add a bounded LRU policy (e.g., 100 entries) to prevent memory growth.
- [ ] **Update IMPROVEMENTS.md**: mark all completed items as [x] to keep the plan in sync with reality.
