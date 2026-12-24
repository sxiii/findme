package com.findme.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** A single recent-search entry: coordinates, optional place label, and when it was searched. */
@Serializable
data class SearchHistoryEntry(
    val latitude: Double,
    val longitude: Double,
    val searchedAt: Long = System.currentTimeMillis(),
    /** Human-readable place name when known (forward geocode / reverse geocode); null for legacy entries. */
    val label: String? = null
)

/**
 * Persists a bounded list of recent searches (newest first) so users can re-search
 * past locations without retyping coordinates. Capped at [MAX_ENTRIES] to prevent
 * unbounded DataStore growth.
 */
object SearchHistoryStore {
    /** Maximum number of recent searches retained; older entries are evicted. */
    const val MAX_ENTRIES = 10

    private val HISTORY_KEY = stringPreferencesKey("search_history")
    private val json = Json { ignoreUnknownKeys = true }
    private val historySerializer = ListSerializer(SearchHistoryEntry.serializer())

    private val Context.searchHistoryDataStore: DataStore<Preferences> by
        preferencesDataStore(name = "findme_search_history")

    @Volatile private var store: DataStore<Preferences>? = null

    fun init(context: Context) {
        if (store == null) {
            store = context.applicationContext.searchHistoryDataStore
        }
    }

    private val dataStore: DataStore<Preferences>
        get() = store ?: error("SearchHistoryStore not initialized. Call SearchHistoryStore.init(context) first.")

    /** Records a search, newest first, replacing any exact-coordinate duplicate. Cap [MAX_ENTRIES]. */
    suspend fun saveSearch(latitude: Double, longitude: Double, label: String? = null) {
        val entry = SearchHistoryEntry(
            latitude = latitude,
            longitude = longitude,
            label = label?.trim()?.takeIf { it.isNotEmpty() }
        )
        dataStore.edit { preferences ->
            val existing = loadFromPreferences(preferences)
            val updated = addSearchEntry(existing, entry)
            preferences[HISTORY_KEY] = json.encodeToString(historySerializer, updated)
        }
    }

    /** Loads all recent searches, newest first. */
    suspend fun loadSearchHistory(): List<SearchHistoryEntry> {
        val prefs = dataStore.data.first()
        return loadFromPreferences(prefs)
    }

    /** Clears all recent searches. */
    suspend fun clearSearchHistory() {
        dataStore.edit { preferences ->
            preferences[HISTORY_KEY] = json.encodeToString(historySerializer, emptyList())
        }
    }

    /** Removes the saved search at the exact coordinate, if present. */
    suspend fun removeSearch(latitude: Double, longitude: Double) {
        dataStore.edit { preferences ->
            val remaining = removeSearchEntry(loadFromPreferences(preferences), latitude, longitude)
            preferences[HISTORY_KEY] = json.encodeToString(historySerializer, remaining)
        }
    }

    /** Pure, unit-testable helper for removing one exact-coordinate entry. */
    fun removeSearchEntry(
        existing: List<SearchHistoryEntry>,
        latitude: Double,
        longitude: Double
    ): List<SearchHistoryEntry> = existing.filterNot {
        it.latitude == latitude && it.longitude == longitude
    }

    /**
     * Pure, unit-testable helper: returns a newest-first list with [entry] inserted at
     * the front, exact-coordinate duplicates removed, and the result capped at [max].
     */
    fun addSearchEntry(
        existing: List<SearchHistoryEntry>,
        entry: SearchHistoryEntry,
        max: Int = MAX_ENTRIES
    ): List<SearchHistoryEntry> =
        (listOf(entry) + existing.filter {
            !(it.latitude == entry.latitude && it.longitude == entry.longitude)
        }).sortedByDescending { it.searchedAt }.take(max)

    private fun loadFromPreferences(prefs: Preferences): List<SearchHistoryEntry> {
        val raw = prefs[HISTORY_KEY] ?: return emptyList()
        return runCatching {
            json.decodeFromString(historySerializer, raw)
        }.getOrDefault(emptyList())
    }
}
