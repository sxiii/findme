package com.findme.app.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class GeoUriTest {
    @Test fun plainCoordinates() {
        assertEquals("geo:1.250000,-2.000000?q=1.250000,-2.000000", geoUri(1.25, -2.0))
    }

    @Test fun encodedLabel() {
        assertEquals(
            "geo:0.000000,0.000000?q=0.000000,0.000000(Caf%C3%A9%20%26%20%23%2B%28A%29)",
            geoUri(0.0, 0.0, "Café & #+(A)")
        )
    }

    @Test fun blankLabel() {
        assertEquals(geoUri(1.0, 2.0), geoUri(1.0, 2.0, "  "))
    }

    @Test fun localeIndependent() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.FRANCE)
            assertEquals("geo:1.100000,2.200000?q=1.100000,2.200000", geoUri(1.1, 2.2))
        } finally {
            Locale.setDefault(old)
        }
    }
}
