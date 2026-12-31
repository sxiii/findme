package com.findme.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Network-backed location services (Nominatim reverse-geocode, Overpass POIs).
 *
 * Both public suspend functions run their OkHttp calls on [Dispatchers.IO] and
 * are *cooperatively cancellable*: if the calling coroutine is cancelled (tab
 * switch, new search, screen disposal), the in-flight OkHttp [Call] is
 * cancelled and `CancellationException` propagates instead of a `Result`.
 */
class LocationRepository {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .writeTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Reverse-geocodes coordinates via Nominatim OpenStreetMap.
     *
     * Note: cancellation is intentionally NOT converted into a [Result]
     * failure — cancelling the enclosing coroutine cancels this call.
     */
    // Bounded in-memory cache for reverse geocode results (max 100 entries, access-ordered LRU).
    // Keeps repeated lookups for identical coordinates (e.g. radius/category chip changes)
    // from re-hitting Nominatim, while preventing unbounded memory growth.
    private val reverseCache: MutableMap<Pair<Double, Double>, PlaceInfo> =
        object : java.util.LinkedHashMap<Pair<Double, Double>, PlaceInfo>(16, 0.75f, true) {
            override fun removeEldestEntry(
                eldest: Map.Entry<Pair<Double, Double>, PlaceInfo>
            ): Boolean {
                return size > 100
            }
        }

