package io.github.muserooms.link

import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.service.MuseRoomsRuntime

/** A pairing with the owner [id]. Its tokens are made up. */
internal fun testPairing(id: String) =
    SavedPairing("access", "refresh", "device", "user", "", "", "", 0, "none", "gadget-123abc", pairingId = id)

/** A session that was never opened. */
internal fun closedSession() = LinkSession("localhost", "vm", "token", MuseRoomsRuntime.buildDeviceDescription("test"))

/** A control link that is what the test says. */
internal class FakeControlLink : ControlLink {
    var asked = 0
    var retries = 0
    var open: OwnedControlSession? = null
    override val control: OwnedControlSession? get() { asked++; return open }
    override var lastVm: Pair<String, String>? = null
    override fun retryNow() { retries++ }
}
