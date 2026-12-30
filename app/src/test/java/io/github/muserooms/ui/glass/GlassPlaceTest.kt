package io.github.muserooms.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlassPlaceTest {
    /** Where [matrix] takes the point [x], [y] of a pane, counted from the bottom left as GL does. */
    private fun at(matrix: FloatArray, x: Float, y: Float) =
        Pair(matrix[0] * x + matrix[4] * y + matrix[12], matrix[1] * x + matrix[5] * y + matrix[13])

    private fun assertAt(x: Float, y: Float, is_: Pair<Float, Float>) {
        assertEquals(x, is_.first, 1e-5f)
        assertEquals(y, is_.second, 1e-5f)
    }

    @Test fun aCardSeesThePartOfTheSceneBehindIt() {
        // A scene three times as wide as it is high, moved to the left on a 960x480 room.
        val box = SceneBox(-240f, 0f, 1440f, 480f)
        assertEquals(ScenePart(0.5f, 0.25f, 0.75f, 0.75f), box.behind(480f, 120f, 360f, 240f))
    }

    @Test fun aCardOnItsWayInReachesPastTheScene() {
        val part = SceneBox(0f, 0f, 960f, 480f).behind(900f, 0f, 480f, 480f)!!
        assertEquals(900f / 960f, part.left, 1e-5f)
        assertEquals(1380f / 960f, part.right, 1e-5f)
    }

    @Test fun nothingIsSeenWithoutASceneOrACard() {
        assertNull(SceneBox(0f, 0f, 0f, 480f).behind(0f, 0f, 10f, 10f))
        assertNull(SceneBox(0f, 0f, 960f, 480f).behind(0f, 0f, 0f, 10f))
    }

    @Test fun theMatrixTakesThePaneToItsPartFromTheBottom() {
        val m = ScenePart(0.5f, 0.25f, 0.75f, 0.75f).matrix()
        assertAt(0.5f, 0.25f, at(m, 0f, 0f))
        assertAt(0.75f, 0.75f, at(m, 1f, 1f))
        assertAt(0.5f, 0.75f, at(m, 0f, 1f))
    }

    @Test fun theWholeSceneStaysAndAPictureIsTurnedOver() {
        assertAt(0.3f, 0.2f, at(UPRIGHT, 0.3f, 0.2f))
        assertAt(0.3f, 0.8f, at(TOP_FIRST, 0.3f, 0.2f))
    }
}
