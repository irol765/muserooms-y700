package io.github.muserooms.service

import io.github.muserooms.muse.protocol.VoicePcmSource
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer

internal class CallInput(
    private val buffer: PreRollFrameBuffer,
    private val ready: kotlinx.coroutines.channels.ReceiveChannel<Unit>,
    private val active: () -> Boolean,
    // TEMP-WK424-CALLDIAG: told once, when the call first takes a mic frame. Removed with it.
    private val onFirstFrame: () -> Unit = {},
) : VoicePcmSource {
    override val realtime = true
    // Both entry points rely on CallSilenceTimer. The independent wake guard can reject quiet speech.
    override val wakePreRollBytes: Int? get() = null
    override fun backlogBytes() = buffer.backlogBytes()

    private var frameTaken = false

    override suspend fun nextFrame(): ByteArray? {
        while (active()) {
            buffer.pollTriggeredFrame()?.let {
                if (!frameTaken) {
                    frameTaken = true
                    onFirstFrame()
                }
                return it
            }
            // Sleep until the mic loop says a frame arrived (every 40 ms), not on a 10 ms poll.
            kotlinx.coroutines.withTimeoutOrNull(80L) { ready.receive() }
        }
        return null
    }
}
