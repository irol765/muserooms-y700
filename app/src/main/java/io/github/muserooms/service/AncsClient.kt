package io.github.muserooms.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.UUID

/**
 * Apple Notification Center Service: what an iPhone tells a paired accessory about its notifications.
 * MuseRooms shows ringing calls and, if the owner allows, other notifications. Pure parsing;
 * [AncsClient] does the Bluetooth.
 */
internal object Ancs {
    const val EVENT_ADDED = 0
    const val EVENT_REMOVED = 2
    const val FLAG_SILENT = 0x01
    const val FLAG_PRE_EXISTING = 0x04
    const val CATEGORY_INCOMING_CALL = 1
    const val CATEGORY_MISSED_CALL = 2
    /** Active call: an answered one, or one made from the phone. The Phone app sends it until the call ends. */
    const val CATEGORY_ACTIVE_CALL = 12
    const val PHONE_APP = "com.apple.mobilephone"
    private const val CMD_NOTIFICATION = 0
    private const val CMD_APP = 1
    private const val ATTR_APP = 0
    private const val ATTR_TITLE = 1
    private const val ATTR_SUBTITLE = 2
    private const val ATTR_MESSAGE = 3
    private const val ATTR_DATE = 5
    private const val APP_NAME = 0
    const val TITLE_MAX = 64
    const val SUBTITLE_MAX = 64
    /** As much of the message as the phone will send, for Muse to read later. */
    const val MESSAGE_MAX = 500

    data class Event(val id: Int, val flags: Int, val category: Int, val uid: Int)

    fun event(v: ByteArray): Event? {
        if (v.size < 8) return null
        return Event(v[0].toInt() and 0xff, v[1].toInt() and 0xff, v[2].toInt() and 0xff, uid(v, 4))
    }

    private fun uid(v: ByteArray, at: Int) = (v[at].toInt() and 0xff) or ((v[at + 1].toInt() and 0xff) shl 8) or
        ((v[at + 2].toInt() and 0xff) shl 16) or ((v[at + 3].toInt() and 0xff) shl 24)

    /** Whether an added notification may be a call, worth asking about. */
    fun mayBeCall(category: Int) = category == CATEGORY_INCOMING_CALL || category == CATEGORY_ACTIVE_CALL

    /** Whether a notification of [category] is a call that rings, from the Phone app or another. */
    fun isRinging(category: Int) = category == CATEGORY_INCOMING_CALL

    /** Whether a notification of [category] from [app] is a call going on. */
    fun isTalking(category: Int, app: String) = category == CATEGORY_ACTIVE_CALL && app == PHONE_APP

    /** One like [isNews], but from before the link came up. */
    fun isEarlierNews(e: Event) = e.flags and FLAG_PRE_EXISTING != 0 && isNews(e.copy(flags = e.flags and FLAG_PRE_EXISTING.inv()))

    /** A new notification to show: not a call, not one the phone had already, not a silent one. */
    fun isNews(e: Event) = !mayBeCall(e.category) && e.category != CATEGORY_MISSED_CALL &&
        e.flags and (FLAG_PRE_EXISTING or FLAG_SILENT) == 0

    /**
     * GetNotificationAttributes for [uid]: everything the phone tells about it. The app, the title (the
     * caller, the sender), the subtitle, the message and the phone's own time for it.
     */
    fun askAttributes(uid: Int): ByteArray = byteArrayOf(
        CMD_NOTIFICATION.toByte(), uid.toByte(), (uid shr 8).toByte(), (uid shr 16).toByte(), (uid shr 24).toByte(),
        ATTR_APP.toByte(),
        ATTR_TITLE.toByte(), TITLE_MAX.toByte(), 0,
        ATTR_SUBTITLE.toByte(), SUBTITLE_MAX.toByte(), 0,
        ATTR_MESSAGE.toByte(), (MESSAGE_MAX and 0xff).toByte(), (MESSAGE_MAX shr 8).toByte(),
        ATTR_DATE.toByte(),
    )

    /** The first line of a message, without the spaces around it. */
    fun firstLine(message: String): String = message.trim().lineSequence().firstOrNull()?.trim().orEmpty()

    /** GetAppAttributes for [app]: its display name. */
    fun askAppName(app: String): ByteArray =
        byteArrayOf(CMD_APP.toByte()) + app.toByteArray(Charsets.UTF_8) + byteArrayOf(0, APP_NAME.toByte())

