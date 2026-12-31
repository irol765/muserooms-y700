package io.github.muserooms.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The talk card folds away a minute after its last touch — unless a push-to-talk exchange
 * is under way on it. These are the states that hold it up.
 */
class PttBusyTest {
    @Test fun `an armed card with nothing under way is not busy`() {
        assertFalse(MuseRoomsUiState(pttOpen = true).pttBusy)
    }

    @Test fun `a recording holds the card`() {
        assertTrue(MuseRoomsUiState(pttOpen = true, pttRecording = true).pttBusy)
    }

    @Test fun `a note waiting for its reply holds the card`() {
        assertTrue(MuseRoomsUiState(pttOpen = true, pttSending = true).pttBusy)
    }

    @Test fun `the reply being read aloud holds the card`() {
        assertTrue(MuseRoomsUiState(pttOpen = true, museSpeaking = true).pttBusy)
    }

    @Test fun `nothing holds the card once push-to-talk is closed`() {
        assertFalse(MuseRoomsUiState(pttOpen = false, pttRecording = true).pttBusy)
        assertFalse(MuseRoomsUiState(pttOpen = false, pttSending = true).pttBusy)
        assertFalse(MuseRoomsUiState(pttOpen = false, museSpeaking = true).pttBusy)
    }
}
