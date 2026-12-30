package io.github.muserooms.service

import java.nio.ByteBuffer
import java.nio.ByteOrder
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import io.github.muserooms.phone.MicLoan
import io.github.muserooms.muse.audio.AndroidMic24kCapture
import io.github.muserooms.muse.protocol.VoiceCall
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.muse.wakeword.WakeWordBacklogException
import io.github.muserooms.voice.DeafEar
import io.github.muserooms.voice.WakeEar
import io.github.muserooms.voice.WakeOpening
import java.util.concurrent.atomic.AtomicLong

/** Each detector reset also invalidates any detection still waiting to start a call. */
internal class WakeCallGuard {
    private val revision = AtomicLong()
    val generation get() = revision.get()
    fun reset() { revision.incrementAndGet() }

    /** Whether a call may start: by a tap (null) always, by the wake word only while its detection still counts. */
    fun accepts(detection: Long?): Boolean = detection == null || detection == generation
}

internal class AudioCaptureLoop(
    /** A phone call on this device borrows the microphone. */
    private val loan: MicLoan,
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val preRollBuffer: PreRollFrameBuffer,
    private val wakeCalls: WakeCallGuard,
    private val isCallActive: () -> Boolean,
    /** Why the service keeps the wake word off right now (a call still closing, an unconfirmed end), or null. */
    private val serviceBlock: () -> String?,
    /** Whether another app has the microphone, see [MicSharing]. */
    private val micTaken: () -> Boolean,
    /** Another app or the device has just given the microphone back, see [MicSharing.cameBack]. */
    private val micBack: () -> Boolean,
    private val onWake: (Long) -> Unit,
    /** Each frame handed to a call, so the call input can read it at once. */
    private val onFrame: () -> Unit,
    /** Each frame while no call is on and the microphone is not muted. */
    private val onRoom: (ByteArray) -> Unit,
    private val onOverflow: () -> Unit,
    /** Only the wake word was said: the place for the start sound. */
    private val onWakeAlone: () -> Unit,
) {
    private var audioLoopJob: Job? = null
    private var repairJob: Job? = null
    @Volatile private var captureRate: Int? = null

    internal companion object {
        private const val TAG = "MuseRooms"

        /**
         * The first reason the wake word is not being listened for, or null while it is. The reason
         * goes to the log and the service dump, so a deaf device can be explained afterwards.
         */
        fun listenBlock(s: MuseRoomsUiState, now: Long, callActive: Boolean, service: String?, hwMuted: Boolean, micTaken: Boolean = false,
            deaf: Boolean = false): String? = when {
            callActive -> "call"
            service != null -> service
            now < s.postHangupGuardUntilElapsedMs -> "after_hangup"
            s.suspendedVmId != null -> "vm_asleep"
            !s.isPaired -> "unpaired"
            s.effectiveStage != ScreenStage.STANDBY -> "screen_${s.effectiveStage.name.lowercase()}"
            s.resting && !s.restListens -> "resting"
            s.phoneCalls.talking -> "phone_call"
            hwMuted -> "mic_muted"
            micTaken -> "mic_in_use"
            deaf -> "wake_word_unreadable"
            else -> null
        }

        /** Over soon by themselves: the detector already hears along, so it is ready when they are. */
        private val SHORT_BLOCKS = setOf("call_closing", "after_hangup")
        /** Between two tries to read the owner's wake word again. */
        private const val FIRST_REPAIR_MS = 5_000L
        private const val REPAIR_MS = 60_000L
        private const val FRAME_MS = VoiceCall.FRAME_SAMPLES / 24

        /** RMS of 16-bit little-endian PCM, for the once-a-minute mic log. */
        fun rms(pcm: ByteArray): Int = WakeOpening.level(pcm).toInt()
    }

    /** In turn with [ensureAudioLoop], which comes from other threads: only one loop may hold the microphone. */
    @Synchronized
    fun restartAudioLoop() {
        val prev = audioLoopJob
        audioLoopJob = null
        ensureAudioLoop(waitForPrevious = prev)
    }

    @Synchronized
    fun ensureAudioLoop(waitForPrevious: Job? = null) {
        if (audioLoopJob?.isActive == true) return
        audioLoopJob = scope.launch {
            if (waitForPrevious != null) {
                try {
                    waitForPrevious.cancelAndJoin()
                } catch (_: Exception) {
                }
            }
            while (isActive) {
                if (!_state.value.hasMicPermission) {
                    _state.update { it.copy(wakeListeningActive = false) }
                    delay(2000L)
                    continue
                }
                if (!loan.hold()) {
                    delay(100L)
                    continue
                }
                var record: AndroidMic24kCapture? = null
                var detector: WakeEar? = null
                try {
                    val sensitivity = _state.value.wakeSensitivity
                    detector = WakeWords.openOrDeaf(sensitivity)
                    val deaf = detector === DeafEar
                    val rate = captureRate ?: AndroidMic24kCapture.captureRateFor(AndroidMic24kCapture.nativeInputRate()).also {
                        // Open the microphone at the rate it really runs at, so Android does not resample
                        // it by linear interpolation, which costs the wake word detector part of its score.
                        captureRate = it
                        Log.i(TAG, "Microphone opened at $it Hz")
                    }
                    record = AndroidMic24kCapture(deviceRate = rate)

                    val frameShorts = ShortArray(VoiceCall.FRAME_SAMPLES)
                    val silence = MicSilence(micTaken, MicGate.present)
                    var micLogAt = 0L
                    var detectorGeneration = wakeCalls.generation
                    var lastBlock: String? = "starting"
                    var scoreAt = 0L
                    var nearMiss = 0f
                    val recent = ArrayDeque<ByteArray>()
                    var opening: WakeOpening? = null
                    var repairAt = SystemClock.elapsedRealtime() + FIRST_REPAIR_MS

                    // Deaf only until the owner's word can be read: then this opens anew.
                    micBack() // It is being opened now anyway.
                    while (isActive && _state.value.hasMicPermission && !loan.wanted && !(deaf && !WakeWords.state.value.unreadable)) {
                        val generation = wakeCalls.generation
                        val pcmBytes = record.nextFrame()
                        val nowElapsed = SystemClock.elapsedRealtime()
                        if (deaf && nowElapsed >= repairAt && repairJob?.isActive != true) {
                            repairAt = nowElapsed + REPAIR_MS
                            repairJob = scope.launch(Dispatchers.IO) { WakeWords.repair() }
                        }
                        val wasSilent = silence.muted
                        silence.hear(pcmBytes)
                        val silent = silence.muted
                        val gate = MicGate.muted(nowElapsed)
                        if (silent && !wasSilent) Log.i(TAG, "Mic went silent (gate=$gate)")
                        if (!silent && wasSilent) Log.i(TAG, "Mic has sound again (gate=$gate)")
                        if (nowElapsed - micLogAt > 60_000L) {
                            micLogAt = nowElapsed
                            Log.i(TAG, "Mic level rms=${rms(pcmBytes)} silent=$silent gate=$gate " +
                                "wake best=${"%.2f".format(maxOf(nearMiss, detector.takePeakScore()))} ($sensitivity, ${if (WakeWords.state.value.useOwn) "own" else "hey_muse"})")
                            nearMiss = 0f
                        }
                        // Only a long press really switches the mic. A short press while muted turns the
                        // light (and the switch's state file) off but leaves the mic cut, so it counts as
                        // muted when either the switch says so or [MicSilence] does.
                        val hwMuted = gate == true || silent
                        val muteQuiet = hwMuted && gate == false

                        if (micBack()) {
                            Log.i(TAG, "The microphone is free again; opening it anew")
                            break
                        }

                        val callActive = isCallActive()
                        if (callActive) {
                            try {
                                when (val answer = opening?.hear(pcmBytes)) {
                                    null -> preRollBuffer.pushFrame(pcmBytes, nowElapsed)
                                    WakeOpening.Answer.Wait -> Unit
                                    WakeOpening.Answer.Silent -> { opening = null; onWakeAlone() }
                                    is WakeOpening.Answer.Speaking -> {
                                        opening = null
                                        Log.i(TAG, "Speech goes on after the wake word (${answer.frames.size * FRAME_MS} ms kept)")
                                        answer.frames.forEach { preRollBuffer.pushFrame(it, nowElapsed) }
                                    }
                                }
                                onFrame()
                            } catch (_: WakeWordBacklogException) {
                                onOverflow()
                                continue
                            }
                        } else opening = null

                        if (!callActive && !hwMuted) onRoom(pcmBytes)

                        if (detectorGeneration != generation) {
                            detector.reset()
                            detectorGeneration = generation
                        }

                        val curState = _state.value
                        val block = listenBlock(curState, nowElapsed, callActive, serviceBlock(), hwMuted, silence.taken, deaf)
                        val shouldDetect = block == null
                        if (block != lastBlock) {
                            Log.i(TAG, "Wake word ${if (block == null) "listening" else "off: $block"}")
                            CallDiagnostics.note("wake ${block ?: "listening"}")
                            lastBlock = block
                        }

                        if (shouldDetect) {
                            recent.addLast(pcmBytes)
                            if (recent.size > WakeOpening.BEFORE_MS / FRAME_MS) recent.removeFirst()
                        } else recent.clear()

                        var woke = false
                        if (shouldDetect || block in SHORT_BLOCKS) {
                            val readTotal = pcmBytes.size / 2
                            ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
                                .asShortBuffer().get(frameShorts, 0, readTotal)
                            if (io.github.muserooms.BuildConfig.DEBUG) MicTap.push(pcmBytes)
                            woke = detector.feed(frameShorts, readTotal)
                            if (woke && !shouldDetect) { woke = false; detector.reset() }
                            if (!woke && shouldDetect && nowElapsed - scoreAt > 1_500L) {
                                // Near misses go to the log, so a wake word that is heard but not
                                // taken can be told from one that never reaches the detector.
                                scoreAt = nowElapsed
                                val peak = detector.takePeakScore()
                                if (peak > nearMiss) nearMiss = peak
                                if (peak >= 0.1f) Log.i(TAG, "Wake score ${"%.2f".format(peak)} (not taken)")
                            }
                        }

                        val cur = _state.value
                        if (woke || cur.wakeListeningActive != shouldDetect || cur.hardwareMicMuted != hwMuted ||
                            cur.micMuteQuiet != muteQuiet) {
                            if (woke) detector.takePeakScore() // starts the next peak afresh
                            _state.update { s ->
                                s.copy(
                                    wakeListeningActive = shouldDetect,
                                    hardwareMicMuted = hwMuted,
                                    micMuteQuiet = muteQuiet,
                                )
                            }
                        }

                        if (woke) nearMiss = 0f
                        if (woke && !isCallActive()) {
                            detector.reset()
                            val before = recent.toList()
                            onWake(generation)
                            if (isCallActive()) opening = WakeOpening(before, FRAME_MS)
                        }
                    }
                    if (loan.wanted) {
                        Log.i(TAG, "Wake word off: phone_call, the call has the microphone")
                        CallDiagnostics.note("wake phone_call")
                        _state.update { it.copy(wakeListeningActive = false) }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Audio capture loop restarting after error: ${e.message}")
                    _state.update { it.copy(wakeListeningActive = false) }
                    delay(1500L)
                } finally {
                    try {
                        record?.close()
                    } catch (_: Exception) {
                    }
                    loan.release()
                    try {
                        detector?.close()
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }
}