    sealed interface Reply
    data class Attributes(
        val uid: Int, val app: String, val title: String, val message: String,
        val subtitle: String = "",
        /** The phone's time for it, as it sends it: yyyyMMdd'T'HHmmSS in the phone's own zone. */
        val date: String = "",
    ) : Reply
    data class AppName(val app: String, val name: String) : Reply

    /**
     * Gathers an answer on the data source, which arrives split over several notifications when it
     * is longer than the link's packets. Returns it once every attribute asked for is in.
     */
    class Answer {
        private var buf = ByteArray(0)
        private var lastAt = 0L

        fun reset() { buf = ByteArray(0) }

        /**
         * [part] of an answer, arriving at [now] (ms). A part long after the last one starts a new
         * answer: the rest of an earlier one was lost, and it must not run into this one.
         */
        fun add(part: ByteArray, now: Long = 0L): Reply? {
            if (buf.isNotEmpty() && now - lastAt > PART_GAP_MS) reset()
            lastAt = now
            buf += part
            val reply = when (buf.firstOrNull()?.toInt()) {
                null -> return null
                CMD_NOTIFICATION -> notification()
                CMD_APP -> app()
                else -> { reset(); return null }
            }
            if (reply != null) reset()
            return reply
        }

        private fun notification(): Attributes? {
            if (buf.size < 5) return null
            val values = attributes(5, 5) ?: return null
            return Attributes(uid(buf, 1), values[ATTR_APP].orEmpty(), values[ATTR_TITLE].orEmpty(), values[ATTR_MESSAGE].orEmpty(),
                values[ATTR_SUBTITLE].orEmpty(), values[ATTR_DATE].orEmpty())
        }

        private fun app(): AppName? {
            val nul = (1 until buf.size).firstOrNull { buf[it].toInt() == 0 } ?: return null
            val values = attributes(nul + 1, 1) ?: return null
            return AppName(String(buf, 1, nul - 1, Charsets.UTF_8), values[APP_NAME].orEmpty())
        }

        /** [count] attributes from [from] on: id, two-byte length, value. Null until all are in. */
        private fun attributes(from: Int, count: Int): Map<Int, String>? {
            val values = HashMap<Int, String>()
            var i = from
            repeat(count) {
                if (i + 3 > buf.size) return null
                val id = buf[i].toInt() and 0xff
                val len = (buf[i + 1].toInt() and 0xff) or ((buf[i + 2].toInt() and 0xff) shl 8)
                if (i + 3 + len > buf.size) return null
                values[id] = String(buf, i + 3, len, Charsets.UTF_8)
                i += 3 + len
            }
            return values
        }

        private companion object {
            /** The parts of one answer come within milliseconds of each other. */
            const val PART_GAP_MS = 1_000L
        }
    }
}

/** A notification or call on the set iPhone, as the phone described it. */
internal data class PhoneNotice(
    val uid: Int, val app: String, val appName: String, val title: String,
    /** The first line, for the screen. */
    val message: String,
    /** The whole message as the phone gave it (up to [Ancs.MESSAGE_MAX] bytes), for Muse. */
    val body: String = "",
    val subtitle: String = "",
    /** The phone's time for it, as it sends it (yyyyMMdd'T'HHmmSS). */
    val date: String = "",
    /** Apple's category: 4 social, 5 schedule, 6 email, 7 news … ; 1 an incoming call. */
    val category: Int = 0,
)

/**
 * Keeps a link to the set phone while it is connected, and reports what an iPhone says: its calls
 * ([onCalls], at each change), and, while [wantsNews], each new notification
 * ([onNews]) and its removal ([onGone]); [AncsRouter] decides what they mean. A phone without ANCS
 * (an Android phone) is asked again now and then. Names and messages never go to the log.
 */
