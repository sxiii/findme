package com.findme.app.data

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorMessagesTest {

    @Test
    fun offlineErrorMentionsInternet() {
        val message = ErrorMessages.forThrowable(UnknownHostException("api.example.com"))
        assertTrue(message.contains("internet", ignoreCase = true))
    }

    @Test
    fun timeoutErrorIsActionable() {
        val message = ErrorMessages.forThrowable(SocketTimeoutException())
        assertTrue(message.contains("too long", ignoreCase = true))
    }

    @Test
    fun rateLimitExplainsWhatToDo() {
        val message = ErrorMessages.forHttp(429, "OpenStreetMap")
        assertTrue(message.contains("Wait", ignoreCase = true))
    }

    @Test
    fun serverErrorNamesTheService() {
        val message = ErrorMessages.forHttp(503, "Overpass")
        assertTrue(message.contains("Overpass"))
    }

    @Test
    fun emptyIOExceptionFallsBackToNetworkMessage() {
        val message = ErrorMessages.forThrowable(IOException())
        assertTrue(message.contains("network", ignoreCase = true))
    }

    @Test
    fun validCoordinatesPassValidation() {
        assertNull(ErrorMessages.validateCoordinates("59.9139", "10.7522"))
    }

    @Test
    fun outOfRangeLatitudeIsRejected() {
        assertEquals(
            "Latitude must be between -90 and 90 degrees.",
            ErrorMessages.validateCoordinates("91", "10")
        )
    }
}
