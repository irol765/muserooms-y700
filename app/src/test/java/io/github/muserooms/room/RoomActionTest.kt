package io.github.muserooms.room

import java.io.File
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomActionTest {
    private val files = listOf(File("wave.mp4"), File("wave-night.mp4"), File("bow.mp4"))

    @Test fun theDayClipByDay() {
        assertEquals("wave.mp4", RoomControls.pickAction(files, "wave", night = false)?.name)
    }

    @Test fun theNightClipAtNight() {
        assertEquals("wave-night.mp4", RoomControls.pickAction(files, "wave", night = true)?.name)
    }

    @Test fun theDayClipAtNightWhenThereIsNoNightOne() {
        assertEquals("bow.mp4", RoomControls.pickAction(files, "bow", night = true)?.name)
    }

    @Test fun noClip() {
        assertNull(RoomControls.pickAction(files, "jump", night = false))
        assertNull(RoomControls.pickAction(emptyList(), "wave", night = true))
    }

    @Test fun stateLoopsUnderOlderNamesGetTheirNamesNow() {
        val names = listOf("speaking", "listening-night", "waking", "wave", "think", "thinking")
        assertEquals(
            mapOf("speaking" to "speak", "listening-night" to "listen-night", "waking" to "connect"),
            RoomControls.renames(names),
        )
    }

    @Test fun twoOlderNamesForOneLoopRenameOnlyTheFirst() {
        assertEquals(mapOf("connecting" to "connect"), RoomControls.renames(listOf("connecting", "waking")))
    }

    @Test fun nightIsSixInTheEveningToSixInTheMorning() {
        assertTrue(RoomControls.isNight(LocalTime.of(18, 0)))
        assertTrue(RoomControls.isNight(LocalTime.of(5, 59)))
        assertFalse(RoomControls.isNight(LocalTime.of(6, 0)))
        assertFalse(RoomControls.isNight(LocalTime.of(17, 59)))
    }
}
