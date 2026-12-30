package io.github.muserooms.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicComebackTest {
    private val mic = MicComeback()

    @Test fun `another app that stops recording gives it back, once`() {
        mic.recordings(1)
        mic.recordings(2)
        assertFalse(mic.take())
        mic.recordings(1)
        assertTrue(mic.take())
        assertFalse(mic.take())
    }

    @Test fun `opening it anew is no comeback of its own`() {
        listOf(1, 0, 1).forEach(mic::recordings)
        assertFalse(mic.take())
    }

    @Test fun `so does the end of the device's mute`() {
        mic.muted(false)
        assertFalse(mic.take())
        mic.muted(true)
        assertFalse(mic.take())
        mic.muted(false)
        assertTrue(mic.take())
    }
}
