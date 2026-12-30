package io.github.muserooms.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import io.github.muserooms.phone.CallFaces
import io.github.muserooms.phone.CallJournal
import io.github.muserooms.phone.CallEar
import io.github.muserooms.phone.CallRecorder
import io.github.muserooms.phone.CallTape
import io.github.muserooms.phone.EchoPhone
import io.github.muserooms.phone.OwnerWakeEar
import io.github.muserooms.phone.MicLoan
import io.github.muserooms.phone.HandsFreeState
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.screen.readScreenGeometry
import kotlin.math.roundToInt
import io.github.muserooms.voice.VoiceEnrollment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.muserooms.R
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.muse.audio.AndroidSoundPlayer
import io.github.muserooms.muse.audio.SoundPlayer
import io.github.muserooms.muse.audio.soundPlayCommand
import io.github.muserooms.muse.ble.AndroidBlePairingServer
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.muse.protocol.AvatarSync
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.DeviceDescription
import io.github.muserooms.muse.protocol.GadgetIdentity
import io.github.muserooms.muse.protocol.GadgetService
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.MuseApi
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.muse.protocol.ServiceEvent
import io.github.muserooms.muse.protocol.ServicePolicy
import io.github.muserooms.muse.protocol.WaitReason
import io.github.muserooms.muse.rtc.VideoCall
import io.github.muserooms.muse.video.AndroidH264SurfaceDecoder
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.muse.wakeword.WakeSensitivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicLong

@SuppressLint("StaticFieldLeak")
object MuseRoomsRuntime {
    private const val TAG = "MuseRooms"
    private const val RECORDINGS_LOOK_MS = 10 * 60_000L
    private const val CALL_OUT_DELAY_MS = 300L
    /** The version Muse was last told about, by pairing. */
    private val runtimeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled background coroutine exception", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + runtimeExceptionHandler)
    private val _state = MutableStateFlow(MuseRoomsUiState())
    /** Pinged by the mic loop after each frame; a call's input waits on it. */
    private val frameReady = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    val state: StateFlow<MuseRoomsUiState> = _state.asStateFlow()
    internal val commandPermissions = CommandPermissions()

    private var appContext: Context? = null

    private fun s(resId: Int, fallback: String): String = AppStrings.get(appContext, resId, fallback)

    private fun sf(resId: Int, fallback: String, vararg args: Any): String =
        AppStrings.format(appContext, resId, fallback, *args)

    private fun mainChatNames(): Set<String> =
        setOfNotNull(appContext?.getString(R.string.chat_main), appContext?.getString(R.string.chat_main_full))

    private var store: GadgetStateStore? = null
    private var storeDir: File? = null
    private val soundPlayerLock = Any()
    private val soundInterruptions = AtomicLong()
    private var soundPlayer: SoundPlayer? = null
    internal var soundPlayerFactory: () -> SoundPlayer = ::AndroidSoundPlayer
    private var bleServer: AndroidBlePairingServer? = null
    private var pairingCountdownJob: Job? = null

    private fun obtainSoundPlayer(): SoundPlayer = synchronized(soundPlayerLock) {
        val current = soundPlayer
        if (current != null && current.state != SoundPlayer.State.CLOSED) {
            current
        } else {
            soundPlayerFactory().also { soundPlayer = it }
        }
    }

    internal val runtimeSoundPlayer: SoundPlayer = object : SoundPlayer {
        override val interruptions get() = soundInterruptions.get()
        override val state: SoundPlayer.State
            get() {
                if (isCallActive || MuseVoice.playing || VoiceRecorder.enrollment.active) return SoundPlayer.State.BUSY
                if (isMediaMuted()) return SoundPlayer.State.MUTED
                return synchronized(soundPlayerLock) {
                    soundPlayer?.state?.takeIf { it != SoundPlayer.State.CLOSED } ?: SoundPlayer.State.IDLE
                }
            }

        override suspend fun play(mp3: ByteArray, limitMs: Int, beforeStart: () -> Unit): Int =
            obtainSoundPlayer().play(mp3, limitMs) {
                if (isCallActive) throw CommandFailure("interrupted", "Call started")
                notWhileRecording()
                if (MuseVoice.playing) throw CommandFailure("busy", "Muse's voice is playing")
                if (isMediaMuted()) throw CommandFailure("muted", "Sound is muted")
                beforeStart()
            }
    }

    /** The owner says their wake word for the training: any other sound would be recorded with it. */
    private fun notWhileRecording() {
        if (VoiceRecorder.enrollment.active) throw CommandFailure("busy", RECORDING_VOICE)
    }
    private const val RECORDING_VOICE = "The owner is recording their wake word just now, which takes about 3 minutes, so nothing may sound. Write in the chat, or try later"

