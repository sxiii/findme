package com.findme.app.network

import com.squareup.moshi.JsonClass
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST

@JsonClass(generateAdapter = true)
data class OverpassResponse(
    val elements: List<Element>
)

@JsonClass(generateAdapter = true)
data class Element(
    val type: String,
    val id: Long,
    val lat: Double?,
    val lon: Double?,
    val tags: Map&lt;String, String&gt;?
)

interface OverpassApi {
    @FormUrlEncoded
    @POST("/api/interpreter")
    suspend fun query(@Field("data") query: String): OverpassResponse
}
