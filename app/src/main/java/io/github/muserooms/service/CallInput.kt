package io.github.muserooms.service

import io.github.muserooms.muse.protocol.VoicePcmSource
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer

internal class CallInput(
    private val buffer: PreRollFrameBuffer,
    private val ready: kotlinx.coroutines.channels.ReceiveChannel<Unit>,
    // TEMP-WK424-CALLDIAG: told once, when the call first takes a mic frame. Removed with it.
    // Before [active], so a trailing lambda still means [active].
    private val onFirstFrame: () -> Unit = {},
    private val active: () -> Boolean,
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
