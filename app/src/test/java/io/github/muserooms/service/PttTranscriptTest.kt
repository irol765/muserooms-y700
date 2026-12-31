package io.github.muserooms.service

import io.github.muserooms.muse.protocol.ChatReceipt
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PttTranscriptTest {

    private fun userEvent(id: String, text: String) = JSONObject()
        .put("type", "event").put("event", "message.user")
        .put("payload", JSONObject().put("message_id", id).put("display_text", text))

    private fun transcriptEvent(userId: String, userText: String, replyId: String = "a1") = JSONObject()
        .put("type", "event").put("event", "message.assistant")
        .put("payload", JSONObject()
            .put("message_id", replyId)
            .put("transcript", JSONObject().put("messages", JSONArray()
                .put(JSONObject().put("role", "user").put("id", userId)
                    .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", userText))))
                .put(JSONObject().put("role", "assistant").put("id", replyId)
                    .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", "the answer")))))))

    @Test
    fun `the note's own event carries its words`() {
        val tap = PttTranscriptTap()
        tap.feed(userEvent("m1", "what is the weather"))
        assertEquals("what is the weather", tap.questionFor(ChatReceipt("m1", "s1")))
    }

    @Test
    fun `the transcript riding with the reply carries the question`() {
        val tap = PttTranscriptTap()
        tap.feed(transcriptEvent("m7", "play some music"))
        assertEquals("play some music", tap.questionFor(ChatReceipt("m7", "s1")))
    }

    @Test
    fun `the matched note wins over other user rows`() {
        val tap = PttTranscriptTap()
        tap.feed(userEvent("m1", "from the phone"))
        tap.feed(transcriptEvent("m2", "from the tablet"))
        assertEquals("from the tablet", tap.questionFor(ChatReceipt("m2", "s1")))
        assertEquals("from the phone", tap.questionFor(ChatReceipt("m1", "s1")))
    }

    @Test
    fun `one unmatched candidate is taken to be the note`() {
        val tap = PttTranscriptTap()
        tap.feed(userEvent("m9", "only words"))
        assertEquals("only words", tap.questionFor(ChatReceipt("other", "s1")))
        assertEquals("only words", tap.questionFor(null))
    }

    @Test
    fun `no words on the stream, no question`() {
        val tap = PttTranscriptTap()
        assertNull(tap.questionFor(ChatReceipt("m1", "s1")))
        tap.feed(userEvent("m1", "one"))
        tap.feed(userEvent("m2", "two"))
        assertNull(tap.questionFor(ChatReceipt("m3", "s1")))
    }

    @Test
    fun `commentary and assistant rows are not the owner's words`() {
        val tap = PttTranscriptTap()
        tap.feed(JSONObject().put("type", "event").put("event", "message.user")
            .put("payload", JSONObject().put("message_id", "m1").put("display_text", "a note to itself")
                .put("metadata", JSONObject().put("is_commentary", true))))
        tap.feed(transcriptEvent("m2", "real words", replyId = "a9"))
        assertNull(tap.questionFor(ChatReceipt("m1", "s1")))
        assertEquals("real words", tap.questionFor(ChatReceipt("m2", "s1")))
    }
}
