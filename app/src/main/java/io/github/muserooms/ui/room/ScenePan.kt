package io.github.muserooms.ui.room

import kotlin.math.abs

/** How far the scene is moved sideways, where it rests, and how far it can go. All in screen px. */
internal class ScenePan(
    /** Whether no room is there yet; the empty room slides then. */
    private val emptyRoom: () -> Boolean,
) {
    private var width = 0
    private var height = 0
    /** Width over height of what fills the panel; scenes are 3:1 panoramas, so they pan. */
    private var contentAspect = 2f

    /** Sideways offset of the scene in px; positive shows more of its left side. */
    var now = 0f
    /** Where the scene rests: centred, or moved over to make room for a widget. */
    var rest = 0f

    fun resize(w: Int, h: Int) {
        width = w
        height = h
    }

    /** How far the scene goes to either side before its edge comes into view. */
    fun range(): Float {
        if (height == 0) return 0f
        // The empty room is a 3:1 panorama too, so it slides the same way as Muse's rooms.
        val aspect = if (emptyRoom()) EMPTY_ROOM_ASPECT else contentAspect
        return maxOf(0f, (height * aspect - width) / 2f)
    }

    /** Muse can always be moved over to its place; a scene too narrow for that shows its edge colour beyond. */
    private fun limit(): Float = maxOf(range(), abs(rest))

    /** [px], or the furthest the scene can go that way. */
    fun within(px: Float): Float = limit().let { px.coerceIn(-it, it) }

    /** A picture of this shape is the scene now. */
    fun showPicture(aspect: Float) { contentAspect = aspect }

    /**
     * A video of [videoAspect] covers a view of [viewAspect]. True when the scene is moved so far
     * that it leaves a strip of the panel bare.
     */
    fun showVideo(videoAspect: Float, viewAspect: Float): Boolean {
        if (videoAspect > viewAspect) {
            contentAspect = videoAspect
            now = within(now)
            return abs(now) > range() + 1f
        }
        contentAspect = viewAspect
        return abs(now) > 1f
    }

    /** Where Muse is on the panel, left and right edge: the middle of the scene, [half] to each side. */
    fun museSpan(half: Float): Pair<Float, Float> {
        val mid = width / 2f + now
        return (mid - half) to (mid + half)
    }

    /**
     * The place a drag from [from] ends at. Like pages: one swipe moves one place over, in the
     * direction of the drag, once it goes a little way or is flicked ([speed], px a second);
     * otherwise it springs back.
     */
    fun snap(stops: List<Float>, from: Float, speed: Float): Float {
        val sorted = stops.sorted()
        val start = sorted.indices.minByOrNull { abs(sorted[it] - from) } ?: 0
        val dx = now - from
        val step = when {
            dx > width * SWIPE_PART || speed > FLICK_SPEED -> 1
            dx < -width * SWIPE_PART || speed < -FLICK_SPEED -> -1
            else -> 0
        }
        return sorted[(start + step).coerceIn(0, sorted.lastIndex)]
    }

    /** Where a flick carries the scene when it may stop anywhere. */
    fun glide(speed: Float): Float = within(now + speed * GLIDE_S)

    private companion object {
        const val EMPTY_ROOM_ASPECT = 3f
        /** The part of the panel's width a drag has to go to move on to the next place. */
        const val SWIPE_PART = 0.06f
        /** A flick: this many px a second. */
        const val FLICK_SPEED = 700f
        /** A flick goes on for as far as its speed would take it in this time. */
        const val GLIDE_S = 0.25f
    }
}
