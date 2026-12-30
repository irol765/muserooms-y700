package io.github.muserooms.talk

import android.os.SystemClock
import io.github.muserooms.muse.protocol.VoicePcmSink

/**
 * How loud Muse's voice is right now. PCM is queued ahead of the speaker, so each
 * chunk's level is stamped with when it will actually sound.
 */
object VoiceLevel {
    private const val SIZE = 128
    private const val BYTES_PER_MS = 48 // 24 kHz mono PCM16
    private val due = LongArray(SIZE)
    private val level = FloatArray(SIZE)
    private var head = 0

    @Synchronized
    fun push(dueAt: Long, value: Float) {
        due[head] = dueAt
        level[head] = value
        head = (head + 1) % SIZE
    }

    @Synchronized
    fun clear() { due.fill(0L) }

    /** 0..1: the newest chunk already sounding, or 0 once the speaker has gone quiet. */
    @Synchronized
    fun current(now: Long = SystemClock.elapsedRealtime()): Float {
        var bestAt = 0L
        var best = 0f
        for (i in 0 until SIZE) {
            val at = due[i]
            if (at in (bestAt + 1)..now) { bestAt = at; best = level[i] }
        }
        return if (now - bestAt < 160L) best else 0f
    }

    /** Passes PCM through to [sink], noting each chunk's loudness on the way. */
    class Tap(private val sink: VoicePcmSink) : VoicePcmSink by sink {
        override fun write(pcm: ByteArray): Int {
            val ahead = runCatching { sink.queuedBytes }.getOrDefault(0)
            val queued = sink.write(pcm)
            var sum = 0.0
            var n = 0
            var i = 0
            while (i + 1 < pcm.size) {
                val s = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xFF)).toShort().toDouble()
                sum += s * s
                n++
                i += 2
            }
            val rms = if (n == 0) 0.0 else kotlin.math.sqrt(sum / n)
            push(SystemClock.elapsedRealtime() + ahead / BYTES_PER_MS, (rms / 4000.0).coerceIn(0.0, 1.0).toFloat())
            return queued
        }

        override fun flush(): Int {
            clear()
            return sink.flush()
        }
    }
}
