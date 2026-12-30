package io.github.muserooms.wake

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Debug builds only: the last few seconds of what the wake word detector was given, written out
 * as a WAV on request from adb, to check what the microphone delivers. Nothing is kept on disk
 * until asked for, and release builds never fill it.
 */
internal object MicTap {
    private const val RATE = 24_000
    private const val SECONDS = 8
    private val ring = ByteArray(RATE * 2 * SECONDS)
    private var pos = 0
    private var filled = false

    @Synchronized
    fun push(pcm: ByteArray) {
        var i = 0
        while (i < pcm.size) {
            val n = minOf(pcm.size - i, ring.size - pos)
            System.arraycopy(pcm, i, ring, pos, n)
            pos += n
            i += n
            if (pos == ring.size) { pos = 0; filled = true }
        }
    }

    @Synchronized
    fun writeWav(file: File): Int {
        val data = if (filled) ring.copyOfRange(pos, ring.size) + ring.copyOfRange(0, pos) else ring.copyOfRange(0, pos)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + data.size); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2)
            putShort(2); putShort(16); put("data".toByteArray()); putInt(data.size)
        }.array()
        file.writeBytes(header + data)
        return data.size
    }

    @Synchronized
    fun clear() { pos = 0; filled = false }
}
