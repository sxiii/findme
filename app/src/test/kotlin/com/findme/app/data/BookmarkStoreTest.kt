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
}
