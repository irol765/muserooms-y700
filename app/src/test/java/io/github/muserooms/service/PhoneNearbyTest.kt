package io.github.muserooms.service

import io.github.muserooms.phone.Nearness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNearbyTest {
    @Test fun saysWhereThePhoneIsWithARoughDistanceAndTheSignal() {
        for (place in Nearness.Place.entries) {
            val told = PhoneNearby.answer(Nearness.Found(place, -60), true)
            assertEquals(place.name.lowercase(), told.getString("iphone"))
            assertTrue("about" in told.getString("distance"))
            assertEquals(-60, told.getInt("signal_dbm"))
        }
    }

    @Test fun aConnectedPhoneWithoutASignalIsNotCalledAway() =
        assertEquals("unknown", PhoneNearby.answer(null, true).getString("iphone"))

    @Test fun neverSaysThatTheOwnerIsOut() {
        val told = PhoneNearby.answer(null, false)
        assertEquals("not_connected", told.getString("iphone"))
        assertFalse(told.has("distance"))
        assertTrue("does not mean that the owner is out" in told.getString("note"))
    }
}