@SuppressLint("MissingPermission")
internal class AncsClient(
    private val context: Context,
    onCalls: (PhoneCalls) -> Unit,
    onNews: (PhoneNotice) -> Unit = {},
    onGone: (Int) -> Unit = {},
    /** Everything the phone said about a call, to keep. */
    onCallSeen: (PhoneNotice) -> Unit = {},
    wantsNews: () -> Boolean = { false },
    /** Whether the phone has an LE link now ([PhoneSignal]). */
    private val leUp: () -> Boolean = { false },
) {
    /** Where the link stands, for dumpsys and the watchdogs. */
    enum class Phase(private val text: String) {
        IDLE("idle"), CONNECTING("connecting"), CONNECTED("connected"), SUBSCRIBING("subscribing"),
        READING("reading"), RETRY("waiting to retry"), NO_SERVICE("no notice service");
        override fun toString() = text
    }

    private val main = Handler(Looper.getMainLooper())
    private var address: String? = null
    private var gatt: BluetoothGatt? = null
    private var unsupported = false
    private var retryMs = FIRST_RETRY_MS
    private val cccds = ArrayDeque<BluetoothGattDescriptor>()
    /** Commands for the control point, one written at a time. */
    private val asks = ArrayDeque<ByteArray>()
    private var asking = false
    /** Tries left for the command at the head of [asks] when the stack will not take it. */
    private var askTries = 0
    private val answer = Ancs.Answer()
    private val router = AncsRouter(
        ask = { asks.addLast(it); gatt?.let(::askNext) },
        later = { ms, step -> main.postDelayed(step, ms) },
        onCalls = { calls ->
            note(when { calls.ringing != null -> "call ringing"; calls.talking -> "call going on"; else -> "no call" })
            onCalls(calls)
        },
        onNews = onNews, onGone = onGone, onCallSeen = onCallSeen, wantsNews = wantsNews,
    )

    /** The last few things that happened, for dumpsys: the log drops lines when the app logs a lot. */
    private val events = ArrayDeque<String>()
    @Volatile var status = Phase.IDLE
        private set

    private fun note(what: String) {
        Log.i(TAG, what)
        val line = java.time.LocalTime.now().withNano(0).toString() + " " + what
        synchronized(events) { events.addLast(line); while (events.size > 12) events.removeFirst() }
    }

    /** Lines for the service's dumpsys. */
    fun dump(): List<String> = listOf("ancs $status") + synchronized(events) { events.map { "  ancs $it" } }

    /** The set phone and whether it is connected now; from any thread. */
    fun follow(phone: String?, connected: Boolean) { main.post { apply(phone, connected) } }

    /**
     * The phone's LE link came up or went down; on the main thread. An iPhone gives its notices over one link at a time:
     * with LE up it closes the other and refuses it from then on. So they move along at once.
     */
    fun onLeLink() {
        if (address == null || unsupported || (gatt != null && overLe == leUp())) return
        note(if (leUp()) "the phone is on LE; moving there" else "the phone left LE; moving back")
        close()
        overLe = false
        retryMs = FIRST_RETRY_MS
        open()
    }

    private fun apply(phone: String?, connected: Boolean) {
        val target = phone?.uppercase()?.takeIf { connected }
        if (target == address && gatt != null) return
        if (target != address) unsupported = false
        overLe = false
        // Another phone, or none: nothing of this one stays.
        close(mayReturn = target != null && target == address)
        address = target
        retryMs = FIRST_RETRY_MS
        if (target == null) status = Phase.IDLE
        else if (!unsupported) open()
        // Still no notice service on this phone: keep asking now and then.
        else main.postDelayed(retryUnsupported, UNSUPPORTED_RETRY_MS)
    }

    private fun open() {
        val addr = address ?: return
        val device = try { BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(addr) } catch (_: Exception) { null } ?: return
        if (leUp()) overLe = true
        note(if (overLe) "connecting over LE" else "connecting"); status = Phase.CONNECTING
        // An iPhone answers on LE only now and then, mostly while it is used. Its notices are also there over the link that
        // carries its sound (BR/EDR), which is up by now: that first, unless LE is up, and LE for a phone that does not
        // offer them there.
        gatt = device.connectGatt(context.applicationContext, overLe && !leUp(), callback,
            if (overLe) BluetoothDevice.TRANSPORT_LE else BluetoothDevice.TRANSPORT_BREDR)
        main.removeCallbacks(stuck)
        main.postDelayed(stuck, if (overLe) LE_WAIT_MS else CLASSIC_WAIT_MS)
    }

    private fun close(mayReturn: Boolean = true) {
        main.removeCallbacks(setupStuck)
        discovering = false
        subscribeTries = 0
        main.removeCallbacks(reopen)
        main.removeCallbacks(stuck)
        main.removeCallbacks(retryUnsupported)
        main.removeCallbacks(writeStuck)
        refreshed = false
        gatt?.let { it.disconnect(); it.close() }
        gatt = null
        cccds.clear(); asks.clear(); asking = false; askTries = 0; answer.reset()
        router.reset(mayReturn)
    }

    private val reopen = Runnable { if (address != null && gatt == null && !unsupported) open() }
    /** Still not connected after a long while: start over. */
    private val stuck = Runnable {
        if (gatt != null && status == Phase.CONNECTING) {
            note("no answer")
            close()
            overLe = !overLe
            open()
        }
    }
    private var discovering = false

    private fun discover(g: BluetoothGatt, why: String) {
        discovering = true
        note("reading services ($why)")
        if (!g.discoverServices()) { note("could not read services"); dropped() }
    }

    /** Connected, but the notices never started: start over. */
    private val setupStuck = Runnable {
        if (gatt != null && status != Phase.READING) { note("setup stalled at $status; starting over"); dropped() }
    }

    /** Whether to ask the phone over LE this time, by waiting for it to show itself, instead of over the link of its sound. */
    private var overLe = false
    /** Whether this link already read its services afresh. */
    private var refreshed = false
    private val retryUnsupported = Runnable {
        if (address != null && gatt == null && unsupported) { unsupported = false; refreshed = false; overLe = false; open() }
    }

    /** BluetoothGatt.refresh, hidden in the SDK: drops the cached services so the next read is live. */
    private fun refresh(g: BluetoothGatt): Boolean =
        runCatching { g.javaClass.getMethod("refresh").invoke(g) as Boolean }.getOrDefault(false)

    private fun dropped() {
        close()
        overLe = false
        status = Phase.RETRY
        if (address == null || unsupported) return
        main.postDelayed(reopen, retryMs)
        retryMs = (retryMs * 2).coerceAtMost(MAX_RETRY_MS)
    }

    private fun subscribeNext(g: BluetoothGatt) {
        // The phone may list what it has as soon as the last subscription is written.
        if (cccds.size == 1) router.begin()
        val d = cccds.removeFirstOrNull() ?: run { note("reading notices"); status = Phase.READING; retryMs = FIRST_RETRY_MS; PhoneNotices.markShared(); return }
        subscribe(g, d)
    }

    private var subscribeTries = 0

    private fun subscribe(g: BluetoothGatt, d: BluetoothGattDescriptor) {
        g.setCharacteristicNotification(d.characteristic, true)
        d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        if (!g.writeDescriptor(d)) dropped()
    }

    /**
     * Writes the next command to the control point, one at a time. A command the stack will not take
     * now is tried again shortly, a few times; a write that never completes is given up on, so the
     * commands after it still go.
     */
    private fun askNext(g: BluetoothGatt) {
        if (asking || g != gatt) return
        val ask = asks.firstOrNull() ?: return
        val cp = g.getService(SERVICE)?.getCharacteristic(CONTROL_POINT) ?: run { asks.clear(); return }
        cp.value = ask
        if (g.writeCharacteristic(cp)) {
            asks.removeFirst(); askTries = 0; asking = true
            main.removeCallbacks(writeStuck)
            main.postDelayed(writeStuck, WRITE_WAIT_MS)
        } else if (++askTries < ASK_TRIES) {
            main.postDelayed({ askNext(g) }, ASK_RETRY_MS)
        } else {
            note("a command was not taken; skipped")
            asks.removeFirst(); askTries = 0
            askNext(g)
        }
    }

    /** The phone never confirmed a write: go on with the next command, and drop a half answer. */
    private val writeStuck = Runnable {
        val g = gatt ?: return@Runnable
        if (!asking) return@Runnable
        note("a command went unanswered")
        asking = false; answer.reset()
        askNext(g)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            main.post {
                if (g != gatt) return@post
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    main.removeCallbacks(stuck)
                    note("connected"); this@AncsClient.status = Phase.CONNECTED
                    // Bigger packets first; the answer does not always come, so read the services anyway soon.
                    if (!g.requestMtu(MTU)) discover(g, "no mtu")
                    else main.postDelayed({ if (g == gatt && !discovering) discover(g, "mtu unanswered") }, MTU_WAIT_MS)
                    main.postDelayed(setupStuck, SETUP_WAIT_MS)
                } else {
                    note("link closed ($status)")
                    dropped()
                }
            }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            main.post {
                if (g == gatt && !discovering) discover(g, "mtu $mtu")
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            main.post {
                if (g != gatt) return@post
                val service = g.getService(SERVICE)
                if (service == null) {
                    // The services may be an old copy: read them afresh once before deciding.
                    if (!refreshed && refresh(g)) {
                        refreshed = true
                        note("no notice service; reading services again")
                        main.postDelayed({ if (g == gatt) g.discoverServices() }, 600L)
                        return@post
                    }
                    if (!overLe) {
                        note("no notice service here; trying LE")
                        close()
                        overLe = true
                        open()
                        return@post
                    }
                    // Not an iPhone, or it shares no notifications yet: try again now and then.
                    note("the phone offers no notices")
                    unsupported = true
                    this@AncsClient.status = Phase.NO_SERVICE
                    close()
                    main.postDelayed(retryUnsupported, UNSUPPORTED_RETRY_MS)
                    return@post
                }
                listOf(DATA_SOURCE, NOTIFICATION_SOURCE).forEach { uuid ->
                    service.getCharacteristic(uuid)?.getDescriptor(CCCD)?.let { cccds.addLast(it) }
                }
                note("subscribing"); this@AncsClient.status = Phase.SUBSCRIBING
                subscribeNext(g)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            main.post {
                if (g != gatt) return@post
                if (status in OLD_TABLE && !refreshed && refresh(g)) {
                    // The stack may have kept an old table of the phone's services, as after the phone restarts:
                    // drop it and read them again.
                    refreshed = true
                    cccds.clear()
                    subscribeTries = 0
                    note("old service table; reading services again")
                    main.postDelayed({ if (g == gatt) discover(g, "fresh table") }, 600L)
                } else if (status != BluetoothGatt.GATT_SUCCESS) {
                    // Right after connecting, iOS can refuse while the link is still being encrypted:
                    // try the same subscription again a little later before giving up.
                    if (subscribeTries < SUBSCRIBE_TRIES) {
                        subscribeTries++
                        note("subscription refused ($status); trying again")
                        main.postDelayed({ if (g == gatt) subscribe(g, d) }, SUBSCRIBE_WAIT_MS)
                    } else {
                        // iOS keeps refusing until "Share System Notifications" is on for this device.
                        note("the phone does not share notifications ($status)")
                        dropped()
                    }
                } else { subscribeTries = 0; subscribeNext(g) }
            }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            main.post {
                if (g != gatt) return@post
                main.removeCallbacks(writeStuck)
                asking = false
                askNext(g)
            }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            val v = c.value?.copyOf() ?: return
            main.post {
                    if (g != gatt) return@post
                    when (c.uuid) {
                        NOTIFICATION_SOURCE -> Ancs.event(v)?.let(router::onEvent)
                        DATA_SOURCE -> answer.add(v, android.os.SystemClock.elapsedRealtime())?.let(router::onReply)
                    }
            }
        }
    }

    companion object {
        private const val TAG = "MuseRoomsAncs"
        private val SERVICE = UUID.fromString("7905F431-B5CE-4E99-A40F-4B1E122D00D0")
        private val NOTIFICATION_SOURCE = UUID.fromString("9FBF120D-6301-42D9-8C58-25E699A21DBD")
        private val CONTROL_POINT = UUID.fromString("69D1D8F3-45E1-49A8-9821-9BBDFDAAD9D9")
        private val DATA_SOURCE = UUID.fromString("22EAC6E9-24D6-4BB5-BE44-B36ACE7C7BFB")
        private val CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val MTU = 185
        private const val WRITE_WAIT_MS = 5_000L
        private const val ASK_TRIES = 3
        private const val ASK_RETRY_MS = 500L
        /** A phone that showed no notice service is asked again this often. */
        private const val UNSUPPORTED_RETRY_MS = 600_000L
        private const val LE_WAIT_MS = 300_000L
        private const val CLASSIC_WAIT_MS = 30_000L
        private const val MTU_WAIT_MS = 3_000L
        private const val SUBSCRIBE_TRIES = 3
        /** ATT "invalid handle": the characteristic is not where the cached table says. */
        private const val GATT_INVALID_HANDLE = 1
        /** Also what the phone says when it does not share its notifications. */
        private const val GATT_WRITE_NOT_PERMITTED = 3
        /** Answers to a write that went to the wrong place, when the table of services is old. */
        private val OLD_TABLE = setOf(GATT_INVALID_HANDLE, GATT_WRITE_NOT_PERMITTED)
        private const val SUBSCRIBE_WAIT_MS = 2_000L
        private const val SETUP_WAIT_MS = 30_000L
        private const val FIRST_RETRY_MS = 10_000L
        private const val MAX_RETRY_MS = 300_000L
    }
}
