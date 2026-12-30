package io.github.muserooms.link

import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.service.MuseRoomsRuntime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenOwnerTest {
    private val old = "test_token_aaaaaaaaaaaaaaaa"
    private val other = "test_token_bbbbbbbbbbbbbbbb"
    private val hint = GadgetStateStore.sdkTokenHint(old)

    @Test fun anotherTokenUnpairs() {
        assertTrue(MuseRoomsRuntime.tokenChangesOwner(hint, "zzzz" + other))
    }

    @Test fun theSameTokenKeepsThePairing() {
        assertFalse(MuseRoomsRuntime.tokenChangesOwner(hint, old))
        assertFalse(MuseRoomsRuntime.tokenChangesOwner(hint, "  $old\n"))
    }

    @Test fun anUnknownHintKeepsThePairing() {
        assertFalse(MuseRoomsRuntime.tokenChangesOwner("none", other))
        assertFalse(MuseRoomsRuntime.tokenChangesOwner("", other))
    }
}
