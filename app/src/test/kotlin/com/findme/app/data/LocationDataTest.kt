package com.findme.app.data

import org.junit.Test
import org.junit.Assert.*
import com.findme.app.data.CoordinateFormat
import com.findme.app.data.DistanceUnit
import com.findme.app.data.NearbyPoi
import com.findme.app.data.BookmarkedPlace
import com.findme.app.data.sortNearbyPois
import com.findme.app.data.bookmarkDistanceAndBearing
import com.findme.app.data.compassDirection
import com.findme.app.data.dms
import com.findme.app.data.equirectangularMeters
import com.findme.app.data.formatCoordinate
import com.findme.app.data.formatDistance
import com.findme.app.data.haversineMeters
import com.findme.app.data.nearbyCacheMatches
import com.findme.app.data.NearbyPoiSnapshot
import com.findme.app.data.filterBookmarks
import com.findme.app.data.formatPoiRating
import com.findme.app.data.poiDetailRows
import com.findme.app.data.baseZoomForRadius

class LocationDataTest {

    @Test
    fun geoHackPageUrl_knownCoordinates_producesExpectedShape() {
        val url = GeoHackPageExtractor.pageUrl(40.7128, -74.0060)
        assertTrue(url.startsWith("https://geohack.toolforge.org/geohack.php?params="))
        assertTrue(url.contains("40.712800_N"))
        assertTrue(url.contains("74.006000_W"))
    }

    @Test
    fun geoHackPageUrl_southernWesternHemisphere_usesCorrectMarkers() {
        val url = GeoHackPageExtractor.pageUrl(-33.8688, 151.2093) // Sydney
        assertTrue(url.contains("33.868800_S"))
        assertTrue(url.contains("151.209300_E"))
    }

