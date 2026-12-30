package io.github.muserooms.phone

import io.github.muserooms.FakeSealer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CallRecorderTest {
    @get:Rule val folder = TemporaryFolder()

    /** There is no encoder in a unit test, so the recorder meets a device that gives it none. */
    @Test fun `a recording that cannot start says so and never stops the call`() {
        val recordings = CallRecordings(folder.root, FakeSealer())
        val lost = CountDownLatch(1)
        val recorder = CallRecorder(recordings, {}) { lost.countDown() }
        assertTrue(lost.await(10, TimeUnit.SECONDS))
        assertTrue(recorder.broken)
        // The call goes on with its sound.
        repeat(1_000) { recorder.caller(ShortArray(256)); recorder.room(ShortArray(256)) }
        recorder.close()
        assertEquals(emptyList<CallRecordings.Recording>(), recordings.list())
    }
}
