package io.github.muserooms.phone

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A word with Muse in the middle of a phone call. The call is held from "Hey Muse" to the end of that
 * conversation, so Muse hears the room and not the caller, and the caller hears neither.
 */
internal class CallAside(
    private val scope: CoroutineScope,
    /** Holds the phone call, or lets it go on. */
    private val hold: (Boolean) -> Unit,
    /** Starts the conversation; false when that is not possible now. */
    private val startTalk: () -> Boolean,
    private val talking: () -> Boolean,
) {
    @Volatile var on = false
        private set

    @Synchronized
    fun begin() {
        if (on) return
        set(true)
        if (!startTalk()) { set(false); return }
        scope.launch {
            while (talking()) delay(LOOK_MS)
            // The end chime is not for the caller.
            delay(CHIME_MS)
            set(false)
        }
    }

    private fun set(now: Boolean) {
        on = now
        hold(now)
    }

    private companion object {
        const val LOOK_MS = 100L
        const val CHIME_MS = 500L
    }
}
