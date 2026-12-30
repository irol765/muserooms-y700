package io.github.muserooms.link

import io.github.muserooms.FakeContext
import io.github.muserooms.FakePrefs
import io.github.muserooms.FakeSealer
import io.github.muserooms.command.MuseReadGate
import io.github.muserooms.command.MuseReads
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.phone.CallRecordings
import io.github.muserooms.phone.CallSummary
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.service.PinnedNotes
import io.github.muserooms.voice.wakeFile
import io.github.muserooms.wake.WakeWords
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The device goes to someone else: nothing the last owner made, said or allowed goes with it. */
class OwnerDataTest {
    @get:Rule val temp = TemporaryFolder()
    private val app by lazy { FakeContext(temp.root) }
    private val state = MutableStateFlow(MuseRoomsUiState(pinnedNotice = "Dentist at 10"))
    private val notes = PinnedNotes { app.prefs("pinned_notice") }
    private val recordings by lazy { CallRecordings(File(temp.root, "call-recordings"), FakeSealer()) }
    private val kept = CallSummary::class.java.getDeclaredField("kept").apply { isAccessible = true }
    private var keptBefore: Any? = null

    @Before fun start() {
        keptBefore = kept.get(null)
        kept.set(null, recordings)
        MuseReadGate.load(FakePrefs())
        WakeWords.attachForTest(app, FakeSealer())
    }

    @After fun stop() {
        kept.set(null, keptBefore)
        MuseReadGate.load(FakePrefs())
        WakeWords.attachForTest(null)
    }

    @Test fun theirFilesGoWithThePairingAndTheDevicesStay() {
        val store = GadgetStateStore(File(temp.root, "musegadget"), ownerData = OwnerData.files(temp.root))
        store.saveNewPairing(testPairing("owner"))
        // By name, as they are on devices that are in use.
        val folders = listOf("room", "widgets", "voice-samples").map { File(temp.root, it) }
        val files = listOf("notices.json", "phone_notices.sealed", "phone_notices.json", "wake-word.sealed").map { File(temp.root, it) }
        folders.forEach { it.mkdirs(); File(it, "something").writeText("of theirs") }
        files.forEach { it.writeText("of theirs") }
        val devices = File(temp.root, "speech-model").apply { writeText("of the device") }
        store.unpair()
        assertEquals(emptyList<File>(), (folders + files).filter { it.exists() })
        assertTrue(devices.exists())
    }

    @Test fun whatTheyAllowedAndRecordedGoesToo() {
        notes.save("owner", "Dentist at 10")
        MuseReads.entries.forEach { MuseReadGate.setAlways(it, true) }
        recordings.save(System.currentTimeMillis(), 0, 60, byteArrayOf(1))
        assertEquals(1, recordings.list().size)
        File(temp.root, WakeWords.FILE).writeBytes(FakeSealer().seal(wakeFile()))
        WakeWords.attachForTest(app, FakeSealer())
        assertTrue(WakeWords.use(true))

        OwnerData(state, notes).forget(app)
        assertEquals("", notes.saved("owner"))
        assertEquals("", state.value.pinnedNotice)
        assertEquals(emptySet<MuseReads>(), MuseReadGate.always.value)
        assertEquals(0, recordings.list().size)
        assertEquals(WakeWords.HEY_MUSE, WakeWords.state.value.phrase)
        assertFalse(File(temp.root, WakeWords.FILE).exists())
    }

    @Test fun aPinnedNoteIsShownToItsOwnerOnly() {
        notes.save("hanako", "Dentist at 10")
        notes.save("taro", "Buy milk")
        assertEquals("Dentist at 10", notes.saved("hanako"))
        notes.save("hanako", "")
        assertEquals("", notes.saved("hanako"))
        assertEquals("Buy milk", notes.saved("taro"))
        // Nobody is paired: nothing is kept or shown.
        notes.save("", "Whose is this?")
        assertEquals("", notes.saved(""))
        assertEquals("", notes.saved(null))
    }
}
