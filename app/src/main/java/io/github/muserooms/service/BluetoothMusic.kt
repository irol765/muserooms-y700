package io.github.muserooms.service

import io.github.muserooms.muse.protocol.CommandFailure
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Music the owner's phone plays through the Echo Show over Bluetooth. The Echo Show is an A2DP sink
 * and AVRCP controller; the Bluetooth app publishes the phone's player as a media browser service.
 * MuseRooms binds to that service, so it needs no notification access to read or control the music.
 *
 * All Android objects are used on the main thread, except transport calls, which are binder calls.
 */
// It holds only the application context, which lives as long as the process.
@SuppressLint("StaticFieldLeak")
internal object BluetoothMusic {
    private const val TAG = "MuseRoomsBtMusic"
    /** A phone's "previous" goes to the start of the track after about this far into it. */
    private const val PHONE_RESTART_MS = 3_000L
    private const val RESTART_WAIT_MS = 1_500L
    private const val TRACK_WAIT_MS = 2_000L
    private val SERVICE = ComponentName(
        "com.android.bluetooth", "com.android.bluetooth.avrcpcontroller.BluetoothMediaBrowserService",
    )
    /** BluetoothProfile.A2DP_SINK, hidden in the public SDK. */
    private const val A2DP_SINK = 11
    /** BluetoothA2dpSink and BluetoothAvrcpController connection changes; both classes are hidden. */
    private const val ACTION_SINK_STATE = "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED"
    private const val ACTION_AVRCP_STATE = "android.bluetooth.avrcp-controller.profile.action.CONNECTION_STATE_CHANGED"
    /** The iPhone's sound stops up to seven seconds after it is told to, and MusicStream takes its time. */
    private const val EXPECT_MS = 12_000L
    /** The phone may only be late with its word. */
    private const val RENEW_AFTER_MS = 3_000L
    /** A track's end and the phone's word on the next one are this far apart at most. */
    private const val PAST_END_MS = 5_000L
    private const val RETRY_MIN_MS = 2_000L
    private const val RETRY_MAX_MS = 60_000L
    /** Cover art is decoded down to about this size: the card shows it at well under 200 px. */
    private const val ART_PX = 400

    private val _state = MutableStateFlow(BluetoothMusicState())
    val state: StateFlow<BluetoothMusicState> = _state
    private val _art = MutableStateFlow<Bitmap?>(null)
    /** The current track's cover art, when the phone sends one. */
    val art: StateFlow<Bitmap?> = _art

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var context: Context? = null
    private var browser: MediaBrowser? = null
    @Volatile private var controller: MediaController? = null
    private val clock = PlayClock()
    private val stream = MusicStream()
    @Volatile private var sound: MusicSound? = null
    private var link: MusicLink? = null
    /** The phone says that it plays while no sound comes: its word is an old one. */
    private var stuck = false
    private var stuckAt = 0L
    private val renew = Runnable { renewLink() }

    fun renewLinkNow() { main.post { link?.renew { publish() } } }

    /** Only in silence, which it does not break, and after a call, not during it. */
    private fun renewLink() {
        if (!stuck) return
        if (CallVolume.mutedForPhone) { main.postDelayed(renew, RENEW_AFTER_MS); return }
        link?.takeIf { it.ready && sound?.streaming == false }?.renew { publish() }
    }

