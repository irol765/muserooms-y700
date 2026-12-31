package io.github.muserooms.screen

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** A rectangle in whole units: left, top, width and height. */
data class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right: Int get() = x + w
    val bottom: Int get() = y + h
    /** The same box mirrored about the centre line of a space [spaceW] wide. */
    fun mirrored(spaceW: Int) = Box(spaceW - x - w, y, w, h)
    fun shifted(dx: Int) = Box(x + dx, y, w, h)
}

/**
 * Sizes and positions on this device's screen, from its real size in px (landscape, full
 * screen, no system bars). No Android types, so it can be tested on its own.
 *
 * The app was drawn for the Echo Show 5's 960x480 panel. Everything the app draws is laid out
 * in design units on a canvas at least 960x480: the canvas is the screen scaled down by
 * [scale], the larger factor that still fits 960x480 into the screen. One side of the canvas
 * is then exactly 960 or 480 and the other is at least that, so nothing made for 960x480 runs
 * off the screen; the extra room goes to the panes. On a 960x480 screen one design unit is one
 * pixel and every number is the one the app always had.
 *
 * Muse's scene is different: it fills the screen by height, so its numbers (in scene px) scale
 * with [sceneScale], the screen height over 480.
 */
/** The WebView settings a full-screen web page is given; see [ScreenGeometry.webPageScaling]. */
data class WebPageScaling(
    val useWideViewPort: Boolean,
    val loadWithOverviewMode: Boolean,
    /** The zoom the page starts at, as a WebView percent (100 at the Echo Show 5's density). */
    val initialScalePercent: Int,
)

