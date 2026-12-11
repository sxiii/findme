package com.findme.app.data

import kotlinx.serialization.Serializable

@Serializable
data class BookmarkedPlace(
    val latitude: Double,
    val longitude: Double,
    val name: String?,
    val category: String?,
    val savedAt: Long = System.currentTimeMillis()
)