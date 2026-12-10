# Improvement Plan - Findme

## UI/UX Enhancements
- [x] **Copy Feedback**: Add a transient 'Copied!' Toast or snackbar feedback when clicking the copy buttons in `PlaceCard`.
- [x] **Distance Unit Toggle**: Allow switching between Metric (km/m) and Imperial (mi/ft) units globally.
- [x] **Nearby POI Categorization**: Add category iconography for common POI types (Restaurant, Hospital, etc.) via `poiIconFor()` in `LocationScreen`.
- [x] **Empty States**: Display user-friendly empty states if no location data/nearby POIs are found.
- [x] **Map Style Switcher**: Toggle between Standard, Dark, and Topographic tiles directly on the map.
- [x] **Map Reload Guard**: Avoid unnecessary WebView reloads when only Compose state changes.

## Features
- [x] **Map Persistence**: Store last searched coordinate in Preferences (`LocationStore` DataStore) and restore on launch.
- [x] **GeoHack Detail**: Expand GeoHack DB tab to show more provider details beyond just links (e.g., source name, reliability tag).
- [x] **Performance**: Ensure repository calls are fully cancellable if the user switches tabs or triggers a new search.
- [x] **Saved/bookmarked places**: Persist favorite coordinates, view in a separate tab, share, copy, delete.

## Suggested next improvements
- [ ] **Nearby Radius Presets**: Add one-tap radius chips so users can quickly switch between 250m / 500m / 1km / 2km without retyping.
- [ ] **DMS Coordinate View**: Show decimal and DMS coordinates together with copy actions for easier cross-tool use.
- [ ] **Data Source Summary**: Surface a small source badge for Nominatim, Overpass, GeoHack, and cached bookmarks to make provenance clearer.
- [ ] **Bookmark Search**: Add text filtering in Saved places so long bookmark lists stay usable.