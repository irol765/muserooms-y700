package io.github.muserooms.ui.room

import kotlin.math.abs

/** What the end of a touch on the scene means. */
internal sealed interface TouchEnd {
    /** The drag comes to rest at this place. */
    data class Snap(val to: Float) : TouchEnd
    /** The drag carries on a little to here, and goes back to rest later. */
    data class Glide(val to: Float) : TouchEnd
    data object Tap : TouchEnd
    data object Nothing : TouchEnd
}

/** A touch on the scene: a tap, or a sideways drag that looks around a scene wider than the panel. */
internal class PanTouch(
    private val pan: ScenePan,
    /** How far a finger moves before it is a drag. */
    private val slop: Int,
    /** The offsets a drag may come to rest at, or null to look around freely. */
    private val stops: () -> List<Float>?,
) {
    private var downX = 0f
    private var downPan = 0f
    private var dragging = false

    fun down(x: Float) {
        downX = x
        downPan = pan.now
        dragging = false
    }

    /** True when the finger's move to [x] has just made this touch a drag. */
    fun begins(x: Float): Boolean {
        if (dragging || abs(x - downX) <= slop) return false
        dragging = pan.range() > 0f || stops() != null
        return dragging
    }

    /** Where the scene goes with the finger at [x], or null while this is no drag. */
    fun follow(x: Float): Float? = if (dragging) pan.within(downPan + (x - downX)) else null

    /** The finger is gone, moving at [speed] px a second; [lifted] is false when the touch was taken away. */
    fun end(speed: Float, lifted: Boolean): TouchEnd {
        if (!dragging) return if (lifted) TouchEnd.Tap else TouchEnd.Nothing
        dragging = false
        val places = stops() ?: return TouchEnd.Glide(pan.glide(speed))
        return TouchEnd.Snap(pan.snap(places, downPan, speed))
    }
}
