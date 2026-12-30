package io.github.muserooms.service

/**
 * What a silent microphone means. On an Echo Show, pure zeros for a while are a switched-off mic, unless another app
 * is recording: Android then hands us zeros too, and the mic is only [taken]. A phone or a tablet has no such switch:
 * it may give zeros in a quiet room, or because Android keeps the sound from the app, so there the mic is always on.
 */
internal class MicSilence(
    /** Whether Android gives our microphone to another app now. Asked only while the mic is silent. */
    private val takenByAnother: () -> Boolean,
    /** This device has a switch that cuts the microphone. */
    private val hasSwitch: Boolean = true,
) {
    private var zeros = 0

    /** The mic has given only zeros for [MUTE_SAMPLES], with nobody else using it. */
    val muted: Boolean get() = hasSwitch && zeros >= MUTE_SAMPLES

    /** Another app has the microphone. */
    var taken = false
        private set

    fun hear(pcm: ByteArray) {
        val silent = pcm.all { it == 0.toByte() }
        // A mic that was off before the other app came stays off.
        taken = silent && !muted && takenByAnother()
        zeros = if (silent && !taken) (zeros + pcm.size / 2).coerceAtMost(MUTE_SAMPLES) else 0
    }

    companion object {
        /** 0.6 s. */
        const val MUTE_SAMPLES = io.github.muserooms.muse.protocol.VoiceCall.SAMPLE_RATE * 600 / 1000
    }
}
