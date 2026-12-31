package io.github.muserooms.phone

import android.content.Context
import android.media.AudioManager

/**
 * How loud the caller is: the voice call stream's own level, which nothing sets for the owner.
 * Android's Bluetooth may leave that stream at whatever the phone last had; the volume keys
 * during a call move it, and nothing moves it on its own.
 */
internal class CallLoudness(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)

    /** From 0 to 1. */
    val level: Float
        get() {
            val a = audio ?: return 0f
            val max = a.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
            return if (max > 0) a.getStreamVolume(AudioManager.STREAM_VOICE_CALL).toFloat() / max else 0f
        }

    /** The call began: its volume stays as it is. */
    fun begin() = Unit

    /** A volume key. */
    fun step(up: Boolean) {
        audio?.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL,
            if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
    }

    /** The call is over, answered or not: its volume stays as it is. */
    fun end() = Unit
}
