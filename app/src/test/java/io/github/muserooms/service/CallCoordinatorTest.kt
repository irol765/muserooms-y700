package io.github.muserooms.service

import io.github.muserooms.muse.protocol.CallSilenceTimer
import io.github.muserooms.muse.protocol.VoiceCallEvent
import io.github.muserooms.muse.rtc.VideoCallEvent
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class CallCoordinatorTest {
    private val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.CONNECTING))
    private var active = true
    private var chimes = 0
    private val events = CallCoordinator(state, { active }, CallSilenceTimer {}) { chimes++ }

    @Test fun levelsDoNotSignalReadinessOrEndThinking() {
        events.onVideo(VideoCallEvent.AudioLevel(10, false))
        assertEquals(CallPhase.CONNECTING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.Ready)
        events.onVoice(VoiceCallEvent.WorkingChanged(true))
        events.onVoice(VoiceCallEvent.AudioLevel(5, false))
        assertEquals(CallPhase.THINKING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.AudioLevel(0, true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        events.onVoice(VoiceCallEvent.AudioLevel(10, false))
        assertEquals(CallPhase.LISTENING, state.value.callPhase)
    }

    @Test fun closedAndReplacedCallsCannotUpdateTheScreenOrPlayReady() {
        events.onVideo(VideoCallEvent.Connected("udp"))
        assertEquals("udp", state.value.videoTransport)
        events.onVideo(VideoCallEvent.AudioLevel(30, true))
        assertEquals(CallPhase.SPEAKING, state.value.callPhase)
        active = false
        val before = state.value
        events.onVideo(VideoCallEvent.VideoFrame(320, 240))
        events.onVideo(VideoCallEvent.Connected("tcp"))
        assertSame(before, state.value)
        active = true
        state.value = MuseRoomsUiState()
        events.onVoice(VoiceCallEvent.Ready)
        assertEquals(CallPhase.IDLE, state.value.callPhase)
        assertEquals(1, chimes)
    }

    @Test fun cachedTargetsRequireMatchingOwnerVmAndAge() {
        val target = LinkCoordinator.CachedVmTarget("a", "one", "", "", 10L)
        assertTrue(target.usableBy("a", null, 10L))
        assertTrue(target.usableBy("a", "one", 10L))
        assertFalse(target.usableBy("a", "two", 10L))
        assertFalse(target.usableBy("b", "one", 10L))
        assertFalse(target.usableBy("a", "one", 10L + 25 * 60_000L))
    }

    @Test fun onlyTheFirstWordsCanBeAQuickAction() {
        var talk = 0
        var more = 0
        val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING))
        val call = CallCoordinator(state, { true }, CallSilenceTimer {}, onTalk = { talk++ }, onMoreSaid = { more++ }) {}
        call.onVoice(VoiceCallEvent.UserTranscript("1", "今日の天気は"))
        // Muse may say a word before it runs the command.
        call.onVoice(VoiceCallEvent.TranscriptDelta("r", "はい"))
        assertEquals(1 to 0, talk to more)
        call.onVoice(VoiceCallEvent.UserTranscript("2", "音量を下げて"))
        assertEquals(2 to 1, talk to more)
    }

    @Test fun anUnclearAnswerToMusesCallIsPassedOnAsNeither() {
        val answers = mutableListOf<Boolean?>()
        val state = MutableStateFlow(MuseRoomsUiState(callPhase = CallPhase.LISTENING, museCalling = true))
        val call = CallCoordinator(state, { true }, CallSilenceTimer {}, onMuseAnswer = { answers += it }) {}
        listOf("もういいよ", "だめ").forEachIndexed { i, said -> call.onVoice(VoiceCallEvent.UserTranscript("$i", said)) }
        assertEquals(listOf(null, false), answers)
        // Not talk: nothing of it goes into the conversation.
        assertEquals("", state.value.transcriptText)
        call.onVoice(VoiceCallEvent.UserTranscript("2", "いいよ、どうした？"))
        assertEquals(true, answers.last())
        assertEquals("${USER_LINE}いいよ、どうした？", state.value.transcriptText.trim())
    }
}