    @Test
    fun geoHackPageUrl_outOfRangeLatitude_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            GeoHackPageExtractor.pageUrl(91.0, 0.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GeoHackPageExtractor.pageUrl(-91.0, 0.0)
        }
    }

    @Test
    fun geoHackPageUrl_outOfRangeLongitude_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            GeoHackPageExtractor.pageUrl(0.0, 181.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            GeoHackPageExtractor.pageUrl(0.0, -181.0)
        }
    }

    @Test
    fun haversineMeters_knownDistance_nycLondon() {
        val dist = haversineMeters(40.7128, -74.0060, 51.5074, -0.1278)
        assertTrue("Expected ~5570 km, got ${dist / 1000.0} km", dist > 5500000.0 && dist < 5650000.0)
    }

    @Test
    fun haversineMeters_symmetry() {
        val a = haversineMeters(40.7128, -74.0060, 51.5074, -0.1278)
        val b = haversineMeters(51.5074, -0.1278, 40.7128, -74.0060)
        assertEquals(a, b, 1.0)
    }

    @Test
    fun haversineMeters_zeroDistance() {
        val dist = haversineMeters(40.7128, -74.0060, 40.7128, -74.0060)
        assertEquals(0.0, dist, 1e-6)
    }

    @Test
    fun equirectangularMeters_zeroDistance() {
        val dist = equirectangularMeters(40.7128, -74.0060, 40.7128, -74.0060)
        assertEquals(0.0, dist, 1e-6)
    }

    @Test
    fun formatCoordinate_decimalAndDms() {
        val dec = formatCoordinate(40.7128, -74.0060, CoordinateFormat.DECIMAL)
        assertEquals("40.712800, -74.006000", dec)

        val dms = formatCoordinate(40.7128, -74.0060, CoordinateFormat.DMS)
        assertTrue(dms.contains("40°"))
        assertTrue(dms.contains("N"))
    }

    @Test
    fun dms_knownValues() {
        val latN = dms(40.7128, true)
        assertTrue(latN.contains("N"))
        val latS = dms(-33.8688, true)
        assertTrue(latS.contains("S"))
        val lonW = dms(-74.0060, false)
        assertTrue(lonW.contains("W"))
        val lonE = dms(2.2945, false)
        assertTrue(lonE.contains("E"))
    }

    @Test
    fun dms_roundsSecondsBeforeSplitting_noSixtySeconds() {
        // 40.999999 -> degrees=40, minutes=59, seconds should round to ~59 not roll to 60
        val out = dms(40.999999, true)
        assertFalse("Seconds must not render as 60: $out", out.contains("60\""))
        assertFalse("Minutes must not render as 60: $out", out.contains("60'"))
    }

    @Test
    fun dms_minuteCarry() {
        // 40.998333 -> approx 40° 59' 54" N, seconds round up to carry into minutes
        val out = dms(40.998333, true)
        assertTrue("Unexpected: $out", out.contains("40°") && out.contains("N"))
        assertFalse("Seconds must not render as 60: $out", out.contains("60\""))
    }

    @Test
    fun dms_degreeCarry() {
        // 89.9999 -> seconds/minutes carry into degrees; degrees must stay <= 89
        val out = dms(89.9999, true)
        assertTrue("Degree carry boundary: $out", out.startsWith("89") || out.startsWith("90"))
        assertFalse("Seconds must not render as 60: $out", out.contains("60\""))
    }

    @Test
    fun bearingDegrees_knownValues() {
        // NYC to London is roughly NE
        val bearing = bearingDegrees(40.7128, -74.0060, 51.5074, -0.1278)
        assertTrue("Expected NE-ish bearing, got $bearing", bearing >= 0.0 && bearing <= 90.0)
    }

    @Test
    fun compassDirection_16points() {
        assertEquals("N", compassDirection(0.0))
        assertEquals("NNE", compassDirection(22.5))
        assertEquals("NE", compassDirection(45.0))
        assertEquals("E", compassDirection(90.0))
        assertEquals("S", compassDirection(180.0))
        assertEquals("W", compassDirection(270.0))
    }

    @Test
    fun formatDistance_metricAndImperial() {
        val metric = formatDistance(1500.0, DistanceUnit.METRIC, null)
        assertTrue(metric.contains("km"))
        val imperial = formatDistance(1500.0, DistanceUnit.IMPERIAL, null)
        assertTrue(imperial.contains("ft"))
    }

    @Test
    fun formatDistance_subMetreAndSubFoot() {
        assertEquals("< 1 m", formatDistance(0.4, DistanceUnit.METRIC, null))
        assertEquals("< 1 ft", formatDistance(0.1, DistanceUnit.IMPERIAL, null))
    }

    @Test
    fun formatDistance_avoidsThousandUnitRounding() {
        // %.0f would round 999.5 -> 1000; formatter must switch to km instead.
        val metric = formatDistance(999.5, DistanceUnit.METRIC, null)
        assertTrue("Expected km for 999.5 m, got $metric", metric.contains("km"))
        assertFalse("Must not show 1000 m: $metric", metric.contains("1000 m"))

        // 1609.34 m ≈ 5280 ft; just under that in feet should stay in ft,
        // just at the round-up boundary should switch to mi.
        val almostMile = formatDistance(1609.0, DistanceUnit.IMPERIAL, null)
        val atMileBoundary = formatDistance(1609.344, DistanceUnit.IMPERIAL, null) // ~5280.00 ft
        // 5279.5 ft / 3.28084 ≈ 1609.19 m — ensure we don't print "5280 ft"
        val boundaryFeet = formatDistance(1609.19, DistanceUnit.IMPERIAL, null)
        assertFalse("Must not show 5280 ft: $boundaryFeet", boundaryFeet.contains("5280 ft"))
        assertTrue(almostMile.contains("ft") || almostMile.contains("mi"))
        assertTrue(atMileBoundary.contains("mi") || atMileBoundary.contains("ft"))
    }

    @Test
    fun formatDistance_nonFiniteOrNegative_emDash() {
        assertEquals("—", formatDistance(Double.NaN, DistanceUnit.METRIC, null))
        assertEquals("—", formatDistance(Double.POSITIVE_INFINITY, DistanceUnit.IMPERIAL, null))
        assertEquals("—", formatDistance(-5.0, DistanceUnit.METRIC, null))
    }

    @Test
    fun overpassEndpoints_primaryAndFallbackConfigured() {
        assertEquals(
            "https://overpass-api.de/api/interpreter",
            LocationRepository.OVERPASS_ENDPOINTS.first()
        )
        assertTrue(LocationRepository.OVERPASS_ENDPOINTS.size >= 2)
        assertTrue(LocationRepository.OVERPASS_ENDPOINTS.any { it.contains("kumi") })
    }

    @Test
    fun bearingAndCompass_knownDirections() {
        // Due north
        assertEquals("N", compassDirection(bearingDegrees(51.5, -0.12, 52.5, -0.12)))
        // Due south
        assertEquals("S", compassDirection(bearingDegrees(52.5, -0.12, 51.5, -0.12)))
        // NYC -> London is NE
        val b = bearingDegrees(40.7128, -74.0060, 51.5074, -0.1278)
        assertTrue("Expected NE-ish bearing $b", b >= 0.0 && b <= 90.0)
        assertEquals("NE", compassDirection(b))
    }

    @Test
    fun bearing_wrapAround() {
        // Crossing the antimeridian eastbound: 179°E -> 179°W is ~90° east.
        val b = bearingDegrees(0.0, 179.0, 0.0, -179.0)
        assertTrue("Expected ~90° eastbound, got $b", b in 89.0..91.0)
    }

    @Test
    fun nearbyCacheMatches_sameKey_accepts() {
        val snapshot = NearbyPoiSnapshot(
            latitude = 40.71280,
            longitude = -74.00600,
            radiusMeters = 500,
            category = "food",
            pois = emptyList()
        )
        assertTrue(nearbyCacheMatches(snapshot, 40.712801, -74.006002, 500, "FOOD"))
    }

    @Test
    fun nearbyCacheMatches_differentRadiusOrPlace_rejects() {
        val snapshot = NearbyPoiSnapshot(
            latitude = 40.7128,
            longitude = -74.0060,
            radiusMeters = 500,
            category = "all",
            pois = emptyList()
        )
        assertFalse(nearbyCacheMatches(snapshot, 40.7128, -74.0060, 1000, "all"))
        assertFalse(nearbyCacheMatches(snapshot, 41.0, -74.0060, 500, "all"))
        assertFalse(nearbyCacheMatches(snapshot, 40.7128, -74.0060, 500, "transit"))
    }

    @Test
    fun nearbyPoi_openingHours_defaultsToNull() {
        val poi = NearbyPoi(
            name = "Cafe",
            category = "cafe",
            latitude = 40.7128,
            longitude = -74.0060,
            distanceMeters = 120.0
        )
        assertNull(poi.openingHours)
    }

    @Test
    fun sortNearbyPois_byDistance_keepsOrder() {
        val pois = listOf(
            NearbyPoi("B", "cafe", 0.0, 0.0, 1000.0),
            NearbyPoi("A", "cafe", 0.0, 0.0, 100.0),
            NearbyPoi("C", "cafe", 0.0, 0.0, 500.0)
        )
        val sorted = sortNearbyPois(pois, "distance")
        assertEquals(listOf(100.0, 500.0, 1000.0), sorted.map { it.distanceMeters })
    }

    @Test
    fun sortNearbyPois_byName_caseInsensitive() {
        val pois = listOf(
            NearbyPoi("Bakery", "shop", 0.0, 0.0, 10.0),
            NearbyPoi("apple", "food", 0.0, 0.0, 100.0),
            NearbyPoi("Cafe", "cafe", 0.0, 0.0, 50.0)
        )
        val sorted = sortNearbyPois(pois, "name")
        assertEquals(listOf("apple", "Bakery", "Cafe"), sorted.map { it.name })
    }

    @Test
    fun sortNearbyPois_unknownSortBy_fallsBackToDistance() {
        val pois = listOf(
            NearbyPoi("B", "cafe", 0.0, 0.0, 900.0),
            NearbyPoi("A", "cafe", 0.0, 0.0, 100.0)
        )
        val sorted = sortNearbyPois(pois, "bogus")
        assertEquals(listOf(100.0, 900.0), sorted.map { it.distanceMeters })
    }

    @Test
    fun bookmarkDistanceAndBearing_validCoordinates_returnsPair() {
        val originLat = 40.7128
        val originLon = -74.0060
        val bookmark = BookmarkedPlace(latitude = 40.7484, longitude = -73.9857, name = "Empire State", category = null)
        val result = bookmarkDistanceAndBearing(originLat, originLon, bookmark)
        assertNotNull(result)
        val (distance, bearing) = result!!
        assertTrue(distance > 0.0)
        assertTrue(bearing in 0.0..360.0)
    }

    @Test
    fun bookmarkDistanceAndBearing_invalidOrigin_returnsNull() {
        val bookmark = BookmarkedPlace(latitude = 1.0, longitude = 1.0, name = null, category = null)
        assertNull(bookmarkDistanceAndBearing(Double.NaN, -74.0060, bookmark))
        assertNull(bookmarkDistanceAndBearing(Double.POSITIVE_INFINITY, -74.0060, bookmark))
        assertNull(bookmarkDistanceAndBearing(40.7128, Double.NEGATIVE_INFINITY, bookmark))
    }

    @Test
    fun bookmarkDistanceAndBearing_invalidBookmark_returnsNull() {
        assertNull(bookmarkDistanceAndBearing(40.7128, -74.0060, BookmarkedPlace(latitude = Double.NaN, longitude = 1.0, name = "X", category = null)))
        assertNull(bookmarkDistanceAndBearing(40.7128, -74.0060, BookmarkedPlace(latitude = 1.0, longitude = Double.NaN, name = "X", category = null)))
    }

    @Test
    fun nearbyPoi_openingHours_isPreserved() {
        val poi = NearbyPoi(
            name = "Cafe",
            category = "cafe",
            latitude = 40.7128,
            longitude = -74.0060,
            distanceMeters = 120.0,
            openingHours = "Mo-Fr 09:00-17:00"
        )
        assertEquals("Mo-Fr 09:00-17:00", poi.openingHours)
    }

    @Test
    fun nearbyPoi_osmUrl_defaultsToNull() {
        val poi = NearbyPoi(
            name = "Cafe",
            category = "cafe",
            latitude = 40.7128,
            longitude = -74.0060
        )
        assertNull(poi.osmUrl)
    }

    @Test
    fun nearbyPoi_osmUrl_isPreserved() {
        val url = "https://www.openstreetmap.org/node/12345"
        val poi = NearbyPoi(
            name = "Cafe",
            category = "cafe",
            latitude = 40.7128,
            longitude = -74.0060,
            osmUrl = url
        )
        assertEquals(url, poi.osmUrl)
    }

    @Test
    fun nearbyPoi_ratingDefaultsToNull() {
        val poi = NearbyPoi(
            name = "Cafe",
            category = "cafe",
            latitude = 40.7128,
            longitude = -74.0060
        )
        assertNull(poi.rating)
        assertNull(poi.reviewCount)
        assertNull(poi.phone)
        assertNull(poi.website)
        assertNull(poi.wheelchair)
        assertNull(poi.cuisine)
    }

    @Test
    fun nearbyPoi_extendedFields_preserved() {
        val poi = NearbyPoi(
            name = "Test Restaurant",
            category = "restaurant",
            latitude = 40.7128,
            longitude = -74.0060,
            phone = "+1-555-123-4567",
            website = "https://example.com",
            wheelchair = "yes",
            cuisine = "italian;pizza"
        )
        assertEquals("+1-555-123-4567", poi.phone)
        assertEquals("https://example.com", poi.website)
        assertEquals("yes", poi.wheelchair)
        assertEquals("italian;pizza", poi.cuisine)
    }

    @Test
    fun formatPoiRating_withAndWithoutCount() {
        val withCount = NearbyPoi("A", "cafe", 0.0, 0.0, 1.0, rating = 4.5, reviewCount = 12)
        assertEquals("★ 4.5 (12)", formatPoiRating(withCount))
        val noCount = NearbyPoi("B", "cafe", 0.0, 0.0, 1.0, rating = 3.2)
        assertEquals("★ 3.2", formatPoiRating(noCount))
        val noRating = NearbyPoi("C", "cafe", 0.0, 0.0, 1.0)
        assertNull(formatPoiRating(noRating))
    }

    @Test
    fun sortNearbyPois_byRating_ordersHighFirstUnreviewedLast() {
        val pois = listOf(
            NearbyPoi("Unreviewed", "cafe", 0.0, 0.0, 10.0),
            NearbyPoi("Low", "cafe", 0.0, 0.0, 20.0, rating = 2.5),
            NearbyPoi("High", "cafe", 0.0, 0.0, 30.0, rating = 4.5),
            NearbyPoi("Mid", "cafe", 0.0, 0.0, 40.0, rating = 3.5)
        )
        val sorted = sortNearbyPois(pois, "rating")
        assertEquals(listOf("High", "Mid", "Low", "Unreviewed"), sorted.map { it.name })
    }

    @Test
    fun sortNearbyPois_byRating_tieBreakedByReviewCountThenDistance() {
        val pois = listOf(
            NearbyPoi("FarMany", "cafe", 0.0, 0.0, 500.0, rating = 4.0, reviewCount = 5),
            NearbyPoi("NearFew", "cafe", 0.0, 0.0, 10.0, rating = 4.0, reviewCount = 1),
            NearbyPoi("NearFewFar", "cafe", 0.0, 0.0, 60.0, rating = 4.0, reviewCount = 1)
        )
        val sorted = sortNearbyPois(pois, "rating")
        assertEquals(listOf("FarMany", "NearFew", "NearFewFar"), sorted.map { it.name })
    }

    @Test
    fun filterBookmarks_byCategory_caseInsensitive() {
        val bookmarks = listOf(
            BookmarkedPlace(latitude = 40.0, longitude = -74.0, name = "Cafe A", category = "Cafe"),
            BookmarkedPlace(latitude = 40.1, longitude = -74.1, name = "Grocery B", category = "Grocery"),
            BookmarkedPlace(latitude = 40.2, longitude = -74.2, name = "NoCat", category = null)
        )
        val filtered = filterBookmarks(bookmarks, "", category = "cafe")
        assertEquals(listOf("Cafe A"), filtered.map { it.name })
    }

    @Test
    fun filterBookmarks_byCategory_excludesUncategorized() {
        val bookmarks = listOf(
            BookmarkedPlace(latitude = 40.0, longitude = -74.0, name = "Cafe A", category = "Cafe"),
            BookmarkedPlace(latitude = 40.2, longitude = -74.2, name = "NoCat", category = null)
        )
        val filtered = filterBookmarks(bookmarks, "", category = "cafe")
        assertEquals(listOf("Cafe A"), filtered.map { it.name })
    }

    @Test
    fun filterBookmarks_categoryCombinedWithQuery() {
        val bookmarks = listOf(
            BookmarkedPlace(latitude = 40.0, longitude = -74.0, name = "Cafe One", category = "Cafe"),
            BookmarkedPlace(latitude = 40.1, longitude = -74.1, name = "Cafe Two", category = "Cafe"),
            BookmarkedPlace(latitude = 40.2, longitude = -74.2, name = "Downtown Cafe", category = "Cafe")
        )
        val filtered = filterBookmarks(bookmarks, "two", category = "cafe")
        assertEquals(listOf("Cafe Two"), filtered.map { it.name })
    }

    @Test
    fun filterBookmarks_noCategory_preservesNewestFirstOrder() {
        val bookmarks = listOf(
            BookmarkedPlace(latitude = 1.0, longitude = 1.0, name = "Old", category = null, savedAt = 100L),
            BookmarkedPlace(latitude = 2.0, longitude = 2.0, name = "New", category = null, savedAt = 200L)
        )
        val filtered = filterBookmarks(bookmarks, "old", category = null)
        assertEquals(listOf("Old"), filtered.map { it.name })
    }

    @Test
    fun poiDetailRows_includesPresentFieldsAndCoordinates() {
        val poi = NearbyPoi(
            name = "Test Restaurant",
            category = "restaurant",
            latitude = 40.7128,
            longitude = -74.0060,
            phone = "+1-555-123-4567",
            website = "https://example.com",
            openingHours = "Mo-Fr 09:00-17:00",
            wheelchair = "yes",
            cuisine = "italian;pizza"
        )
        val rows = poiDetailRows(poi)
        assertEquals(
            listOf(
                "Phone",
                "Website",
                "Opening hours",
                "Cuisine",
                "Wheelchair access",
                "Coordinates",
                "Coordinates (DMS)"
            ),
            rows.map { it.first }
        )
        // Both coordinate formats are always present: decimal stays stable,
        // DMS rounds seconds before splitting so no "60″" rollovers.
        val byLabel = rows.associate { it.first to it.second }
        assertEquals("40.712800, -74.006000", byLabel["Coordinates"])
        assertEquals("40° 42' 46\" N, 74° 0' 22\" W", byLabel["Coordinates (DMS)"])
    }

    @Test
    fun poiDetailRows_omitsAbsentOptionalFields() {
        val poi = NearbyPoi(
            name = "Simple Cafe",
            category = "cafe",
            latitude = 48.8584,
            longitude = 2.2945
        )
        val rows = poiDetailRows(poi)
        assertEquals(listOf("Coordinates", "Coordinates (DMS)"), rows.map { it.first })
    }

    @Test
    fun baseZoomForRadius_defaultRadiusKeepsHistoricalZoom15() {
        assertEquals(15, baseZoomForRadius(250))
        assertEquals(15, baseZoomForRadius(500))
    }

    @Test
    fun baseZoomForRadius_stepsDownAsRadiusGrows() {
        // Larger search radii zoom out so the POI field stays in the ~300 px view.
        assertEquals(14, baseZoomForRadius(501))
        assertEquals(14, baseZoomForRadius(1000))
        assertEquals(13, baseZoomForRadius(1001))
        assertEquals(13, baseZoomForRadius(2000))
        assertEquals(12, baseZoomForRadius(2001))
        assertEquals(12, baseZoomForRadius(4000))
        assertEquals(11, baseZoomForRadius(4001))
        assertEquals(11, baseZoomForRadius(10000))
    }

    @Test
    fun isFixStale_freshFix_isNotStale() {
        assertFalse(isFixStale(1_000L))
        assertFalse(isFixStale(0L))
        assertFalse(isFixStale(-30_000L)) // clock skew — treat as fresh
    }

    @Test
    fun isFixStale_oldFix_isStale() {
        assertTrue(isFixStale(GPS_FIX_STALE_MS + 1))
        assertTrue(isFixStale(600_000L)) // 10 min
    }

    @Test
    fun isFixStale_exactThreshold_isNotStale() {
        assertFalse(isFixStale(GPS_FIX_STALE_MS))
    }

    @Test
    fun isFixStale_customThreshold() {
        assertTrue(isFixStale(5_000L, thresholdMs = 4_000L))
        assertFalse(isFixStale(3_000L, thresholdMs = 4_000L))
    }

    @Test
    fun baseZoomForRadius_monotonicNonIncreasing() {
        var previous = Int.MAX_VALUE
        for (radius in 50..10000 step 50) {
            val zoom = baseZoomForRadius(radius)
            assertTrue("Zoom must never increase as radius grows at $radius", zoom <= previous)
            previous = zoom
        }
    }

    @Test
    fun formatSnapshotAge_freshSnapshot_isJustNow() {
        val now = 1_000_000_000L
        assertEquals("just now", formatSnapshotAge(now - 30_000L, now)) // 30 s
        assertEquals("just now", formatSnapshotAge(now, now)) // exactly now
        assertEquals("just now", formatSnapshotAge(now + 5_000L, now)) // clock skew
    }

    @Test
    fun formatSnapshotAge_minutes() {
        val now = 2_000_000_000L
        assertEquals("1 min ago", formatSnapshotAge(now - 60_000L, now))
        assertEquals("12 min ago", formatSnapshotAge(now - 12 * 60_000L, now))
        assertEquals("59 min ago", formatSnapshotAge(now - 59 * 60_000L, now))
    }

    @Test
    fun formatSnapshotAge_hours() {
        val now = 3_000_000_000L
        assertEquals("1 h ago", formatSnapshotAge(now - 60 * 60_000L, now))
        assertEquals("3 h ago", formatSnapshotAge(now - 3 * 3_600_000L, now))
        assertEquals("23 h ago", formatSnapshotAge(now - 23 * 3_600_000L, now))
    }

    @Test
    fun formatSnapshotAge_days() {
        val now = 4_000_000_000L
        assertEquals("2 d ago", formatSnapshotAge(now - 2L * 86_400_000L, now))
        assertEquals("30 d ago", formatSnapshotAge(now - 30L * 86_400_000L, now))
    }

    @Test
    fun nearbyFetchResult_defaultsTotalMatchesAndCachedAt() {
        val result = NearbyFetchResult(pois = emptyList())
        assertFalse(result.fromCache)
        assertNull(result.totalMatches)
        assertNull(result.cachedAt)
    }

    @Test
    fun nearbyPoiSnapshot_serializationRoundTrip_keepsTotalMatches() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val snapshot = NearbyPoiSnapshot(
            latitude = 40.7128,
            longitude = -74.0060,
            radiusMeters = 500,
            category = "food",
            pois = listOf(
                NearbyPoi(
                    name = "Cafe",
                    category = "Cafe",
                    latitude = 40.71,
                    longitude = -74.00
                )
            ),
            cachedAt = 1_000L,
            totalMatches = 42
        )
        val encoded = json.encodeToString(NearbyPoiSnapshot.serializer(), snapshot)
        val decoded = json.decodeFromString(NearbyPoiSnapshot.serializer(), encoded)
        assertEquals(42, decoded.totalMatches)
        assertEquals(1, decoded.pois.size)
    }

    @Test
    fun nearbyPoiSnapshot_legacyJsonWithoutTotalMatches_deserializesAsNull() {
        // Snapshots persisted before totalMatches existed must still load:
        // the field carries a default and the store decodes tolerantly.
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val legacy = """{"latitude":40.7128,"longitude":-74.0060,"radiusMeters":500,"category":"all","pois":[],"cachedAt":1000}"""
        val decoded = json.decodeFromString(NearbyPoiSnapshot.serializer(), legacy)
        assertNull(decoded.totalMatches)
        assertEquals(500, decoded.radiusMeters)
    }
}
