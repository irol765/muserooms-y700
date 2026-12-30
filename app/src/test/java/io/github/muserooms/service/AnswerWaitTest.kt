package io.github.muserooms.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerWaitTest {
    private val wait = AnswerWait(15_000L)
    private fun over(now: Long, rms: Int = 50, listening: Boolean = true, working: Boolean = false) = wait.over(now, listening, rms, working)

    @Test fun `silence is over after the wait`() {
        assertFalse(over(1_000L))
        assertFalse(over(16_000L))
        assertTrue(over(16_001L))
    }

    @Test fun `the time does not run while it connects`() {
        assertFalse(over(1_000L, listening = false))
        assertFalse(over(60_000L, listening = false))
        assertFalse(over(61_000L))
        assertFalse(over(75_000L))
        assertTrue(over(76_001L))
    }

    @Test fun `an answer said at the end is waited for`() {
        over(1_000L)
        assertFalse(over(15_900L, rms = 900))
        assertFalse(over(17_500L))
        assertFalse(over(18_000L, working = true))
        assertTrue(over(18_500L))
    }

    @Test fun `talk in the room does not hold it for good`() {
        over(1_000L)
        assertFalse(over(22_000L, rms = 900, working = true))
        assertTrue(over(22_001L, rms = 900, working = true))
    }

    @Test fun `the hum of a loud room is no voice`() {
        for (now in 1_000L..16_000L step 150L) assertFalse(over(now, rms = 500))
        assertTrue(over(16_001L, rms = 600))
    }

    @Test fun `an early noise does not lengthen it`() {
        over(1_000L, rms = 900)
        assertTrue(over(16_001L))
    }
}
