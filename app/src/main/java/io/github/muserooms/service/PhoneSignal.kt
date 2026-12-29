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
 * keeps a Bluetooth LE link of its own. An iPhone answers on LE only now and then, mostly while it is used: the link is
 * made then, and stays when the screen goes off.
 */
@SuppressLint("MissingPermission")
internal class PhoneSignal(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var address: String? = null
    private var gatt: BluetoothGatt? = null
    @Volatile private var up = false
    private val asks = mutableListOf<CompletableDeferred<Int?>>()

    /** For the service's dumpsys. */
    fun dump(): String = "signal link " + if (up) "up" else if (gatt != null) "waiting for the phone" else "idle"

    /** The set phone and whether it is connected now; from any thread. */
    fun follow(phone: String?, connected: Boolean) {
        main.post {
            val target = phone?.uppercase()?.takeIf { connected }
            if (target == address && (gatt != null || target == null)) return@post
            close()
            address = target
            open()
        }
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

    private val reopen = Runnable { if (gatt == null) open() }

    private fun open() {
        val device = address?.let { runCatching { BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(it) }.getOrNull() } ?: return
        // Waits for as long as it takes for the phone to show itself.
        gatt = device.connectGatt(context.applicationContext, true, callback, BluetoothDevice.TRANSPORT_LE)
        if (gatt == null) main.postDelayed(reopen, REOPEN_MS)
    }

    private fun close() {
        main.removeCallbacks(reopen)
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
                if (!up) { close(); main.postDelayed(reopen, REOPEN_MS) }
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
    }
}
