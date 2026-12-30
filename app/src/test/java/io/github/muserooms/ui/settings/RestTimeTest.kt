package io.github.muserooms.ui.settings

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RestTimeTest {
    private val prefs = FakePrefs()
    private val rest = RestTime(prefs)

    @Test fun sleepsAfterTenMinutesUntilTheOwnerChooses() {
        assertTrue(rest.enabled)
        assertEquals(10, rest.minutes)
        assertEquals(2, rest.index)
    }

    @Test fun eachChoiceIsReadBackAtItsPlace() {
        (0..RestTime.CHOICES.size).forEach { rest.choose(it); assertEquals(it, rest.index) }
        assertEquals(60, rest.minutes)
    }

    @Test fun offKeepsTheMinutes() {
        rest.choose(1)
        rest.choose(0)
        assertFalse(rest.enabled)
        assertEquals(5, rest.minutes)
        assertEquals(0, rest.index)
    }

    @Test fun minutesThatAreNoChoiceLightNothing() {
        prefs.kept["auto_dim_minutes"] = 7
        assertEquals(-1, rest.index)
    }
}

/** Settings kept in a map. */
private class FakePrefs : SharedPreferences, SharedPreferences.Editor {
    val kept = HashMap<String, Any?>()
    override fun getAll() = kept
    override fun getString(key: String, d: String?) = kept[key] as String? ?: d
    override fun getStringSet(key: String, d: MutableSet<String>?) = d
    override fun getInt(key: String, d: Int) = kept[key] as Int? ?: d
    override fun getLong(key: String, d: Long) = kept[key] as Long? ?: d
    override fun getFloat(key: String, d: Float) = kept[key] as Float? ?: d
    override fun getBoolean(key: String, d: Boolean) = kept[key] as Boolean? ?: d
    override fun contains(key: String) = key in kept
    override fun edit() = this
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun putString(key: String, v: String?) = apply { kept[key] = v }
    override fun putStringSet(key: String, v: MutableSet<String>?) = apply { kept[key] = v }
    override fun putInt(key: String, v: Int) = apply { kept[key] = v }
    override fun putLong(key: String, v: Long) = apply { kept[key] = v }
    override fun putFloat(key: String, v: Float) = apply { kept[key] = v }
    override fun putBoolean(key: String, v: Boolean) = apply { kept[key] = v }
    override fun remove(key: String) = apply { kept.remove(key) }
    override fun clear() = apply { kept.clear() }
    override fun commit() = true
    override fun apply() = Unit
}
