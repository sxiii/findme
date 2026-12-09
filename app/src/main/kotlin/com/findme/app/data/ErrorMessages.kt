package com.findme.app.data

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Converts low-level network and input failures into short, actionable user messages. */
object ErrorMessages {

    fun forThrowable(error: Throwable): String = when (error) {
        is UnknownHostException ->
            "No internet connection. Check your network and try again."
        is SocketTimeoutException ->
            "The location service took too long to respond. Try again in a moment."
        is IllegalArgumentException ->
            error.message?.takeIf { it.isNotBlank() } ?: "The supplied value is not valid."
        is IOException ->
            error.message?.takeIf { it.isNotBlank() }
                ?: "The network request failed. Check your connection and try again."
        else ->
            error.message?.takeIf { it.isNotBlank() }
                ?: "Something went wrong. Please try again."
    }

    fun forHttp(code: Int, service: String): String = when (code) {
        400 -> "$service rejected the request. Check the coordinates and try again."
        401, 403 -> "$service denied access. Try again later."
        404 -> "$service found no result for these coordinates."
        408 -> "$service timed out. Try again in a moment."
        429 -> "Too many requests to $service. Wait a minute and try again."
        in 500..599 -> "$service is temporarily unavailable. Try again later."
        else -> "$service returned an unexpected error (HTTP $code)."
    }

    /** Returns a validation message, or null when both coordinate strings are valid. */
    fun validateCoordinates(latitudeText: String, longitudeText: String): String? {
        val latitude = latitudeText.trim().toDoubleOrNull()
            ?: return "Latitude must be a number, for example 59.9139."
        val longitude = longitudeText.trim().toDoubleOrNull()
            ?: return "Longitude must be a number, for example 10.7522."
        if (latitude !in -90.0..90.0) return "Latitude must be between -90 and 90 degrees."
        if (longitude !in -180.0..180.0) return "Longitude must be between -180 and 180 degrees."
        return null
    }
}
