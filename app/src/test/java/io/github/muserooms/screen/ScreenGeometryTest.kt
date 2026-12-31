package io.github.muserooms.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenGeometryTest {
    @Test fun echoShow5KeepsTheOldNumbers() {
        val g = ScreenGeometry(960, 480)
        assertEquals(1f, g.scale)
        assertEquals(960, g.designW)
        assertEquals(480, g.designH)
        for (v in listOf(0, 1, 22, 305, 448, 959)) assertEquals(v, g.px(v))
        // The constants MainActivity had: GLASS_X/Y/W/H, WIDGET_X, WIDGET_BOTTOM, the two shifts.
        assertEquals(Box(490, 22, 448, 436), g.glass)
        assertEquals(22, g.leftPaneX)
        assertEquals(458, g.widgetBottom)
        assertEquals(Box(22, 178, 448, 280), g.widgetBox(full = false))
        assertEquals(Box(22, 98, 448, 360), g.widgetBox(full = true))
        assertEquals(448 to 280, g.widgetPx(full = false))
        assertEquals(448 to 360, g.widgetPx(full = true))
        assertEquals(234f, g.callShiftPx)
        assertEquals(230f, g.widgetShiftPx)
        assertEquals(Box(28, 24, 56, 56), g.mark)
        // The scene: 1440x480, 3:1, Muse within x 550-890.
        assertEquals(1440, g.sceneW)
        assertEquals(480, g.sceneH)
        assertEquals("3:1", g.sceneRatioText)
        assertEquals(170f, g.characterHalf)
        assertEquals(240, g.sceneOffset(0f))
        assertEquals(10, g.sceneOffset(g.widgetShiftPx))
        assertEquals(474, g.sceneOffset(-g.callShiftPx))
        assertEquals(43, g.scenePx(43))
    }

    @Test fun sceneShapeCheckMatchesTheOldOne() {
        val g = ScreenGeometry.ECHO_SHOW_5
        assertTrue(g.sceneShapeOk(1440, 480))
        assertTrue(g.sceneShapeOk(1442, 480))
        assertFalse(g.sceneShapeOk(960, 480))
        assertFalse(g.sceneShapeOk(1920, 1080))
        assertFalse(g.sceneShapeOk(1440, 0))
        // Elsewhere the device asks for its own shape: a 1280x800 screen wants 1920x800.
        val tab = ScreenGeometry(1280, 800)
        assertTrue(tab.sceneShapeOk(1920, 800))
        assertFalse(tab.sceneShapeOk(1440, 480))
    }

    @Test fun webPagesScaleBackToTheEchoDensity() {
        // On the Echo Show 5 the page starts at 100%, as it always did.
        assertEquals(WebPageScaling(true, true, 100), ScreenGeometry.ECHO_SHOW_5.webPageScaling())
        // At twice the Echo's density the same page starts at half size, so it covers the
        // same part of the screen instead of running off it.
        val dense = ScreenGeometry(2560, 1600, ScreenGeometry.ECHO_SHOW_5_DENSITY * 2)
        val scaling = dense.webPageScaling()
        assertTrue(scaling.useWideViewPort)
        assertTrue(scaling.loadWithOverviewMode)
        assertEquals(50, scaling.initialScalePercent)
    }

    @Test fun standbyCardHangsUnderTheClock() {
        // The clock's bottom is 130 on every screen; the card hangs 48 below it, at 178 on
        // both the Echo Show 5 and the taller Y700 canvas, not sunk to the bottom (298 there).
        assertEquals(178, ScreenGeometry(960, 480).widgetBox(full = false).y)
        assertEquals(178, ScreenGeometry(2560, 1600).widgetBox(full = false).y)
        // The full column still fills down to the panes' bottom line on both.
        assertEquals(98, ScreenGeometry(960, 480).widgetBox(full = true).y)
        assertEquals(218, ScreenGeometry(2560, 1600).widgetBox(full = true).y)
    }

    @Test fun stageVisualizerSizesStayAtTheEchoDensity() {
        // The visualizer's bars and dots were tuned in Echo Show 5 dp. Its dp factor is
        // pinned to the Echo reference (1.21875), so the pixel sizes are the Echo ones
        // even on the Y700, whose own density is 2.5 and made them about twice too fat.
        assertEquals(9f * 1.21875f, ScreenGeometry.stageDp(9f), 0.001f)
        assertEquals(24f * 1.21875f, ScreenGeometry.stageDp(24f), 0.001f)
        assertEquals(112f * ScreenGeometry.ECHO_SHOW_5_DENSITY, ScreenGeometry.stageDp(112f), 0.001f)
        assertEquals(0f, ScreenGeometry.stageDp(0f), 0.001f)
    }

    @Test fun setupActionsStayUnderTheHelpText() {
        // The help text's bottom is 374 on every screen; the buttons are at 388 on both
        // the Echo Show 5 and the taller Y700 canvas, not sunk to the bottom (508 there).
        assertEquals(388, ScreenGeometry(960, 480).setupActionsY(374))
        assertEquals(388, ScreenGeometry(2560, 1600).setupActionsY(374))
    }

    @Test fun landscapeTurnsAPortraitReading() {
        val g = ScreenGeometry.landscape(800, 1280, 2f)
        assertEquals(1280, g.widthPx)
        assertEquals(800, g.heightPx)
        assertEquals(2f, g.density)
    }

    private val screens = listOf(960 to 480, 1280 to 800, 1024 to 600, 1920 to 1080, 2400 to 1080, 1024 to 768)

    @Test fun everythingFitsOnEachScreen() {
        for ((w, h) in screens) {
            val g = ScreenGeometry(w, h)
            val name = "${w}x$h"
            // The design canvas covers the screen (to within half a unit) and is at least 960x480.
            assertTrue(name, g.designW >= 960 && g.designH >= 480)
            assertEquals(name, w.toFloat(), g.designW * g.scale, g.scale / 2 + 0.01f)
            assertEquals(name, h.toFloat(), g.designH * g.scale, g.scale / 2 + 0.01f)
            val boxes = listOf(g.glass, g.widgetBox(false), g.widgetBox(true), g.mark, g.clockBox,
                g.widgetBox(false).mirrored(g.designW), g.glass.mirrored(g.designW))
            for (b in boxes) {
                assertTrue("$name $b", b.x >= 0 && b.y >= 0 && b.right <= g.designW && b.bottom <= g.designH)
                assertTrue("$name $b", g.px(b.right) <= w && g.px(b.bottom) <= h)
            }
            // The panes do not overlap, with the gap on the centre line.
            assertTrue(name, g.leftPaneX + g.paneW + ScreenGeometry.PANE_GAP <= g.rightPaneX)
            assertTrue(name, g.paneW >= 448)
            // The clock stays above a card widget.
            assertTrue(name, g.clockBox.bottom <= g.widgetBox(false).y)
            // Muse fits in the left pane in a call: the scene's middle, slid by callShiftPx.
            val museMid = w / 2f - g.callShiftPx
            if (w * 3 >= h * 4 + 1) {
                assertTrue(name, museMid - g.characterHalf >= 0f)
                assertTrue(name, museMid + g.characterHalf <= g.px(g.glass.x))
            }
        }
    }

    @Test fun theSceneIsOneAndAHalfScreensWithTheScreenInTheMiddle() {
        for ((w, h) in screens) {
            val g = ScreenGeometry(w, h)
            val name = "${w}x$h"
            assertEquals(name, h, g.sceneH)
            assertEquals(name, 0, g.sceneW % 2)
            assertTrue(name, kotlin.math.abs(g.sceneW - w * 1.5f) <= 1f)
            // The middle slice is the screen: equal margins either side.
            val o = g.sceneOffset(0f)
            assertTrue(name, kotlin.math.abs(o - (g.sceneW - (o + w))) <= 1)
            // Every rest the scene slides to still covers the screen.
            for (shift in listOf(g.widgetShiftPx, -g.widgetShiftPx, -g.callShiftPx)) {
                val at = g.sceneOffset(shift)
                assertTrue("$name $shift", at >= 0 && at + w <= g.sceneW)
            }
            // Muse's zone is inside the scene and centred.
            assertTrue(name, g.sceneW / 2 - g.scenePx(170) >= 0)
            assertTrue(name, g.sceneShapeOk(g.sceneW, g.sceneH))
        }
    }

    @Test fun sizesAreWholePixels() {
        val g = ScreenGeometry(1280, 800)
        assertEquals(4f / 3f, g.scale, 1e-6f)
        assertEquals(960, g.designW)
        assertEquals(600, g.designH)
        assertEquals(597 to 373, g.widgetPx(false))
        assertEquals(597 to 480, g.widgetPx(true))
        assertEquals(1920, g.sceneW)
        assertEquals("2.4:1", g.sceneRatioText)
        val hd = ScreenGeometry(1920, 1080)
        assertEquals(2f, hd.scale)
        assertEquals(540, hd.designH)
        assertEquals(896 to 560, hd.widgetPx(false))
        assertEquals(2880, hd.sceneW)
        assertEquals("2.67:1", hd.sceneRatioText)
        val small = ScreenGeometry(1024, 600)
        assertEquals(960, small.designW)
        assertEquals(563, small.designH)
        assertEquals(1536, small.sceneW)
    }

    @Test fun counterScaleUndoesTheCanvasScale() {
        // At the Echo's scale of 1 the counter-scale changes nothing.
        assertEquals(1f, ScreenGeometry(960, 480).counterScale)
        // The Y700: 2560x1599 at density 2.5. A view laid out at px() of its canvas size
        // and shrunk by the counter-scale lands back at exactly its canvas size.
        val g = ScreenGeometry(2560, 1599, 2.5f)
        assertEquals(8f / 3f, g.scale, 1e-6f)
        assertEquals(0.375f, g.counterScale, 1e-6f)
        assertEquals(960, g.designW)
        assertEquals(600, g.designH)
        assertEquals(1195, g.px(448))
        assertEquals(448f, g.px(448) * g.counterScale, 1f)
        assertEquals(747, g.px(280))
        assertEquals(280f, g.px(280) * g.counterScale, 1f)
    }
}
