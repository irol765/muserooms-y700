package io.github.muserooms.service

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.music.BluetoothMusic
import io.github.muserooms.notice.AncsClient
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.CallEar
import io.github.muserooms.phone.EchoPhone
import io.github.muserooms.phone.MicLoan
import io.github.muserooms.phone.OwnerWakeEar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * All of the owner's phone: which one it is ([chosen]), its calls ([calls]) and their recordings ([recordings]), with the
 * parts of the device they run on, which are made when the app starts ([start]). The rest of the app is in [Room].
 */
internal class OwnerPhone(
    scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val context: () -> Context?,
    /** The device's own settings for calls. */
    private val prefs: () -> SharedPreferences?,
    private val mic: MicLoan,
    private val room: Room,
) {
    /** The conversation with Muse, as the phone needs it. */
    interface Room {
        val inTalk: Boolean
        /** Starts one inside a phone call. */
        fun startTalk(): Boolean
        fun hangUp(reason: String, expectedCall: Long? = null)
        /** Stops Muse's recorded voice. */
        fun stopVoice()
    }

    private var watcher: PhoneWatcher? = null
    /** Reads the set iPhone's ringing calls and notifications over Bluetooth (Apple's notification service). */
    private var ancs: AncsClient? = null
    private var signal: PhoneSignal? = null
    /** The music stays off while the owner is on the phone. */
    private var quiet: PhoneQuiet? = null
    /** Phone calls on the Echo Show itself, or null where it cannot carry their sound. */
    @Volatile var echo: EchoPhone? = null
        private set

    val calls = OwnerCalls(scope, _state, { echo?.let(::EchoLine) }, object : OwnerCalls.Room {
        override val inTalk get() = room.inTalk
        override fun startTalk() = room.startTalk()
        override fun hangUp(reason: String, expectedCall: Long?) = room.hangUp(reason, expectedCall)
        override fun stopVoice() = room.stopVoice()
        override fun quiet(busy: Boolean) { this@OwnerPhone.quiet?.follow(busy) }
    })
    val recordings = PhoneRecordings(scope, _state, prefs, context, { echo != null }, lost = { echo?.recording = false })
    val chosen = ChosenPhone(scope, _state, prefs, radio(), followers())

    /** Puts the calls on the screen too, once the app has a context. */
    private var onNoticed: (PhoneCalls) -> Unit = calls::follow

    val started: Boolean get() = watcher != null

    fun start(ctx: Context) {
        watcher = PhoneWatcher(ctx, chosen::onConnection).also { it.start() }
        PhoneNotices.initialize(ctx)
        val main = Handler(Looper.getMainLooper())
        val later: (Long, () -> Unit) -> Unit = { ms, step -> main.postDelayed(step, ms) }
        val sources = CallSources(_state, SystemClock::elapsedRealtime, System::currentTimeMillis, later,
            { echo?.recording == true }, PhoneNotices::recordCall, calls::follow)
        onNoticed = { calls -> main.post { sources.noticed(calls) } }
        echo = EchoPhone.install(ctx, mic, { chosen.address }, ::openEar, { _state.value.recordCalls }, recordings::openTape) { now, muted ->
            main.post { sources.line(now, muted) }
        }
        if (echo != null) recordings.keepClearing(ctx)
        quiet = prefs()?.let { prefs -> PhoneQuiet(PhoneQuietSpeaker(ctx, prefs), later).also { it.recover() } }
        signal = PhoneSignal(ctx,
            busy = { echo?.line?.inCall == true || BluetoothMusic.state.value.let { it.active && it.playback == "playing" } },
            onLink = { ancs?.onLeLink() })
        ancs = AncsClient(ctx, ::onNoticedCalls, PhoneNotices::add, PhoneNotices::remove, { n -> main.post { sources.seen(n) } },
            wantsNews = PhoneNotices::wanted, leUp = { signal?.up == true })
        chosen.restore()
        recordings.restore()
    }

    /** The iPhone's notifications tell of its calls. */
    fun onNoticedCalls(calls: PhoneCalls) = onNoticed(calls)

    private fun openEar(): CallEar =
        OwnerWakeEar({ WakeWords.open(_state.value.wakeSensitivity) }, onWake = {
            CallDiagnostics.note("wake heard in a phone call")
            calls.talkInCall()
        }) { Log.i("MuseRoomsCall", it) }

    /** Devices bonded to the Echo Show, for the "talk only while this phone is connected" choice. */
    fun bonded(): List<BondedPhone> = watcher?.bonded().orEmpty()

    /** Android lets only a privileged app ask a device to connect. */
    fun canReach(): Boolean = context()?.checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED

    /** How strong the set iPhone's signal is, in dBm; null when it is not connected. */
    suspend fun readSignal(): Int? = signal?.read()

    /** Makes sure there is a signal to read, if the iPhone answers within a few seconds. */
    suspend fun reach() { signal?.reach() }

    /** The iPhone notice link's state and its last events, for dumpsys. */
    fun dump(): List<String> = ancs?.dump().orEmpty() + listOfNotNull(signal?.dump())

    private fun radio() = object : ChosenPhone.Radio {
        override fun isConnected(address: String) = watcher?.isConnected(address) == true
        override fun connect(address: String) = watcher?.connect(address) == true
        override val mayConnect get() = canReach()
    }

    private fun followers() = object : ChosenPhone.Room {
        override fun chosenChanged() { echo?.line?.chosenChanged() }
        override fun follow(address: String?, connected: Boolean) {
            ancs?.follow(address, connected)
            signal?.follow(address, connected)
            if (!connected) PhoneNotices.clear()
        }
        override fun wentAway() = room.hangUp("phone_away")
    }

    private class EchoLine(private val phone: EchoPhone) : OwnerCalls.Line {
        override val connected get() = phone.line.connected
        override val talking get() = phone.talking
        override var held by phone::held
        override fun dial(digits: String) = phone.line.dial(digits)
        override fun hangUp() = phone.line.hangUp()
    }
}
