package io.github.muserooms.service

import io.github.muserooms.FakeContext
import io.github.muserooms.FakeSealer
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.voice.SpeechModelFile
import io.github.muserooms.voice.WakeCourse
import io.github.muserooms.voice.WakeWish
import io.github.muserooms.voice.wakeFile
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** A wake word of the owner's own: their voice leaves the device, and the word changes, only after their press. */
class WakeWordSetupTest {
    companion object {
        /** One for all: the recordings stay where the app first put them. */
        private val dir: File = Files.createTempDirectory("wake-setup").toFile()
        @AfterClass @JvmStatic fun clean() { dir.deleteRecursively() }
    }

    private val app = FakeContext(dir)
    private val setup = app.prefs("wake_word_setup").kept
    private val word = File(dir, "${VoiceRecorder.FOLDER}/${WakeCourse.WORD}")

    @Before fun start() {
        WakeWords.attachForTest(app, FakeSealer(), SpeechModelFile(File(dir, "model"),
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad") { _, _ -> "abc".toByteArray() })
        VoiceRecorder.initialize(app)
        VoiceRecorder.delete(WakeCourse.KINDS)
        setup["phrase"] = "ねえミューズ"; setup["reading"] = "ねえ ミューズ"
    }

    @After fun stop() = WakeWords.attachForTest(null)

    private fun recorded() { word.mkdirs(); File(word, "01.sealed").writeText("a voice") }

    /** Runs [step] and presses [yes] at its question; what Muse is told when it is refused. */
    private fun pressing(yes: Boolean, what: WakeAsk.What, step: suspend () -> Unit): String? = runBlocking {
        val run = async { runCatching { step() } }
        val q = WakeAsk.question.first { it != null }!!
        assertEquals(what, q.what)
        assertEquals("ねえミューズ", q.phrase)
        WakeAsk.answer(q, yes)
        (run.await().exceptionOrNull() as CommandFailure?)?.code
    }

    private fun refusal(step: suspend () -> Unit): String? = runBlocking { (runCatching { step() }.exceptionOrNull() as CommandFailure?)?.code }

    @Test fun aNoDeletesTheRecordingsInsteadOfSendingThem() {
        recorded()
        assertEquals("declined", pressing(false, WakeAsk.What.SEND) { WakeWordSetup.send(app) })
        assertEquals(0, VoiceRecorder.count(WakeCourse.KINDS))
        assertEquals("declined", WakeWordSetup.status(app).getString("setup"))
        // Muse asking once more finds nothing to send.
        assertEquals("not_found", refusal { WakeWordSetup.send(app) })
    }

    @Test fun anotherQuestionOnScreenIsNoYesAndLosesNothing() = runBlocking {
        recorded()
        val other = async { WakeAsk.ask(WakeAsk.What.USE, "おーいミューズ", 60_000L) }
        val q = WakeAsk.question.first { it != null }!!
        assertEquals("no_answer", refusal { WakeWordSetup.send(app) })
        assertEquals(1, VoiceRecorder.count(WakeCourse.KINDS))
        WakeAsk.answer(q, false)
        other.await()
        Unit
    }

    @Test fun aNoToTheNewWordChangesNothing() {
        recorded()
        assertEquals("declined", pressing(false, WakeAsk.What.USE) { WakeWordSetup.add(app) { wakeFile() } })
        assertEquals(WakeWords.State(), WakeWords.state.value)
        // They may still change their mind.
        assertEquals(1, VoiceRecorder.count(WakeCourse.KINDS))
    }

    @Test fun aWordTheOwnerDidNotRecordIsNotEvenAskedAbout() {
        assertEquals("invalid_file", refusal { WakeWordSetup.add(app) { wakeFile({ it.put("phrase", "おーいミューズ") }) } })
        assertEquals("invalid_file", refusal { WakeWordSetup.add(app) { "no wake word".toByteArray() } })
        setup.clear()
        assertEquals("not_found", refusal { WakeWordSetup.add(app) { error("must not be fetched") } })
        assertNull(WakeAsk.question.value)
        assertEquals(WakeWords.State(), WakeWords.state.value)
    }

    @Test fun aWordThatWakesTooEasilyIsNotRecorded() {
        assertEquals("invalid_params", refusal { WakeWordSetup.record(app, WakeWish.of("ねえ", "ねえ")) })
        assertEquals("ねえミューズ", setup["phrase"])
    }

    @Test fun aRecordingEndsWithTheApp() {
        setup["step"] = "RECORDING"
        assertEquals("none", WakeWordSetup.status(app).getString("setup"))
        setup["step"] = "SENT"
        assertEquals("sent", WakeWordSetup.status(app).getString("setup"))
        WakeWordSetup.forget(app)
        assertEquals("none", WakeWordSetup.status(app).getString("setup"))
    }
}
