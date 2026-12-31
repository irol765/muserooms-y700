package io.github.muserooms.service

/**
 * One push-to-talk exchange on the talk card: what the owner said (the transcript of the
 * voice note, or a stand-in line when no transcript came back) and Muse's reply.
 */
data class PttTurn(val question: String, val reply: String)

/** The talk card keeps only the newest few exchanges; older ones fall off the top. */
const val MAX_PTT_TURNS = 20

/** [turns] with [turn] added at the end, trimmed to the newest [MAX_PTT_TURNS]. */
fun appendPttTurn(turns: List<PttTurn>, turn: PttTurn): List<PttTurn> =
    (turns + turn).takeLast(MAX_PTT_TURNS)
