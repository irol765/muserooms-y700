package io.github.muserooms.service

import io.github.muserooms.FakeContext
import io.github.muserooms.FakeSealer
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.voice.DeafEar
import io.github.muserooms.voice.SpeechModelFile
import io.github.muserooms.voice.wakeFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** Which word wakes Muse: the owner's own only after their press, and then never anyone else's voice by itself. */
class WakeWordsTest {
    @get:Rule val temp = TemporaryFolder()
    private val sealer = FakeSealer()
    private var online = true
    private val app by lazy { FakeContext(temp.root) }
    private val file get() = File(temp.root, WakeWords.FILE)
    private val state get() = WakeWords.state.value

    @Before fun start() = WakeWords.attachForTest(app, sealer, SpeechModelFile(File(temp.root, "model"),
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad") { _, _ -> if (online) "abc".toByteArray() else throw IOException("offline") })

    @After fun stop() = WakeWords.attachForTest(null)

    @Test fun aLearnedWordWaitsForTheOwnersPress() {
        assertEquals("ねえミューズ", WakeWords.install(wakeFile()))
        assertEquals(WakeWords.HEY_MUSE, state.phrase)
        start()
        assertFalse(state.useOwn)
        assertTrue(WakeWords.use(true))
        assertEquals("ねえミューズ", state.phrase)
        start()
        assertEquals("ねえミューズ", state.phrase)
    }

    @Test fun thereIsNothingToUseWithoutALearnedWord() {
        assertFalse(WakeWords.use(true))
        assertEquals(WakeWords.HEY_MUSE, state.phrase)
    }

    @Test fun aWordThatCannotRunMakesItDeafNotOpenToEveryone() {
        WakeWords.install(wakeFile()); WakeWords.use(true)
        sealer.busy = true
        start()
        assertTrue(state.useOwn)
        assertSame(DeafEar, WakeWords.openOrDeaf(WakeSensitivity.DEFAULT))
        assertTrue(state.unreadable)
        WakeWords.repair()
        assertTrue("still busy", state.unreadable)
        // The keystore answers again.
        sealer.busy = false
        WakeWords.repair()
        assertFalse(state.unreadable)
        assertEquals("ねえミューズ", state.phrase)
    }

    @Test fun aSpeechModelThatIsNotBackYetKeepsItDeaf() {
        WakeWords.install(wakeFile()); WakeWords.use(true)
        File(temp.root, "model").delete()
        online = false
        assertSame(DeafEar, WakeWords.openOrDeaf(WakeSensitivity.DEFAULT))
        WakeWords.repair()
        assertTrue(state.unreadable)
        online = true
        WakeWords.repair()
        assertFalse(state.unreadable)
    }

    @Test fun anUnusableFileLeavesTheWordAsItIs() {
        WakeWords.install(wakeFile()); WakeWords.use(true)
        val before = file.readBytes()
        assertThrows(IllegalArgumentException::class.java) { WakeWords.install("no wake word".toByteArray()) }
        File(temp.root, "model").delete()
        online = false
        assertThrows(IOException::class.java) { WakeWords.install(wakeFile({ it.put("phrase", "おーいミューズ") })) }
        assertEquals("ねえミューズ", state.phrase)
        assertEquals(before.toList(), file.readBytes().toList())
    }

    @Test fun theWordIsNotOnTheStorageAsItIs() {
        WakeWords.install(wakeFile())
        assertFalse("MRWAKE1" in file.readText(Charsets.ISO_8859_1))
    }

    @Test fun aDeletedWordIsGoneForGood() {
        WakeWords.install(wakeFile()); WakeWords.use(true)
        WakeWords.delete()
        assertEquals(WakeWords.State(), state)
        assertFalse(file.exists())
        start()
        assertEquals(WakeWords.State(), state)
    }
}
