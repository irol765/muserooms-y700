package io.github.muserooms.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager

/**
 * What Muse's voice and the chimes play as. On an Echo Show they have the voice call volume to
 * themselves, apart from the music's. On a phone that sound would come from the earpiece, so
 * there Muse plays beside the music, from the speaker.
 */
internal object VoiceOutput {
    @Volatile var usage = AudioAttributes.USAGE_VOICE_COMMUNICATION
        private set

    /** Muse's volume is apart from the music's. */
    val apart: Boolean get() = usage == AudioAttributes.USAGE_VOICE_COMMUNICATION

    fun choose(context: Context) {
        val outputs = context.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
        usage = usageFor(outputs.map { it.type })
    }

    fun usageFor(outputs: List<Int>): Int =
        if (AudioDeviceInfo.TYPE_BUILTIN_EARPIECE in outputs) AudioAttributes.USAGE_ASSISTANT
        else AudioAttributes.USAGE_VOICE_COMMUNICATION
}
