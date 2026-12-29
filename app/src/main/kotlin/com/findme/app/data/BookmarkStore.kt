package com.findme.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.bookmarkDataStore: DataStore<Preferences> by preferencesDataStore(name = "findme_bookmarks")

/** Outcome of merging a new bookmark into the saved list. */
enum class BookmarkMergeOutcome {
    /** No saved bookmark existed at (or within ~10 m of) these coordinates — a new entry was added. */
    ADDED,

    /** A saved bookmark already existed at these coordinates — it was replaced instead of duplicated. */
    REPLACED_EXISTING
}

/** 5-decimal (≈10 m grid) coordinate key used for near-duplicate detection. */
private fun bookmarkNearKey(latitude: Double, longitude: Double): String =
    String.format(java.util.Locale.US, "%.5f|%.5f", latitude, longitude)

/**
 * Pure, unit-testable merge: insert [new] into [existing] without creating
 * coordinate duplicates. Duplicates are detected two ways:
 *  - exact coordinate match (identical Double values), and
 *  - near match: the same 5-decimal lat/lon grid key (≈10 m), which catches
 *    re-saves of the same place after GPS drift (e.g. 51.507401 vs 51.507402).
 *
 * When a match is found the matched entry(ies) are removed and [new] takes
 * their place — the newest name/category/coordinates win, so the list stays
 * duplicate-free while the fresh metadata surfaces. Returns the updated list
 * plus the outcome so callers can toast "already bookmarked" instead of
 * implying a fresh save.
 */
fun mergeBookmarks(
    existing: List<BookmarkedPlace>,
    new: BookmarkedPlace
): Pair<List<BookmarkedPlace>, BookmarkMergeOutcome> {
    val newKey =
        if (new.latitude.isFinite() && new.longitude.isFinite()) bookmarkNearKey(new.latitude, new.longitude) else ""
    val survivors = existing.filterNot { bookmark ->
        (bookmark.latitude == new.latitude && bookmark.longitude == new.longitude) ||
            (newKey.isNotEmpty() && bookmarkNearKey(bookmark.latitude, bookmark.longitude) == newKey)
    }
    val outcome =
        if (survivors.size == existing.size) BookmarkMergeOutcome.ADDED else BookmarkMergeOutcome.REPLACED_EXISTING
    return (survivors + new) to outcome
}

/**
 * Persists bookmarked places in a JSON string inside Preferences DataStore.
 * Mirrors the init/load pattern of [LocationStore].
 */
object BookmarkStore {
    private val BOOKMARKS_KEY = stringPreferencesKey("bookmarks")
    private val json = Json { ignoreUnknownKeys = true }
    private val bookmarksSerializer = ListSerializer(BookmarkedPlace.serializer())

    @Volatile private var store: DataStore<Preferences>? = null

    fun init(context: Context) {
        if (store == null) {
            store = context.applicationContext.bookmarkDataStore
        }
    }

    private val dataStore: DataStore<Preferences>
        get() = store ?: error("BookmarkStore not initialized. Call BookmarkStore.init(context) first.")

    /**
     * Saves a bookmarked place, newest first. Duplicates are merged via
     * [mergeBookmarks] instead of being appended: an exact-coordinate or
     * near-coordinate (≈10 m) re-save replaces the existing entry.
     *
     * @return [BookmarkMergeOutcome.ADDED] when a new entry was created,
     *   [BookmarkMergeOutcome.REPLACED_EXISTING] when an existing bookmark
     *   was replaced instead of duplicated.
     */
    suspend fun saveBookmark(latitude: Double, longitude: Double, name: String?, category: String?): BookmarkMergeOutcome {
        val bookmark = BookmarkedPlace(latitude, longitude, name, category)
        var outcome = BookmarkMergeOutcome.ADDED
        dataStore.edit { preferences ->
            val existing = loadFromPreferences(preferences)
            val (updated, result) = mergeBookmarks(existing, bookmark)
            outcome = result
            preferences[BOOKMARKS_KEY] = json.encodeToString(bookmarksSerializer, updated)
        }
        return outcome
    }

    /** Loads all bookmarks, newest first. */
    suspend fun loadBookmarks(): List<BookmarkedPlace> {
        val prefs = dataStore.data.first()
        val list = loadFromPreferences(prefs)
        // Ensure newest-first ordering regardless of insertion order in DataStore.
        return list.sortedByDescending { it.savedAt }
    }

    /** Removes the bookmark matching the coordinates; returns true when one was removed. */
    suspend fun removeBookmark(latitude: Double, longitude: Double): Boolean {
        var removed = false
        dataStore.edit { preferences ->
            val existing = loadFromPreferences(preferences)
            val filtered = existing.filterNot { it.latitude == latitude && it.longitude == longitude }
            if (filtered.size != existing.size) removed = true
            preferences[BOOKMARKS_KEY] = json.encodeToString(bookmarksSerializer, filtered)
        }
        return removed
    }

    private fun loadFromPreferences(prefs: Preferences): List<BookmarkedPlace> {
        val raw = prefs[BOOKMARKS_KEY] ?: return emptyList()
        return runCatching {
            json.decodeFromString(bookmarksSerializer, raw)
        }.getOrDefault(emptyList())
    }
}