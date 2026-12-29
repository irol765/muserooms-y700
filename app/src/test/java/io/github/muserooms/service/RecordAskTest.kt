package io.github.muserooms.service

import io.github.muserooms.muse.protocol.CommandFailure
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordAskTest {
    private val set = mutableListOf<Boolean>()

    @Test
    fun `on needs the owner's press, off does not`() = runBlocking {
        val no = async(start = CoroutineStart.UNDISPATCHED) { runCatching { RecordAsk.set(true, isOn = false) { set += it } } }
        RecordAsk.answer(RecordAsk.question.value!!, false)
        assertEquals("declined", (no.await().exceptionOrNull() as CommandFailure).code)
        assertEquals(emptyList<Boolean>(), set)
        val yes = async(start = CoroutineStart.UNDISPATCHED) { RecordAsk.set(true, isOn = false) { set += it } }
        RecordAsk.answer(RecordAsk.question.value!!, true)
        assertEquals(true, yes.await().getBoolean("auto_record"))
        RecordAsk.set(false, isOn = true) { set += it }
        assertEquals(listOf(true, false), set)
        assertNull(RecordAsk.question.value)
    }
}
