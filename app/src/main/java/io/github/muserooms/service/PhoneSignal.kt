package io.github.muserooms.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How strong the set phone's signal is. The link that carries its sound and notices only says 0 for "good", so this
 * keeps a Bluetooth LE link of its own. An iPhone answers on LE only now and then, mostly while it is used; once made,
 * the link stays when the screen goes off.
 *
 * Until then it waits, which is easy on the radio but listens for only about 2% of the time and misses most of what the
 * phone sends. So once in a while, and when somebody [reach]es for the phone, it calls: it listens for half of the time,
 * for a few seconds.
 */
@SuppressLint("MissingPermission")
internal class PhoneSignal(
    private val context: Context,
    /** Whether the radio is needed for sound now: then it only waits. */
    private val busy: () -> Boolean,
    /** The LE link came up or went down; on the main thread. */
    private val onLink: () -> Unit = {},
) {
    private val main = Handler(Looper.getMainLooper())
    private var address: String? = null
    private var gatt: BluetoothGatt? = null
    /** Whether the iPhone is on LE now. */
    @Volatile var up = false
        private set
    /** Whether [gatt] calls the phone, rather than waits for it. */
    private var calling = false
    private val reaches = mutableListOf<CompletableDeferred<Unit>>()
    private val asks = mutableListOf<CompletableDeferred<Int?>>()

    /** For the service's dumpsys. */
    fun dump(): String = "signal link " + when {
        up -> "up"
        gatt == null -> "idle"
        calling -> "calling the phone"
        else -> "waiting for the phone"
    }

    /** The set phone and whether it is connected now; from any thread. */
    fun follow(phone: String?, connected: Boolean) {
        main.post {
            val target = phone?.uppercase()?.takeIf { connected }
            if (target == address && (gatt != null || target == null)) return@post
            close()
            address = target
            open(call = !busy())
        }
    }

    /** Calls the phone now if there is no link, and waits a few seconds for it to answer. */
    suspend fun reach() {
        if (up) return
        val reached = CompletableDeferred<Unit>()
        main.post {
            when {
                up || address == null -> reached.complete(Unit)
                else -> { reaches.add(reached); if (!calling) { close(); open(call = true) } }
            }
        }
        try { withTimeoutOrNull(CALL_MS) { reached.await() } } finally { main.post { reaches.remove(reached) } }
    }

    /** In dBm, nearer is closer to 0; null while the phone does not answer on LE. */
    suspend fun read(): Int? {
        val asked = CompletableDeferred<Int?>()
        main.post {
            asks.add(asked)
            // One reading answers everyone who waits.
            if (!up || (asks.size == 1 && gatt?.readRemoteRssi() != true)) tell(null)
        }
        return try { withTimeoutOrNull(READ_WAIT_MS) { asked.await() } } finally { main.post { asks.remove(asked) } }
    }

    private fun tell(dbm: Int?) {
        asks.forEach { it.complete(dbm) }
        asks.clear()
    }

    private val reopen = Runnable { if (gatt == null) open(call = false) }
    /** From waiting to calling, and back. */
    private val turn = Runnable {
        if (up || gatt == null) return@Runnable
        val call = !calling && !busy()
        if (call == calling) { nextTurn(); return@Runnable }
        close()
        open(call)
    }

    private fun nextTurn() { main.postDelayed(turn, if (calling) CALL_MS else REST_MS) }

    private fun open(call: Boolean) {
        val device = address?.let { runCatching { BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(it) }.getOrNull() } ?: return
        calling = call
        gatt = device.connectGatt(context.applicationContext, !call, callback, BluetoothDevice.TRANSPORT_LE)
        if (gatt == null) main.postDelayed(reopen, REOPEN_MS) else nextTurn()
    }

    private fun close() {
        main.removeCallbacks(reopen)
        main.removeCallbacks(turn)
        calling = false
        up = false
        tell(null)
        gatt?.let { it.disconnect(); it.close() }
        gatt = null
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            main.post {
                if (g != gatt) return@post
                up = newState == BluetoothProfile.STATE_CONNECTED
                Log.i(TAG, if (up) "signal link up" else "signal link down ($status)")
                if (up) {
                    main.removeCallbacks(turn)
                    reaches.forEach { it.complete(Unit) }
                    reaches.clear()
                } else { close(); main.postDelayed(reopen, REOPEN_MS) }
                onLink()
            }
        }

        override fun onReadRemoteRssi(g: BluetoothGatt, rssi: Int, status: Int) {
            main.post { if (g == gatt) tell(rssi.takeIf { status == BluetoothGatt.GATT_SUCCESS }) }
        }
    }

    private companion object {
        const val TAG = "MuseRoomsSignal"
        const val READ_WAIT_MS = 3_000L
        const val REOPEN_MS = 3_000L
        const val CALL_MS = 8_000L
        /** Between two calls. */
        const val REST_MS = 50_000L
    }
}
