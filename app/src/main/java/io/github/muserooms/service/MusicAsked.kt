package io.github.muserooms.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the owner or Muse asked to see of the music, for the screen to follow. Times are elapsedRealtime ms; 0: never. */
internal class MusicAsked(private val now: () -> Long) {
    private val _asked = MutableStateFlow(0L)
    /** When Muse last started or changed the music, or the player was asked for; the screen shows the card then. */
    val asked: StateFlow<Long> = _asked
    /** How long the player that was asked for last stays, or null for its usual time. */
    @Volatile var askedMs: Long? = null
        private set
    private val _putAway = MutableStateFlow(0L)
    val putAway: StateFlow<Long> = _putAway
    private val _queueAsked = MutableStateFlow(0L)
    /** When the list was asked for on the screen (media.show_queue). */
    val queueAsked: StateFlow<Long> = _queueAsked
    /**
     * Muse or "Hey Muse, stop" paused the music: the home screen puts the card away and goes
     * back to the centre at once, where a pause from the card's own button leaves it up.
     * Cleared when the music plays again.
     */
    val voicePaused = MutableStateFlow(false)

    fun showPlayer(ms: Long?) {
        askedMs = ms
        voicePaused.value = false
        _asked.value = now()
    }

    fun hidePlayer() { _putAway.value = now() }

    fun showQueue(at: Long) { _queueAsked.value = at }
}
