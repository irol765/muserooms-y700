package io.github.muserooms.ui.standby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StandbyRulesTest {
    @Test fun `the row that leaves the playlist glides along`() {
        val slots = listOf(3, 4, null)
        assertEquals(listOf(2, 3, 4, null), queueRows(slots, 1, current = 2, size = 5, fits = 3))
        assertEquals(listOf(1, 2, 3, 4), queueRows(listOf(1, 2, 3), -1, current = 0, size = 5, fits = 3))
        assertEquals(listOf(1, 2, 3, null), queueRows(listOf(1, 2, 3), -1, current = 0, size = 4, fits = 3))
        assertEquals(slots, queueRows(slots, 0, current = 2, size = 5, fits = 3))
        assertEquals(slots, queueRows(slots, 2, current = 2, size = 5, fits = 3))
    }

    @Test fun `a notice leaves when dragged far enough up or flicked`() {
        assertTrue(PhoneNoticeCards.swipedAway(-26f, 0f))
        assertFalse(PhoneNoticeCards.swipedAway(-20f, 0f))
        assertTrue(PhoneNoticeCards.swipedAway(-20f, -700f))
        assertFalse(PhoneNoticeCards.swipedAway(-5f, -700f))
        assertFalse(PhoneNoticeCards.swipedAway(80f, 900f))
    }

    @Test fun `an app keeps its colour`() = assertEquals(noticeColor("com.example.mail"), noticeColor("com.example.mail"))
}
