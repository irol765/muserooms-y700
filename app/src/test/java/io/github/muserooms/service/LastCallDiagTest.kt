package io.github.muserooms.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TEMP-WK424-CALLDIAG: the settings line keeps the server's words whole. Removed with it. */
class LastCallDiagTest {
    @Test fun `stage end and server stand side by side`() {
        val line = LastCallDiag.lineFor("audio_ready", "not_connected", "fetch_vms_http=403", 0L)
        assertEquals("TEMP last call: stage=audio_ready end=not_connected server=fetch_vms_http=403", line)
    }

    @Test fun `an end not yet named and no server word show as dashes`() {
        val line = LastCallDiag.lineFor("start", "", "", 0L)
        assertEquals("TEMP last call: stage=start end=- server=-", line)
    }

    @Test fun `a long server error is kept whole`() {
        val error = "transport_error=IllegalStateException: " + "x".repeat(600)
        val line = LastCallDiag.lineFor("session_begin", "transport_failed", error, 0L)
        assertTrue(line.endsWith(error))
    }
}
