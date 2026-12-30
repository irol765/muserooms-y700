package io.github.muserooms.service

import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine

/** Stands in for waiting: a wait is over when the test says so. With Dispatchers.Unconfined, what follows runs at once. */
internal class Pauses {
    private val waits = ArrayDeque<Pair<Long, CancellableContinuation<Unit>>>()
    /** What is waited for now, in milliseconds. */
    val now: List<Long> get() = waits.filter { it.second.isActive }.map { it.first }

    suspend fun wait(ms: Long) = suspendCancellableCoroutine { waits += ms to it }

    /** Lets the oldest wait end. */
    fun pass() {
        while (true) {
            val (_, wait) = waits.removeFirst()
            if (wait.isActive) return wait.resume(Unit)
        }
    }
}
