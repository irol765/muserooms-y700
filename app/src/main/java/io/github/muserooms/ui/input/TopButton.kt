package io.github.muserooms.ui.input

import android.util.Log
import android.view.KeyEvent

/** The top button: a press shorter than this rests; longer is the hardware's mute. */
internal const val REST_PRESS_MS = 800L

/**
 * The top (mic) button, remapped from POWER to F12 by the device's gating.kl. Holding it mutes the
 * mic in hardware; a short press rests or wakes the screen, mic on or not. While muted the device also
 * turns its red light off and keeps the mic cut: muted and asleep.
 */
internal class TopButton {
    private var downAt = 0L
    private var mutedAtPress = false

    /** One key event at [eventTime]; true when a short press ends with it. [muted] is asked when a press begins. */
    fun shortPress(action: Int, repeatCount: Int, eventTime: Long, muted: () -> Boolean): Boolean {
        if (action == KeyEvent.ACTION_DOWN && repeatCount == 0) {
            downAt = eventTime
            mutedAtPress = muted()
        } else if (action == KeyEvent.ACTION_UP && downAt != 0L) {
            val held = eventTime - downAt
            Log.i("MuseRoomsRest", "top button held $held ms (muted at press: $mutedAtPress)")
            downAt = 0L
            return held < REST_PRESS_MS
        }
        return false
    }
}