    suspend fun reverseGeocode(
        latitude: Double,
        longitude: Double,
        forceReload: Boolean = false
    ): Result<PlaceInfo> =
        withContext(Dispatchers.IO) {
            // Return cached result when only radius/category changed and coordinates
            // stay the same — avoids re-hitting Nominatim for identical lookups.
            // Retry passes forceReload=true to bypass a stale/failed cached entry.
            val key = Pair(latitude, longitude)
            if (!forceReload) {
                reverseCache[key]?.let { return@withContext Result.success(it) }
            } else {
                reverseCache.remove(key)
            }

            try {
                val url = "https://nominatim.openstreetmap.org/reverse?format=json" +
                    "&lat=$latitude&lon=$longitude&addressdetails=1"
                val request = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "FindMe/1.0")
                    .build()

                val body = executeCancellable(request) { response: Response ->
                    if (!response.isSuccessful) {
                        throw HttpStatusException(response.code)
                    }
                    response.body?.string()
                        ?: throw Exception("OpenStreetMap returned an empty response. Try again.")
                }

                val result = json.decodeFromString(ReverseGeocodeResult.serializer(), body)
                val address = buildAddressString(result.address)
                Result.success(
                    PlaceInfo(
                        coordinates = LocationCoordinates(latitude, longitude),
                        address = address.ifBlank { result.displayName },
                        description = result.displayName,
                        displayName = result.displayName
                    )
                ).also { reverseCache[key] = it.getOrThrow() }

            } catch (e: HttpStatusException) {
                currentCoroutineContext().ensureActive()
                Result.failure(Exception(ErrorMessages.forHttp(e.code, "OpenStreetMap")))
            } catch (e: Exception) {
                // Cancellation must propagate — do not swallow it into a Result.
                currentCoroutineContext().ensureActive()
                Result.failure(Exception(ErrorMessages.forThrowable(e)))
            }
        }

    /** Category keywords matched against Overpass amenity/shop/tourism/leisure tags. */
    private enum class PoiCategory(val keywords: Set<String>) {
        ALL(emptySet()),
        FOOD(setOf("restaurant", "cafe", "bar", "pub", "fast_food", "ice_cream", "bakery", "food_court")),
        TRANSIT(setOf("bus_station", "train_station", "subway_entrance", "taxi", "car_sharing", "bicycle_rental", "car_rental", "airport", "ferry_terminal")),
        PHARMACY(setOf("pharmacy", "chemist")),
        GROCERY(setOf("supermarket", "convenience", "grocery", "marketplace", "butcher", "greengrocer")),
        HOSPITAL(setOf("hospital", "clinic", "doctors", "dentist", "veterinary")),
        PARKING(setOf("parking", "parking_space", "parking_entrance")),
        ATM(setOf("atm", "bank")),
        LEISURE(setOf("park", "playground", "cinema", "theatre", "nightclub", "gym", "swimming_pool", "stadium", "zoo", "amusement_arcade", "golf_course", "marina"));

        fun matches(categoryTag: String?): Boolean = if (this == ALL) true else categoryTag?.lowercase() in keywords

        companion object {
            /** Safely resolves a category label; falls back to [ALL] for unrecognised strings instead of throwing. */
            fun fromLabel(label: String): PoiCategory =
                values().firstOrNull { it.name.equals(label, ignoreCase = true) } ?: ALL
        }
    }

    /** Last successful nearby fetch; reused when Overpass is unreachable for the same query key. */
    @Volatile
    private var nearbySnapshot: NearbyPoiSnapshot? = null

    /**
     * Fetches named POIs within [radiusMeters] of the point via the Overpass API.
     * Cancellable in the same way as [reverseGeocode].
     *
     * A larger candidate limit is fetched so results can be ranked locally by
     * Haversine distance; the [limit] parameter is applied client-side after sorting,
     * ensuring the displayed list is reliably the nearest POIs.
     *
     * [category] filters results to food, transit, pharmacy, grocery, hospital, parking, or atm POIs; "all" returns everything.
     * On Overpass failure, returns the in-memory snapshot for the same coordinate/radius/category when present.
     */
    suspend fun getNearbyPois(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int = 500,
        limit: Int = 20,
        category: String = "all"
    ): Result<NearbyFetchResult> = withContext(Dispatchers.IO) {
        require(radiusMeters in 50..10000) { "Radius must be between 50 and 10000 meters." }
        require(limit in 1..100) { "Limit must be between 1 and 100." }
        try {
            var totalMatches = 0
            val poiCategory = PoiCategory.fromLabel(category)
            // Fetch all named POIs server-side; category filtering is done
            // client-side by poiCategory.matches() below. A single bracketed
            // keyword list (e.g. [amenity="restaurant"][name][amenity="cafe"][name])
            // would AND conditions and return empty results, so we keep [name]
            // and filter categories locally after the Haversine ranking.
            val typeFilter = "[name]"
            val query = "[out:json];(node(around:$radiusMeters,$latitude,$longitude)$typeFilter;" +
                "way(around:$radiusMeters,$latitude,$longitude)$typeFilter;" +
                "relation(around:$radiusMeters,$latitude,$longitude)$typeFilter);out center ${limit * 5};"

            val body = ("data=" + java.net.URLEncoder.encode(query, "UTF-8"))
                .toRequestBody("application/x-www-form-urlencoded".toMediaType())

            // Try primary Overpass endpoint first, fall back to the kumi mirror on
            // network failure or HTTP 429/5xx (rate-limit / availability).
            var lastError: Exception? = null
            var responseBody: String? = null
            for (url in OVERPASS_ENDPOINTS) {
                currentCoroutineContext().ensureActive()
                val request = Request.Builder()
                    .url(url)
                    .post(body)
                    .addHeader("User-Agent", "FindMe/1.0")
                    .build()
                try {
                    responseBody = executeCancellable(request) { response: Response ->
                        if (!response.isSuccessful) throw HttpStatusException(response.code)
                        response.body?.string()
                            ?: throw Exception("Overpass returned an empty response. Try again.")
                    }
                    break
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: HttpStatusException) {
                    lastError = e
                    // Only retry on rate-limit / server errors; other codes are final.
                    if (e.code != 429 && e.code !in 500..599) throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            val bodyText = responseBody ?: throw lastError ?: Exception("Overpass request failed.")

            val overpassResult = json.decodeFromString(OverpassResponse.serializer(), bodyText)

            val pois = overpassResult.elements.mapNotNull { elem ->
                val name = elem.tags["name"] ?: return@mapNotNull null
                val categoryTag = elem.tags["amenity"] ?: elem.tags["shop"] ?: elem.tags["tourism"]
                    ?: elem.tags["leisure"] ?: elem.tags["building"] ?: "poi"
                if (!poiCategory.matches(categoryTag)) return@mapNotNull null
                val lat = elem.lat ?: elem.center?.lat ?: return@mapNotNull null
                val lon = elem.lon ?: elem.center?.lon ?: return@mapNotNull null
                val dist = haversineMeters(latitude, longitude, lat, lon)
                val osmType = elem.type ?: (if (elem.lat != null) "node" else "way")
                // OSM review:rating is a free-form 0..5 string ("4.5", "4.5/5", …);
                // keep only clean finite values so bad data never reaches the UI.
                val rating = elem.tags["review:rating"]
                    ?.substringBefore('/')
                    ?.trim()
                    ?.toDoubleOrNull()
                    ?.takeIf { it.isFinite() && it in 0.0..5.0 }
                val reviewCount = elem.tags["review:count"]?.trim()?.toIntOrNull()?.takeIf { it >= 0 }
                NearbyPoi(
                    name = name,
                    category = categoryTag.replaceFirstChar { it.uppercase() },
                    latitude = lat,
                    longitude = lon,
                    distanceMeters = dist,
                    openingHours = elem.tags["opening_hours"]?.takeIf { it.isNotBlank() },
                    osmUrl = "https://www.openstreetmap.org/$osmType/${elem.id}",
                    rating = rating,
                    reviewCount = reviewCount,
                    phone = elem.tags["phone"]?.takeIf { it.isNotBlank() }
                        ?: elem.tags["contact:phone"]?.takeIf { it.isNotBlank() },
                    website = elem.tags["website"]?.takeIf { it.isNotBlank() }
                        ?: elem.tags["contact:website"]?.takeIf { it.isNotBlank() },
                    wheelchair = elem.tags["wheelchair"]?.takeIf { it.isNotBlank() },
                    cuisine = elem.tags["cuisine"]?.takeIf { it.isNotBlank() }
                )
            }.distinctBy { poi -> Triple(poi.name, poi.latitude, poi.longitude) }
                .sortedBy { it.distanceMeters }
                .also { totalMatches = it.size }
                .take(limit)

            nearbySnapshot = NearbyPoiSnapshot(
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters,
                category = category,
                pois = pois,
                totalMatches = totalMatches
            )
            Result.success(NearbyFetchResult(pois = pois, fromCache = false, totalMatches = totalMatches))
        } catch (e: HttpStatusException) {
            currentCoroutineContext().ensureActive()
            cachedNearbyOrFailure(latitude, longitude, radiusMeters, category) {
                Exception(ErrorMessages.forHttp(e.code, "Overpass"))
            }
        } catch (e: Exception) {
            // Cancellation must propagate — do not swallow it into a Result.
            currentCoroutineContext().ensureActive()
            cachedNearbyOrFailure(latitude, longitude, radiusMeters, category) {
                Exception(ErrorMessages.forThrowable(e))
            }
        }
    }

    private fun cachedNearbyOrFailure(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        category: String,
        errorFactory: () -> Exception
    ): Result<NearbyFetchResult> {
        val cached = nearbySnapshot
        if (cached != null && nearbyCacheMatches(cached, latitude, longitude, radiusMeters, category)) {
            return Result.success(
                NearbyFetchResult(
                    pois = cached.pois,
                    fromCache = true,
                    // Legacy snapshots have no totalMatches — the list size is
                    // the best available figure instead of pretending no truncation.
                    totalMatches = cached.totalMatches ?: cached.pois.size,
                    cachedAt = cached.cachedAt
                )
            )
        }
        return Result.failure(errorFactory())
    }

    /** Exposes the in-memory nearby snapshot for tests / DataStore hydration. */
    fun peekNearbySnapshot(): NearbyPoiSnapshot? = nearbySnapshot

    /** Seeds the in-memory nearby snapshot (e.g. after loading from DataStore). */
    fun seedNearbySnapshot(snapshot: NearbyPoiSnapshot?) {
        nearbySnapshot = snapshot
    }

    private fun buildAddressString(address: AddressInfo): String {
        val parts = mutableListOf<String>()
        address.houseNumber?.let { parts.add(it) }
        address.road?.let { parts.add(it) }
        address.suburb?.let { parts.add(it) }
        address.city?.let { parts.add(it) }
        address.town?.let { parts.add(it) }
        address.county?.let { parts.add(it) }
        address.state?.let { parts.add(it) }
        address.postcode?.let { parts.add(it) }
        address.country?.let { parts.add(it) }
        return parts.joinToString(", ")
    }

    /**
     * Executes [request] as a cancellable OkHttp call. When the enclosing
     * coroutine is cancelled, [Call.cancel] is invoked; a cancelled coroutine
     * awaiting this will resume with [kotlinx.coroutines.CancellationException].
     *
     * On HTTP 429 (rate-limit), retries up to [maxRetries] times with exponential
     * back-off: 1 s, 2 s, 4 s, … (capped at 16 s). Each retry delay is
     * cancellable if the parent coroutine is abandoned.
     */
    private suspend fun <R> executeCancellable(request: Request, maxRetries: Int = 2, block: (Response) -> R): R {
        var attempt = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            try {
                return suspendCancellableCoroutine<R> { continuation ->
                    val call: Call = client.newCall(request)
                    continuation.invokeOnCancellation { call.cancel() }
                    call.enqueue(object : okhttp3.Callback {
                        override fun onFailure(call: Call, e: java.io.IOException) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(e)
                            }
                        }

                        override fun onResponse(call: Call, response: Response) {
                            if (!continuation.isActive) {
                                response.close()
                                return
                            }
                            if (response.code == 429) {
                                response.close()
                                if (continuation.isActive) {
                                    continuation.resumeWithException(HttpStatusException(429))
                                }
                                return
                            }
                            try {
                                val value = response.use { block(it) }
                                if (continuation.isActive) {
                                    continuation.resume(value)
                                }
                            } catch (t: Throwable) {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(t)
                                }
                            }
                        }
                    })
                }
            } catch (e: HttpStatusException) {
                // Rate limit: retry the same request with exponential back-off.
                if (e.code == 429 && attempt < maxRetries) {
                    attempt++
                    kotlinx.coroutines.delay(calculateBackoffMs(attempt))
                    continue
                }
                throw e
            }
        }
    }

    /** Returns the back-off delay in ms for a given 1-based retry attempt. Max 16 s. */
    internal fun calculateBackoffMs(attempt: Int): Long {
        val base = 1_000L
        val exp = (attempt - 1).coerceAtLeast(0)
        return (base shl exp).coerceAtMost(16_000L)
    }

    companion object {
        val OVERPASS_ENDPOINTS = listOf(
            "https://overpass-api.de/api/interpreter",
            "https://overpass.kumi.systems/api/interpreter"
        )

        /** Minimum spacing between Nominatim search requests (ToS: max 1 req/s). */
        const val NOMINATIM_MIN_INTERVAL_MS = 1_100L

        /**
         * Pure helper: milliseconds to wait before the next Nominatim search
         * request given the previous request's timestamp, the current time, and
         * the minimum interval. A non-positive [lastRequestAt] means "never
         * requested" and waits 0 ms.
         */
        fun nominatimThrottleDelay(
            lastRequestAt: Long,
            now: Long,
            minIntervalMs: Long = NOMINATIM_MIN_INTERVAL_MS
        ): Long {
            if (lastRequestAt <= 0L) return 0L
            return (lastRequestAt + minIntervalMs - now).coerceAtLeast(0L)
        }
    }

    @kotlinx.serialization.Serializable
    data class SearchResult(
        val lat: String? = null,
        val lon: String? = null,
        @kotlinx.serialization.SerialName("display_name")
        val displayName: String? = null
    )

    /** A live place-name suggestion from the Nominatim search API. */
    @kotlinx.serialization.Serializable
    data class PlaceSuggestion(
        val lat: String? = null,
        val lon: String? = null,
        @kotlinx.serialization.SerialName("display_name")
        val displayName: String? = null,
        val type: String? = null
    )

    /**
     * Pure, unit-testable parser for Nominatim search responses: drops entries
     * without parseable coordinates, dedupes by (lat, lon), and normalizes the
     * coordinates to 6 decimals so the UI display is stable.
     */
    internal fun parsePlaceSuggestions(body: String): List<PlaceSuggestion> {
        val results = runCatching {
            json.decodeFromString(ListSerializer(PlaceSuggestion.serializer()), body)
        }.getOrElse { return emptyList() }
        val seen = java.util.LinkedHashSet<Pair<Double, Double>>()
        return results.mapNotNull { suggestion ->
            val lat = suggestion.lat?.toDoubleOrNull() ?: return@mapNotNull null
            val lon = suggestion.lon?.toDoubleOrNull() ?: return@mapNotNull null
            if (!seen.add(lat to lon)) return@mapNotNull null
            suggestion.copy(
                lat = String.format(java.util.Locale.US, "%.6f", lat),
                lon = String.format(java.util.Locale.US, "%.6f", lon)
            )
        }
    }

    /**
     * Searches for the best-matching place by name using the Nominatim search API.
     * Returns [PlaceInfo] for the first result, or a 404-style error when no match
     * is found. Cancellation propagates like other repository calls.
     */
    suspend fun searchPlace(query: String): Result<PlaceInfo> = withContext(Dispatchers.IO) {
        try {
            val trimmed = query.trim()
            require(trimmed.length >= 3) { "Search query must be at least 3 characters long." }

            throttleNominatim()

            val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://nominatim.openstreetmap.org/search?format=json&q=$encoded&addressdetails=1&limit=1"
            val request = Request.Builder()
                .url(url)
                .addHeader("User-Agent", "FindMe/1.0")
                .build()

            val body = executeCancellable(request) { response: Response ->
                if (!response.isSuccessful) {
                    throw HttpStatusException(response.code)
                }
                response.body?.string()
                    ?: throw Exception("Nominatim search returned an empty response. Try again.")
            }

            val results = json.decodeFromString(ListSerializer(SearchResult.serializer()), body)
            if (results.isEmpty()) {
                return@withContext Result.failure(Exception(ErrorMessages.forHttp(404, "Nominatim")))
            }

            val first = results.first()
            val lat = first.lat?.toDoubleOrNull()
            val lon = first.lon?.toDoubleOrNull()
            if (lat == null || lon == null) {
                return@withContext Result.failure(Exception("Nominatim returned an incomplete result for this place."))
            }

            val display = first.displayName?.takeIf { it.isNotBlank() } ?: trimmed
            Result.success(
                PlaceInfo(
                    coordinates = LocationCoordinates(lat, lon),
                    address = display,
                    description = display,
                    displayName = display
                )
            )
        } catch (e: HttpStatusException) {
            currentCoroutineContext().ensureActive()
            Result.failure(Exception(ErrorMessages.forHttp(e.code, "Nominatim")))
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Result.failure(Exception(ErrorMessages.forThrowable(e)))
        }
    }

    /**
     * Live typeahead: fetches up to [limit] place-name suggestions for [query]
     * from the Nominatim search API. Results are parsed through
     * [parsePlaceSuggestions] (deduped, coordinate-normalized). Shorter queries
     * (< 3 characters) return an empty list without touching the network, and
     * the request is throttled so Nominatim stays within its 1 request/second
     * ToS even under rapid typing. Cancellation propagates like other calls.
     */
    suspend fun searchPlaceSuggestions(query: String, limit: Int = 6): Result<List<PlaceSuggestion>> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 3) {
                return@withContext Result.success(emptyList())
            }
            try {
                throttleNominatim()
                val encoded = java.net.URLEncoder.encode(trimmed, "UTF-8")
                val clampedLimit = limit.coerceIn(1, 20)
                val url = "https://nominatim.openstreetmap.org/search?format=json&q=$encoded" +
                    "&addressdetails=0&limit=$clampedLimit"
                val request = Request.Builder()
                    .url(url)
                    .addHeader("User-Agent", "FindMe/1.0")
                    .build()

                val body = executeCancellable(request) { response: Response ->
                    if (!response.isSuccessful) {
                        throw HttpStatusException(response.code)
                    }
                    response.body?.string()
                        ?: throw Exception("Nominatim search returned an empty response. Try again.")
                }

                Result.success(parsePlaceSuggestions(body))
            } catch (e: HttpStatusException) {
                currentCoroutineContext().ensureActive()
                Result.failure(Exception(ErrorMessages.forHttp(e.code, "Nominatim")))
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                Result.failure(Exception(ErrorMessages.forThrowable(e)))
            }
        }

    /**
     * Nominatim ToS allows at most 1 request per second; [lastNominatimRequestAt]
     * plus [throttleNominatim] keep search-endpoint requests at least
     * [NOMINATIM_MIN_INTERVAL_MS] apart even while the user types.
     */
    @Volatile
    private var lastNominatimRequestAt: Long = 0L

    /** Suspends (cancellably) until Nominatim ToS spacing is satisfied. */
    private suspend fun throttleNominatim() {
        val waitMs = nominatimThrottleDelay(lastNominatimRequestAt, System.currentTimeMillis())
        if (waitMs > 0L) {
            kotlinx.coroutines.delay(waitMs)
            currentCoroutineContext().ensureActive()
        }
        lastNominatimRequestAt = System.currentTimeMillis()
    }

    private class HttpStatusException(val code: Int) : Exception("HTTP $code")
}