    /** `sound.speak`: Muse's voice from an MP3 on its VM, with Muse talking in the room while it plays. */
    private suspend fun speak(session: LinkSession, path: String, onlyIf: (() -> Boolean)? = null): JSONObject {
        val file = path.trim().trimStart('/')
        if (file.isEmpty() || file.toByteArray().size > 255 || ".." in file.split('/') || file.any { it.code < 32 || it == '\\' }) {
            throw CommandFailure("bad_params", "Give the MP3's path on this VM, e.g. workspace/hello.mp3")
        }
        if (isCallActive) throw CommandFailure("busy", "A conversation is open, so no voice can play. Write the message in the chat of that conversation: the owner sees it there at once. Or wait until it ends")
        fun phoneFirst() { if (ownerOnPhone()) throw CommandFailure("busy", "The owner's phone is ringing or in a call, so no voice can play. Write in the chat, or wait until the call ends") }
        phoneFirst()
        notWhileRecording()
        if (MuseVoice.playing || runtimeSoundPlayer.state == SoundPlayer.State.BUSY) {
            throw CommandFailure("busy", "Wait until the current sound or conversation ends")
        }
        if (isMediaMuted()) throw CommandFailure("muted", "Sound is muted on the Echo Show")
        val ctx = appContext ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        val bytes = withTimeoutOrNull(45_000L) { RoomControls.fetch(session, file, SPEAK_MAX_BYTES, ctx.filesDir) }
            ?: throw CommandFailure("download_failed", "The MP3 download timed out")
        // Muse's call answered or declined, or a conversation opened, while it downloaded: no message.
        if (onlyIf != null && (!onlyIf() || isCallActive)) return JSONObject().put("queued", false)
        if (isCallActive) throw CommandFailure("interrupted", "A conversation started")
        phoneFirst()
        notWhileRecording()
        // The phone's music goes down under Muse's voice, as in a conversation.
        val music = BluetoothMusic.state.value.let { it.active && it.playback == "playing" }
        if (music) CallVolume.duck(ctx) else CallVolume.syncVoice(ctx)
        _state.update { it.copy(museSpeaking = true) }
        val duration = try {
            MuseVoice.play(bytes, SPEAK_MAX_MS) { voiceEnded() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            voiceEnded()
            throw e
        } catch (_: Exception) {
            voiceEnded()
            throw CommandFailure("not_mp3", "Give an MP3 that plays (11 kHz or more)")
        }
        // It rang in the moment the voice took to start.
        if (ownerOnPhone()) stopVoice()
        return JSONObject().put("queued", true).put("bytes", bytes.size)
            .put("duration_ms", minOf(duration, SPEAK_MAX_MS)).put("truncated", duration > SPEAK_MAX_MS)
    }

    /** The answer button on Muse's call: a conversation where Muse speaks first. */
    fun answerMuseCall() = ring.accept()

    /** The decline button on Muse's call. */
    fun declineMuseCall() = ring.decline()

    /** What Muse said and wrote in the conversation that is open now. */
    internal fun conversationLines(): List<String> = _state.value.let { st ->
        if (st.callPhase == CallPhase.IDLE) emptyList() else st.transcriptText.split("\n\n").filter { it.isNotBlank() && !it.startsWith(USER_LINE) }
    }
    internal val conversationOpen: Boolean get() = _state.value.callPhase != CallPhase.IDLE

    /** Muse's recorded voice ended or was stopped: Muse stops talking, and the music comes back up unless a call holds it down. */
    private fun voiceEnded() {
        _state.update { it.copy(museSpeaking = false) }
        if (!isCallActive) appContext?.let { CallVolume.restore(it) }
    }

    /** The owner's phone rings or is in a call: what is said there comes first. */
    private fun ownerOnPhone(): Boolean = _state.value.phoneCalls.busy || echoPhone?.talking == true

    private fun stopVoice() {
        if (!MuseVoice.playing && !_state.value.museSpeaking) return
        MuseVoice.stop()
        voiceEnded()
    }

    private const val SPEAK_MAX_BYTES = 512 * 1024
    private const val SPEAK_MAX_MS = 30_000

    private fun isMediaMuted(): Boolean {
        val audio = appContext?.getSystemService(AudioManager::class.java) ?: return false
        return audio.isStreamMute(AudioManager.STREAM_MUSIC) || audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
    }

    internal fun closeSoundPlayer() {
        val current = synchronized(soundPlayerLock) {
            soundInterruptions.incrementAndGet()
            soundPlayer.also { soundPlayer = null }
        }
        try {
            (current as? Closeable)?.close()
        } catch (_: Exception) {
        }
    }

    private val calls = ActiveCall()
    private val texts = AppTexts { appContext }

    private val links = LinkCoordinator(
        scope, { store }, { _state.value.linkConnected }, { isCallActive },
        { network.isOnline() }, ::buildDeviceDescription,
    )

    private val h264Decoder = AndroidH264SurfaceDecoder(
        onFirstFrameRendered = { w, h ->
            Log.i(TAG, "First live H.264 character frame rendered (${w}x${h})")
            _state.update { s ->
                if (isCallActive && s.callPhase != CallPhase.IDLE) {
                    s.copy(liveVideoActive = true, liveVideoWidth = w, liveVideoHeight = h)
                } else s
            }
        },
        onVideoSizeChanged = { w, h ->
            _state.update { s ->
                if (isCallActive && s.callPhase != CallPhase.IDLE) {
                    s.copy(liveVideoWidth = w, liveVideoHeight = h)
                } else s
            }
        },
    )
    private val preRollBuffer = PreRollFrameBuffer()
    private val wakeCalls = WakeCallGuard()
    private val callDevice = AndroidCallDevice { appContext }

    private val endCalls: EndCallSender = EndCallSender(scope, _state, { store }, { link.control }, wakeCalls, texts, { link.reconnect() })

    internal val link: MuseLink = MuseLink(scope, _state, this, { store }, { storeDir }, links, endCalls, texts, linkRoom())
    private val network: NetworkReturn = NetworkReturn(scope, _state, texts, { appContext }, link)
    private val avatars = AvatarRounds(scope, _state, this, { store }, { storeDir }, { appContext != null }, link)
    private val notices = NoticeSender(scope, _state, { store }, link)
    private val updateNews = UpdateNews(scope) { appContext }
    private val rest = ScreenRest(_state, wakeCalls)

    private val quick: QuickRequests = QuickRequests(scope, _state, calls, { call -> hangupCall("quick_action", expectedCall = call) }, { appContext }, ::runQuickCommand)

    private val conversation: Conversation = Conversation(scope, _state, calls, { store }, conversationRoom(), callDevice, preRollBuffer, wakeCalls,
        quick, endCalls, texts, { h264Decoder.resetSession() }, ::callTalk)

    private val ring: MuseRing = MuseRing(scope, _state, calls, ringRoom())

    private fun linkRoom(): MuseLink.Room = object : MuseLink.Room {
        override val inCall get() = isCallActive
        override val started get() = appContext != null
        override fun newService(store: GadgetStateStore, onEvent: (ServiceEvent) -> Unit) = gadgetService(store, onEvent)
        override fun closeSoundPlayer() = this@MuseRoomsRuntime.closeSoundPlayer()
        override fun clearWifiWarning() = network.clearWarning()
        override fun serviceWaits(reason: WaitReason) = network.serviceWaits(reason)
        override fun mainChatNames() = this@MuseRoomsRuntime.mainChatNames()
        override fun savedPinned(ownerKey: String) = this@MuseRoomsRuntime.savedPinned(ownerKey)
        override fun connected(session: LinkSession, ownerKey: String) { avatars.fetch(); updateNews.tell(session, ownerKey) }
        override fun unpaired(hangupReason: String, message: String) = handleAuthUnpaired(hangupReason, message)
    }

    /** The SDK's connection service with this app's commands and policy. */
    private fun gadgetService(st: GadgetStateStore, onEvent: (ServiceEvent) -> Unit) = GadgetService(
        st,
        // The service fills in each pairing's node id.
        buildDeviceDescription(nodeId = ""),
        commands = { owner -> buildDeviceCommands(this, owner.pairingId, runtimeSoundPlayer) },
        onEvent = onEvent,
        policy = ServicePolicy(
            // The VM is left to sleep; a call or a due notice wakes it on purpose.
            wakeUnreachableVm = false,
            skipSuspendedVm = true,
            isNetworkAvailable = network::isOnline,
        ),
        onCommandEvent = CallDiagnostics::record,
        // Crash reports stay off: none are recorded or sent unless the owner opts in.
    )

    private fun conversationRoom(): Conversation.Room = object : Conversation.Room {
        override fun ownerOnPhone() = this@MuseRoomsRuntime.ownerOnPhone()
        override fun phoneAway() = phoneBlocksTalk()
        override fun refused() { _talkRefused.tryEmit(Unit) }
        override fun retryLink() = link.retryNow()
        override fun silence() { stopVoice(); closeSoundPlayer() }
        override fun prepareNext(delayMs: Long) = resumeAfterCall(delayMs)
    }

    private fun ringRoom(): MuseRing.Room = object : MuseRing.Room {
        override fun ownerOnPhone() = this@MuseRoomsRuntime.ownerOnPhone()
        override fun phoneAway() = phoneBlocksTalk()
        override fun startTalk(greeting: Boolean, answering: Boolean) = startVoiceCall(greeting = greeting, answering = answering)
        override fun hangUp(reason: String, expectedCall: Long?, chime: Boolean) = hangupCall(reason, expectedCall, chime)
        override fun stopVoice() = this@MuseRoomsRuntime.stopVoice()
    }

    private fun callWords(): CallTalk.Words = object : CallTalk.Words {
        override fun endPhoneCall(said: String, callGen: Long) = endsPhoneCall(said, callGen)
        override fun answerMuse(yes: Boolean?, callGen: Long) = ring.answered(yes, callGen)
        override fun hangUp(reason: String) = hangupCall(reason)
    }

    private fun callTalk(request: CallRequest): Conversation.Talk = CallTalk(
        request, scope, _state, calls, links, { link.control }, endCalls, quick, callDevice, preRollBuffer, frameReady, callWords(),
        newSessions = ::vmSessions, newCall = { it.open(h264Decoder) }, resetVideo = { h264Decoder.resetSession() },
    )

    private fun vmSessions(request: CallRequest): FreshSessions = VmSessions(
        request, _state, calls, links, { link.control }, texts, network::isOnline,
        refreshToken = { link.rotateToken(it).first }, retryLink = link::retryNow,
    )

    private val micLoan = MicLoan()
    private val capture = AudioCaptureLoop(
        micLoan,
        scope, _state, preRollBuffer, wakeCalls, { isCallActive },
        {
            when {
                calls.closingHolds() -> "call_closing"
                endCalls.paused -> "end_unconfirmed"
                VoiceRecorder.enrollment.active -> "voice_recording"
                else -> null
            }
        },
        { micSharing?.taken() == true },
        { micSharing?.cameBack() == true },
        { generation ->
            if (!startVoiceCall(wakeGeneration = generation)) {
                Log.i(TAG, "Wake word heard, no call started")
                CallDiagnostics.note("wake heard, no call")
            }
        },
        { frameReady.trySend(Unit) },
        VoiceRecorder.enrollment::hear,
        onWakeAlone = {
            preRollBuffer.muteUntil(SystemClock.elapsedRealtime() + callDevice.startSoundMs())
            EarconPlayer.playWakeChime()
        },
        onOverflow = {
            hangupCall("input_overflow")
            _state.update {
                it.copy(
                    errorSeverity = ErrorSeverity.NETWORK_WARNING,
                    errorMessage = s(R.string.error_input_overflow, "Recording buffer limit exceeded while waiting for call connection"),
                )
            }
        },
    )

    private fun updateBusy(): Boolean = UpdateMoment.mustWait(
        _state.value, isCallActive, callSoundHere = echoPhone?.talking == true, voiceRecording = VoiceRecorder.enrollment.active)

    /** Installs a newer release now (Update in the settings); it waits for its [UpdateMoment]. */
    suspend fun updateApp(): String = AppUpdater.update { updateBusy() }

    /** The same for a press on the screen or for Muse: the screen says when it did not work. */
    fun updateAppAsync() { scope.launch { AppUpdater.updateAsked { updateBusy() } } }

    private val isCallActive: Boolean
        get() = calls.active

    private fun deviceGuide(firstMsg: String): String = """# Amazon Echo Show 5 (1st Gen)

A smart display running MuseRooms v${io.github.muserooms.BuildConfig.VERSION_NAME} on LineageOS 18.1 with a ${ScreenGeometry.current.widthPx}x${ScreenGeometry.current.heightPx} touchscreen, two mics, a speaker and local Hey Muse wake-word detection.

- This device is your room in MuseRooms (called ルーム, 部屋 or MuseRooms).
- Hands-free voice conversations with live captions.
- MuseRooms can start realtime voice and video calls in side chats. The first text message creates the chat. MuseRooms then targets it by thread ID when starting a call. Never speak IDs.
- When asked to use a side chat for calls, check `chat.list` for local names. For an existing name use `chat.switch`. To return to main, switch to Main. Use `chat.current` to distinguish the active call from the next one.
- For a new side chat, ask for any missing local name and whether to use it for future calls. Explain that creation sends "$firstMsg" to the new chat and ask permission. If declined, stop. Only after explicit consent call `chat.create` with confirmed=true and select=true for a requested switch (select=false for creation only).
- E.g. "Use a side chat called Living Room from next time": select Living Room for future calls; if missing, create it as above. Report success only from the result. Never retry a failed creation automatically.
- Changing the destination keeps the live call in its original chat. Tell the user to end the call and say "Hey Muse" or tap to start the next one. The selection persists. History is not copied.
- `muserooms.health`: `sdk_version`, uptime, memory and wake-word status.
- `display.card`: pin or clear a short note on the clock screen.
- `sound.play`: play an MP3 on this VM (up to 512 KiB, 30 s). `sound.speak`: the same for your TTS voice, to speak to the owner outside a call.
- `audio.set_volume` (media) and `display.set_brightness` (system) take an integer percent, 0-100.
- The Echo Show is also a Bluetooth speaker for the owner's phone. While the phone is connected, `media.play`, `media.pause`, `media.next`, `media.previous`, `media.restart` (this track from the start) and `media.now_playing` act on the music it plays (source "bluetooth"). `media.queue` lists its play queue; `media.play_item` plays one item. Without a phone, the commands act on the active Android media player. Use pause for stop requests. These commands cannot launch a player or pick music on the phone. For a music request, run the command first and say nothing before it; then answer in one short line: 了解, then the artist and title the result gives, like 了解、浜崎あゆみの「Dearest」だよ.
- Quick actions: "Hey Muse" and then only a set phrase runs on the device and closes the call without you: music controls, showing a widget by its words (天気予報を表示して; give widget.save `words`, or widget.words for a widget without them), and phrases registered with `quick.add` (e.g. おやすみ → media.pause + display.set_brightness). When the owner asks for the same simple thing a second time, register it yourself and say so in one line.
- If a command says settings opened for a permission, explain the access and ask the user to allow it and return to MuseRooms. If it says a request is waiting, wait. Do not repeat the command or claim success. The device retries once on return and displays the result locally.

## More features
When you enter MuseRooms, and whenever its version above changes, read each guide with `muserooms.guide`. Answer about the room's features from them, not from memory.
- scene: your home on the standby screen, a video scene with clips (`display.set_scene`, `scene.*`).
- widgets: small panels beside you on the screen (`widget.*`).
- notices: a widget made fresh at the same time each day, like morning news (`notice.*`).
- browser: web pages and muse.ai full screen, which you can read and use (`display.open_browser`, `browser.*`).
- phone: the owner's iPhone calls, notifications and contacts (`phone.*`).
- wakeword: a wake word of the owner's own, that you train (`wakeword.*`)."""

    /** The store has wiped the owner's files: every feature lets go of what was theirs, and the pinned notes go. */
    private fun forgetOwnerData(ctx: Context) {
        pinnedPrefs()?.edit()?.clear()?.apply()
        Features.all.forEach { it.forgetOwner(ctx) }
        _state.update { it.copy(pinnedNotice = "") }
    }

    /** The note display.card pinned, kept per owner so a restart or reboot does not drop it. */
    private fun pinnedPrefs() = appContext?.getSharedPreferences("pinned_notice", Context.MODE_PRIVATE)

    private fun savedPinned(ownerKey: String?): String =
        ownerKey?.takeIf { it.isNotEmpty() }?.let { pinnedPrefs()?.getString(it, null) } ?: ""

    private fun savePinned(ownerKey: String, text: String) {
        if (ownerKey.isEmpty()) return
        pinnedPrefs()?.edit()?.apply { if (text.isEmpty()) remove(ownerKey) else putString(ownerKey, text) }?.apply()
    }

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        synchronized(this) {
            if (appContext == null) {
                // A debug build may show another language for screenshots (ACTION_PREVIEW_LOCALE).
                appContext = PreviewLocale.wrap(ctx)
                // Before anything tells Muse about the screen: the briefs and guides use its size.
                readScreenGeometry(ctx)
                EarconPlayer.loadClips(ctx)
                WidgetControls.inCall = { _state.value.callPhase != CallPhase.IDLE }
                Features.all.forEach { it.load(ctx) }
                AppUpdater.load(ctx)
                AppUpdater.start(scope) { updateBusy() }
                VoiceOutput.choose(ctx)
                CallVolume.recover(ctx)
                CallVolume.makeRoom(ctx)
                CallVolume.syncVoice(ctx)
                network.watch(ctx)
                scope.launch {
                    var wasInCall = false
                    _state.collect {
                        oneRound(TAG, "following the conversation") {
                            rest.follow(it)
                            // The phone's music plays on, quieter, while Muse talks.
                            val inCall = it.callPhase != CallPhase.IDLE
                            if (inCall != wasInCall) {
                                wasInCall = inCall
                                val music = BluetoothMusic.state.value.let { m -> m.active && m.playback == "playing" }
                                if (!inCall) CallVolume.restore(ctx) else if (music) CallVolume.duck(ctx) else CallVolume.syncVoice(ctx)
                            }
                            // A Wi-Fi kick held back by a call runs once the call is over.
                            if (network.kickPending && it.callPhase == CallPhase.IDLE) network.tryKick()
                        }
                    }
                }
                // Music started during the call (Muse played it, or the phone did) goes down too.
                scope.launch {
                    BluetoothMusic.state.collect { m ->
                        oneRound(TAG, "turning the music down") {
                            val inCall = _state.value.callPhase != CallPhase.IDLE
                            if (inCall && m.active && m.playback == "playing" && !CallVolume.ducked) CallVolume.duck(ctx)
                        }
                    }
                }
                val dir = File(ctx.filesDir, "musegadget")
                storeDir = dir
                // Secrets sealed before the app was renamed move to the new key first.
                SecretKeyMove.run(dir)
                // What Muse made for this owner goes when the pairing does, so the next owner never sees it.
                // Device settings (display, calls, kiosk) stay with the device.
                store = GadgetStateStore(
                    dir,
                    ownerData = listOf(
                        File(ctx.filesDir, "room"), File(ctx.filesDir, "widgets"), File(ctx.filesDir, "notices.json"),
                        File(ctx.filesDir, PhoneNotices.LOG_FILE), File(ctx.filesDir, PhoneNotices.PLAIN_LOG_FILE),
                        File(ctx.filesDir, VoiceRecorder.FOLDER), File(ctx.filesDir, WakeWords.FILE),
                    ),
                    // The SDK token and the device's tokens stay encrypted on disk, with a key kept in Android Keystore.
                    sealer = AndroidKeystoreSealer(SecretKeyMove.ALIAS),
                    onOwnerGone = { scope.launch { forgetOwnerData(ctx) } },
                )
            }
        }
        refreshStateFromDisk()
        callPrefs()?.getInt("silence_length", 1)?.let { v -> _state.update { it.copy(silenceLength = v) } }
        SceneSize.load(ctx)
        VoiceRecorder.initialize(ctx)
        WakeWords.initialize(ctx)
        val sensitivity = savedSensitivity(callPrefs()?.getString("wake_sensitivity", null))
        _state.update { it.copy(wakeSensitivity = sensitivity) }
        if (phoneWatcher == null) {
            micSharing = MicSharing(ctx)
            phoneWatcher = PhoneWatcher(ctx, ::onPhoneConnection).also { it.start() }
            PhoneNotices.initialize(ctx)
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            val faces = CallFaces(SystemClock::elapsedRealtime, { ms, step -> main.postDelayed(step, ms) }) { face ->
                _state.update { it.copy(callFace = face) }
                if (face != null) CallOut.begun()
            }
            val journal = CallJournal(System::currentTimeMillis, { ms, step -> main.postDelayed(step, ms) }, PhoneNotices::recordCall)
            var noticed = PhoneCalls()
            var line = HandsFreeState()
            onNoticedCalls = { calls ->
                main.post {
                    noticed = calls
                    faces.phone(calls)
                    journal.follow(noticed, line)
                    followCalls(noticed.with(line))
                }
            }
            echoPhone = EchoPhone.install(ctx, micLoan, ::phoneAddress, ::callEar, { _state.value.recordCalls }, ::callTape) { now, muted ->
                main.post {
                    line = now
                    faces.line(now, muted)
                    _state.update { it.copy(callRecording = echoPhone?.recording == true) }
                    journal.follow(noticed, line)
                    followCalls(noticed.with(line))
                }
            }
            // Recordings go when their day is over, not only when someone looks.
            if (echoPhone != null) scope.launch(Dispatchers.IO) {
                while (isActive) { oneRound(TAG, "clearing old recordings") { CallSummary.recordings(ctx).prune() }; delay(RECORDINGS_LOOK_MS) }
            }
            phoneQuiet = callPrefs()?.let { prefs ->
                PhoneQuiet(PhoneQuietSpeaker(ctx, prefs)) { ms, step -> main.postDelayed(step, ms) }.also { it.recover() }
            }
            signal = PhoneSignal(ctx,
                busy = { echoPhone?.line?.inCall == true || BluetoothMusic.state.value.let { it.active && it.playback == "playing" } },
                onLink = { ancs?.onLeLink() })
            ancs = AncsClient(ctx, ::onPhoneCalls, PhoneNotices::add, PhoneNotices::remove, { n -> main.post { journal.seen(n) } },
                wantsNews = PhoneNotices::wanted, leUp = { signal?.up == true })
            val prefs = callPrefs()
            val address = prefs?.getString("phone_address", null)
            // Before the switch existed, setting a device turned the gate on.
            applyPhoneRequired(prefs?.getBoolean("phone_required", address != null) ?: false)
            applyPhone(address, prefs?.getString("phone_name", null))
            applyPhoneAutoConnect(prefs?.getBoolean("phone_auto_connect", false) ?: false)
            _state.update { it.copy(recordCalls = prefs?.getBoolean("record_calls", false) ?: false) }
        }
        BluetoothMusic.start(ctx)
        Sensors.start(ctx, scope)
        ensureBackgroundLoops()
    }

