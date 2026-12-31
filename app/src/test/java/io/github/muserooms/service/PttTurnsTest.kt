package io.github.muserooms.service

import org.junit.Assert.assertEquals
import org.junit.Test

class PttTurnsTest {

    @Test
    fun `turns keep their order, question over answer`() {
        var turns = emptyList<PttTurn>()
        turns = appendPttTurn(turns, PttTurn("first question", "first answer"))
        turns = appendPttTurn(turns, PttTurn("second question", "second answer"))
        assertEquals(
            listOf(PttTurn("first question", "first answer"), PttTurn("second question", "second answer")),
            turns,
        )
    }

    @Test
    fun `only the newest twenty turns stay`() {
        var turns = emptyList<PttTurn>()
        for (i in 1..25) turns = appendPttTurn(turns, PttTurn("q$i", "r$i"))
        assertEquals(MAX_PTT_TURNS, turns.size)
        assertEquals("q6", turns.first().question)
        assertEquals("q25", turns.last().question)
    }
}
