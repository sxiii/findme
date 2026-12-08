# Improvement Plan - Findme

## UI/UX Enhancements
- [x] **Copy Feedback**: Add a transient 'Copied!' Toast or snackbar feedback when clicking the copy buttons in `PlaceCard`.
- [x] **Distance Unit Toggle**: Allow switching between Metric (km/m) and Imperial (mi/ft) units globally.
- [ ] **Nearby POI Categorization**: Current POIs lack category iconography; add basic icons for common POI types (Restaurant, Hospital, etc.).
- [ ] **Empty States**: Display user-friendly empty states if no location data/nearby POIs are found.

## Features
- [ ] **Map Persistence**: Store last searched coordinate in Preferences to provide a starting point on app launch.
- [ ] **GeoHack Detail**: Expand GeoHack DB tab to show more provider details beyond just links (e.g., source name, reliability tag).

## Bug Fixes / Maintenance
- [ ] **Error Handling**: Standardize error messaging across `LocationScreen` (currently disparate local errors).
- [ ] **Performance**: Ensure repository calls are fully cancellable if the user switches tabs or triggers a new search.
