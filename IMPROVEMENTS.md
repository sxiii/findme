# Findme — Improvement Suggestion List

## Bugs

1. **POI rows don't open in maps** — `LocationScreen.kt` line ~504: POI list rows have `onClick = { /* open POI in external maps */ }` (empty). Tapping a POI does nothing. Should launch a `geo:` Intent or OpenStreetMap link.
2. **Dead/broken MapLibreMap.kt** — imports `com.mapbox.*` classes that are not declared as dependencies in `app/build.gradle.kts`. The file is not referenced anywhere in the app (LocationScreen uses `MapView`, not `MapLibreMap`). It will fail to compile if ever included.
3. **Duplicate haversineMeters** — `LocationRepository.calculateDistanceMeters` (private, lines 105-114) duplicates `LocationData.haversineMeters` (public, lines 123-132). Should delegate to the shared function.
4. **FUNCTIONS.md documentation mismatches** — references `FindmeTest.kt` but the actual test file is `LocationDataTest.kt`; references `LocationRepository.haversineMeters` but the method lives in `LocationData`.

## Features / UX improvements

5. **POI rows: open in external maps** — tapping a nearby POI should open it in Google Maps / OSM via `geo:` Intent with fallback to browser.
6. **POI rows: copy coordinates** — POI rows already have a copy button, but should also copy the POI's coordinates (not just the name).
7. **Distance comparison toggle** — PlaceCard already shows Haversine + Equirectangular distances; expose the same dual-distance display for nearby POIs.
8. **Recent locations history** — store last N searched coordinates in DataStore for quick re-selection.
9. **Pull-to-refresh** — add swipe-to-refresh on the POI list to re-fetch without re-entering coordinates.
10. **Dark theme tile layer** — MapView loads Leaflet with default tiles; add a dark tile URL when `isDarkMode` is true.
11. **GeoHack link validation** — validate extracted URLs before display (some may be malformed or dead).
12. **Share POI individually** — add a share button on each POI row (currently only the main PlaceCard has share).

## Work items selected for this run

- Fix bug #1: POI click handler opens POI in external maps ✓ (LocationScreen.kt lines 498-520)
- Fix bug #2: remove dead MapLibreMap.kt ✓ (stripped to placeholder)
- Fix bug #3: deduplicate haversineMeters (delegate to LocationData) ✓ (LocationRepository.kt line 106)
- Fix bug #4: correct FUNCTIONS.md documentation mismatches ✓ (tests/class references fixed)
- Feature #6: POI rows copy coordinates (in addition to name) ✓ (LocationScreen.kt lines 555-578)
- Feature #10: Dark theme tile layer + Street/Dark/Satellite layer toggle ✓ (MapView.kt)
- Missing import `LocationData` in LocationScreen.kt ✓
- Rewrote LocationDataTest.kt with proper package/class wrapper + 11 new tests ✓

## Next cycle candidates

- Pull-to-refresh on POI list (swipe-to-refresh)
- Recent locations history via DataStore
- GeoHack link validation before display
- Distance comparison toggle for POI rows (showAllDistances already wired at row level)
