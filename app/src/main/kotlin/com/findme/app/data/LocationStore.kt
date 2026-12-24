package com.findme.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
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
    private val OFFLINE_ONLY_KEY = stringPreferencesKey("offline_only")
    private val NEARBY_SNAPSHOT_KEY = stringPreferencesKey("nearby_snapshot")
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
        dataStore.edit { preferences ->
            preferences[MAP_STYLE_KEY] = style
        }
    }

    /** Loads the persisted map style, defaulting to STANDARD when none has been saved. */
    suspend fun loadMapStyle(): String {
        val prefs = dataStore.data.first()
        return prefs[MAP_STYLE_KEY] ?: "Standard"
    }

    /** Saves the user's selected distance unit (METRIC / IMPERIAL) across restarts. */
    suspend fun saveDistanceUnit(unit: String) {
        dataStore.edit { preferences ->
            preferences[DISTANCE_UNIT_KEY] = unit
        }
    }

    /** Loads the persisted distance unit, defaulting to METRIC when none has been saved. */
    suspend fun loadDistanceUnit(): String {
        val prefs = dataStore.data.first()
        return prefs[DISTANCE_UNIT_KEY] ?: "METRIC"
    }

    /** Persists whether nearby searches should stay in user-selected offline mode. */
    suspend fun saveOfflineOnly(offlineOnly: Boolean) {
        dataStore.edit { preferences ->
            preferences[OFFLINE_ONLY_KEY] = offlineOnly.toString()
        }
    }

    /** Loads offline mode preference, defaulting to network-enabled mode. */
    suspend fun loadOfflineOnly(): Boolean {
        val prefs = dataStore.data.first()
        return prefs[OFFLINE_ONLY_KEY]?.toBooleanStrictOrNull() ?: false
    }

    /** Persists the last successful nearby-POI snapshot for offline Overpass fallback. */
    suspend fun saveNearbySnapshot(snapshot: NearbyPoiSnapshot) {
        runCatching {
            val encoded = json.encodeToString(NearbyPoiSnapshot.serializer(), snapshot)
            dataStore.edit { preferences ->
                preferences[NEARBY_SNAPSHOT_KEY] = encoded
            }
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
}
