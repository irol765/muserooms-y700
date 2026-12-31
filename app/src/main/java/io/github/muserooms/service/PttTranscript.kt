package io.github.muserooms.service

import io.github.muserooms.muse.protocol.ChatReceipt
import org.json.JSONObject

/**
 * Watches one chat's raw subscription events for the words of a voice note the owner has
 * just sent, so the talk card can put the question over Muse's answer.
 *
 * The chat's own results never carry them: `ChatResult` holds only Muse's replies, and
 * the turn machinery drops the user's rows. The raw stream does carry the user's message
 * — as its own event, and inside the conversation transcript that rides with later
 * events — so this tap keeps the user rows it sees go by and, once the send's receipt is
 * known, hands back the one that was this note. Pure apart from its own list: feed one
 * subscription in order, then ask.
 */
internal class PttTranscriptTap {

    private class Candidate(val ids: Set<String>, val text: String)

    private val lock = Any()
    private val candidates = mutableListOf<Candidate>()

    fun feed(event: JSONObject) {
        val payload = event.optJSONObject("payload") ?: return
        if (payload.optJSONObject("metadata")?.opt("is_commentary") == true) return
        synchronized(lock) {
            if (event.optString("event") == "message.user") {
                payloadText(payload)?.let { add(idsOf(payload), it) }
            }
            val rows = payload.optJSONObject("transcript")?.optJSONArray("messages") ?: return
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                if (row.optString("role") != "user") continue
                payloadText(row)?.let { add(idsOf(row), it) }
            }
        }
    }

    /**
     * The words of the note [receipt] acknowledges, or null when the stream never showed
     * them. With no receipt to match against — or no match — a single candidate is taken
     * to be the note: push-to-talk sends one note at a time on this chat.
     */
    fun questionFor(receipt: ChatReceipt?): String? = synchronized(lock) {
        if (receipt != null) {
            // ChatReceipt's own id set is internal to the SDK; its two ids are public.
            val wanted = listOfNotNull(receipt.messageId, receipt.replyToMessageId)
                .flatMap { listOf(it, it.bare()) }.toSet()
            candidates.lastOrNull { c -> c.ids.any { it in wanted } }?.let { return it.text }
        }
        if (candidates.size == 1) candidates[0].text else null
    }

    private fun add(ids: Set<String>, text: String) {
        if (candidates.any { it.ids == ids && it.text == text }) return
        candidates.add(Candidate(ids, text))
        while (candidates.size > MAX_CANDIDATES) candidates.removeAt(0)
    }

    private fun idsOf(row: JSONObject): Set<String> =
        listOf(row.optString("message_id"), row.optString("id"))
            .filter { it.isNotEmpty() }
            .flatMap { listOf(it, it.bare()) }
            .toSet()

    /** A message row's words, wherever this payload keeps them; the transcript's rows first. */
    private fun payloadText(row: JSONObject): String? {
        val parts = row.optJSONArray("content")
        if (parts != null) {
            val joined = (0 until parts.length()).mapNotNull { i ->
                val part = parts.optJSONObject(i) ?: return@mapNotNull null
                if (part.optString("type") == "text") part.optString("text").takeIf { it.isNotBlank() } else null
            }.joinToString("\n")
            cleaned(joined)?.let { return it }
        }
        cleaned(row.optString("display_text"))?.let { return it }
        (row.opt("transcript") as? String)?.let { cleaned(it)?.let { text -> return text } }
        cleaned(row.optString("text"))?.let { return it }
        (row.opt("content") as? String)?.let { cleaned(it)?.let { text -> return text } }
        return null
    }

    private fun cleaned(raw: String): String? =
        raw.filter { it >= ' ' || it == '\n' }.trim().take(MAX_TEXT).takeIf { it.isNotEmpty() }

    private fun String.bare() = removePrefix("assistant-msg-")

    private companion object {
        const val MAX_CANDIDATES = 32
        const val MAX_TEXT = 4_000
    }
}
