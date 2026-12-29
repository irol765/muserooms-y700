package io.github.muserooms.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs

/**
 * Counts what makes a voice sound broken, as it arrived and before anything is done to it: to tell a voice that came
 * broken from one that was spoiled here. Numbers only, never the sound. For 16-bit mono sound; pure.
 */
internal class VoiceCheck {
    private var samples = 0L
    private var clipped = 0L
    private var clicks = 0
    private var breaks = 0
    private var power = 0.0
    private var stepPower = 0.0
    private var last = 0
    private var talking = false

    /** [pcm] as it arrived; [waiting]: how many bytes were still to be played before it. */
    fun feed(pcm: ByteArray, waiting: Int) {
        val s = ShortArray(pcm.size / 2)
        if (s.isEmpty()) return
        ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(s)
        var before = last
        var stepSum = 0L
        for (v in s) { stepSum += abs(v - before); before = v.toInt() }
        // A click is a step far beyond the others around it.
        val far = maxOf(CLICK_LEAST, stepSum / s.size * CLICK_TIMES)
        before = last
        var sum = 0.0
        for (v in s) {
            val step = v - before
            if (abs(step) > far) clicks++
            if (abs(v.toInt()) >= FULL) clipped++
            sum += v.toDouble() * v
            stepPower += step.toDouble() * step
            before = v.toInt()
        }
        // Nothing was left to play while a word was going on: the rest came too late.
        if (talking && waiting <= 0) breaks++
        talking = sum / s.size > TALKING * TALKING
        last = before
        power += sum
        samples += s.size
    }

    /** For the log; null when nothing was said. [clicks], [breaks] and the share of hiss are what a rough voice raises. */
    fun report(): String? = if (samples == 0L || power == 0.0) null else String.format(Locale.ROOT,
        "clicks %d, breaks %d, cut off %.2f%%, hiss %.1f%%", clicks, breaks, clipped * 100.0 / samples, stepPower / power * 50)

    private companion object {
        const val CLICK_LEAST = 2_500L
        const val CLICK_TIMES = 12
        const val FULL = 32_700
        /** The level of a frame inside a word. */
        const val TALKING = 600.0
    }
}
