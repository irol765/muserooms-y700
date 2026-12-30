package io.github.muserooms.ui.standby

import android.graphics.Bitmap
import io.github.muserooms.service.BluetoothMusic
import io.github.muserooms.service.BluetoothMusicState
import io.github.muserooms.service.Widget
import io.github.muserooms.service.WidgetControls
import java.time.LocalTime

/** The phone's music, as the cards see and control it. */
internal interface MusicSource {
    val state: BluetoothMusicState
    val art: Bitmap?
    /** Muse or a voice command paused it. */
    val voicePaused: Boolean
    /** It was told to stop here, while its sound still fades. */
    val stopping: Boolean
    /** How long the player that was asked for last stays, or null for its usual time. */
    val askedMs: Long?
    fun previous()
    fun togglePlay()
    fun next()
    /** Plays the track at [index] of the queue, counted from 1. */
    fun playItem(index: Int)
}

internal object PhoneMusic : MusicSource {
    override val state get() = BluetoothMusic.state.value
    override val art get() = BluetoothMusic.art.value
    override val voicePaused get() = BluetoothMusic.voicePaused.value
    override val stopping get() = BluetoothMusic.stopping.value
    override val askedMs get() = BluetoothMusic.askedMs
    override fun previous() = BluetoothMusic.previous()
    override fun togglePlay() = BluetoothMusic.togglePlay()
    override fun next() = BluetoothMusic.next()
    override fun playItem(index: Int) {
        BluetoothMusic.execute("media.play_item", org.json.JSONObject().put("index", index))
    }
}

/** The widgets Muse made. */
internal interface WidgetSource {
    val all: List<Widget>
    /** The one Muse asked for with widget.show, or null. */
    val askedName: String?
    fun hideAsked()
    fun current(nowMs: Long, now: LocalTime): Widget?
    fun forSide(right: Boolean, nowMs: Long, now: LocalTime): Widget?
    fun stack(right: Boolean): List<Widget>
}

internal object MuseWidgets : WidgetSource {
    override val all get() = WidgetControls.widgets.value
    override val askedName get() = WidgetControls.shown.value?.name
    override fun hideAsked() = WidgetControls.hideShown()
    override fun current(nowMs: Long, now: LocalTime) = WidgetControls.current(nowMs, now)
    override fun forSide(right: Boolean, nowMs: Long, now: LocalTime) = WidgetControls.forSide(right, nowMs, now)
    override fun stack(right: Boolean) = WidgetControls.stack(right)
}
