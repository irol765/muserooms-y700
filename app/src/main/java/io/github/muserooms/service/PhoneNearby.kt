package io.github.muserooms.service

import android.os.SystemClock
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.phone.Nearness
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** Tells Muse whether the owner's iPhone is near the Echo Show. */
internal object PhoneNearby {
    private const val APART_MS = 900L
    private val nearness = Nearness()
    private val measuring = Mutex()

    /** The answer to phone.nearby. */
    suspend fun tell(): JSONObject {
        if (MuseRoomsRuntime.phoneAddress() == null)
            throw CommandFailure("unavailable", "No phone is set on this Echo Show. The owner sets it in 設定, スマホ連携.")
        MuseReadGate.pass(MuseReads.NEARBY)
        return measuring.withLock {
            val readings = mutableListOf<Int>()
            for (i in 1..Nearness.READINGS) {
                // Without its signal there is nothing to wait for.
                readings += MuseRoomsRuntime.phoneSignal() ?: break
                if (i < Nearness.READINGS) delay(APART_MS)
            }
            answer(nearness.of(readings, SystemClock.elapsedRealtime()), MuseRoomsRuntime.phoneConnected())
        }
    }

    internal fun answer(found: Nearness.Found?, connected: Boolean): JSONObject = when {
        found != null -> JSONObject().put("iphone", found.place.name.lowercase()).put("distance", when (found.place) {
            Nearness.Place.BESIDE -> "within about 1 m"
            Nearness.Place.NEAR -> "within about 5 m, and it may be right beside"
            Nearness.Place.FARTHER -> "beyond about 5 m, or behind a wall or door"
        }).put("signal_dbm", found.dbm)
        connected -> JSONObject().put("iphone", "unknown")
            .put("note", "It is connected by Bluetooth, so it is in range, but its signal cannot be read now.")
        else -> JSONObject().put("iphone", "not_connected")
            .put("note", "Out of range, or its Bluetooth is off. This does not mean that the owner is out.")
    }
}