    /** What was asked for here last, and when, until [doubt]. */
    private var expected: Pair<String, Long>? = null
    private val doubt = Runnable { expected = null; publish() }
    /** When the phone last said something. While it plays, Android moves the state's own time on without it. */
    private var saidAt = 0L
    /** The sound has gone another way than the phone's last word, so its position is no longer known. */
    private var astray = false
    /** Looks again once the sound is sure. */
    private val listen = Runnable { publish() }
    @Volatile private var sink: BluetoothProfile? = null
    private var retryMs = RETRY_MIN_MS
    private var loggedFailure = false
    /** The now-playing folder's items, for phones whose session has no queue. */
    private var browseQueue: List<QueueEntry> = emptyList()
    private val subscribed = mutableSetOf<String>()
    /** The art now shown or being loaded: a bitmap from the metadata, or the URI it is read from. */
    private var artKey: Any? = null

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        main.post {
            if (context != null) return@post
            context = app
            registerReceiver(app)
            sound = MusicSound(app, main, ::publish)
            link = MusicLink(app, main) { sink }
            ensureSink(app)
            connect()
        }
    }

    // ---- Commands ----

    /**
     * Runs media command [name] on the phone's music. Returns null when no phone is connected,
     * so the caller can use the Android media player instead.
     */
    fun execute(name: String, params: JSONObject): JSONObject? {
        val s = _state.value
        val c = controller
        if (!s.active || c == null) return null
        val now = SystemClock.elapsedRealtime()
        when (name) {
            "media.now_playing" -> return BluetoothMusicModel.nowPlayingJson(s, now)
            "media.queue" -> return BluetoothMusicModel.queueJson(s.queue, current(s), s.queueTitle)
                .put("source", "bluetooth").put("device", s.device)
            "media.show_queue" -> {
                val out = JSONObject().put("source", "bluetooth").put("device", s.device)
                if (s.queue.isEmpty()) return out.put("available", false).put("result", "the phone shares no list")
                _queueAsked.value = now
                return out.put("result", "shown").put("count", s.queue.size)
            }
        }
        orders++
        val payload = JSONObject().put("source", "bluetooth").put("device", s.device)
        val controls = c.transportControls
        when (name) {
            "media.play" -> {
                if (s.playback == "playing" && !_stopping.value) {
                    // Asked for all the same: the screen shows it.
                    showPlayer()
                    return payload.put("result", "already in requested state")
                }
                _stopping.value = false
                CallVolume.cancelFade()
                controls.play()
                expect("playing")
            }
            "media.pause" -> {
                if (s.playback == "paused") {
                    _voicePaused.value = true
                    return payload.put("result", "already in requested state")
                }
                pause(c)
            }
            "media.next" -> {
                controls.skipToNext()
                queueTitle(s, +1)?.let { payload.put("title", it) }
            }
            "media.previous" -> {
                // The phone takes "previous" as "from the start" a few seconds into a track; then a
                // second one goes to the track before, so "前の曲" never just replays this one.
                val sentAt = SystemClock.elapsedRealtime()
                val startPos = BluetoothMusicModel.position(s, now)
                controls.skipToPrevious()
                if (restartedInstead(s.title, startPos, sentAt)) controls.skipToPrevious()
                queueTitle(s, -1)?.let { payload.put("title", it) }
            }
            "media.restart" -> {
                val pos = BluetoothMusicModel.position(s, now)
                // Near the start the phone's "previous" would go to the track before.
                if (pos != null && pos < PHONE_RESTART_MS) return payload.put("result", "already at the start")
                controls.skipToPrevious()
                s.title?.let { payload.put("title", it) }
                s.artist?.takeIf { it.isNotBlank() }?.let { payload.put("artist", it) }
            }
            "media.play_item" -> {
                val (index, entry) = BluetoothMusicModel.pickEntry(s.queue, params)
                when {
                    entry.queueId != null -> controls.skipToQueueItem(entry.queueId)
                    entry.mediaId != null -> controls.playFromMediaId(entry.mediaId, null)
                    else -> throw CommandFailure("unsupported", "the phone cannot play this item")
                }
                payload.put("index", index).put("title", entry.title)
            }
            else -> return null
        }
        if (name == "media.pause") _voicePaused.value = true else showPlayer()
        // A track change: wait a moment for the phone to report the new track, so Muse can name its
        // title and artist (the queue often holds titles only). Off the main thread, as all callers are.
        if (name == "media.next" || name == "media.previous" || name == "media.play_item") {
            val changed = awaitTrackChange(s.title)
            if (changed != null) {
                payload.put("title", changed.title)
                changed.artist?.takeIf { it.isNotBlank() }?.let { payload.put("artist", it) }
            }
        }
        return payload.put("result", "sent")
    }

    /**
     * After a "previous" sent at [sentAt]: true when the phone went back to the start of the
     * same track ([title]) instead of to the track before. A new title means it moved on.
     */
    private fun restartedInstead(title: String?, startPos: Long?, sentAt: Long): Boolean {
        val until = sentAt + RESTART_WAIT_MS
        while (SystemClock.elapsedRealtime() < until) {
            val now = _state.value
            if (!now.title.isNullOrBlank() && now.title != title) return false
            val pos = now.positionMs
            if (now.positionAt > sentAt && pos != null && pos < PHONE_RESTART_MS &&
                (startPos == null || startPos >= PHONE_RESTART_MS)) return true
            Thread.sleep(80L)
        }
        // No word from the phone: judge by where the track was.
        return startPos == null || startPos >= PHONE_RESTART_MS
    }

    /** The new track once the phone reports one other than [before], or null after [TRACK_WAIT_MS]. */
    private fun awaitTrackChange(before: String?): BluetoothMusicState? {
        val until = SystemClock.elapsedRealtime() + TRACK_WAIT_MS
        while (SystemClock.elapsedRealtime() < until) {
            val now = _state.value
            if (!now.title.isNullOrBlank() && now.title != before) return now
            Thread.sleep(100L)
        }
        return null
    }

    /** Shows the player for [ms] (its usual time when null), in a conversation too. False when no phone's music is there. */
    fun showPlayer(ms: Long? = null): Boolean {
        if (!_state.value.active) return false
        askedMs = ms
        _voicePaused.value = false
        _asked.value = SystemClock.elapsedRealtime()
        return true
    }

    /** Puts the player away. */
    fun hidePlayer() { _putAway.value = SystemClock.elapsedRealtime() }

    /** How long the player that was asked for last stays, or null for its usual time. */
    @Volatile var askedMs: Long? = null
        private set
    private val _putAway = MutableStateFlow(0L)
    val putAway: StateFlow<Long> = _putAway

    /** The card's play/pause button. */
    fun togglePlay() {
        val c = controller ?: return
        orders++
        if (_state.value.playback == "playing" && !_stopping.value) pause(c)
        else { _voicePaused.value = false; _stopping.value = false; CallVolume.cancelFade(); c.transportControls.play(); expect("playing") }
    }

    private fun stop(c: MediaController) {
        c.transportControls.pause()
        expect("paused")
    }

    /** The phone takes seconds to do and to say it: until then the screen shows what was asked for. */
    private fun expect(playback: String) {
        main.post {
            expected = playback to SystemClock.elapsedRealtime()
            main.removeCallbacks(doubt)
            main.postDelayed(doubt, EXPECT_MS)
            publish()
        }
    }

    private val _stopping = MutableStateFlow(false)
    /** The music was told to stop here, until it plays again: the room follows at once, while the sound still fades. */
    val stopping: StateFlow<Boolean> = _stopping

    /** Fades the music out, as a sudden silence startles. */
    private fun pause(c: MediaController) {
        _stopping.value = true
        val ctx = context ?: return stop(c)
        // Its sound goes on after the screen says paused.
        CallVolume.fadeOut(ctx, { sound?.streaming ?: (_state.value.playback == "playing") }) { stop(c) }
    }

    /**
     * Muse or "Hey Muse, stop" paused the music: the home screen puts the card away and goes
     * back to the centre at once, where a pause from the card's own button leaves it up.
     * Cleared when the music plays again.
     */
    private val _voicePaused = MutableStateFlow(false)
    val voicePaused: StateFlow<Boolean> = _voicePaused

    fun next() { orders++; controller?.transportControls?.skipToNext() }
    fun previous() { orders++; controller?.transportControls?.skipToPrevious() }

    /** Counts what the owner or Muse did with the music here, to see whether they did since. */
    @Volatile var orders = 0
        private set
    /** When the music last stopped without a word from here (elapsedRealtime). */
    @Volatile private var stoppedAt: Long? = null
    private var ordersBefore = 0
    /** Since when it plays (elapsedRealtime), or null. */
    @Volatile private var playsSince: Long? = null

    /** A phone call begins. True when the music played, also when the phone itself stopped it just now for the call. */
    fun pauseForPhone(): Boolean {
        val c = controller ?: return false
        val s = _state.value
        if (!s.active) return false
        val now = SystemClock.elapsedRealtime()
        if (s.playback == "playing") {
            pause(c)
            // What began only now is the ringtone, which the iPhone sends as music.
            return playsSince?.let { now - it > BluetoothMusicModel.PLAYING_GAP_MS } == true
        }
        val at = stoppedAt ?: return false
        return now - at < BluetoothMusicModel.PLAYING_GAP_MS
    }

    /** Said even if the phone seems to play already: its last word can be from before the call. */
    fun resumeAfterPhone() {
        if (!_state.value.active) return
        _stopping.value = false
        CallVolume.cancelFade()
        val play = {
            controller?.transportControls?.play()
            expect("playing")
        }
        main.post { val l = link; if (stuck && l != null) l.renew(play) else play() }
    }

    /** When Muse last started or changed the music (elapsedRealtime); the screen shows the card then. */
    private val _queueAsked = MutableStateFlow(0L)
    /** When the list was asked for on the screen (media.show_queue); 0: never. */
    val queueAsked: StateFlow<Long> = _queueAsked
    private val _asked = MutableStateFlow(0L)
    val asked: StateFlow<Long> = _asked

    /** The title [step] places from the current track in the queue, when the queue knows it. */
    private fun queueTitle(s: BluetoothMusicState, step: Int): String? =
        current(s)?.let { s.queue.getOrNull(it + step)?.title }?.takeIf { it.isNotBlank() }

    private fun current(s: BluetoothMusicState) =
        BluetoothMusicModel.currentIndex(s.queue, s.activeQueueId, s.title, s.artist)

    // ---- The browser service and its session ----

    private val connection = object : MediaBrowser.ConnectionCallback() {
        override fun onConnected() {
            val b = browser ?: return
            val ctx = context ?: return
            val c = try {
                MediaController(ctx, b.sessionToken)
            } catch (e: RuntimeException) {
                Log.w(TAG, "no session from the Bluetooth media service: ${e.javaClass.simpleName}")
                drop(); retryLater(); return
            }
            controller = c
            c.registerCallback(sessionCallback, main)
            retryMs = RETRY_MIN_MS
            loggedFailure = false
            Log.i(TAG, "connected to the Bluetooth media service")
            publish()
            browse()
        }

        override fun onConnectionSuspended() {
            Log.i(TAG, "the Bluetooth media service went away")
            drop(); retryLater()
        }

        override fun onConnectionFailed() {
            if (!loggedFailure) Log.w(TAG, "cannot connect to the Bluetooth media service; retrying")
            loggedFailure = true
            drop(); retryLater()
        }
    }

    private val sessionCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            saidAt = SystemClock.elapsedRealtime()
            astray = false
            publish()
        }
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) = publish()
        override fun onQueueTitleChanged(title: CharSequence?) = publish()
        override fun onSessionDestroyed() {
            Log.i(TAG, "the Bluetooth media session ended")
            drop(); retryLater()
        }
    }

    private val retry = Runnable { connect() }

    private fun connect() {
        val ctx = context ?: return
        if (browser != null) return
        val b = MediaBrowser(ctx, SERVICE, connection, null)
        browser = b
        try {
            b.connect()
        } catch (e: RuntimeException) {
            Log.w(TAG, "cannot bind the Bluetooth media service: ${e.javaClass.simpleName}")
            drop(); retryLater()
        }
    }

    private fun retryLater() {
        main.removeCallbacks(retry)
        main.postDelayed(retry, retryMs)
        retryMs = (retryMs * 2).coerceAtMost(RETRY_MAX_MS)
    }

    /** Bluetooth or a phone just came up: try now rather than at the next backoff step. */
    private fun reconnectNow() {
        retryMs = RETRY_MIN_MS
        if (browser == null) {
            main.removeCallbacks(retry)
            connect()
        } else if (controller != null) {
            browse(fresh = true)
        }
    }

    private fun drop() {
        controller?.unregisterCallback(sessionCallback)
        controller = null
        browser?.let { b -> runCatching { b.disconnect() } }
        browser = null
        subscribed.clear()
        browseQueue = emptyList()
        clock.reset()
        publish()
    }

    /**
     * Reads the phone's now-playing folder from the browse tree. The root lists one folder per
     * connected phone (or the players and the now-playing folder directly); only those and the
     * now-playing folders under them are opened, so the phone's library is not walked.
     */
    private fun browse(fresh: Boolean = false) {
        if (fresh) {
            browser?.let { b -> for (id in subscribed) runCatching { b.unsubscribe(id) } }
            subscribed.clear()
            browseQueue = emptyList()
        }
        val b = browser?.takeIf { it.isConnected } ?: return
        subscribe(b, b.root, Folder.ROOT)
    }

    private enum class Folder { ROOT, PHONE, NOW_PLAYING }

    private fun subscribe(b: MediaBrowser, id: String, kind: Folder) {
        if (!subscribed.add(id)) return
        try {
            b.subscribe(id, object : MediaBrowser.SubscriptionCallback() {
                override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) {
                    if (browser !== b) return
                    if (kind == Folder.NOW_PLAYING) {
                        browseQueue = children.filter { it.isPlayable }.map { item ->
                            QueueEntry(
                                title = item.description.title?.toString().orEmpty(),
                                artist = item.description.subtitle?.toString()?.takeIf { it.isNotBlank() },
                                mediaId = item.mediaId,
                            )
                        }
                        publish()
                        return
                    }
                    for (child in children) {
                        if (!child.isBrowsable) continue
                        val childId = child.mediaId ?: continue
                        when {
                            BluetoothMusicModel.isNowPlayingFolder(childId, child.description.title?.toString()) ->
                                subscribe(b, childId, Folder.NOW_PLAYING)
                            // Under the root: one folder per phone. Below that, only now playing is opened.
                            kind == Folder.ROOT -> subscribe(b, childId, Folder.PHONE)
                        }
                    }
                }
            })
        } catch (e: RuntimeException) {
            Log.w(TAG, "cannot browse a Bluetooth folder: ${e.javaClass.simpleName}")
        }
    }

    // ---- State ----

    /** True while an adb UI preview shows a sample track; real updates wait until it ends. */
    @Volatile private var previewing = false

    /**
     * Shows a made-up track on the now-playing card for an adb UI preview ([samples]), or ends the
     * preview and shows the real state again. Nothing is sent to a phone.
     */
    internal fun previewForUi(samples: PreviewSamples?) {
        val was = previewing
        previewing = samples != null
        if (samples == null) {
            // Only after its own preview, and the real cover is read again: other previews end here too.
            if (was) { artKey = null; _art.value = null; publish() }
            return
        }
        val now = SystemClock.elapsedRealtime()
        _state.value = BluetoothMusicState(
            session = true, phoneConnected = true, device = "iPhone", playback = "playing",
            title = samples.songs[2], artist = samples.artist, album = "Preview",
            durationMs = 225_000L, positionMs = 83_000L, positionAt = now, hasArt = true,
            playingSeenAt = now,
            queue = samples.songs.mapIndexed { i, t -> QueueEntry(title = t, artist = samples.artist, queueId = i.toLong()) },
            queueTitle = "Preview", activeQueueId = 2L,
        )
        _art.value = sampleArt()
    }

    /** A plain gradient square standing in for cover art in the preview. */
    private fun sampleArt(): Bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { bmp ->
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 300f, 300f, 0xFFFFB36B.toInt(), 0xFF6B4BFF.toInt(),
                android.graphics.Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, 300f, 300f, paint)
    }

    private fun publish() {
        if (previewing) return
        val c = controller
        val md = c?.metadata
        val ps = c?.playbackState
        val sessionQueue = c?.queue.orEmpty().map { item ->
            QueueEntry(
                title = item.description.title?.toString().orEmpty(),
                artist = item.description.subtitle?.toString()?.takeIf { it.isNotBlank() },
                queueId = item.queueId,
            )
        }
        val claimed = BluetoothMusicModel.playbackName(ps?.state)
        val phone = phoneDevice(claimed)
        val time = ps?.takeIf { it.position >= 0L && it.state != PlaybackState.STATE_NONE }?.let {
            clock.report(it.position, it.lastPositionUpdateTime, it.playbackSpeed, it.state == PlaybackState.STATE_FAST_FORWARDING)
        }
        val now = SystemClock.elapsedRealtime()
        val speed = time?.speed?.takeIf { it != 0f } ?: 1f
        val streaming = sound?.streaming
        val known = stream.follow(claimed, saidAt, streaming, now)
        val stuckNow = known == "paused" && claimed == "playing"
        if (stuckNow && !stuck) { main.removeCallbacks(renew); main.postDelayed(renew, RENEW_AFTER_MS) }
        // Playing on does not mend it; a new word does.
        if (stuckNow || saidAt > stuckAt) stuck = stuckNow
        if (stuckNow) stuckAt = now
        val heard = expected?.takeIf { it.second > saidAt && c != null }?.first ?: known
        if (heard != claimed) astray = true
        val lengthMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0L }
        main.removeCallbacks(listen)
        // The sound and the phone's word differ, and it is not sure yet which is right.
        if (known == claimed && streaming != null && streaming != (claimed == "playing")) main.postDelayed(listen, MusicStream.SURE_MS + 50)
        fun text(vararg keys: String) = keys.firstNotNullOfOrNull { k -> md?.getString(k)?.takeIf { it.isNotBlank() } }
        val next = BluetoothMusicState(
            session = c != null,
            phoneConnected = phone.first,
            device = phone.second,
            playback = heard,
            title = text(MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: md?.description?.title?.toString()?.takeIf { it.isNotBlank() },
            artist = text(MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
            album = text(MediaMetadata.METADATA_KEY_ALBUM),
            durationMs = lengthMs,
            // Unknown rather than wrong: a phone that went quiet would leave it at the end for good.
            positionMs = time?.positionMs?.takeIf { !astray && (lengthMs == null || it <= lengthMs + PAST_END_MS) },
            positionAt = time?.at ?: 0L,
            speed = speed,
            hasArt = _art.value != null,
            queue = sessionQueue.ifEmpty { if (c != null) browseQueue else emptyList() },
            queueTitle = c?.queueTitle?.toString(),
            activeQueueId = ps?.activeQueueItemId?.takeIf { it != MediaSession.QueueItem.UNKNOWN_ID.toLong() },
        )
        val was = _state.value.playback
        _state.update { BluetoothMusicModel.advance(it, next, now) }
        // Played again (from the phone too): the card may come forward again.
        if (next.playback == "playing" && was != "playing") { _voicePaused.value = false; _stopping.value = false }
        if (was == "playing" && next.playback != "playing") stoppedAt = now.takeIf { orders == ordersBefore }
        if (next.playback == "playing") ordersBefore = orders
        playsSince = if (next.playback == "playing") playsSince ?: now else null
        loadArt(if (next.active) md else null)
    }

    /**
     * Whether a phone is connected as an audio source, and its name. Without the A2DP sink profile
     * (not ready yet), a session that is playing or paused counts as connected.
     */
    @SuppressLint("MissingPermission")
    private fun phoneDevice(playback: String): Pair<Boolean, String?> {
        val proxy = sink ?: return (playback == "playing" || playback == "paused" || playback == "buffering") to null
        return try {
            val device = proxy.connectedDevices.firstOrNull() ?: return false to null
            true to (device.name?.takeIf { it.isNotBlank() } ?: device.address)
        } catch (e: RuntimeException) {
            Log.w(TAG, "cannot read the A2DP sink connections: ${e.javaClass.simpleName}")
            (playback == "playing" || playback == "paused") to null
        }
    }

    private fun ensureSink(ctx: Context) {
        if (sink != null) return
        val adapter = BluetoothAdapter.getDefaultAdapter() ?: return
        runCatching {
            adapter.getProfileProxy(ctx, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    main.post { sink = proxy; link?.recover(); publish() }
                }
                override fun onServiceDisconnected(profile: Int) {
                    main.post { sink = null; publish() }
                }
            }, A2DP_SINK)
        }.onFailure { Log.w(TAG, "no A2DP sink profile: ${it.javaClass.simpleName}") }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                ACTION_SINK_STATE, ACTION_AVRCP_STATE -> {
                    val connected = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED
                    // A phone that left takes its folders with it; one that came brings new ones.
                    if (connected) reconnectNow() else browse(fresh = true)
                    publish()
                }
                BluetoothAdapter.ACTION_STATE_CHANGED ->
                    if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON) {
                        ensureSink(ctx.applicationContext)
                        reconnectNow()
                    }
            }
        }
    }

    private fun registerReceiver(ctx: Context) {
        val filter = IntentFilter().apply {
            addAction(ACTION_SINK_STATE)
            addAction(ACTION_AVRCP_STATE)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        // Sent by the Bluetooth app, so the receiver has to be exported.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            ctx.registerReceiver(receiver, filter)
        }
    }

    // ---- Cover art ----

    /** Cover art from the metadata: a bitmap, else a URI read off the main thread. */
    private fun loadArt(md: MediaMetadata?) {
        val bitmap = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: md?.description?.iconBitmap
        if (bitmap != null) {
            if (artKey !== bitmap) { artKey = bitmap; setArt(bitmap) }
            return
        }
        val uri = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
        ).firstNotNullOfOrNull { k -> md?.getString(k)?.takeIf { it.isNotBlank() } }
            ?: md?.description?.iconUri?.toString()?.takeIf { it.isNotBlank() }
        if (uri == null) {
            if (artKey != null) { artKey = null; setArt(null) }
            return
        }
        if (uri == artKey) return
        artKey = uri
        setArt(null)
        val ctx = context ?: return
        io.launch {
            val decoded = decode(ctx, uri)
            main.post { if (artKey == uri) setArt(decoded) }
        }
    }

    private fun setArt(bitmap: Bitmap?) {
        _art.value = bitmap
        _state.update { it.copy(hasArt = bitmap != null) }
    }

    private fun decode(ctx: Context, uri: String): Bitmap? = try {
        val u = Uri.parse(uri)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= ART_PX && bounds.outHeight / (sample * 2) >= ART_PX) sample *= 2
        ctx.contentResolver.openInputStream(u)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    } catch (e: Exception) {
        Log.w(TAG, "cannot read the cover art: ${e.javaClass.simpleName}")
        null
    }
}
