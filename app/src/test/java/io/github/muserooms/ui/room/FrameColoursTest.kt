package io.github.muserooms.ui.room

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameColoursTest {
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    @Test fun `the clock's corner is the top left of the small frame`() {
        assertEquals(SmallBox(0, 0, 38, 18), smallBox(0, 0, 380, 180, 960, 480))
        assertEquals(SmallBox(58, 0, 96, 18), smallBox(580, 0, 960, 180, 960, 480))
    }

    @Test fun `a box off the frame or without a size still has a pixel`() {
        assertEquals(SmallBox(95, 47, 96, 48), smallBox(2_000, 900, 2_100, 950, 960, 480))
        assertEquals(SmallBox(10, 10, 11, 11), smallBox(100, 100, 100, 100, 960, 480))
    }

    @Test fun `only the box counts for the brightness`() {
        val box = SmallBox(0, 0, 38, 18)
        assertEquals(1f, averageLuma(box) { x, y -> if (x < 38 && y < 18) white else black }, 0.001f)
        assertEquals(0f, averageLuma(box) { x, y -> if (x < 38 && y < 18) black else white }, 0.001f)
        assertEquals(0.5f, averageLuma(box) { x, _ -> if (x < 19) white else black }, 0.001f)
    }

    @Test fun `green looks brighter than red, and red than blue`() {
        val box = SmallBox(0, 0, 2, 2)
        assertEquals(0.715f, averageLuma(box) { _, _ -> 0xFF00FF00.toInt() }, 0.001f)
        assertEquals(0.213f, averageLuma(box) { _, _ -> 0xFFFF0000.toInt() }, 0.001f)
        assertEquals(0.072f, averageLuma(box) { _, _ -> 0xFF0000FF.toInt() }, 0.001f)
    }

    @Test fun `the bare strip takes the colour just inside the scene's edge`() {
        // Moved 230 px right on a 960 px panel, the scene begins at 230: 234 px is column 23 of 96.
        assertEquals(23, edgeColumn(230f, 960))
        // Moved left it ends at 730: 726 px is column 72.
        assertEquals(72, edgeColumn(-230f, 960))
        assertEquals(95, edgeColumn(2_000f, 960))
    }

    @Test fun `the strip's colour is the average down that column`() {
        val colour = columnColour(23) { x, y -> if (x != 23) white else if (y < 24) 0xFF204060.toInt() else 0xFF406080.toInt() }
        assertEquals(0xFF305070.toInt(), colour)
    }
}
