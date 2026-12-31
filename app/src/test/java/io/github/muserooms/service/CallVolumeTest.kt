package io.github.muserooms.service

import org.junit.Assert.assertFalse
import org.junit.Test

class CallVolumeTest {
    /** No change was the app's own at the start, so a change from outside is shown. */
    @Test fun selfChangeIsShort() {
        assertFalse(CallVolume.selfChange(now = Long.MAX_VALUE / 2))
    }
}
