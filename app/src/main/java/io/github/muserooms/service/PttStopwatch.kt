package io.github.muserooms.service

/**
 * When a push-to-talk recording stops on its own. Pure logic over an injected clock, so the
 * rules can be tested without a microphone: a recording never runs past [MAX_MS] (the chat's
 * attachment limit leaves no room for more), and one started by the wake word (auto) also
 * stops once the owner has spoken and then been quiet for [SILENCE_STOP_MS]. A recording the
 * owner holds the button for stops only at the cap; letting go is what ends it.
 */
internal class PttStopwatch(private val now: () -> Long) {
    private var startMs = 0L
    private var lastSpeechMs = 0L
    private var speechSeen = false
    private var auto = false

    fun start(autoStop: Boolean) {
        startMs = now()
        lastSpeechMs = startMs
        speechSeen = false
        auto = autoStop
    }

    /** Feed one frame's RMS level; true when the recording must stop now. */
    fun hear(rms: Double): Boolean {
        val t = now()
        if (rms >= SPEECH_RMS) {
            speechSeen = true
            lastSpeechMs = t
        }
        if (t - startMs >= MAX_MS) return true
        return auto && speechSeen && t - lastSpeechMs >= SILENCE_STOP_MS
    }

    companion object {
        /** sendVoice refuses attachments over 2 MiB; 24 kHz PCM16 mono is 48 000 bytes a second. */
        const val MAX_MS = 40_000L
        const val SILENCE_STOP_MS = 1_600L

        /** RMS of 16-bit samples above which a frame counts as speech. A quiet room sits far below. */
        const val SPEECH_RMS = 250.0
    }
}
