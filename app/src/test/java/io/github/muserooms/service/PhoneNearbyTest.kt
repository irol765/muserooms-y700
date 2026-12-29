package io.github.muserooms.service

import io.github.muserooms.phone.Nearness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNearbyTest {
    @Test fun saysHowNearTheOwnerIsWithARoughDistanceAndTheSignal() {
        for (place in Nearness.Place.entries) {
            val told = PhoneNearby.answer(Nearness.Found(place, -60), true)
            assertEquals(place.name.lowercase(), told.getString("owner"))
            assertTrue("about" in told.getString("distance"))
            assertEquals(-60, told.getInt("signal_dbm"))
        }
    }

    @Test fun aConnectedPhoneWithoutASignalIsNotCalledAway() =
        assertEquals("unknown", PhoneNearby.answer(null, true).getString("owner"))

    @Test fun awayComesWithWhatItCanMean() {
        val told = PhoneNearby.answer(null, false)
        assertEquals("away", told.getString("owner"))
        assertFalse(told.has("distance"))
        assertTrue("its Bluetooth is off" in told.getString("note"))
    }
}