class ScreenGeometry(
    /** Screen width in px. */
    val widthPx: Int,
    /** Screen height in px. */
    val heightPx: Int,
    /** Android's display density, which a web page reads as devicePixelRatio. */
    val density: Float = ECHO_SHOW_5_DENSITY,
) {
    init {
        require(widthPx > 0 && heightPx > 0) { "screen size must be positive" }
    }

    /** Screen px per design unit. */
    val scale: Float = min(widthPx / DESIGN_W.toFloat(), heightPx / DESIGN_H.toFloat())
    /** The design canvas: at least 960x480, the screen's shape. */
    val designW: Int = (widthPx / scale).roundToInt().coerceAtLeast(DESIGN_W)
    val designH: Int = (heightPx / scale).roundToInt().coerceAtLeast(DESIGN_H)

    /** Design units to whole screen px. */
    fun px(d: Int): Int = (d * scale).roundToInt()
    fun px(d: Float): Int = (d * scale).roundToInt()
    /** Design units to screen px, unrounded (for movements and text sizes). */
    fun pxF(d: Float): Float = d * scale
    /**
     * The scale that undoes [scale] for a single view inside the scaled canvas: a view
     * laid out at [px] of its canvas size and shrunk by this much keeps its place and
     * size, and is drawn at the panel's real resolution.
     */
    val counterScale: Float get() = 1f / scale

    // The two panes. In a call the conversation card is the right pane and Muse stands in the
    // middle of the left one; a widget takes a side's pane. 22 units from the outer edges
    // and a 20-unit gap on the centre line (448 wide at 960).

    val paneW: Int = (designW - 2 * PANE_MARGIN - PANE_GAP) / 2
    val leftPaneX: Int = PANE_MARGIN
    val rightPaneX: Int = designW - PANE_MARGIN - paneW
    val paneY: Int = PANE_MARGIN
    val paneH: Int = designH - 2 * PANE_MARGIN
    /** The conversation card in a call. */
    val glass: Box get() = Box(rightPaneX, paneY, paneW, paneH)
    /** Widgets stand on the call card's bottom line. */
    val widgetBottom: Int get() = paneY + paneH

    /** A left widget in design units (= CSS px of its page): a card under the clock, or the full column. */
    fun widgetBox(full: Boolean): Box {
        val h = if (full) WIDGET_FULL_H else WIDGET_CARD_H
        // The card hangs under the clock, 48 units below its bottom, instead of standing on
        // the panes' bottom line: on a taller canvas (the Y700's is 600 units) the bottom
        // line sank it far from the clock it belongs under. Under the clock it is at 178 on
        // any screen, as on the Echo Show 5. The full column takes the clock's place, so it
        // still fills down to the bottom line.
        val y = if (full) widgetBottom - h else clockBox.bottom + WIDGET_CARD_TOP_GAP
        return Box(leftPaneX, y, paneW, h)
    }
    /** A widget's page size in CSS px, as Muse designs it. */
    fun widgetCss(full: Boolean): Pair<Int, Int> = widgetBox(full).let { it.w to it.h }
    /** A widget's size in screen px, the size of a picture widget. */
    fun widgetPx(full: Boolean): Pair<Int, Int> = widgetBox(full).let { px(it.w) to px(it.h) }

    /** The Muse mark at the top left. */
    val mark: Box get() = Box(28, 24, 56, 56)
    /** Where the small clock and its date stand on the left, with room for the mark before it. */
    val clockBox: Box get() = Box(MARK_ROOM + 30, 10, 300, 120)

    /** How far the scene slides in a call (and to the talk card): Muse to the middle of the left pane. */
    val callShiftPx: Float get() = pxF(designW / 2f - (leftPaneX + paneW / 2f))
    /** How far the scene slides for a widget: a quarter of the screen, less 10 units (230 at 960). */
    val widgetShiftPx: Float get() = pxF(designW / 4f - 10f)

    // The scene, in scene px: as tall as the screen and one and a half screens wide, so it pans.

    val sceneH: Int = heightPx
    /** 1.5 screen widths, rounded to an even number for the video encoder. */
    val sceneW: Int = (widthPx * 3 + 2) / 4 * 2
    /** Scene px per px of the 480-tall scene the brief was written for. */
    val sceneScale: Float = heightPx / DESIGN_H.toFloat()
    fun scenePx(v: Int): Int = (v * sceneScale).roundToInt()
    val sceneRatio: Float get() = sceneW.toFloat() / sceneH
    /** The scene's shape for people: "3:1", else like "2.4:1". */
    val sceneRatioText: String
        get() {
            val r = sceneRatio
            val whole = r.roundToInt()
            if (abs(r - whole) < 0.005f) return "$whole:1"
            return String.format(java.util.Locale.ROOT, "%.2f", r).trimEnd('0').trimEnd('.') + ":1"
        }
    /** Whether a [w]x[h] picture or clip has the scene's shape, allowing a little rounding. */
    fun sceneShapeOk(w: Int, h: Int): Boolean = h > 0 && abs(w.toFloat() / h - sceneRatio) <= 0.03f

    /**
     * How a full-screen web page is scaled. A page reads [density] as its devicePixelRatio,
     * so on a screen denser than the Echo Show 5's the same page is drawn that much bigger
     * and runs off the panel. The page therefore gets the wide viewport and the overview
     * fit the widget pages already use, and starts at the scale that makes it cover the
     * same part of the screen as on the Echo Show 5 (100% at that density).
     */
    fun webPageScaling(): WebPageScaling = WebPageScaling(
        useWideViewPort = true,
        loadWithOverviewMode = true,
        initialScalePercent = (ECHO_SHOW_5_DENSITY / density * 100).roundToInt().coerceAtLeast(1),
    )

    /**
     * The setup screen's action buttons stand under the help text, 14 units below its
     * bottom, instead of pinned to the bottom of the canvas: on a taller canvas (the
     * Y700's is 600 units) the pinned row sank far away from the text it belongs to.
     * Under the help text the row is where it is on the Echo Show 5 (388) on any screen.
     */
    fun setupActionsY(helpBottom: Int): Int = helpBottom + 14
    /** Half the width Muse stays within on the scene (x 550-890 of 1440x480). */
    val characterHalf: Float get() = 170f * sceneScale
    /** Where the scene's left edge is off the screen's, in scene px, when the scene has slid by [shiftPx]. */
    fun sceneOffset(shiftPx: Float): Int = ((sceneW - widthPx) / 2f - shiftPx).roundToInt()

    companion object {
        const val DESIGN_W = 960
        const val DESIGN_H = 480
        const val PANE_MARGIN = 22
        const val PANE_GAP = 20
        const val WIDGET_CARD_H = 280
        const val WIDGET_FULL_H = 360
        /** The standby widget card hangs this far under the clock. */
        const val WIDGET_CARD_TOP_GAP = 48
        /** Room the Muse mark takes at the top left of the home screen. */
        const val MARK_ROOM = 62
        /** Android's density on the Echo Show 5 (195 dpi). */
        const val ECHO_SHOW_5_DENSITY = 1.21875f

        /**
         * Pixels for a stage visualizer size. The visualizer draws raw pixels inside a
         * box the geometry has already scaled, and its bars and dots were tuned in
         * Echo Show 5 dp; multiplying by the panel's own density as well blew them up
         * a second time (on the Y700, density 2.5 against the Echo's 1.21875, they came
         * out about twice too fat). Pin the factor to the Echo reference so the pixel
         * sizes, and so the proportions, are the Echo ones on any panel. This fork is
         * built for the Y700, where the pinned factor replaces the panel's 2.5.
         */
        fun stageDp(value: Float): Float = value * ECHO_SHOW_5_DENSITY
        val ECHO_SHOW_5 = ScreenGeometry(DESIGN_W, DESIGN_H)

        /** This device's screen, set once the app has read it; the Echo Show 5 until then. */
        @Volatile var current: ScreenGeometry = ECHO_SHOW_5

        /** The screen of [w]x[h] px in landscape (the app runs in landscape only). */
        fun landscape(w: Int, h: Int, density: Float): ScreenGeometry =
            ScreenGeometry(maxOf(w, h), minOf(w, h), density)
    }
}
