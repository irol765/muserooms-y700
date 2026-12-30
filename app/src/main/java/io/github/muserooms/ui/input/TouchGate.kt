package io.github.muserooms.ui.input

import android.view.MotionEvent
import io.github.muserooms.ui.rest.RestKeeper

/** Keeps the touch that wakes the screen, from the finger's coming down to its going up, from doing anything else. */
internal class TouchGate(private val rest: RestKeeper) {
    private var swallowing = false

    /** [action] of a touch: true when it goes no further. */
    fun takes(action: Int): Boolean {
        if (action == MotionEvent.ACTION_DOWN && rest.touched()) {
            swallowing = true
            return true
        }
        if (!swallowing) return false
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) swallowing = false
        return true
    }
}
