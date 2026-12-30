package io.github.muserooms.ui.input

/** The owner's drag of the scene: the widget stays away meanwhile, and until the scene has settled. Times are uptime. */
internal class HomeDrag {
    var on = false
        private set
    private var settleUntil = 0L
    /** A swipe has just picked where the scene rests (RoomView.onSnap comes before the drag ends). */
    private var snapped = false

    fun snapped() { snapped = true }

    fun begin() { on = true }

    fun end() { on = false }

    /** After [end]: true when a swipe came to a stop, and its widget shows now, not after the scene has settled. */
    fun settle(now: Long): Boolean {
        val due = snapped
        snapped = false
        settleUntil = if (due) 0L else now + SETTLE_MS
        return due
    }

    fun holds(now: Long): Boolean = on || now < settleUntil

    private companion object {
        const val SETTLE_MS = 480L
    }
}
