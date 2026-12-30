package io.github.muserooms.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** TEMP-WK424-CALLDIAG: the settings line keeps the end raw. Removed with it. */
class LastCallDiagTest {
    @Test fun `stage admission and the raw end stand side by side`() {
        val line = LastCallDiag.lineFor("ready", "sent", "remote_end", "fetch_vms_http=200", 0L)
        assertEquals("TEMP last call: stage=ready admission=sent end=remote_end server=fetch_vms_http=200", line)
    }

    @Test fun `an unlisted reason is not folded into other`() {
        val line = LastCallDiag.lineFor("run_begin", "not sent", "live_voice_not_entitled", "", 0L)
        assertEquals("TEMP last call: stage=run_begin admission=not sent end=live_voice_not_entitled", line)
    }

    @Test fun `an end not yet named shows as a dash`() {
        val line = LastCallDiag.lineFor("start", "not sent", "", "", 0L)
        assertEquals("TEMP last call: stage=start admission=not sent end=-", line)
    }

    @Test fun `an exception end is kept whole`() {
        val error = "IllegalStateException: " + "x".repeat(600)
        val line = LastCallDiag.lineFor("session_begin", "not sent", error, "", 0L)
        assertTrue(line.endsWith(error))
    }

    @Test fun `a refusal body is read, and cut at 500 characters`() {
        val refused = io.github.muserooms.muse.protocol.HttpStatusException(403, "denied: ".toByteArray())
        assertEquals("denied: ", LastCallDiag.httpBodyHead(refused))
        val long = io.github.muserooms.muse.protocol.HttpStatusException(403, "y".repeat(900).toByteArray())
        assertEquals(500, LastCallDiag.httpBodyHead(long)?.length)
        assertEquals(null, LastCallDiag.httpBodyHead(IllegalStateException("no body")))
    }
}
