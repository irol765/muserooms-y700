package io.github.muserooms.service

/**
 * The owner's answer to a question on the screen (Muse reading the iPhone's notices, a widget
 * reaching a host): no, yes this time, or yes from now on. While a question shows, words said in
 * the conversation answer it too ([answerByVoice]).
 */
object OwnerAsk {
    enum class Answer { ONCE, ALWAYS, DENY }

    /** The question on screen, which takes an answer said aloud; null when none shows. */
    @Volatile var voiceTarget: ((Answer) -> Unit)? = null

    /** The question whether to make a phone call, which takes a yes or a no said aloud; null when none shows. */
    @Volatile var callTarget: ((Boolean) -> Unit)? = null

    /**
     * A yes or a no to making a phone call, or null. Only when nothing else is said: the owner's own request
     * ("田中さんに電話かけて") can reach here a moment late, and must not be taken for the yes.
     */
    internal fun callAnswer(said: String): Boolean? {
        val t = said.filterNot { it.isWhitespace() || it in "、。，,.!！?？「」" }.lowercase()
        ChineseAnswers.yesOrNo(t)?.let { return it }
        return if (t in CALL_YES) true else if (t in CALL_NO) false else null
    }

    /** An answer said in the conversation while a question shows; true if it was one. */
    fun answerByVoice(said: String): Boolean {
        callTarget?.let { target ->
            val yes = callAnswer(said) ?: return false
            android.os.Handler(android.os.Looper.getMainLooper()).post { target(yes) }
            return true
        }
        val target = voiceTarget ?: return false
        val answer = voiceAnswer(said) ?: return false
        android.os.Handler(android.os.Looper.getMainLooper()).post { target(answer) }
        return true
    }

    /** What the owner's words answer, or null if they are about something else. */
    internal fun voiceAnswer(said: String): Answer? {
        val t = said.filterNot { it.isWhitespace() || it in "、。，,.!！?？「」" }.lowercase()
        if (t.isEmpty() || t.length > 24) return null
        ChineseAnswers.permission(t)?.let { return it }
        if (t == "no" || t.startsWith("no,") || DENY_WORDS.any { it in t }) return Answer.DENY
        // Nothing but the answer: "これから出かけるね", or the request itself ("通知読んで") coming late, is no yes.
        if (!ONLY_AN_ANSWER.matches(t) || ONCE_WORDS.none { it in t }) return null
        return if (ALWAYS_WORDS.any { it in t }) Answer.ALWAYS else Answer.ONCE
    }

    /**
     * A yes to Muse's call: a yes word, and nothing that puts it off. "いいよ、どうした？" is a yes;
     * "うん、ちょっと待って", "はい、今忙しい" and "いいよって言いたいけど" are not.
     */
    internal fun clearYes(said: String): Boolean {
        val t = kana(said.filterNot { it.isWhitespace() || it in "、。，,.!！?？「」~〜" }.lowercase())
        if (t.isEmpty() || t.length > 20) return false
        if (ChineseAnswers.clearYes(t)) return true
        if (t == "no" || DENY_WORDS.any { it in t } || NOT_NOW_WORDS.any { it in t }) return false
        return YES_WORDS.any { it in t }
    }

    /**
     * The same words however the transcript writes them: katakana as hiragana, and the kanji of a
     * yes ("良いよ", "宜しく") as kana.
     */
    private fun kana(text: String): String {
        val b = StringBuilder(text.length)
        for (c in text) b.append(if (c in '\u30A1'..'\u30F6') c - 0x60 else c)
        return b.toString().replace("良い", "いい").replace("善い", "いい").replace("好い", "いい")
            .replace("宜しく", "よろしく").replace("願い", "ねがい")
    }

    private val YES_WORDS = listOf("いいよ", "いいですよ", "いいね", "いいっすよ", "ええよ", "おっけー", "どうぞ", "おねがい",
        "よろしく", "大丈夫", "うん", "はい", "了解", "okay", "yeah", "sure", "yes", "ok")
    /** Words that put the yes off: wait, busy, later, but. */
    private val NOT_NOW_WORDS = listOf("待って", "まって", "忙し", "いそがし", "ちょっと", "無理", "むり", "あとで", "後で", "今は",
        "今度", "また", "けど", "でも", "ない", "later", "wait", "busy", "but", "not")

    private val CALL_YES = setOf("はい", "うん", "ええ", "お願い", "お願いします", "おねがい", "おねがいします", "発信", "発信して", "かけて", "かけてください",
        "いいよ", "はいお願いします", "うんお願い", "はいかけて", "うんかけて", "ok", "okay", "オッケー", "yes", "yesplease", "sure", "callthem", "goahead")
    private val CALL_NO = setOf("いいえ", "いや", "ううん", "だめ", "ダメ", "やめて", "やめる", "やっぱりやめて", "やっぱりいい", "キャンセル", "かけないで",
        "no", "nothanks", "cancel", "don't", "stop")
    private val DENY_WORDS = listOf("拒否", "だめ", "ダメ", "駄目", "いいえ", "ううん", "いや", "嫌", "やめ", "しない",
        "読まないで", "見ないで", "断", "deny", "don't", "ノー", "のー", "結構")
    private val ALWAYS_WORDS = listOf("今後", "いつも", "常に", "ずっと", "次から", "これから", "always")
    private val ONCE_WORDS = listOf("許可", "いいよ", "いいですよ", "オッケー", "okay", "ok", "はい", "どうぞ",
        "読んで", "お願い", "うん", "ええ", "yes", "yeah", "sure", "allow")
    /** What may stand around an answer without making it something else. */
    private val AROUND_AN_ANSWER = listOf("ヘイミューズ", "heymuse", "あ", "じゃあ", "まあ", "もちろん", "今回", "一度", "のみ", "だけ", "は", "も", "で", "なら",
        "ね", "よ", "です", "します", "する", "して", "ください", "once", "it", "please", "thistime", "fromnowon")
    private val ONLY_AN_ANSWER = Regex((ALWAYS_WORDS + ONCE_WORDS + AROUND_AN_ANSWER).joinToString("|", "(?:", ")+", transform = Regex::escape))
}
