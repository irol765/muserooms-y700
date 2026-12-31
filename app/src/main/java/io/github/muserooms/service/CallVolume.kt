package io.github.muserooms.service

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * The music's own level, for everyone who sets or shows it, and the fade that stops the music gently.
 *
 * Nothing here moves a stream for a conversation any more: Muse's voice plays on its own stream at
 * the level the owner set, the music keeps its level while Muse talks, and no voice is turned up.
 * What is left is the level the phone's music is at (another while it is muted for a phone call,
 * [mutedForPhone]), setting it when the owner or Muse asks ([setMusicIndex]), and fading it out
 * when the music stops ([fadeOut]).
 */
object CallVolume {
    private const val MUSIC = AudioManager.STREAM_MUSIC
    /** A volume change the app made itself in this window is not shown on screen. */
    private const val SELF_CHANGE_MS = 600L
    /** Where the level the music fades from is kept, so a restart mid-fade still brings it back. */
    private const val PREFS = "call_volume"
    private const val KEY_FADED_FROM = "faded_from"

    @Volatile private var selfChangeAt = 0L

    /** Whether a volume change just now was the app's own (a step of the music's fade). */
    fun selfChange(now: Long = SystemClock.elapsedRealtime()): Boolean = now - selfChangeAt < SELF_CHANGE_MS

    /** The app started: music a fade left turned down (the app stopped mid-fade) comes back. */
    fun recover(ctx: Context) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // Levels a conversation once turned down, from before the app stopped moving them: the keys
        // go, the level stays as it is.
        prefs.edit().remove("saved").remove("ducked_to").remove("voice_above_music").apply()
        val faded = prefs.getInt(KEY_FADED_FROM, -1)
        if (faded > 0) {
            prefs.edit().remove(KEY_FADED_FROM).apply()
            ctx.getSystemService(AudioManager::class.java)?.setStreamVolume(MUSIC, faded, 0)
        }
    }

    /** The music stream's highest level. */
    fun top(audio: AudioManager): Int = audio.getStreamMaxVolume(MUSIC)

    /** The music is muted because the owner is on the phone ([PhoneQuiet]); its level then reads as 0. */
    @Volatile internal var mutedForPhone = false

    private val main by lazy { Handler(Looper.getMainLooper()) }
    @Volatile private var fade: MusicFade? = null

    /** The music stream's level, or the one it comes back to while it fades out. */
    private fun level(audio: AudioManager): Int = fade?.level ?: audio.getStreamVolume(MUSIC)

    private fun setLevel(audio: AudioManager, index: Int) {
        val f = fade
        if (f?.level != null) f.level = index else audio.setStreamVolume(MUSIC, index, 0)
    }

    /** Fades the music out, then runs [stop], which stops the player; [playing] tells when it did. */
    fun fadeOut(ctx: Context, playing: () -> Boolean, stop: () -> Unit) {
        val audio = ctx.getSystemService(AudioManager::class.java) ?: return stop()
        main.post {
            val f = fade ?: MusicFade({ audio.getStreamVolume(MUSIC) }, { index ->
                selfChangeAt = SystemClock.elapsedRealtime()
                audio.setStreamVolume(MUSIC, index, 0)
                // A restart in the middle must not leave the music silent.
                val edit = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                fade?.level?.let { edit.putInt(KEY_FADED_FROM, it) } ?: edit.remove(KEY_FADED_FROM)
                edit.apply()
            }, { ms, step -> main.postDelayed(step, ms) }).also { fade = it }
            f.out(playing, stop)
        }
    }

    /** The music plays again: no fade may stop it or keep it down. */
    fun cancelFade() { main.post { fade?.cancel() } }

    /** Ends a fade at once, with the player stopped and the level back. On the main thread. */
    fun finishFade() { fade?.finish() }

    /** The music's own level: its level, or the one from before the mute while it is muted for the phone. */
    fun musicIndex(audio: AudioManager): Int =
        (if (mutedForPhone) lastAudible(audio) else null) ?: level(audio)

    /** Android keeps the level from before the mute, but not in the public SDK. */
    private fun lastAudible(audio: AudioManager): Int? = runCatching {
        audio.javaClass.getMethod("getLastAudibleStreamVolume", Int::class.javaPrimitiveType).invoke(audio, MUSIC) as Int
    }.getOrNull()

    /** Sets the music's own level; while it fades out, the level it comes back to. */
    fun setMusicIndex(ctx: Context, index: Int) {
        val audio = ctx.getSystemService(AudioManager::class.java) ?: return
        setLevel(audio, index.coerceIn(0, top(audio)))
    }
}
