package io.github.muserooms.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PttStopwatchTest {
    private var now = 0L
    private val watch = PttStopwatch { now }

    private fun hear(rms: Double, atMs: Long): Boolean {
        now = atMs
        return watch.hear(rms)
    }

    @Test fun `a held recording runs to the cap and no further`() {
        watch.start(autoStop = false)
        assertFalse(hear(0.0, PttStopwatch.MAX_MS - 1))
        assertTrue(hear(0.0, PttStopwatch.MAX_MS))
    }

    @Test fun `a held recording ignores silence before the cap`() {
        watch.start(autoStop = false)
        assertFalse(hear(1_000.0, 100))
        assertFalse(hear(0.0, 100 + PttStopwatch.SILENCE_STOP_MS + 1))
    }

    @Test fun `an auto recording stops after speech ends`() {
        watch.start(autoStop = true)
        assertFalse(hear(1_000.0, 100))
        assertFalse(hear(0.0, 100 + PttStopwatch.SILENCE_STOP_MS - 1))
        assertTrue(hear(0.0, 100 + PttStopwatch.SILENCE_STOP_MS))
    }

    @Test fun `an auto recording waits for speech before silence can stop it`() {
        watch.start(autoStop = true)
        assertFalse(hear(0.0, PttStopwatch.SILENCE_STOP_MS + 1_000))
    }

    @Test fun `speech resets the silence clock`() {
        watch.start(autoStop = true)
        assertFalse(hear(1_000.0, 100))
        assertFalse(hear(0.0, 1_000))
        assertFalse(hear(1_000.0, 1_500))
        assertFalse(hear(0.0, 1_500 + PttStopwatch.SILENCE_STOP_MS - 1))
        assertTrue(hear(0.0, 1_500 + PttStopwatch.SILENCE_STOP_MS))
    }

    @Test fun `a restart forgets the speech before it`() {
        watch.start(autoStop = true)
        assertFalse(hear(1_000.0, 100))
        now = 5_000
        watch.start(autoStop = true)
        assertFalse(hear(0.0, 5_000 + PttStopwatch.SILENCE_STOP_MS + 1))
    }
}
