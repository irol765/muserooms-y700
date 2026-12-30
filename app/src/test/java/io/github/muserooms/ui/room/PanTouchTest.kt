package io.github.muserooms.ui.room

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A finger on a 960x480 panel, with a drag beginning after 8 px. */
class PanTouchTest {
    private val pan = ScenePan { false }.apply { resize(960, 480); showPicture(3f) }
    private var places: List<Float>? = listOf(230f, 0f, -234f)
    private val touch = PanTouch(pan, slop = 8) { places }

    /** Moves the finger as the screen does; true when a drag began. */
    private fun move(x: Float): Boolean {
        val began = touch.begins(x)
        touch.follow(x)?.let { pan.now = it }
        return began
    }

    @Test fun `a finger that hardly moves is a tap and leaves the scene still`() {
        touch.down(500f)
        assertFalse(move(508f))
        assertFalse(move(492f))
        assertEquals(0f, pan.now, 0f)
        assertEquals(TouchEnd.Tap, touch.end(0f, lifted = true))
    }

    @Test fun `a touch the system takes away is no tap`() {
        touch.down(500f)
        assertEquals(TouchEnd.Nothing, touch.end(0f, lifted = false))
    }

    @Test fun `the scene follows the finger from where it was`() {
        pan.now = 100f
        touch.down(500f)
        assertTrue(move(509f))
        assertEquals(109f, pan.now, 0f)
        assertFalse("a drag begins once", move(400f))
        assertEquals(0f, pan.now, 0f)
        // Back at the start it is still a drag, not a tap.
        move(500f)
        assertEquals(100f, pan.now, 0f)
        assertTrue(touch.end(0f, lifted = true) is TouchEnd.Snap)
    }

    @Test fun `the scene stops at its edge under a finger that goes on`() {
        touch.down(100f)
        move(900f)
        assertEquals(240f, pan.now, 0f)
        move(-900f)
        assertEquals(-240f, pan.now, 0f)
    }

    @Test fun `on the home screen a swipe rests at the next place`() {
        touch.down(500f)
        move(600f)
        assertEquals(TouchEnd.Snap(230f), touch.end(0f, lifted = true))
    }

    @Test fun `a swipe the system takes away rests at a place too`() {
        touch.down(500f)
        move(520f)
        assertEquals(TouchEnd.Snap(0f), touch.end(0f, lifted = false))
    }

    @Test fun `without places a flick carries on and stops anywhere`() {
        places = null
        touch.down(500f)
        move(550f)
        assertEquals(TouchEnd.Glide(150f), touch.end(400f, lifted = true))
    }

    @Test fun `a scene that cannot slide takes a sideways move as a tap`() {
        places = null
        pan.showPicture(2f)
        touch.down(500f)
        assertFalse(move(800f))
        assertNull(touch.follow(800f))
        assertEquals(TouchEnd.Tap, touch.end(0f, lifted = true))
    }

    @Test fun `the touch after a drag starts anew`() {
        touch.down(500f)
        move(600f)
        touch.end(0f, lifted = true)
        touch.down(500f)
        assertEquals(TouchEnd.Tap, touch.end(0f, lifted = true))
    }
}
