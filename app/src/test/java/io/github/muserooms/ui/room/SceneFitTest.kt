package io.github.muserooms.ui.room

import io.github.muserooms.screen.ScreenGeometry
import org.junit.Assert.assertEquals
import org.junit.Test

class SceneFitTest {
    /** Left, top, right and bottom edge on the panel of a video whose view fills it. */
    private fun edges(scale: VideoScale, w: Int, h: Int) = listOf(
        w / 2f - w * scale.x / 2f, h / 2f - h * scale.y / 2f, w / 2f + w * scale.x / 2f, h / 2f + h * scale.y / 2f,
    )

    private fun scene(videoW: Int, videoH: Int, w: Int, h: Int) = edges(coverScale(videoW.toFloat() / videoH, w.toFloat() / h), w, h)
    private fun avatar(videoW: Int, videoH: Int) = edges(insideScale(videoW.toFloat() / videoH, 1f), 364, 364)

    private fun assertEdges(expected: List<Float>, actual: List<Float>) =
        expected.zip(actual).forEach { (e, a) -> assertEquals("$expected but was $actual", e, a, 0.01f) }

    @Test fun `a panorama fills the height with nothing cut off above or below`() {
        assertEdges(listOf(-240f, 0f, 1200f, 480f), scene(1440, 480, 960, 480))
    }

    @Test fun `a panorama of half the size looks the same`() {
        assertEdges(listOf(-240f, 0f, 1200f, 480f), scene(720, 240, 960, 480))
    }

    @Test fun `a panorama fills the height of other screens too`() {
        assertEdges(listOf(-560f, 0f, 1840f, 800f), scene(1440, 480, 1280, 800))
        assertEdges(listOf(-420f, 0f, 2820f, 1080f), scene(1440, 480, 2400, 1080))
    }

    @Test fun `a video of the screen's shape fits it exactly`() {
        assertEdges(listOf(0f, 0f, 960f, 480f), scene(1920, 960, 960, 480))
    }

    @Test fun `a video narrower than the screen fills the width and keeps its shape`() {
        // 480x480 becomes 960x960: the middle half of it shows.
        assertEdges(listOf(0f, -240f, 960f, 720f), scene(480, 480, 960, 480))
    }

    @Test fun `all of the avatar's clip shows inside the round frame`() {
        assertEdges(listOf(0f, 0f, 364f, 364f), avatar(512, 512))
        assertEdges(listOf(0f, 91f, 364f, 273f), avatar(960, 480))
        assertEdges(listOf(91f, 0f, 273f, 364f), avatar(480, 960))
    }

    @Test fun `a picture lies where a video of its shape would`() {
        assertEquals(PicturePlace(1f, -240f, 0f), scenePicture(1440f, 480f, 960, 480, 0f))
        assertEquals(PicturePlace(2f, -240f, 0f), scenePicture(720f, 240f, 960, 480, 0f))
        // 480x480 becomes 960x960, with 240 px cut off above and below.
        assertEquals(PicturePlace(2f, 0f, -240f), scenePicture(480f, 480f, 960, 480, 0f))
    }

    @Test fun `a picture moves with the slide`() {
        assertEquals(-10f, scenePicture(1440f, 480f, 960, 480, 230f).x, 0f)
        assertEquals(-474f, scenePicture(1440f, 480f, 960, 480, -234f).x, 0f)
    }

    @Test fun `the empty room slides but never shows what is beyond its ends`() {
        assertEquals(PicturePlace(1f, -10f, 0f), emptyRoomPicture(1440f, 480f, 960, 480, 230f))
        // A 2400x1080 phone: the room is 3240 px wide there, 420 px over on each side.
        assertEquals(PicturePlace(2.25f, 0f, 0f), emptyRoomPicture(1440f, 480f, 2400, 1080, 590f))
        assertEquals(PicturePlace(2.25f, -840f, 0f), emptyRoomPicture(1440f, 480f, 2400, 1080, -590f))
    }

    @Test fun `the round frame stands in the middle, clear of the notice line`() {
        // 288 px across: from 336 to 624, and from 80 to 368 (the notice line is at 400).
        assertEquals(RoundPlace(336, 80, 0.72f), roundPlace(ScreenGeometry.ECHO_SHOW_5))
        // 1280x800, 4/3 the size: 384 px across, from 448 to 832.
        val larger = roundPlace(ScreenGeometry(1280, 800))
        assertEquals(448, larger.left)
        assertEquals(107, larger.top)
        assertEquals(384f, CIRCLE * larger.scale, 0.01f)
    }
}
