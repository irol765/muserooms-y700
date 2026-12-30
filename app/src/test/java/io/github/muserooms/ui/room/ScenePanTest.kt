package io.github.muserooms.ui.room

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenePanTest {
    private var emptyRoom = false
    private val pan = ScenePan { emptyRoom }.apply { resize(960, 480) }
    /** The home screen's places on an Echo Show 5: beside a widget, the middle, beside the talk card. */
    private val places = listOf(230f, 0f, -234f)

    private fun video(w: Int, h: Int, screenW: Int = 960, screenH: Int = 480) =
        pan.showVideo(w.toFloat() / h, screenW.toFloat() / screenH)

    private fun snap(from: Float, to: Float, speed: Float = 0f): Float {
        pan.now = to
        return pan.snap(places, from, speed)
    }

    @Test fun `a panorama moves 240 px to each side at most`() {
        for ((w, h) in listOf(1440 to 480, 720 to 240)) {
            video(w, h)
            assertEquals(240f, pan.range(), 0f)
            assertEquals(240f, pan.within(900f), 0f)
            assertEquals(-240f, pan.within(-900f), 0f)
            assertEquals(100f, pan.within(100f), 0f)
        }
    }

    @Test fun `on other screens it goes as far as its edge`() {
        pan.resize(1280, 800)
        video(1440, 480, 1280, 800)
        assertEquals(560f, pan.range(), 0.01f)
        pan.resize(2400, 1080)
        video(1440, 480, 2400, 1080)
        assertEquals(420f, pan.range(), 0.01f)
    }

    @Test fun `a scene no wider than the screen has nowhere to go`() {
        video(960, 480)
        assertEquals(0f, pan.range(), 0f)
        video(480, 480)
        assertEquals(0f, pan.range(), 0f)
        assertEquals(0f, pan.within(50f), 0f)
    }

    @Test fun `the empty room slides like a panorama, whatever scene was there before`() {
        video(960, 480)
        emptyRoom = true
        assertEquals(240f, pan.range(), 0f)
    }

    @Test fun `a picture slides as far as its shape allows`() {
        pan.showPicture(3f)
        assertEquals(240f, pan.range(), 0f)
        pan.showPicture(2.5f)
        assertEquals(120f, pan.range(), 0f)
    }

    @Test fun `nothing slides before the screen has a size`() {
        val early = ScenePan { true }
        assertEquals(0f, early.range(), 0f)
    }

    @Test fun `Muse gets to its place even in a scene too narrow for it`() {
        pan.rest = 230f
        pan.now = 230f
        assertTrue("a bare strip shows", video(960, 480))
        assertEquals(230f, pan.now, 0f)
        assertEquals(230f, pan.within(400f), 0f)
        assertEquals(-230f, pan.within(-400f), 0f)
    }

    @Test fun `a panorama at its place leaves nothing bare`() {
        pan.rest = -234f
        pan.now = -234f
        assertFalse(video(1440, 480))
        assertEquals(-234f, pan.now, 0f)
    }

    @Test fun `a scene that is a little too narrow leaves a strip bare`() {
        // 1200 px wide: 120 px to each side, and Muse's place is at 230.
        pan.rest = 230f
        pan.now = 230f
        assertTrue(video(1200, 480))
        pan.now = 120f
        assertFalse(video(1200, 480))
    }

    @Test fun `a narrower scene pulls the view back to its edge`() {
        video(1440, 480)
        pan.now = -240f
        assertFalse(video(1200, 480))
        assertEquals(-120f, pan.now, 0f)
    }

    @Test fun `a short drag springs back, a longer one moves one place over`() {
        // 6% of the panel: 57.6 px.
        assertEquals(0f, snap(from = 0f, to = 57f), 0f)
        assertEquals(230f, snap(from = 0f, to = 58f), 0f)
        assertEquals(0f, snap(from = 0f, to = -57f), 0f)
        assertEquals(-234f, snap(from = 0f, to = -58f), 0f)
    }

    @Test fun `on a wider screen the drag has to go further`() {
        pan.resize(1920, 960)
        assertEquals(0f, snap(from = 0f, to = 115f), 0f)
        assertEquals(230f, snap(from = 0f, to = 116f), 0f)
    }

    @Test fun `a flick moves one place over however short it is`() {
        assertEquals(230f, snap(from = 0f, to = 10f, speed = 701f), 0f)
        assertEquals(-234f, snap(from = 0f, to = -10f, speed = -701f), 0f)
        assertEquals(0f, snap(from = 0f, to = 10f, speed = 699f), 0f)
    }

    @Test fun `one swipe never skips the middle and never leaves the last place`() {
        assertEquals(0f, snap(from = 230f, to = -240f, speed = -3_000f), 0f)
        assertEquals(0f, snap(from = -234f, to = 240f, speed = 3_000f), 0f)
        assertEquals(230f, snap(from = 230f, to = 240f, speed = 3_000f), 0f)
        assertEquals(-234f, snap(from = -234f, to = -240f, speed = -3_000f), 0f)
    }

    @Test fun `a drag begun between two places counts from the nearer one`() {
        assertEquals(230f, snap(from = 90f, to = 160f), 0f)
        assertEquals(230f, snap(from = 140f, to = 150f), 0f)
        assertEquals(0f, snap(from = 140f, to = 70f), 0f)
    }

    @Test fun `with one place only it always springs back there`() {
        pan.now = -200f
        assertEquals(-234f, pan.snap(listOf(-234f), -234f, 5_000f), 0f)
    }

    @Test fun `a flick carries on for a quarter of a second's way, to the edge at most`() {
        video(1440, 480)
        pan.now = 50f
        assertEquals(50f, pan.glide(0f), 0f)
        assertEquals(150f, pan.glide(400f), 0f)
        assertEquals(240f, pan.glide(2_000f), 0f)
        assertEquals(-240f, pan.glide(-2_000f), 0f)
    }

    @Test fun `Muse is where the middle of the scene is`() {
        assertEquals(310f to 650f, pan.museSpan(170f))
        pan.now = 230f
        assertEquals(540f to 880f, pan.museSpan(170f))
    }
}
