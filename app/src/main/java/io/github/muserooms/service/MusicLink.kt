package io.github.muserooms.service

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.SystemClock
import android.util.Log

/**
 * Connects the phone's music anew. After a phone call the iPhone can stop telling the track and whether it plays,
 * for good, though it still does as told: only a new connection brings that back. Phone calls have a connection of
 * their own, which stays. Everything runs on [main].
 */
@SuppressLint("MissingPermission")
internal class MusicLink(context: Context, private val main: Handler, private val sink: () -> BluetoothProfile?) : MusicRenewal.Link {
    private val prefs = context.getSharedPreferences("bluetooth_music", Context.MODE_PRIVATE)
    private var busy = false
    private var lastAt: Long? = null

    override val ready: Boolean get() = !busy && lastAt.let { it == null || SystemClock.elapsedRealtime() - it > AGAIN_MS }

    override fun renew(then: () -> Unit) {
        val music = sink()
        val phone = music?.let { m -> runCatching { m.connectedDevices.firstOrNull() }.getOrNull() }
        if (!ready || music == null || phone == null) return then()
        Log.i(TAG, "the phone no longer tells what it plays; connecting its music anew")
        prefs.edit().putString(KEY, phone.address).apply()
        music.ask("disconnect", phone)
        // Android calls it disconnected at once, but ignores a connect until it really is.
        connect(music, phone, CLOSE_MS, then)
    }

    /** The app stopped between the two: the music must not stay disconnected. */
    fun recover() {
        val address = prefs.getString(KEY, null) ?: return
        val music = sink() ?: return
        val phone = runCatching { BluetoothAdapter.getDefaultAdapter().getRemoteDevice(address) }.getOrNull() ?: return
        if (!busy) connect(music, phone, 0L) {}
    }

    private fun connect(music: BluetoothProfile, phone: BluetoothDevice, afterMs: Long, then: () -> Unit) {
        busy = true
        lastAt = SystemClock.elapsedRealtime()
        main.postDelayed({ attempt(music, phone, TRIES, then) }, afterMs)
    }

    private fun attempt(music: BluetoothProfile, phone: BluetoothDevice, left: Int, then: () -> Unit) {
        val state = music.at(phone)
        if (state != BluetoothProfile.STATE_CONNECTED && left > 0) {
            if (state == BluetoothProfile.STATE_DISCONNECTED) music.ask("connect", phone)
            main.postDelayed({ attempt(music, phone, left - 1, then) }, LOOK_MS)
            return
        }
        Log.i(TAG, if (left > 0) "music connected anew" else "the music did not connect again")
        prefs.edit().remove(KEY).apply()
        busy = false
        // The remote control comes up a moment after the sound.
        main.postDelayed(then, SETTLE_MS)
    }

    private fun BluetoothProfile.at(phone: BluetoothDevice) = runCatching { getConnectionState(phone) }.getOrNull()

    /** Hidden in the public SDK. */
    private fun BluetoothProfile.ask(what: String, phone: BluetoothDevice) {
        runCatching { javaClass.getMethod(what, BluetoothDevice::class.java).invoke(this, phone) }
            .onFailure { Log.w(TAG, "cannot $what the music: ${(it.cause ?: it).javaClass.simpleName}") }
    }

    private companion object {
        const val TAG = "MuseRoomsMusic"
        const val KEY = "renewing"
        const val CLOSE_MS = 4_000L
        const val LOOK_MS = 3_000L
        const val TRIES = 10
        const val SETTLE_MS = 1_500L
        const val AGAIN_MS = 600_000L
    }
}
