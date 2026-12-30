package io.github.muserooms.ui.room

import io.github.muserooms.ui.room.ClipWatch.Finding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipWatchTest {
    private class FakeClip : WatchedClip {
        override var present = true
        override var started = true
        override var preparingSince = 0L
        var at = 0
        override fun positionMs() = at
    }

    private val clip = FakeClip()
    private val watch = ClipWatch(clip)

    private fun lookAt(pos: Int): Finding {
        clip.at = pos
        return watch.look(100_000L)
    }

    @Test fun `a clip that moves is left alone, also when it loops`() {
        for (pos in listOf(3_000, 6_000, 1_000, 4_000)) assertEquals(Finding.Fine, lookAt(pos))
    }

    @Test fun `a frozen clip starts again at the second look without movement`() {
        lookAt(3_000)
        assertEquals(Finding.Fine, lookAt(3_000))
        assertEquals(Finding.Stopped(3_000), lookAt(3_000))
        // The new start gets its two looks again.
        assertEquals(Finding.Fine, lookAt(3_000))
        assertEquals(Finding.Fine, lookAt(3_000))
        assertEquals(Finding.Stopped(3_000), lookAt(3_000))
    }

    @Test fun `one look without movement is forgiven`() {
        lookAt(3_000)
        lookAt(3_000)
        assertEquals(Finding.Fine, lookAt(4_000))
        assertEquals(Finding.Fine, lookAt(4_000))
    }

    @Test fun `a player that stopped playing starts again too`() {
        assertEquals(Finding.Fine, lookAt(ClipWatch.NOT_PLAYING))
        assertEquals(Finding.Stopped(ClipWatch.NOT_PLAYING), lookAt(ClipWatch.NOT_PLAYING))
    }

    @Test fun `a slow clip gets twenty seconds to start`() {
        clip.started = false
        clip.preparingSince = 50_000L
        assertEquals(Finding.Fine, watch.look(69_999L))
        assertEquals(Finding.NeverStarted, watch.look(70_000L))
    }

    @Test fun `a missing player is told`() {
        clip.present = false
        assertEquals(Finding.NoPlayer, watch.look(1_000L))
    }

    @Test fun `out of sight nothing counts as stuck`() {
        lookAt(3_000)
        lookAt(3_000)
        watch.rest()
        assertEquals(Finding.Fine, lookAt(3_000))
    }

    @Test fun `a held frame goes after more than six seconds`() {
        assertFalse(watch.heldTooLong(true, 1_000L))
        assertFalse(watch.heldTooLong(true, 7_000L))
        assertTrue(watch.heldTooLong(true, 7_001L))
    }

    @Test fun `a held frame stays while there is nothing to show under it`() {
        clip.present = false
        watch.heldTooLong(true, 1_000L)
        assertFalse(watch.heldTooLong(true, 60_000L))
    }

    @Test fun `the next held frame gets its own six seconds`() {
        watch.heldTooLong(true, 1_000L)
        watch.heldTooLong(false, 4_000L)
        assertFalse(watch.heldTooLong(true, 7_000L))
        assertFalse(watch.heldTooLong(true, 10_000L))
    }
}
