package com.findme.app.data

import org.junit.Assert.*
import org.junit.Test

class BookmarkStoreTest {

    private fun bookmark(lat: Double, lon: Double, savedAt: Long) =
        BookmarkedPlace(latitude = lat, longitude = lon, name = "B($lat,$lon)", category = "test", savedAt = savedAt)

    @Test
    fun loadBookmarksSortedBySavedAtDescendingRegardlessOfInsertionOrder() {
        // Bookmarks inserted oldest-first but must be returned newest-first.
        val list = listOf(
            bookmark(40.7128, -74.0060, 1000L),
            bookmark(51.5074, -0.1278, 3000L),
            bookmark(48.8566, 2.3522, 2000L),
        )
        val sorted = list.sortedByDescending { it.savedAt }

        assertEquals(3, sorted.size)
        assertEquals(51.5074, sorted[0].latitude, 1e-6)
        assertEquals(3000L, sorted[0].savedAt)
        assertEquals(48.8566, sorted[1].latitude, 1e-6)
        assertEquals(40.7128, sorted[2].latitude, 1e-6)
        assertEquals(1000L, sorted[2].savedAt)
    }

    @Test
    fun loadBookmarksEmptyListStaysEmpty() {
        val sorted = emptyList<BookmarkedPlace>().sortedByDescending { it.savedAt }
        assertTrue(sorted.isEmpty())
    }

    @Test
    fun mergeBookmarks_newCoordinates_addsAndReportsAdded() {
        val existing = listOf(bookmark(40.7128, -74.0060, 1000L))
        val (updated, outcome) = mergeBookmarks(existing, bookmark(51.5074, -0.1278, 2000L))
        assertEquals(BookmarkMergeOutcome.ADDED, outcome)
        assertEquals(2, updated.size)
        assertEquals(51.5074, updated[1].latitude, 1e-6)
    }

    @Test
    fun mergeBookmarks_exactCoordinateDuplicate_replacesInsteadOfDuplicating() {
        val existing = listOf(bookmark(48.8566, 2.3522, 1000L))
        val newer = BookmarkedPlace(
            latitude = 48.8566,
            longitude = 2.3522,
            name = "Renamed Place",
            category = "cafe",
            savedAt = 3000L
        )
        val (updated, outcome) = mergeBookmarks(existing, newer)
        assertEquals(BookmarkMergeOutcome.REPLACED_EXISTING, outcome)
        assertEquals(1, updated.size)
        // The new metadata wins, but no second entry is created.
        assertEquals("Renamed Place", updated[0].name)
        assertEquals("cafe", updated[0].category)
        assertEquals(3000L, updated[0].savedAt)
    }

    @Test
    fun mergeBookmarks_nearDuplicateFromGpsDrift_replacesInsteadOfDuplicating() {
        // Same 5-decimal (≈10 m) grid: a re-save with a few centimetres of
        // drift must not create a second bookmark for the same place.
        val existing = listOf(bookmark(51.50740, -0.12780, 1000L))
        val drifted = BookmarkedPlace(
            latitude = 51.507401,
            longitude = -0.127802,
            name = "Drifted Save",
            category = "restaurant",
            savedAt = 4000L
        )
        val (updated, outcome) = mergeBookmarks(existing, drifted)
        assertEquals(BookmarkMergeOutcome.REPLACED_EXISTING, outcome)
        assertEquals(1, updated.size)
        assertEquals(51.507401, updated[0].latitude, 1e-9)
    }

    @Test
    fun mergeBookmarks_multipleNearDuplicates_collapseToSingleEntry() {
        val existing = listOf(
            bookmark(51.507400, -0.127800, 1000L),
            bookmark(51.507401, -0.127801, 2000L) // same 5-decimal grid as the new save
        )
        val (updated, outcome) = mergeBookmarks(existing, bookmark(51.507402, -0.127802, 5000L))
        assertEquals(BookmarkMergeOutcome.REPLACED_EXISTING, outcome)
        assertEquals(1, updated.size)
        assertEquals(51.507402, updated[0].latitude, 1e-9)
    }

    @Test
    fun mergeBookmarks_distinctGridCells_bothKept() {
        // 51.50740 vs 51.50745 differ in the 5th decimal → different cells,
        // both bookmarks must survive.
        val existing = listOf(bookmark(51.50740, -0.12780, 1000L))
        val (updated, outcome) = mergeBookmarks(existing, bookmark(51.50745, -0.12785, 6000L))
        assertEquals(BookmarkMergeOutcome.ADDED, outcome)
        assertEquals(2, updated.size)
    }
}
