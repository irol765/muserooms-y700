package io.github.muserooms.link

import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.service.MuseRoomsRuntime
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The voice link made ahead of a call: whose it is, and when none is made. */
class LinkCoordinatorTest {
    /** Runs what was launched only when told to, so a test can change something in between. */
    private class Steps : CoroutineDispatcher() {
        private val waiting = ConcurrentLinkedQueue<Runnable>()
        override fun dispatch(context: CoroutineContext, block: Runnable) { waiting += block }
        fun run() { while (true) (waiting.poll() ?: return).run() }
    }

    private val dir = Files.createTempDirectory("links").toFile()
    private val store = GadgetStateStore(dir)
    private val steps = Steps()
    private val scope = CoroutineScope(SupervisorJob() + steps)
    private var paired = true
    private var inCall = false
    private var online = true
    private var made = 0
    private val links = LinkCoordinator(scope, { store.takeIf { paired } }, { true }, { inCall }, { online }) {
        made++
        MuseRoomsRuntime.buildDeviceDescription(it)
    }

    init { store.saveNewPairing(pairing("owner")) }

    @After fun close() {
        links.clearPrewarmedVoiceLink(clearVmCache = true)
        scope.cancel()
        steps.run()
        dir.deleteRecursively()
    }

    private fun pairing(id: String) = SavedPairing("access", "refresh", "device", "user", "", "", "", 0, "none", "gadget-123abc", pairingId = id)

    /** Nothing listens there, and it never leaves this machine. */
    private fun knowVm(owner: String = "owner") = links.cacheVmTarget(owner, "vm", "token", "127.0.0.1:1")

    @Test fun aLinkIsMadeForTheOwnersMuse() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(1, made)
        assertEquals("owner", links.owner)
        // Still good: no second one beside it.
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(1, made)
    }

    @Test fun noneIsMadeInACallOfflineOrWithoutAMuse() {
        links.ensurePrewarmedVoiceLink()
        knowVm()
        inCall = true
        links.ensurePrewarmedVoiceLink()
        inCall = false; online = false
        links.ensurePrewarmedVoiceLink()
        online = true; paired = false
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(0, made)
    }

    @Test fun aCallThatStartsFirstGetsNoSecondLinkBesideIt() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        inCall = true
        steps.run()
        assertEquals(0, made)
    }

    @Test fun theLastOwnersMuseIsNotCalled() {
        knowVm("last-owner")
        assertNull(links.cachedTarget("owner"))
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertEquals(0, made)
    }

    @Test fun aNewPairingWhileItWaitsStopsTheLink() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        store.unpair()
        store.saveNewPairing(pairing("next-owner"))
        steps.run()
        assertEquals(0, made)
    }

    @Test fun aSessionIsNoLongerOwnedAfterANewPairing() {
        val session = links.callSession(knowVm(), "gadget-123abc", store)
        assertTrue(session.isOwned())
        store.unpair()
        assertFalse(session.isOwned())
        store.saveNewPairing(pairing("next-owner"))
        assertFalse(session.isOwned())
    }

    @Test fun aLinkThatNeverOpenedIsNotGivenToACall() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        steps.run()
        assertNull(links.takePrewarmedVoiceLink("owner", "vm"))
        // It is gone, and not offered again.
        assertNull(links.owner)
    }

    @Test fun clearingStopsALinkOnItsWayAndKeepsTheAddressUnlessTold() {
        knowVm()
        links.ensurePrewarmedVoiceLink()
        links.clearPrewarmedVoiceLink(clearVmCache = false)
        steps.run()
        assertEquals(0, made)
        assertNotNull(links.cachedTarget("owner", "vm"))
        links.clearPrewarmedVoiceLink(clearVmCache = true)
        assertNull(links.cachedTarget("owner", "vm"))
    }
}
