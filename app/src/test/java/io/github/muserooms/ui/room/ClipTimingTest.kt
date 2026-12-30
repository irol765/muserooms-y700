package io.github.muserooms.ui.room

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipTimingTest {
    private val carry = LoopCarry()
    private val retry = RetryWait()

    @Test fun `the next loop goes on where the last one was`() {
        carry.loopStopped(3_200, now = 10_000L)
        assertEquals(3_200, carry.take(loops = true, now = 10_999L))
        assertNull("only the next one", carry.take(loops = true, now = 10_999L))
    }

    @Test fun `after a second it starts from the top`() {
        carry.loopStopped(3_200, now = 10_000L)
        assertNull(carry.take(loops = true, now = 11_000L))
    }

    @Test fun `a one-shot starts from the top, and so does the loop after it`() {
        carry.loopStopped(3_200, now = 10_000L)
        assertNull(carry.take(loops = false, now = 10_010L))
        assertNull(carry.take(loops = true, now = 10_020L))
    }

    @Test fun `a loop at an unknown place, or stuck, hands nothing on`() {
        carry.loopStopped(-1, now = 10_000L)
        assertNull(carry.take(loops = true, now = 10_000L))
        carry.loopStopped(3_200, now = 10_000L)
        carry.forget()
        assertNull(carry.take(loops = true, now = 10_000L))
    }

    @Test fun `a shorter clip starts at the same moment of its round`() {
        assertEquals(3_200L, LoopCarry.into(3_200, durationMs = 5_000))
        assertEquals(1_200L, LoopCarry.into(3_200, durationMs = 2_000))
        assertNull(LoopCarry.into(null, durationMs = 5_000))
        assertNull("a clip of unknown length", LoopCarry.into(3_200, durationMs = -1))
    }

    @Test fun `each failure waits twice as long, a minute at most`() {
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L), List(7) { retry.failed(0L) })
    }

    @Test fun `a clip that shows makes the next failure wait briefly again`() {
        repeat(4) { retry.failed(0L) }
        retry.worked()
        assertEquals(2_000L, retry.failed(0L))
    }

    @Test fun `the wait is over after its time`() {
        assertTrue(retry.isOver(0L))
        retry.failed(10_000L)
        assertFalse(retry.isOver(11_999L))
        assertTrue(retry.isOver(12_000L))
    }
}
