package io.github.muserooms.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class VoiceCheckTest {
    /** 20 ms of a 200 Hz tone, going on from frame [n]. */
    private fun tone(n: Int, change: (Int, Int) -> Int = { _, v -> v }): ByteArray {
        val out = ByteBuffer.allocate(960).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until 480) out.putShort(change(i, (8_000 * sin(2 * PI * 200 * (n * 480 + i) / 24_000)).toInt()).toShort())
        return out.array()
    }
    private fun VoiceCheck.counts() = report()!!.split(", ").take(3)

    @Test fun aCleanVoiceHasNothingToReport() {
        val check = VoiceCheck()
        repeat(20) { check.feed(tone(it), 960) }
        assertEquals(listOf("clicks 0", "breaks 0", "cut off 0.00%"), check.counts())
    }

    @Test fun aMissingPieceClicks() {
        val check = VoiceCheck()
        check.feed(tone(0), 960)
        check.feed(tone(0) { i, v -> if (i in 100..101) -20_000 else v }, 960)
        assertEquals("clicks 2", check.counts()[0])
    }

    @Test fun lateSoundInsideAWordIsABreakAndAfterItIsNot() {
        val check = VoiceCheck()
        check.feed(tone(0), 0)
        check.feed(tone(1), 0)
        check.feed(ByteArray(960), 960)
        check.feed(tone(2), 0)
        assertEquals("breaks 1", check.counts()[1])
    }

    @Test fun silenceSaysNothing() {
        assertNull(VoiceCheck().apply { feed(ByteArray(960), 0) }.report())
    }
}
