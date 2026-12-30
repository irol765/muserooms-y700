package io.github.muserooms.ui.settings

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DayTextTest {
    @Test fun aDayIsWrittenAsTheLanguageDoes() {
        assertEquals("Dec 28, 2026", dayText("2026-12-28", Locale.US))
        assertEquals("2026/12/28", dayText("2026-12-28", Locale.JAPAN))
    }

    @Test fun whatIsNoDayIsLeftOut() {
        assertNull(dayText("", Locale.US))
        assertNull(dayText("2026-13-01", Locale.US))
    }
}
