package io.github.muserooms.service

import android.content.SharedPreferences

/** The note display.card pinned, kept per owner so a restart or reboot does not drop it. */
internal class PinnedNotes(private val prefs: () -> SharedPreferences?) {
    fun saved(ownerKey: String?): String =
        ownerKey?.takeIf { it.isNotEmpty() }?.let { prefs()?.getString(it, null) } ?: ""

    fun save(ownerKey: String, text: String) {
        if (ownerKey.isEmpty()) return
        prefs()?.edit()?.apply { if (text.isEmpty()) remove(ownerKey) else putString(ownerKey, text) }?.apply()
    }

    fun clear() { prefs()?.edit()?.clear()?.apply() }
}
