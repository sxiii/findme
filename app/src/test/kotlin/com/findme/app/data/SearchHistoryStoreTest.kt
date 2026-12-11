package com.findme.app.data

import org.junit.Assert.*
import org.junit.Test

class SearchHistoryStoreTest {

    private fun entry(lat: Double, lon: Double, at: Long = 0L) =
        SearchHistoryEntry(latitude = lat, longitude = lon, searchedAt = at)

    @Test
    fun addSearchEntry_insertsAtFront() {
        val existing = listOf(entry(40.7128, -74.0060, 1L))
        val result = SearchHistoryStore.addSearchEntry(existing, entry(51.5074, -0.1278, 2L))
        assertEquals(2, result.size)
        // Newest first
        assertEquals(51.5074, result[0].latitude, 1e-6)
        assertEquals(40.7128, result[1].latitude, 1e-6)
    }

    @Test
    fun addSearchEntry_removesExactDuplicate() {
        val existing = listOf(entry(40.7128, -74.0060, 1L), entry(51.5074, -0.1278, 2L))
        val result = SearchHistoryStore.addSearchEntry(existing, entry(40.7128, -74.0060, 3L))
        assertEquals(2, result.size)
        assertEquals(40.7128, result[0].latitude, 1e-6)
        assertEquals(3L, result[0].searchedAt)
        assertEquals(51.5074, result[1].latitude, 1e-6)
    }

    @Test
    fun addSearchEntry_capsAtMax() {
        val max = SearchHistoryStore.MAX_ENTRIES
        // Fill to max
        val existing = (1..max).map { entry(40.0 + it * 0.1, -74.0 + it * 0.1, it.toLong()) }
        // Add one more -> oldest evicted, size stays at max
        val result = SearchHistoryStore.addSearchEntry(existing, entry(100.0, 100.0, (max + 1).toLong()))
        assertEquals(max, result.size)
        assertEquals(100.0, result[0].latitude, 1e-6)
        // Oldest (i=1, lat=40.1) must be gone
        assertFalse(result.any { it.latitude == 40.1 })
    }

    @Test
    fun addSearchEntry_emptyExisting() {
        val result = SearchHistoryStore.addSearchEntry(emptyList(), entry(40.7128, -74.0060))
        assertEquals(1, result.size)
        assertEquals(40.7128, result[0].latitude, 1e-6)
    }

    @Test
    fun addSearchEntry_customMax() {
        val existing = (1..5).map { entry(it * 1.0, 0.0, it.toLong()) }
        val result = SearchHistoryStore.addSearchEntry(existing, entry(99.0, 0.0, 6L), max = 3)
        assertEquals(3, result.size)
        assertEquals(99.0, result[0].latitude, 1e-6)
    }

    @Test
    fun maxEntries_isTen() {
        assertEquals(10, SearchHistoryStore.MAX_ENTRIES)
    }
}