package io.github.muserooms.service

/**
 * The words of a voice note, as they ride the chat stream, can carry the platform's
 * attachment references with them — `[file:audio/wav workspace/…/voice_note-….wav]`
 * after the words, or in place of them. That is machine text, not anything the owner
 * said, so before the talk card shows a question the references come out. Only the
 * known attachment shapes go: a bracketed line that opens with one of the platform's
 * attachment kinds. Ordinary bracketed words are the owner's and stay.
 */
internal object PttTextClean {

    private val ATTACHMENT_REF =
        Regex("""\[(?:file|image|audio|video):[^\]]*]""", RegexOption.IGNORE_CASE)

    private val SPACES = Regex("""[ \t]+""")

    /** [raw] with every attachment reference removed and the leftover spacing tidied. */
    fun clean(raw: String): String =
        ATTACHMENT_REF.replace(raw, "")
            .lines()
            .map { it.replace(SPACES, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
}