    internal fun onConfigurationChanged() = refreshStateFromDisk()

    fun refreshPermissions() {
        val ctx = appContext ?: return
        val hasMic = ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        _state.update { it.copy(hasMicPermission = hasMic) }
        if (hasMic) {
            capture.ensureAudioLoop()
        }
    }

    fun attachVideoSurface(surface: Surface?) {
        h264Decoder.attachSurface(surface)
        if (surface != null) {
            (calls.session as? VideoCall)?.requestKeyframe()
        }
    }

    fun toggleVideoCallMode() {
        _state.update { it.copy(videoCallEnabled = !it.videoCallEnabled) }
    }

    internal fun attachStoreForTest(
        testStore: GadgetStateStore?,
        testStoreDir: File? = null,
        initialState: MuseRoomsUiState? = null,
    ) {
        closeSoundPlayer()
        link.stopService()
        avatars.forget()
        links.clearPrewarmedVoiceLink(clearVmCache = true)
        endCalls.clear()
        link.forget()
        calls.forgetOwner()
        store = testStore
        storeDir = testStoreDir
        if (initialState != null) {
            _state.value = initialState
        }
    }

    fun refreshStateFromDisk() {
        val st = store ?: return
        val baseDir = storeDir
        val ident = st.loadOrCreateIdentity()
        val token = try { st.loadSdkToken() } catch (_: Exception) { null }
        val initialPairing = st.loadPairing()
        val (reconciledOwner, cachedAvatar) = if (baseDir != null) {
            AvatarSync.reconcileAndLoadCache(baseDir) {
                st.loadPairing()?.pairingId ?: ""
            }
        } else {
            (st.loadPairing()?.pairingId ?: "") to AvatarAssets()
        }
        val pairing = if ((initialPairing?.pairingId ?: "") == reconciledOwner) {
            initialPairing
        } else {
            st.loadPairing()
        }
        val ownerKey = pairing?.pairingId ?: ""
        val effectiveCachedAvatar = if (cachedAvatar.ownerKey == ownerKey) cachedAvatar else AvatarAssets()
        val hasMic = appContext?.let {
            it.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        } ?: _state.value.hasMicPermission
        val masked = if (!token.isNullOrBlank() && token.length >= 16) {
            "mgst_••••${token.takeLast(4)}"
        } else {
            ""
        }

        _state.update { prev ->
            if ((st.loadPairing()?.pairingId ?: "") != ownerKey) {
                return@update prev
            }
            val sameOwner = ownerKey.isNotEmpty() && prev.pairedOwnerKey == ownerKey
            val hasLiveSession = ownerKey.isNotEmpty() && link.isLive(ownerKey)
            val effectiveConnected = sameOwner && hasLiveSession && prev.linkConnected
            val effectiveName = if (sameOwner) prev.museName else "Muse"
            prev.copy(
                initialized = true,
                hasMicPermission = hasMic,
                bleName = ident.bleName,
                nodeId = ident.nodeId,
                hasSdkToken = !token.isNullOrBlank(),
                sdkTokenFingerprint = if (token.isNullOrBlank()) {
                    s(R.string.token_not_set, "Not set")
                } else {
                    GadgetStateStore.sdkTokenFingerprint(token)
                },
                sdkTokenMasked = masked,
                isPaired = pairing != null,
                needsPairingRepair = pairing == null && st.hasUnreadablePairing(),
                pairedOwnerKey = ownerKey,
                chats = if (sameOwner) prev.chats else ChatTargets.load(baseDir, ownerKey, mainChatNames()),
                pairedUsername = pairing?.username ?: "",
                museName = effectiveName,
                linkConnected = effectiveConnected,
                suspendedVmId = if (sameOwner) prev.suspendedVmId else null,
                avatarAssets = if (!sameOwner) {
                    effectiveCachedAvatar
                } else if (prev.avatarAssets.ownerKey == ownerKey && prev.avatarAssets.hasAnyMedia) {
                    prev.avatarAssets
                } else if (effectiveCachedAvatar.hasAnyMedia) {
                    effectiveCachedAvatar
                } else {
                    prev.avatarAssets
                },
                pinnedNotice = if (sameOwner) prev.pinnedNotice else savedPinned(ownerKey),
                transcriptText = if (sameOwner) prev.transcriptText else "",
                linkStatusText = if (pairing == null) {
                    s(R.string.status_unpaired, "Unpaired")
                } else if (effectiveConnected) {
                    sf(R.string.status_connected, "%1\$s connected", effectiveName)
                } else {
                    sf(R.string.status_waiting_connection, "%1\$s waiting to connect", effectiveName)
                },
                errorSeverity = if (pairing != null && prev.errorSeverity == ErrorSeverity.AUTH_REQUIRED) ErrorSeverity.NONE else prev.errorSeverity,
                errorMessage = if (pairing != null && prev.errorSeverity == ErrorSeverity.AUTH_REQUIRED) "" else prev.errorMessage,
            )
        }
    }

