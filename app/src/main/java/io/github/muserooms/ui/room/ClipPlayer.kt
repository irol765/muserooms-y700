package io.github.muserooms.ui.room

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.Surface
import android.view.TextureView
import java.io.File

/** Plays one silent clip at a time: one video decoder is used at a time. All on the main thread. */
internal class ClipPlayer(private val events: Events) : WatchedClip {
    /** What the clip that plays now tells; a clip already stopped tells nothing. */
    interface Events {
        fun onSize(view: TextureView, videoW: Int, videoH: Int)
        /** Its first frame is on screen. */
        fun onShown()
        /** A one-shot clip has played to its end; its last frame still shows. */
        fun onFinished()
        fun onFailed(file: File, what: Int, extra: Int)
        /** The clip could not even be opened; it is stopped. */
        fun onUnplayable()
    }

    private var player: MediaPlayer? = null
    private var loops = false
    private val carry = LoopCarry()

    var file: File? = null
        private set
    /** The view the clip plays in, or null while there is none. */
    var view: TextureView? = null
        private set

    override val present: Boolean get() = player != null
    override var started = false
        private set
    override var preparingSince = 0L
        private set

    override fun positionMs(): Int = player?.let { position(it, ClipWatch.NOT_PLAYING) } ?: ClipWatch.NOT_PLAYING

    private fun position(p: MediaPlayer, otherwise: Int): Int =
        runCatching { if (p.isPlaying) p.currentPosition else otherwise }.getOrDefault(otherwise)

    fun start(file: File, view: TextureView, texture: SurfaceTexture, loop: Boolean) {
        val mp = MediaPlayer()
        player = mp
        started = false
        preparingSince = SystemClock.uptimeMillis()
        this.file = file
        this.view = view
        loops = loop
        val from = carry.take(loop, SystemClock.uptimeMillis())
        try {
            // Said to be a film, so that it does not pass for the phone's music (MusicSound).
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
            mp.setDataSource(file.absolutePath)
            val surface = Surface(texture)
            try { mp.setSurface(surface) } finally { surface.release() }
            mp.setVolume(0f, 0f)
            mp.isLooping = loop
            mp.setOnVideoSizeChangedListener { p, w, h -> if (p === player) events.onSize(view, w, h) }
            mp.setOnInfoListener { p, what, _ ->
                if (p === player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) events.onShown()
                false
            }
            mp.setOnPreparedListener {
                if (it !== player) return@setOnPreparedListener
                LoopCarry.into(from, it.duration)?.let { ms -> it.seekTo(ms, MediaPlayer.SEEK_CLOSEST) }
                it.start()
                started = true
            }
            mp.setOnCompletionListener { p -> if (p === player && !loop) events.onFinished() }
            mp.setOnErrorListener { p, what, extra ->
                if (p === player) events.onFailed(file, what, extra)
                true
            }
            mp.prepareAsync()
        } catch (_: Exception) {
            stop()
            events.onUnplayable()
        }
    }

    fun stop() {
        val p = player
        if (p != null && loops) carry.loopStopped(position(p, -1), SystemClock.uptimeMillis())
        else if (p != null) carry.forget()
        player = null
        file = null
        view = null
        p?.release()
    }

    /** Stops, and the next clip starts from the top: carrying a frozen position over would stop at the same frame. */
    fun stopForNewStart() {
        stop()
        carry.forget()
    }

    /** Tells the size of the clip that plays again, e.g. after its view changed. */
    fun repeatSize() {
        val p = player ?: return
        val v = view ?: return
        events.onSize(v, p.videoWidth, p.videoHeight)
    }
}
