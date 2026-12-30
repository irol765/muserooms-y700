package io.github.muserooms.ui.room

/**
 * Where the last loop was when it stopped. Loop to loop (idle, listening, speaking): the clips
 * share Muse's main pose and timing, so the new one picks up where the old one was instead of
 * starting over from frame one. Times are uptime in ms.
 */
internal class LoopCarry {
    private var posMs = NONE
    private var at = 0L

    /** A loop stopped at [pos], or at an unknown place (-1). */
    fun loopStopped(pos: Int, now: Long) {
        posMs = pos
        at = now
    }

    /** The next clip starts from the top. */
    fun forget() { posMs = NONE }

    /** Where the clip that starts now goes on from, or null for its first frame. Counts once. */
    fun take(loops: Boolean, now: Long): Int? {
        val pos = posMs.takeIf { loops && it > 0 && now - at < FRESH_MS }
        forget()
        return pos
    }

    companion object {
        private const val NONE = -1
        private const val FRESH_MS = 1_000L

        /** The same moment in a clip [durationMs] long, or null to start it from the top. */
        fun into(carried: Int?, durationMs: Int): Long? =
            if (carried != null && durationMs > 0) (carried % durationMs).toLong() else null
    }
}

/**
 * How long a clip that failed waits before it is tried again. A media server restart must not
 * leave the kiosk blank: try again, waiting longer each time.
 */
internal class RetryWait {
    private var waitMs = FIRST_MS / 2
    private var until = 0L

    /** The wait in ms after a failure at [now]. */
    fun failed(now: Long): Long {
        waitMs = (waitMs * 2).coerceIn(FIRST_MS, LONGEST_MS)
        until = now + waitMs
        return waitMs
    }

    /** A clip shows: the next failure waits the shortest time again. */
    fun worked() { waitMs = FIRST_MS / 2 }

    fun isOver(now: Long): Boolean = now >= until

    private companion object {
        const val FIRST_MS = 2_000L
        const val LONGEST_MS = 60_000L
    }
}
