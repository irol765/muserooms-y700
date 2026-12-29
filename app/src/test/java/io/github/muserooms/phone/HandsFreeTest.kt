package io.github.muserooms.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which call "hang up" means. The states are Android's: 0 active, 1 held, 2 dialing, 3 alerting, 4 incoming, 5 waiting, 7 ended. */
class HandsFreeTest {
    private fun ends(vararg calls: Int) = HandsFree.theOneToEnd(calls.toList()) { it }

    @Test fun `the one the owner talks in, not the one on hold or waiting`() {
        assertEquals(0, ends(1, 0))
        assertEquals(0, ends(5, 0))
        assertEquals(0, ends(4, 0, 7))
    }

    @Test fun `one being made`() {
        assertEquals(2, ends(1, 2))
        assertEquals(3, ends(3))
    }

    @Test fun `nothing when none goes on`() = assertNull(ends(1, 7))
}
