package io.github.muserooms.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallOutTest {
    @Test
    fun severalPeopleGoBackToMuse() {
        val json = CallOut.choiceJson(listOf(Callee("Hanako", "090-0000-0001", "mobile"), Callee("Hanako", "03-0000-0001", "work")))
        assertEquals("choose", json.getString("result"))
        assertEquals(listOf("mobile", "work"), (0..1).map { json.getJSONArray("people").getJSONObject(it).getString("kind") })
        assertTrue(json.getString("note").contains("Nobody was called"))
    }
}
