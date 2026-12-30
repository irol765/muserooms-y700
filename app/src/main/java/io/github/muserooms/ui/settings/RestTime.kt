package io.github.muserooms.ui.settings

import android.content.SharedPreferences

/** After how many idle minutes Muse goes to sleep by itself, or never; kept in [prefs]. */
internal class RestTime(private val prefs: SharedPreferences) {
    val enabled get() = prefs.getBoolean(PREF_AUTO_DIM_ENABLED, true)
    val minutes get() = prefs.getInt(PREF_AUTO_DIM_MINUTES, AUTO_DIM_DEFAULT_MINUTES)

    /** The place of the choice in the settings row: 0 is off, then [CHOICES]. */
    val index: Int
        get() {
            val sleepMinutes = if (enabled) minutes else 0
            return (listOf(0) + CHOICES).indexOf(sleepMinutes)
        }

    fun choose(index: Int) {
        prefs.edit().apply {
            putBoolean(PREF_AUTO_DIM_ENABLED, index > 0)
            if (index > 0) putInt(PREF_AUTO_DIM_MINUTES, CHOICES[index - 1])
        }.apply()
    }

    companion object {
        val CHOICES = listOf(5, 10, 30, 60)
        private const val PREF_AUTO_DIM_ENABLED = "auto_dim_enabled"
        private const val PREF_AUTO_DIM_MINUTES = "auto_dim_minutes"
        private const val AUTO_DIM_DEFAULT_MINUTES = 10
    }
}
