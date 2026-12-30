package io.github.muserooms.service

/**
 * How long Muse's call waits for the owner's answer once the microphone listens: [waitMs], and up to [EXTRA_MS]
 * more while an answer is on its way, so a "yes" said at the end is not cut off before its words arrive.
 */
internal class AnswerWait(private val waitMs: Long) {
    private var until = 0L
    private var heardAt = 0L
    private var room = Int.MAX_VALUE

    /** Whether the time is over at [now]. [rms] is the microphone's loudness, [working] whether Muse has taken words and works on them. */
    fun over(now: Long, listening: Boolean, rms: Int, working: Boolean): Boolean {
        if (until == 0L) {
            if (!listening) return false
            until = now + waitMs
        }
        if (rms > 0) room = minOf(room, rms)
        if (rms >= maxOf(VOICE_RMS.toLong(), room * 3L)) heardAt = now
        val coming = working || heardAt != 0L && now - heardAt < WORDS_MS
        return now > until + if (coming) EXTRA_MS else 0L
    }

    internal companion object {
        /** The least that counts as a voice, besides three times the quietest of the room. The room's own talk counts too: it costs [EXTRA_MS] at most. */
        const val VOICE_RMS = 200
        /** From the end of the speech to its words. */
        const val WORDS_MS = 2_500L
        const val EXTRA_MS = 6_000L
    }
}
