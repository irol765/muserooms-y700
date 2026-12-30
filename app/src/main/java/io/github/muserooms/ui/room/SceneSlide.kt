package io.github.muserooms.ui.room

import android.animation.ValueAnimator
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator

/** Slides the scene sideways: with a finger ([PanTouch] decides), and by itself to where it rests. */
internal class SceneSlide(
    private val room: View,
    private val pan: ScenePan,
    /** The scene has moved: draw it at its new place. */
    private val onMoved: () -> Unit,
) {
    /** The offsets a drag may come to rest at, or null to look around freely. */
    var snapStops: (() -> List<Float>?)? = null
    /** Called with the offset a drag snapped to. */
    var onSnap: ((Float) -> Unit)? = null
    /** Called when a sideways drag starts (true) and ends (false). */
    var onDrag: ((Boolean) -> Unit)? = null
    /** A tap at x on the panel; without it a tap is a plain click. */
    var onTap: ((Float) -> Unit)? = null

    private val touch = PanTouch(pan, ViewConfiguration.get(room.context).scaledTouchSlop) { snapStops?.invoke() }
    private var velocity: VelocityTracker? = null
    private var anim: ValueAnimator? = null
    private val backToRest = Runnable { slideTo(pan.rest, 1400L) }

    fun onTouch(ev: MotionEvent) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touch.down(ev.x)
                anim?.cancel()
                room.removeCallbacks(backToRest)
                velocity?.recycle()
                velocity = VelocityTracker.obtain().also { it.addMovement(ev) }
            }
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(ev)
                if (touch.begins(ev.x)) onDrag?.invoke(true)
                touch.follow(ev.x)?.let { moveTo(it) }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val v = velocity?.let { it.addMovement(ev); it.computeCurrentVelocity(1000); it.xVelocity } ?: 0f
                velocity?.recycle()
                velocity = null
                end(ev.x, touch.end(v, lifted = ev.actionMasked == MotionEvent.ACTION_UP))
            }
        }
    }

    private fun end(x: Float, end: TouchEnd) {
        when (end) {
            is TouchEnd.Snap -> {
                slideTo(end.to, 600L)
                onSnap?.invoke(end.to)
                onDrag?.invoke(false)
            }
            is TouchEnd.Glide -> {
                // A flick carries on a little and eases to a stop.
                slideTo(end.to, 700L)
                room.postDelayed(backToRest, LOOK_AROUND_MS)
                onDrag?.invoke(false)
            }
            TouchEnd.Tap -> onTap?.invoke(x) ?: room.performClick()
            TouchEnd.Nothing -> {}
        }
    }

    /** The scene rests at [px] from now on, and slides there. */
    fun restAt(px: Float) {
        if (pan.rest == px) return
        pan.rest = px
        room.removeCallbacks(backToRest)
        slideTo(px, 1100L)
    }

    private fun slideTo(to: Float, ms: Long) {
        anim?.cancel()
        if (pan.now == to) return
        anim = ValueAnimator.ofFloat(pan.now, to).apply {
            duration = ms
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { moveTo(it.animatedValue as Float) }
            start()
        }
    }

    private fun moveTo(px: Float) {
        pan.now = px
        onMoved()
    }

    private companion object {
        /** How long the scene stays where a free look around left it. */
        const val LOOK_AROUND_MS = 25_000L
    }
}
