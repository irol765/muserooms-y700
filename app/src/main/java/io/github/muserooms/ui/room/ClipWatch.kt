package io.github.muserooms.ui.room

/** The player as [ClipWatch] sees it. */
internal interface WatchedClip {
    /** A clip is playing or preparing. */
    val present: Boolean
    /** Set once the player has started; a clip still preparing is not "stuck". */
    val started: Boolean
    val preparingSince: Long
    /** Where the clip is in ms, or [ClipWatch.NOT_PLAYING]. */
    fun positionMs(): Int
}

/**
 * Sometimes the decoder stops handing out frames without an error and Muse stands still.
 * Every few seconds ([EVERY_MS]), this checks that playback moves on; if it has not for two
 * checks, the clip starts again. Times are uptime in ms.
 */
internal class ClipWatch(private val clip: WatchedClip) {
    sealed interface Finding {
        data object Fine : Finding
        /** No player: one is needed if a clip is due. */
        data object NoPlayer : Finding
        data object NeverStarted : Finding
        data class Stopped(val atMs: Int) : Finding
    }

    private var lastPos = -1
    private var stuckTicks = 0
    private var heldSince = 0L

    /** The room is out of sight: nothing is expected to move. */
    fun rest() {
        lastPos = -1
        stuckTicks = 0
    }

    /** True when the held frame ([held]: it is up) has stayed so long that the clip under it should show. */
    fun heldTooLong(held: Boolean, now: Long): Boolean {
        if (!held) heldSince = 0L
        else if (heldSince == 0L) heldSince = now
        else return now - heldSince > HELD_MS && clip.present
        return false
    }

    fun look(now: Long): Finding {
        if (!clip.present) {
            rest()
            return Finding.NoPlayer
        }
        if (!clip.started) {
            // Give a slow prepare (a big clip on this SoC) plenty of time before calling it stuck.
            return if (now - clip.preparingSince < PREPARE_MS) Finding.Fine else Finding.NeverStarted
        }
        val pos = clip.positionMs()
        if (pos == NOT_PLAYING || pos == lastPos) stuckTicks++ else stuckTicks = 0
        lastPos = pos
        if (stuckTicks < 2) return Finding.Fine
        rest()
        return Finding.Stopped(pos)
    }

    companion object {
        /** How often the watchdog checks that the clip is still moving. */
        const val EVERY_MS = 3_000L
        const val NOT_PLAYING = -2
        private const val HELD_MS = 6_000L
        private const val PREPARE_MS = 20_000L
    }
}
