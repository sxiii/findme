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

    /** Saves a bookmarked place, newest first; exact coordinate duplicates are replaced. */
    suspend fun saveBookmark(latitude: Double, longitude: Double, name: String?, category: String?) {
        val bookmark = BookmarkedPlace(latitude, longitude, name, category)
        dataStore.edit { preferences ->
            val existing = loadFromPreferences(preferences)
            val updated = (existing.filter {
                !(it.latitude == latitude && it.longitude == longitude)
            } + bookmark)
            preferences[BOOKMARKS_KEY] = json.encodeToString(bookmarksSerializer, updated)
        }
    }

    /** Loads all bookmarks, newest first. */
    suspend fun loadBookmarks(): List<BookmarkedPlace> {
        val prefs = dataStore.data.first()
        val list = loadFromPreferences(prefs)
        // Ensure newest-first ordering regardless of insertion order in DataStore.
        return list.sortedByDescending { it.savedAt }
    }

    /** Removes all bookmarks. */
    suspend fun clearAll() {
        dataStore.edit { preferences ->
            preferences.remove(BOOKMARKS_KEY)
        }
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