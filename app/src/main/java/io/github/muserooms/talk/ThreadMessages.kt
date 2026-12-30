package io.github.muserooms.talk

import io.github.muserooms.muse.protocol.LiveReplies
import org.json.JSONObject

/**
 * Picks Muse's finished messages out of the events of one chat, each once. [thread] is null for the main chat.
 * What is older than [since] (epoch ms) is no news. Pure; feed one subscription in order.
 */
internal class ThreadMessages(thread: String?, private val since: Long) {
    class Message(val id: String, val text: String)

    private val main = thread == null
    private val replies = LiveReplies(thread)
    private val told = HashSet<String>()

    fun feed(event: JSONObject): Message? {
        val p = event.optJSONObject("payload") ?: return null
        if (event.optLong("ts_ms", since) < since) return null
        if (main && p.optBoolean("is_thread")) return null
        // Muse's notes to itself.
        if (p.optJSONObject("metadata")?.optBoolean("is_commentary") == true || p.optString("recipient").trim().equals("commentary", true)) return null
        val reply = replies.feed(event)?.takeIf { it.done } ?: return null
        val text = readable(reply.text)
        if (text.isEmpty() || !told.add(reply.messageId)) return null
        return Message(reply.messageId, text)
    }

    companion object {
        /** As the captions show it: no widgets, no marks of emphasis, not endless. */
        fun readable(raw: String): String = sanitizeDisplayText(raw.replace(WIDGET, " "))
            .replace("**", "").replace(HEADING, "").replace(BLANKS, "\n").trim()
            .let { if (it.length > MOST) it.take(MOST).trimEnd() + "…" else it }

        private val WIDGET = Regex("""\s*\[\[hatch_widget:.*?(]]|$)\s*""", RegexOption.DOT_MATCHES_ALL)
        private val HEADING = Regex("""(?m)^#{1,6}\s+""")
        /** The captions part their lines by an empty one. */
        private val BLANKS = Regex("""\n\s*\n+""")
        private const val MOST = 600
    }
}
