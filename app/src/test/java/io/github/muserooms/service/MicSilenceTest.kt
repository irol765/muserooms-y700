package io.github.muserooms.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MicSilenceTest {
    private var another = false
    private var asked = 0
    private val mic = MicSilence({ asked++; another })
    private val zeros = ByteArray(MicSilence.MUTE_SAMPLES / 10 * 2)
    private val sound = ByteArray(zeros.size) { 1 }

    private fun hear(pcm: ByteArray, times: Int) = repeat(times) { mic.hear(pcm) }

    @Test
    fun longSilenceIsAMutedMic() {
        hear(zeros, 9)
        assertFalse(mic.muted)
        hear(zeros, 1)
        assertTrue(mic.muted)
        assertFalse(mic.taken)
        hear(sound, 1)
        assertFalse(mic.muted)
    }

    @Test
    fun silenceWhileAnotherAppRecordsIsNotMuted() {
        another = true
        hear(zeros, 50)
        assertTrue(mic.taken)
        assertFalse(mic.muted)
    }

    @Test
    fun theLastZerosAfterTheOtherAppStopsAreNotMuted() {
        another = true
        hear(zeros, 50)
        another = false
        hear(zeros, 2)
        assertFalse(mic.muted)
        assertFalse(mic.taken)
        hear(sound, 1)
        assertFalse(mic.muted)
    }

    @Test
    fun aMutedMicStaysMutedWhenAnotherAppStarts() {
        hear(zeros, 10)
        another = true
        hear(zeros, 10)
        assertTrue(mic.muted)
        assertFalse(mic.taken)
    }

    @Test
    fun withoutASwitchTheMicIsAlwaysOn() {
        val phone = MicSilence({ false }, hasSwitch = false)
        repeat(1_000) { phone.hear(zeros) }
        assertFalse(phone.muted)
    }

    @Test
    fun onlyAnEchoHasTheSwitch() {
        assertTrue(MicGate.isEcho("Amzn") && MicGate.isEcho("Amazon"))
        assertFalse(MicGate.isEcho("Xiaomi") || MicGate.isEcho(null))
    }

    @Test
    fun aMicWithSoundAsksNothing() {
        another = true
        hear(sound, 10)
        assertFalse(mic.taken)
        assertEquals(0, asked)
    }
}