    /** True when a new token is not the one the pairing was made with (the hint is unknown for old pairings). */
    internal fun tokenChangesOwner(pairedHint: String, newToken: String): Boolean =
        pairedHint != "none" && pairedHint.isNotEmpty() && pairedHint != GadgetStateStore.sdkTokenHint(newToken.trim())

    fun setSdkToken(rawToken: String): Result<Unit> {
        val st = store ?: return Result.failure(IllegalStateException("Not initialized"))
        return try {
            val before = st.loadPairing()
            st.saveSdkToken(rawToken)
            // A token for another Muse account: the old pairing, its room, widgets, notices and
            // phrases belong to the old owner. Unpair now (that wipes them) and pair again.
            if (before != null && tokenChangesOwner(before.sdkTokenHint, rawToken)) {
                st.unpair()
                handleAuthUnpaired("sdk_token_changed", s(R.string.status_token_changed, "The SDK token changed. Pair again."))
            }
            refreshStateFromDisk()
            _state.update {
                it.copy(
                    setupOverrideStep = if (!it.isPaired) 2 else it.setupOverrideStep,
                    errorSeverity = ErrorSeverity.NONE,
                    errorMessage = "",
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openSetupStep(step: Int?) {
        _state.update { it.copy(setupOverrideStep = step) }
        if (step == null && _state.value.pairingWindowOpen) {
            stopBlePairing()
        }
    }

    private const val PHONE_REACH_FIRST_MS = 5_000L
    private const val PHONE_REACH_EVERY_MS = 30_000L

    /** The saved wake word sensitivity; an unknown or missing value is the default. */
    internal fun savedSensitivity(name: String?): WakeSensitivity =
        WakeSensitivity.entries.firstOrNull { it.name == name } ?: WakeSensitivity.DEFAULT

    private fun callPrefs() = appContext?.getSharedPreferences("call", Context.MODE_PRIVATE)

    fun setSilenceLength(length: Int) {
        val v = length.coerceIn(0, 2)
        callPrefs()?.edit()?.putInt("silence_length", v)?.apply()
        _state.update { it.copy(silenceLength = v) }
    }

    private val phoneGate = PhoneGate()

    /** A call was refused because the device the owner set is not connected; the screen flashes red. */
    private val _talkRefused = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val talkRefused: kotlinx.coroutines.flow.SharedFlow<Unit> = _talkRefused
    private var phoneWatcher: PhoneWatcher? = null
    /** Reads the set iPhone's ringing calls and notifications over Bluetooth (Apple's notification service). */
    private var ancs: AncsClient? = null
    private var signal: PhoneSignal? = null

    /** The set phone, as followed by [ancs]: its address while it is connected. */
    private fun followPhone() {
        val (address, connected) = synchronized(phoneGate) { phoneGate.address to phoneGate.connected }
        ancs?.follow(address, connected)
        signal?.follow(address, connected)
        if (!connected) PhoneNotices.clear()
    }

    /** The music stays off while the owner is on the phone; set once the app has a context. */
    private var phoneQuiet: PhoneQuiet? = null
    /** Puts the calls on the screen; set once the app has a context. */
    private var onNoticedCalls: (PhoneCalls) -> Unit = ::followCalls
    @Volatile private var micSharing: MicSharing? = null
    /** Phone calls on the Echo Show itself, or null where it cannot carry their sound. */
    @Volatile internal var echoPhone: EchoPhone? = null
        private set

    /** Why no phone call can be made from here now, for Muse; null when it can. */
    /** The owner says "Hey Muse" in a phone call: the call is held while they talk. */
    private val aside = CallAside(scope,
        hold = { on ->
            echoPhone?.held = on
            _state.update { it.copy(phoneHeld = on) }
        },
        startTalk = { startVoiceCall(wakeGeneration = wakeCalls.generation, inPhoneCall = true) },
        talking = { isCallActive || _state.value.callPhase != CallPhase.IDLE },
    )

    /** By the wake word, or the button on the call card. */
    fun talkInPhoneCall() {
        scope.launch { if (echoPhone?.talking == true) aside.begin() }
    }

    private fun callEar(): CallEar =
        OwnerWakeEar({ WakeWords.open(_state.value.wakeSensitivity) }, onWake = {
            CallDiagnostics.note("wake heard in a phone call")
            talkInPhoneCall()
        }) { Log.i("MuseRoomsCall", it) }

    private fun callTape(): CallTape? = appContext?.let { ctx ->
        CallRecorder(CallSummary.recordings(ctx), { Log.i("MuseRoomsCall", it) }, onLost = { echoPhone?.recording = false })
    }

    /** Records every phone call taken here, on this device only. Off until the owner turns it on. */
    fun setRecordCalls(on: Boolean) {
        callPrefs()?.edit()?.putBoolean("record_calls", on)?.apply()
        _state.update { it.copy(recordCalls = on) }
    }

    /** Sends the recording of a call to the chat that is chosen now. */
    internal suspend fun sendRecording(session: LinkSession, number: Int): JSONObject {
        val ctx = appContext ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        if (echoPhone == null) throw CommandFailure("unavailable", "This Echo Show is not set up for phone calls.")
        return CallSummary.send(ctx, number, session, _state.value.chats?.threadId)
    }

    /** The first words after "Hey Muse" in a phone call ask to end that call: done here, without waiting for Muse. */
    private fun endsPhoneCall(said: String, callGen: Long): Boolean {
        if (!aside.on || !PhoneWords.endCall(said)) return false
        echoPhone?.line?.hangUp()
        scope.launch { hangupCall("phone_hang_up", expectedCall = callGen) }
        return true
    }

    internal fun callOutProblem(): String? = when {
        echoPhone == null -> "This Echo Show is not set up for phone calls."
        echoPhone?.line?.connected != true -> "The iPhone is not connected for calls. It has to be near, with Bluetooth on."
        _state.value.phoneCalls.busy -> "The owner is on the phone already."
        else -> null
    }

    /** Ends the conversation with Muse and calls [digits] through the owner's phone. */
    internal fun placeCall(digits: String) {
        scope.launch {
            // Muse gets the command's answer first.
            delay(CALL_OUT_DELAY_MS)
            if (isCallActive) hangupCall("phone_calling")
            echoPhone?.line?.dial(digits)
        }
    }

    /** Opens the card that records someone saying the wake word; false while anything else has the microphone. */
    internal fun recordVoice(person: String, phrases: List<String>, count: Int): Boolean {
        if (!readyToRecordVoice() || !Regex("[a-z0-9]{1,20}").matches(person)) return false
        rest.end()
        return VoiceRecorder.enrollment.begin(person, phrases, count)
    }

    internal fun recordVoice(lines: List<VoiceEnrollment.Line>): Boolean {
        if (!readyToRecordVoice()) return false
        rest.end()
        return VoiceRecorder.enrollment.begin(lines)
    }

    /** Nothing else wants the microphone or the screen. */
    internal fun readyToRecordVoice(): Boolean = _state.value.let { s ->
        !isCallActive && _state.value.callPhase == CallPhase.IDLE && !s.museCalling && !MuseVoice.playing && !s.phoneCalls.busy && s.hasMicPermission && s.effectiveStage == ScreenStage.STANDBY
    }

    /** A message with a file to the chat this Echo Show talks in. */
    internal suspend fun sendToChat(text: String, mime: String, name: String, bytes: ByteArray) {
        val session = link.control?.session ?: throw java.io.IOException("not connected to Muse")
        ChatFile.send(session, _state.value.chats?.threadId, text, mime, name, bytes)
    }

    /** The iPhone's notifications tell of its calls. */
    internal fun onPhoneCalls(calls: PhoneCalls) = onNoticedCalls(calls)

    /** The phone's calls changed, whichever way they were noticed. */
    private fun followCalls(calls: PhoneCalls) {
        if (calls == _state.value.phoneCalls) return
        _state.update { it.copy(phoneCalls = calls) }
        PhoneNotices.setRinging(calls.ringing != null)
        if (calls.busy) VoiceRecorder.enrollment.end()
        phoneQuiet?.follow(calls.busy)
        // The phone call is the owner's: Muse stops, and the room's microphone stops sending. Not when the
        // call is held for this conversation, unless another one rings.
        if (calls.busy && !(aside.on && calls.ringing == null)) {
            if (isCallActive) {
                Log.i(TAG, "phone call; ending the conversation")
                hangupCall("phone_ringing")
            }
            // Nor does a voice Muse sent talk over the call.
            stopVoice()
        }
    }

    fun phoneAddress(): String? = synchronized(phoneGate) { phoneGate.address }

    /** The phone the owner set for talk is not connected. */
    private fun phoneBlocksTalk(): Boolean = synchronized(phoneGate) { phoneGate.blocksTalk }

    internal fun phoneConnected(): Boolean = synchronized(phoneGate) { phoneGate.connected }

    /** How strong the set iPhone's signal is, in dBm; null when it is not connected. */
    internal suspend fun phoneSignal(): Int? = signal?.read()

    /** Makes sure there is a signal to read, if the iPhone answers within a few seconds. */
    internal suspend fun reachPhone() { signal?.reach() }

    /** The iPhone notice link's state and its last events, for dumpsys. */
    fun ancsDump(): List<String> = ancs?.dump().orEmpty() + listOfNotNull(signal?.dump())

    /** Devices bonded to the Echo Show, for the "talk only while this phone is connected" choice. */
    fun bondedPhones(): List<BondedPhone> = phoneWatcher?.bonded().orEmpty()

    /** The switch: talk only while the set device is connected. */
    fun setPhoneRequired(on: Boolean) {
        callPrefs()?.edit()?.putBoolean("phone_required", on)?.apply()
        applyPhoneRequired(on)
    }

    private fun applyPhoneRequired(on: Boolean) {
        synchronized(phoneGate) { phoneGate.enabled = on }
        _state.update { it.copy(phoneRequired = on) }
    }

    /** Reach out to the set device while it is away. Works only for a system (privileged) install. */
    fun setPhoneAutoConnect(on: Boolean) {
        callPrefs()?.edit()?.putBoolean("phone_auto_connect", on)?.apply()
        applyPhoneAutoConnect(on)
    }

    private fun applyPhoneAutoConnect(on: Boolean) {
        synchronized(phoneGate) { phoneGate.autoConnect = on }
        _state.update { it.copy(phoneAutoConnect = on, phoneCanReach = canReachPhone()) }
    }

    /** Android lets only a privileged app ask a device to connect. */
    fun canReachPhone(): Boolean = appContext?.checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") ==
        android.content.pm.PackageManager.PERMISSION_GRANTED

    /** The device the switch waits for; null clears it. */
    fun setPhone(phone: BondedPhone?) {
        callPrefs()?.edit()?.apply {
            if (phone == null) remove("phone_address").remove("phone_name")
            else putString("phone_address", phone.address).putString("phone_name", phone.name)
        }?.apply()
        applyPhone(phone?.address, phone?.name)
    }

    private fun applyPhone(address: String?, name: String?) {
        val connected = address != null && phoneWatcher?.isConnected(address) == true
        synchronized(phoneGate) { phoneGate.choose(address, connected) }
        _state.update { it.copy(phoneName = if (address == null) "" else name ?: address, phoneConnected = connected) }
        echoPhone?.line?.chosenChanged()
        followPhone()
    }

    internal fun onPhoneConnection(address: String?, connected: Boolean) {
        val away = synchronized(phoneGate) {
            if (address == null) phoneGate.onBluetoothOff() else phoneGate.onConnection(address, connected)
        }
        _state.update { it.copy(phoneConnected = synchronized(phoneGate) { phoneGate.connected }) }
        followPhone()
        if (away) {
            Log.i(TAG, "phone disconnected; talk is off until it connects again")
            hangupCall("phone_away")
        }
    }

    fun setWakeSensitivity(next: WakeSensitivity) {
        if (_state.value.wakeSensitivity == next) return
        callPrefs()?.edit()?.putString("wake_sensitivity", next.name)?.apply()
        _state.update { it.copy(wakeSensitivity = next) }
        capture.restartAudioLoop()
    }

    /** The owner chose what wakes Muse; false when their own word is not there. */
    internal fun useOwnWakeWord(own: Boolean): Boolean {
        if (WakeWords.state.value.useOwn == own) return true
        if (!WakeWords.use(own)) return false
        capture.restartAudioLoop()
        return true
    }

    /** The owner pressed for it: [bytes] is the wake word from now on. */
    internal fun replaceOwnWakeWord(bytes: ByteArray) {
        WakeWords.install(bytes)
        WakeWords.use(true)
        capture.restartAudioLoop()
    }

    /** Deletes the learned word; "Hey Muse" listens again. */
    internal fun deleteOwnWakeWord() {
        WakeWords.delete()
        capture.restartAudioLoop()
    }

    fun startBlePairing(timeoutSec: Int = 600, force: Boolean = false) {
        val ctx = appContext ?: return
        val st = store ?: return
        stopBlePairing()

        val server = AndroidBlePairingServer(
            context = ctx,
            store = st,
            onStatusUpdate = { msg ->
                _state.update { it.copy(pairingStatusText = msg) }
            },
            onProvisionCommitted = {
                handleProvisionCommitted()
            },
            onPairedSuccess = { saved ->
                handlePairingCompleted(expectedOwnerKey = saved.pairingId)
            },
            onClosed = ::handleBleServerClosed,
        )
        try {
            val ident: GadgetIdentity = server.start(timeoutSec, force = force)
            bleServer = server
            _state.update {
                it.copy(
                    bleName = ident.bleName,
                    pairingWindowOpen = true,
                    pairingRemainingSec = timeoutSec,
                    pairingStatusText = s(R.string.ble_starting, "Starting BLE advertising…"),
                )
            }
            pairingCountdownJob?.cancel()
            pairingCountdownJob = scope.launch {
                var rem = timeoutSec
                while (rem > 0 && isActive && _state.value.pairingWindowOpen) {
                    delay(1000L)
                    rem -= 1
                    _state.update { s -> if (s.pairingWindowOpen) s.copy(pairingRemainingSec = rem) else s }
                }
            }
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    pairingWindowOpen = false,
                    pairingStatusText = sf(R.string.ble_start_error, "BLE start error: %1\$s", e.message ?: e.javaClass.simpleName),
                )
            }
        }
    }

    internal fun handleBleServerClosed(reason: String) {
        pairingCountdownJob?.cancel()
        _state.update {
            it.copy(
                pairingWindowOpen = false,
                pairingRemainingSec = 0,
                pairingStatusText = if (reason.isNotEmpty()) reason else it.pairingStatusText,
            )
        }
    }

    fun stopBlePairing() {
        pairingCountdownJob?.cancel()
        bleServer?.stop()
        bleServer = null
        _state.update { it.copy(pairingWindowOpen = false, pairingRemainingSec = 0) }
    }

    internal fun pendingEndCallsFor(ownerKey: String, vmId: String) = endCalls.snapshot(ownerKey, vmId)

    private fun evictStaleOwnerResources(newOwnerKey: String) {
        endCalls.retainOwner(newOwnerKey)
        val linkOwner = link.control?.ownerKey.orEmpty()
        if (newOwnerKey.isEmpty() || (linkOwner.isNotEmpty() && linkOwner != newOwnerKey)) {
            closeSoundPlayer()
        }
        avatars.keepOnly(newOwnerKey)
        if (isCallActive && calls.ownerKey != newOwnerKey) {
            hangupCall("owner_switched")
        }
        val liveOwner = store?.loadPairing()?.pairingId ?: newOwnerKey
        val cachedOwner = links.cachedVmTarget?.ownerKey
        val prewarmOwner = links.owner
        if (liveOwner.isEmpty() ||
            (cachedOwner != null && cachedOwner != liveOwner) ||
            (prewarmOwner != null && prewarmOwner != liveOwner)
        ) {
            links.clearPrewarmedVoiceLink(clearVmCache = true)
        }
    }

    internal fun handleProvisionCommitted() {
        val ownerKey = store?.loadPairing()?.pairingId ?: return
        evictStaleOwnerResources(ownerKey)
        link.dropStale()
        refreshStateFromDisk()
        if (store?.matchesPairing(ownerKey) != true) return
        if (!link.isLive(ownerKey)) link.connectNewOwner(ownerKey)
    }

    internal fun handlePairingCompleted(expectedOwnerKey: String? = null) {
        val st = store
        val current = st?.loadPairing() ?: return
        val ownerKey = current.pairingId
        if (ownerKey.isEmpty() || (expectedOwnerKey != null && expectedOwnerKey != ownerKey)) return
        evictStaleOwnerResources(ownerKey)
        link.dropStale()
        refreshStateFromDisk()
        if (!st.matchesPairing(ownerKey)) return
        _state.update { prev ->
            if (!prev.isPaired || prev.pairedOwnerKey != ownerKey || !st.matchesPairing(ownerKey)) {
                prev
            } else {
                prev.copy(
                    pairingWindowOpen = false,
                    pairingRemainingSec = 0,
                    setupOverrideStep = 3,
                    errorSeverity = ErrorSeverity.NONE,
                    errorMessage = "",
                )
            }
        }
        if (!st.matchesPairing(ownerKey)) return
        if (!link.isLive(ownerKey)) link.connectNewOwner(ownerKey)
    }

    private var previewStream: Job? = null
    /** What the samples stand in for, to put back at "reset". */
    private var previewFace: io.github.muserooms.phone.CallFace? = null
    private var previewMuseName: String? = null
    private var previewVideo: Boolean? = null

    private fun previewSamples() = PreviewSamples.of(appContext?.resources?.configuration?.locales?.get(0) ?: java.util.Locale.ENGLISH)

    fun applyUiPreview(mode: String) {
        previewStream?.cancel()
        BluetoothMusic.previewForUi(previewSamples().takeIf { mode == "now_playing" })
        when (mode) {
            "streaming" -> {
                // Words arrive a few characters at a time, as in a real reply, to check the captions move.
                val user = "${USER_LINE}今日の予定を教えて\n\n"
                val reply = "おはようございます。今日の東京は晴れで、最高気温は14度です。10時から設計レビュー、" +
                    "午後は資料の見直しがあります。夕方から少し冷えるので、上着があると安心です。" +
                    "ほかに確かめたいことはありますか？"
                _state.update { it.copy(callPhase = CallPhase.SPEAKING, transcriptText = user) }
                previewStream = scope.launch {
                    var i = 0
                    while (i < reply.length) {
                        i = (i + 3).coerceAtMost(reply.length)
                        val text = user + reply.substring(0, i)
                        _state.update { it.copy(transcriptText = text) }
                        delay(90L)
                    }
                }
            }
            "standby" -> {
                hangupCall("ui_preview")
                _state.update {
                    it.copy(
                        hasSdkToken = true,
                        isPaired = true,
                        linkConnected = true,
                        linkStatusText = sf(R.string.status_connected, "%1\$s connected", "Muse"),
                        callPhase = CallPhase.IDLE,
                        hangupSeconds = 0,
                        setupOverrideStep = null,
                        errorSeverity = ErrorSeverity.NONE,
                    )
                }
            }
            "speaking" -> _state.update {
                it.copy(
                    callPhase = CallPhase.SPEAKING,
                    transcriptText = s(R.string.preview_transcript, "Good morning. It's sunny today with a high of 14°C. You have a design review scheduled at 10:00 AM. Are there any notes or items you'd like to prepare?"),
                )
            }
            // One setup screen as it looks (1 token, 2 pairing, 3 passcode, 4 done); "reset" or its
            // close button leaves it. Nothing is started: pairing waits for its button.
            "setup1", "setup2", "setup3", "setup4" -> _state.update { it.copy(setupOverrideStep = mode.last().digitToInt()) }
            "suspended" -> _state.update { it.copy(suspendedVmId = "preview") }
            // For a look at the offline mark; the next link event or a restart puts the real state back.
            "offline" -> _state.update { it.copy(linkConnected = false) }
            "warning" -> _state.update { it.copy(errorSeverity = ErrorSeverity.NETWORK_WARNING, errorMessage = "preview") }
            // The card shows only with no standby notice, as it does while a phone plays music; the
            // gate itself is untouched, and "reset" shows the real connection again.
            "now_playing" -> _state.update { it.copy(phoneConnected = true) }
            "unsuspended" -> _state.update { if (it.suspendedVmId == "preview") it.copy(suspendedVmId = null) else it }
            "conversation" -> _state.update {
                it.copy(
                    callPhase = CallPhase.LISTENING,
                    transcriptText = previewSamples().run { "$USER_LINE$question\n\n$answer\n\n$USER_LINE$remark" },
                )
            }
            // The conversation as a video call before its picture comes; with "conversation" for the words.
            "video_call" -> {
                if (previewVideo == null) previewVideo = _state.value.videoCallEnabled
                _state.update { it.copy(videoCallEnabled = true, callPhase = CallPhase.SPEAKING) }
            }
            // A fixed time and a plain name for screenshots; "reset" shows the real ones again.
            "clock" -> {
                if (previewMuseName == null) previewMuseName = _state.value.museName
                _state.update { it.copy(previewTime = java.time.LocalDateTime.of(2026, 12, 12, 10, 8), museName = "Muse") }
            }
            "phone_ringing", "phone_calling", "phone_talking" -> {
                val face = CallSamples.face(mode, previewSamples())
                _state.update { if (it.callFace == null || it.callFace === previewFace) it.copy(callFace = face) else it }
                previewFace = face
            }
            "muse_calling", "muse_unclear" -> _state.update {
                it.copy(museCalling = true, museUnclear = mode == "muse_unclear", museCallTopic = previewSamples().topic)
            }
            "speaking-long" -> _state.update {
                it.copy(
                    callPhase = CallPhase.SPEAKING,
                    transcriptText = "${USER_LINE}今日の予定を教えて\n\n" +
                        "おはようございます。今日の東京は晴れで、最高気温は14度です。\n\n" +
                        "${USER_LINE}設計レビューの資料はどれが最新？\n\n" +
                        "10時からの設計レビューの資料は、昨日の夜に共有されたものが最新です。気になる点を3つまとめておきました。\n\n" +
                        "1つ目は画面遷移の数、2つ目はエラー時の表示、3つ目はリリース日程です。順番に説明しましょうか？",
                )
            }
            "thinking" -> _state.update { it.copy(callPhase = CallPhase.THINKING, transcriptText = "") }
            "connecting" -> _state.update { it.copy(callPhase = CallPhase.CONNECTING, transcriptText = "") }
            "listening" -> _state.update {
                it.copy(
                    callPhase = CallPhase.LISTENING,
                    transcriptText = "",
                    micRms = 1100,
                )
            }
            "pinned" -> _state.update { it.copy(pinnedNotice = "📰 朝のニュース 12/27(日) 晴れ 7℃/-3℃。朝は冷え込みます。年末の交通情報と、今日の主な出来事をまとめました。") }
            "unpin" -> _state.update { it.copy(pinnedNotice = savedPinned(it.pairedOwnerKey)) }
            "countdown" -> _state.update {
                it.copy(callPhase = CallPhase.LISTENING, transcriptText = "", micRms = 0, hangupSeconds = 5)
            }
            "reset" -> {
                hangupCall("ui_preview")
                val face = previewFace.also { previewFace = null }
                val name = previewMuseName.also { previewMuseName = null }
                val video = previewVideo.also { previewVideo = null }
                _state.update {
                    it.copy(
                        callFace = it.callFace.takeIf { now -> now !== face },
                        museName = name ?: it.museName,
                        videoCallEnabled = video ?: it.videoCallEnabled,
                        museCalling = false,
                        museUnclear = false,
                        museCallTopic = "",
                        previewTime = null,
                        callPhase = CallPhase.IDLE,
                        hangupSeconds = 0,
                        transcriptText = "",
                        setupOverrideStep = null,
                        errorSeverity = ErrorSeverity.NONE,
                        errorMessage = "",
                        phoneConnected = synchronized(phoneGate) { phoneGate.connected },
                    )
                }
                refreshStateFromDisk()
            }
        }
    }

    /** Starts a conversation with Muse, see [Conversation.start]; false when none can start now. */
    fun startVoiceCall(threadId: String? = null, wakeGeneration: Long? = null, greeting: Boolean = false, answering: Boolean = false, inPhoneCall: Boolean = false): Boolean =
        conversation.start(threadId, wakeGeneration, greeting, answering, inPhoneCall)

    /** Muse ran [name], see [QuickRequests.museRan]. */
    internal fun museRanQuick(name: String) = quick.museRan(name)

    fun bargeInCall() = conversation.bargeIn()

    fun hangupCall(reason: String = "user_hangup", expectedCall: Long? = null, chime: Boolean = true): Unit =
        conversation.hangUp(reason, expectedCall, chime)

    private fun resumeAfterCall(delayMs: Long) {
        if (_state.value.isPaired && _state.value.linkConnected) {
            links.ensurePrewarmedVoiceLink(delayMs = delayMs)
            avatars.fetch(delayMs = 1_500L)
        }
    }

    internal fun enqueuePendingEndCall(ownerKey: String, vmId: String, callId: String, bodyBytes: ByteArray, autoFlush: Boolean = true) =
        endCalls.enqueue(ownerKey, vmId, callId, bodyBytes, autoFlush)

    private fun ensureBackgroundLoops() {
        link.ensureService()
        avatars.ensureLoop()
        notices.ensureLoop()
        ensurePhoneReachLoop()
        if (_state.value.hasMicPermission) {
            capture.ensureAudioLoop()
        }
    }

    private var phoneReachJob: Job? = null

    /**
     * With the owner's "connect automatically" on, the Echo Show asks the set device to connect every
     * so often while it is away. An iPhone that turns Bluetooth back on or comes home does not always
     * connect to the Echo Show by itself. Android allows this only for a privileged (system) install.
     */
    private fun ensurePhoneReachLoop() {
        if (phoneReachJob?.isActive == true) return
        phoneReachJob = scope.launch {
            var lastTaken: Boolean? = null
            delay(PHONE_REACH_FIRST_MS)
            while (isActive) {
                oneRound(TAG, "reaching out to the phone") {
                    val target = synchronized(phoneGate) { phoneGate.address?.takeIf { phoneGate.autoConnect && !phoneGate.connected } }
                    if (target != null) {
                        val taken = phoneWatcher?.connect(target) == true
                        if (taken != lastTaken) Log.i(TAG, "reaching out to the phone: ${if (taken) "asked" else "not possible"}")
                        lastTaken = taken
                    } else {
                        lastTaken = null
                    }
                }
                delay(PHONE_REACH_EVERY_MS)
            }
        }
    }

    fun sendNoticeNow(n: NoticeControls.Notice) = notices.sendNow(n)

    fun setResting(on: Boolean, listens: Boolean = false) = rest.set(on, listens)

    fun reconnectNow() = link.reconnectNow()

    internal fun handleAuthUnpaired(hangupReason: String, message: String) {
        val st = store
        val stillPaired = st?.loadPairing() != null
        if (!stillPaired) {
            stopBlePairing()
            closeSoundPlayer()
            link.forget()
            val baseDir = storeDir ?: appContext?.let { File(it.filesDir, "musegadget") }
            if (st != null) {
                endCalls.retainOwner("")
                if (baseDir != null) {
                    AvatarSync.reconcileAndLoadCache(baseDir) { st.loadPairing()?.pairingId ?: "" }
                }
            } else {
                endCalls.clear()
                if (baseDir != null) AvatarSync.clearCache(baseDir)
            }
            links.clearPrewarmedVoiceLink(clearVmCache = true)
            avatars.forget()
            hangupCall(hangupReason)
        }
        refreshStateFromDisk()
        _state.update { s ->
            if (s.isPaired || st?.loadPairing() != null) s else s.copy(
                pairedOwnerKey = "",
                chats = ChatTargets(),
                activeChatName = "",
                pairedUsername = "",
                linkConnected = false,
                linkStatusText = s(R.string.status_unpaired, "Unpaired"),
                avatarAssets = AvatarAssets(),
                museName = "Muse",
                pinnedNotice = "",
                transcriptText = "",
                setupOverrideStep = if (s.hasSdkToken) 2 else 1,
                errorSeverity = ErrorSeverity.AUTH_REQUIRED,
                pairingStatusText = message,
                errorMessage = message,
            )
        }
    }

    internal fun levelForPercent(percent: Int, max: Int): Int = (percent * max / 100.0).roundToInt()

    internal fun buildDeviceDescription(nodeId: String): DeviceDescription =
        DeviceDescription(
            nodeId = nodeId,
            displayName = "Echo Show 5",
            version = MuseApi.APP_VERSION,
            modelId = "echo-show-5-cronos",
            modelName = "Amazon Echo Show 5 1st Gen",
            guide = deviceGuide(s(R.string.chat_first_message, ChatTargets.FIRST_MESSAGE)),
        )

    private val chat = ChatController(
        _state, { store?.matchesPairing(it) == true }, { link.control?.session },
        { storeDir }, ::mainChatNames, ::s,
    )

    internal suspend fun changeChat(
        owner: String,
        name: String,
        action: ChatAction,
        session: LinkSession? = link.control?.session,
    ): ChatTargets = chat.changeChat(owner, name, action, session)

    private fun chatCommands(session: LinkSession, owner: String): List<Command> {
        val firstMsg = s(R.string.chat_first_message, ChatTargets.FIRST_MESSAGE)
        val name = Parameter(JsonType.STRING, "Exact local chat name, up to 32 characters.")
        fun status(chats: ChatTargets): JSONObject {
            val state = _state.value
            return JSONObject().put("next", chats.selected)
                .put("active", if (state.callPhase == CallPhase.IDLE) JSONObject.NULL else state.activeChatName)
        }
        return listOf(
            Command(
                "chat.current",
                "Get the active and next voice and video call destinations on MuseRooms, including side chats.",
            ) {
                status(chat.chatsFor(owner, session))
            },
            Command(
                "chat.list",
                "List main and side chats available for voice and video calls on this MuseRooms. Check before creating or switching.",
            ) {
                val chats = chat.chatsFor(owner, session)
                status(chats).put("names", JSONArray(listOf(ChatTargets.MAIN) + chats.threads.keys))
            },
            Command(
                "chat.switch",
                "Select a listed side chat or Main for future voice and video calls on MuseRooms. The current call stays in place.",
                required = mapOf("name" to name),
            ) {
                status(changeChat(owner, it.getString("name"), ChatAction.SELECT, session))
            },
            Command(
                "chat.create",
                "Create a side chat for voice and video calls on MuseRooms. " +
                    "Set select=true to use it from the next call. " +
                    "Ask permission before sending \"$firstMsg\" to a new chat. Never retry automatically.",
                required = mapOf(
                    "name" to name,
                    "select" to Parameter(JsonType.BOOLEAN, "Use for future calls if true."),
                    "confirmed" to Parameter(JsonType.BOOLEAN, "User confirmed sending the initial message."),
                ),
            ) {
                if (!it.getBoolean("confirmed")) throw CommandFailure("confirmation_required", s(R.string.chat_error_confirmation_required, "Confirmation is required before creating a chat."))
                val action = if (it.getBoolean("select")) ChatAction.CREATE_AND_SELECT else ChatAction.CREATE
                status(changeChat(owner, it.getString("name"), action, session))
            },
        )
    }

    internal fun buildDeviceCommands(
        session: LinkSession,
        ownerKey: String,
        player: SoundPlayer,
    ): List<Command> {
        // Each command first checks that the pairing it was registered for still holds.
        val stillPaired: () -> Unit = {
            if (store?.matchesPairing(ownerKey) != true) throw CommandFailure("unpaired", "This Muse is not paired with the device")
        }
        suspend fun invokeGuarded(cmdName: String, params: JSONObject): JSONObject {
            stillPaired()
            return dispatchDeviceCommand(cmdName, params, ownerKey)
        }
        val percentParam = mapOf(
            "percent" to Parameter(JsonType.INTEGER, "Absolute percentage from 0 to 100 inclusive."),
        )
        return listOf(
            session.soundPlayCommand(player),
            Command(
                name = "sound.speak",
                description = "Tell the owner something in the room, with no conversation after: play an MP3 of your voice made with your TTS, up to 512 KiB and 30 seconds. You are shown talking while it plays. To talk with them, use muserooms.call; for music and other sounds, sound.play. Before you speak up on your own you can check phone.nearby; whether to speak only when the owner is near is up to the two of you (muserooms.guide phone).",
                required = mapOf("path" to Parameter(JsonType.STRING, "MP3 path on the VM, e.g. workspace/chime.mp3")),
                timeoutMs = 55_000L,
            ) { params ->
                stillPaired()
                speak(session, params.optString("path", ""))
            },
            Command(
                name = "muserooms.guide",
                description = "Read the detailed guide for one Echo Show feature: scene, widgets, notices, browser, phone or wakeword.",
                required = mapOf("topic" to Parameter(JsonType.STRING, "scene, widgets, notices, browser, phone or wakeword.")),
            ) { params ->
                val topic = params.optString("topic", "").trim().lowercase()
                val text = Features.guide(topic) ?: throw CommandFailure("invalid_params", "topic is one of ${Features.topics.joinToString()}")
                JSONObject().put("topic", topic).put("guide", text.trim())
            },
            Command(
                name = "muserooms.health",
                description = "Report muse-gadget-android sdk_version, uptime, JVM memory usage, and Hey Muse wake-word status on Echo Show 5.",
            ) { params -> invokeGuarded("muserooms.health", params) },
            Command(
                name = "muserooms.update",
                description = "The MuseRooms app version, whether a newer one is out on GitHub, and the automatic update time. With install=true, updates now: it installs after this call ends, then the app restarts. Install only when the owner asks. What each version changed is in muserooms.history. GitHub is asked at most once a minute; asked again sooner, this gives the last answer.",
                optional = mapOf("install" to Parameter(JsonType.BOOLEAN, "true to update now (the owner asked).")),
                timeoutMs = 60_000L,
            ) { params ->
                val found = AppUpdater.check()
                val result = JSONObject()
                    .put("current", io.github.muserooms.BuildConfig.VERSION_NAME).put("current_date", io.github.muserooms.BuildConfig.BUILD_DATE)
                    .put("available", found?.version ?: JSONObject.NULL).put("available_date", found?.date ?: JSONObject.NULL)
                    .put("automatic", if (AppUpdater.autoOn.value) "daily at %d:00".format(AppUpdater.autoHour.value) else "off")
                if (params.optBoolean("install", false)) {
                    if (found == null) return@Command result.put("installing", false).put("note", "already the latest version")
                    if (!AppUpdater.canUpdate()) throw CommandFailure("unavailable", "This build cannot update itself (only the release APK installed as the device owner can)")
                    updateAppAsync()
                    result.put("installing", true).put("note", "installs when this call ends; the app then restarts")
                }
                result
            },
            Command(
                name = "muserooms.history",
                description = "What each version of MuseRooms changed, newest first: version, date and changes, each with what it is for the owner and the commands you do it with. current is the version on this Echo Show. next_version (次のバージョン) is what this Echo Show has beyond current, not released yet; its in_development works here too, but is still being made and tested. Include both when the owner asks what is new or what is being made. Use it for 何が新しくなった？, 開発中の機能は？, いつからできるの？ or 前のバージョンと何が違う？, and to know which features are there. Tell the owner only the few that matter, in your own words, without command names.",
                optional = mapOf(
                    "version" to Parameter(JsonType.STRING, "Only this version, e.g. 0.3.0, or next for next_version."),
                    "since" to Parameter(JsonType.STRING, "Only the versions after this one, e.g. the one you knew before."),
                ),
            ) { params ->
                val ctx = appContext ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
                WhatsNew.json(WhatsNew.read(ctx), io.github.muserooms.BuildConfig.VERSION_NAME, params.optString("version").trim(), params.optString("since").trim(), takesCalls = echoPhone != null)
            },
            Command(
                name = "display.card",
                description = "Pin or clear a short text note on the Echo Show 5 home screen. It shows as a memo card at the front of the left widget stack until cleared. For richer or daily content (news, weather), make a widget and a notice instead (muserooms.guide topics widgets, notices).",
                required = mapOf(
                    "text" to Parameter(JsonType.STRING, "Note text to pin on screen, or empty string to clear."),
                ),
            ) { params -> invokeGuarded("display.card", params) },
            Command(
                name = "muserooms.call",
                description = "Call the owner on the Echo Show when you want to talk with them now, in a conversation (e.g. to go over what you made). To only tell them something, use sound.speak. " +
                    "Before you speak up on your own you can check phone.nearby; whether to speak only when the owner is near is up to the two of you (muserooms.guide phone). " +
                    "When you call, call out to them with what it is about, concisely, as a question they answer with yes or no: " +
                    "first make an MP3 with your TTS of that (動画できたよ。一緒に見る？). " +
                    "The conversation opens in the Echo Show's current chat (chat.current names it): write the same words there before calling, " +
                    "so its log starts from your call. Pass the MP3's path and the topic. The Echo Show rings and plays it, then listens about 15 seconds for the answer. " +
                    "Only a clear yes (いいよ, うん, はい, どうぞ) or the answer button starts the conversation; a no or silence ends the call. When the words say neither, the Echo Show asks for a yes or a no itself. " +
                    "This returns when they answer: accepted, declined, no_answer or unclear (neither a yes nor a no: do not take it as one). " +
                    "When accepted, the conversation is on (if they answered by voice, their yes is its first words): go on to your point, without asking again. " +
                    "Fails with busy during a conversation, a ringing phone, while the owner's phone is away, or when the owner has set the Echo Show to rest.",
                required = mapOf(
                    "path" to Parameter(JsonType.STRING, "MP3 path on the VM: your call to them, with what it is about, concisely, as a yes-or-no question."),
                    "topic" to Parameter(JsonType.STRING, "What it is about, a few words for the ring card (動画できた)."),
                ),
                timeoutMs = 120_000L,
            ) { params ->
                stillPaired()
                ring.call(sanitizeDisplayText(params.optString("topic", "")).trim().take(40)) { onlyIf -> speak(session, params.optString("path", ""), onlyIf) }
            },
            Command(
                name = "audio.set_volume",
                description = "Set media volume to the nearest supported step. Zero mutes playback.",
                required = percentParam,
            ) { params -> invokeGuarded("audio.set_volume", params) },
            Command(
                name = "display.set_brightness",
                description = "Set manual system brightness. Zero means minimum, not screen off. While the screen rests (auto dim) it stays dim until someone is back.",
                required = percentParam,
            ) { params -> invokeGuarded("display.set_brightness", params) },
        ) + chatCommands(session, ownerKey) + FeatureScope(session, stillPaired) { appContext }.let { scope -> Features.all.flatMap { it.commands(scope) } } +
            MediaControls.descriptions.map { (name, description) ->
            Command(name = name, description = description, required = MediaControls.required[name].orEmpty()) { params ->
                invokeGuarded(name, params)
            }
        }
    }

    internal suspend fun dispatchDeviceCommand(name: String, params: JSONObject, ownerKey: String): JSONObject {
        MuseBusy.mark()
        if (commandPermissions.isPending(name, ownerKey, SystemClock.elapsedRealtime())) {
            throw CommandPermissions.pendingError()
        }
        return try {
            executeDeviceCommand(name, params, ownerKey).also { museRanQuick(name) }
        } catch (e: CommandFailure) {
            if (e.code != CommandPermissions.REQUIRED) throw e
            val requested = withContext(Dispatchers.Main.immediate) {
                if (store?.matchesPairing(ownerKey) != true) {
                    CommandFailure("unpaired", "This Muse is not paired with the device")
                } else {
                    commandPermissions.request(name, params, ownerKey, SystemClock.elapsedRealtime())
                }
            }
            throw requested
        }
    }

    private val deviceCommands = DeviceCommandHandler(_state, { store }, { appContext }, ::closeSoundPlayer, ::savePinned)

    /** One the device runs itself, for a quick action. */
    private fun runQuickCommand(name: String, params: JSONObject, ownerKey: String) { deviceCommands.executeDeviceCommand(name, params, ownerKey, quick = true) }

    internal fun executeDeviceCommand(
        name: String,
        params: JSONObject,
        ownerKey: String? = null,
    ): JSONObject = deviceCommands.executeDeviceCommand(name, params, ownerKey)

}

