package com.findme.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "findme_preferences")

/** Persists the last searched coordinate so the app can restore it on launch. */
object LocationStore {
    private val LAT_KEY = doublePreferencesKey("last_latitude")
    private val LON_KEY = doublePreferencesKey("last_longitude")
    private val LAST_SEARCH_KEY = stringPreferencesKey("last_search_timestamp")
    private val MAP_STYLE_KEY = stringPreferencesKey("map_style")
    private val DISTANCE_UNIT_KEY = stringPreferencesKey("distance_unit")
    private val NEARBY_SNAPSHOT_KEY = stringPreferencesKey("nearby_snapshot")
    private val NEARBY_RADIUS_KEY = intPreferencesKey("nearby_radius")
    private val NEARBY_CATEGORY_KEY = stringPreferencesKey("nearby_category")
    private val NEARBY_SORT_KEY = stringPreferencesKey("nearby_sort")
    private val NEARBY_SORT_MODE_KEY = stringPreferencesKey("nearby_sort_mode")
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile private var store: DataStore<Preferences>? = null

    fun init(context: Context) {
        if (store == null) {
            store = context.applicationContext.dataStore
        }
    }

    private val dataStore: DataStore<Preferences>
        get() = store ?: error("LocationStore not initialized. Call LocationStore.init(context) first.")

    /** Saves the last searched latitude/longitude plus a timestamp. */
    suspend fun saveLastLocation(latitude: Double, longitude: Double) {
        dataStore.edit { preferences ->
            preferences[LAT_KEY] = latitude
            preferences[LON_KEY] = longitude
            preferences[LAST_SEARCH_KEY] = System.currentTimeMillis().toString()
        }
    }

    /** Loads the last saved latitude/longitude, or null if none has been saved yet. */
    suspend fun loadLastLocation(): Pair<Double, Double>? {
        val prefs = dataStore.data.first()
        val lat = prefs[LAT_KEY] ?: return null
        val lon = prefs[LON_KEY] ?: return null
        return Pair(lat, lon)
    }

    /** Saves the user's selected map style so it persists across app restarts. */
    suspend fun saveMapStyle(style: String) {
        dataStore.edit { preferences -> preferences[MAP_STYLE_KEY] = style }
    }

    /** Loads the persisted map style, defaulting to "Auto" (the app's default [MapStyle]) when none has been saved. */
    suspend fun loadMapStyle(): String {
        val prefs = dataStore.data.first()
        return prefs[MAP_STYLE_KEY] ?: "Auto"
    }

    /** Saves the user's selected distance unit (METRIC / IMPERIAL) across restarts. */
    suspend fun saveDistanceUnit(unit: String) {
        dataStore.edit { preferences -> preferences[DISTANCE_UNIT_KEY] = unit }
    }

    /** Loads the persisted distance unit, defaulting to METRIC when none has been saved. */
    suspend fun loadDistanceUnit(): String {
        val prefs = dataStore.data.first()
        return prefs[DISTANCE_UNIT_KEY] ?: "METRIC"
    }

    /** Persists the last successful nearby-POI snapshot for offline Overpass fallback. */
    suspend fun saveNearbySnapshot(snapshot: NearbyPoiSnapshot) {
        runCatching {
            val encoded = json.encodeToString(NearbyPoiSnapshot.serializer(), snapshot)
            dataStore.edit { preferences -> preferences[NEARBY_SNAPSHOT_KEY] = encoded }
        }
    }

    /** Loads the last nearby snapshot, or null when missing/corrupt. */
    suspend fun loadNearbySnapshot(): NearbyPoiSnapshot? {
        val prefs = dataStore.data.first()
        val raw = prefs[NEARBY_SNAPSHOT_KEY] ?: return null
        return runCatching {
            json.decodeFromString(NearbyPoiSnapshot.serializer(), raw)
        }.getOrNull()
    }

    /** Saves the nearby radius preference so it persists across restarts. */
    suspend fun saveNearbyRadius(radius: Int) {
        dataStore.edit { preferences -> preferences[NEARBY_RADIUS_KEY] = radius }
    }

    /** Loads the persisted nearby radius, defaulting to 500 when none has been saved. */
    suspend fun loadNearbyRadius(): Int {
        val prefs = dataStore.data.first()
        return prefs[NEARBY_RADIUS_KEY] ?: 500
    }

    /** Saves the nearby category preference so it persists across restarts. */
    suspend fun saveNearbyCategory(category: String) {
        dataStore.edit { preferences -> preferences[NEARBY_CATEGORY_KEY] = category }
    }

    /** Loads the persisted nearby category, defaulting to "all" when none has been saved. */
    suspend fun loadNearbyCategory(): String {
        val prefs = dataStore.data.first()
        return prefs[NEARBY_CATEGORY_KEY] ?: "all"
    }

    /** Saves the nearby sort mode so it persists across restarts. */
    suspend fun saveNearbySortMode(sort: String) {
        dataStore.edit { preferences -> preferences[NEARBY_SORT_MODE_KEY] = sort }
    }

    /** Loads the persisted nearby sort mode; tolerates old key and defaults to "distance". */
    suspend fun loadNearbySortMode(): String {
        val prefs = dataStore.data.first()
        return prefs[NEARBY_SORT_MODE_KEY] ?: prefs[NEARBY_SORT_KEY] ?: "distance"
    }
}
