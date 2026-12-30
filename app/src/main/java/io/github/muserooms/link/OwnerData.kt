package io.github.muserooms.link

import android.content.Context
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.service.Features
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.service.PinnedNotes
import io.github.muserooms.wake.VoiceRecorder
import io.github.muserooms.wake.WakeWords
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** What was made for the owner: it goes when the pairing does, so the next owner never sees it. */
internal class OwnerData(private val _state: MutableStateFlow<MuseRoomsUiState>, private val notes: PinnedNotes) {
    /** The store has wiped [files]: every feature lets go of what was theirs, and the pinned notes go. */
    fun forget(ctx: Context) {
        notes.clear()
        Features.all.forEach { it.forgetOwner(ctx) }
        _state.update { it.copy(pinnedNotice = "") }
    }

    companion object {
        /** Deleted by the store with the pairing. Device settings (display, calls, kiosk) stay with the device. */
        fun files(filesDir: File) = listOf(
            File(filesDir, "room"), File(filesDir, "widgets"), File(filesDir, "notices.json"),
            File(filesDir, PhoneNotices.LOG_FILE), File(filesDir, PhoneNotices.PLAIN_LOG_FILE),
            File(filesDir, VoiceRecorder.FOLDER), File(filesDir, WakeWords.FILE),
        )
    }
}
