package io.github.muserooms.service

import android.os.SystemClock
import io.github.muserooms.voice.VoiceSamples
import io.github.muserooms.voice.WakeOpening
import java.io.ByteArrayOutputStream

/**
 * The push-to-talk recording in flight. The capture loop already hands every idle frame to a
 * listener (the voice enrollment's `hear`); this is a second one, armed only while the owner
 * talks, so a voice note is built from the same frames without a second recorder on the mic.
 * Frames are the loop's own: 24 kHz, 16-bit, mono — exactly what [VoiceSamples.wav] wraps.
 */
internal object PttCapture {
    /** At 24 kHz PCM16 mono, shorter than this is a stray tap, not a message. */
    private const val MIN_BYTES = 24_000 * 2 * 300 / 1000

    private val lock = Any()
    private var pcm: ByteArrayOutputStream? = null
    private val watch = PttStopwatch { SystemClock.elapsedRealtime() }

    /** Runs when a recording stops by itself (the cap, or speech ending after the wake word). */
    @Volatile
    var onAutoStop: ((ByteArray?) -> Unit)? = null

    val active: Boolean get() = synchronized(lock) { pcm != null }

    fun start(autoStop: Boolean) {
        synchronized(lock) {
            pcm = ByteArrayOutputStream()
            watch.start(autoStop)
        }
    }

    fun hear(frame: ByteArray) {
        var wav: ByteArray? = null
        var stopped = false
        synchronized(lock) {
            val buf = pcm ?: return
            buf.write(frame)
            if (watch.hear(WakeOpening.level(frame))) {
                wav = takeLocked()
                stopped = true
            }
        }
        if (stopped) onAutoStop?.invoke(wav)
    }

    /** Stops now and returns the note as WAV bytes, or null when nothing usable was said. */
    fun stop(): ByteArray? = synchronized(lock) { takeLocked() }

    /** Drops the recording without sending it. */
    fun cancel() {
        synchronized(lock) { pcm = null }
    }

    private fun takeLocked(): ByteArray? {
        val buf = pcm ?: return null
        pcm = null
        val bytes = buf.toByteArray()
        if (bytes.size < MIN_BYTES) return null
        return VoiceSamples.wav(bytes, VoiceSamples.RATE)
    }
}
