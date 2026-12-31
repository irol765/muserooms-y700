package io.github.muserooms.service

import android.content.Context

/**
 * The owner's conversation-style choice, kept across restarts like the call volume
 * ([CallVolume]): a device that reboots must not quietly fall back to the realtime call
 * the owner moved away from.
 */
internal object PttMode {
    private const val PREFS = "ptt_mode"
    private const val KEY = "push_to_talk"

    fun load(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun save(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    }
}
