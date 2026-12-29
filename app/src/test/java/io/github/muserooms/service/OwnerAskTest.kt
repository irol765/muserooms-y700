package io.github.muserooms.service

import io.github.muserooms.service.OwnerAsk.Answer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class OwnerAskTest {
    private fun answer(said: String) = OwnerAsk.voiceAnswer(said)

    @Test fun yesForThisTime() {
        for (said in listOf("許可", "いいよ", "うん、いいよ。", "はい", "どうぞ", "読んで", "OK", "Allow",
            "いいよいいよ", "あ、いいよ", "もちろんいいよ", "はい、お願いします", "許可してください", "今回だけ許可", "Yes, please", "Allow once")) {
            assertEquals(said, Answer.ONCE, answer(said))
        }
    }

    @Test fun yesForGood() {
        for (said in listOf("今後も許可", "いつもいいよ", "これからは読んでいいよ", "Always allow", "はい、今後も許可します", "次からもお願い", "Yes, always allow it")) {
            assertEquals(said, Answer.ALWAYS, answer(said))
        }
    }

    @Test fun noWinsOverYesWords() {
        for (said in listOf("拒否", "だめ", "いいえ", "ううん", "許可しない", "今後は読まないで", "やめて", "No", "Deny")) {
            assertEquals(said, Answer.DENY, answer(said))
        }
    }

    @Test fun otherTalkIsNotAnAnswer() {
        assertNull(answer("昨日の天気はどうだった？"))
        assertNull(answer("いいです"))
        assertNull(answer(""))
        assertNull(answer("Allow it now please and then tell me what came in"))
    }

    @Test fun wordsOfAnAnswerInOtherTalkAreNoAnswer() {
        for (said in listOf("これから出かけるね", "いつも通りだよ", "ずっと雨だね", "I always forget", "Tokyoの天気", "book a table",
            "はい、それで明日の天気は？", "もういいよ", "いつも", "always")) {
            assertNull(said, answer(said))
        }
    }

    @Test fun theRequestItselfComingLateIsNoAnswer() {
        for (said in listOf("LINEの通知読んで", "さっきの電話要約して、お願い", "Read my notifications please")) assertNull(said, answer(said))
    }

    @Test fun onlyAClearYesTakesMusesCall() {
        for (yes in listOf("いいよ", "いいよ！", "うん、いいよ", "はい", "どうぞ", "大丈夫", "ヘイミューズ、いいよ", "OK", "Sure",
            "いいですよ", "うんうん", "はい、お願いします", "もちろんいいよ", "Yeah sure",
            "いいよどうした？", "いいよ、どうしたの？", "うん、なに？", "はい、何？",
            "良いよ、どう？", "良いよどうした？", "イイヨ", "オッケー", "ええよ", "了解", "よろしくお願いします")) {
            assertTrue(yes, OwnerAsk.clearYes(yes))
        }
        for (no in listOf("だめ", "今はだめ", "あとで", "いいよ、でもあとで", "大丈夫じゃない", "見ない", "いや",
            "音量下げて", "今日の天気は", "", "うーん",
            "うん、ちょっと待って", "はい、今忙しい", "大丈夫、今忙しい", "いいよって言いたいけど", "無理")) {
            assertFalse(no, OwnerAsk.clearYes(no))
        }
    }

    @Test fun `only a bare yes makes a phone call`() {
        for (yes in listOf("はい", "うん、お願い。", "かけて", "OK", "Yes, please")) assertEquals(yes, true, OwnerAsk.callAnswer(yes))
        for (no in listOf("いいえ", "やっぱりやめて", "キャンセル", "No, thanks")) assertEquals(no, false, OwnerAsk.callAnswer(no))
        for (other in listOf("花子さんに電話かけて", "花子に発信して", "はい、もしもし聞こえる？", "", "ちょっと待って")) assertEquals(other, null, OwnerAsk.callAnswer(other))
    }

    @Test fun chineseAnswersAreWholeOnes() {
        for (t in listOf("允许一次", "允許一次", "可以。", "好的", "同意")) assertEquals(t, Answer.ONCE, answer(t))
        for (t in listOf("始终允许", "一律允許", "永远允许")) assertEquals(t, Answer.ALWAYS, answer(t))
        for (t in listOf("拒绝", "拒絕", "不可以", "不要", "不允许")) assertEquals(t, Answer.DENY, answer(t))
        for (t in listOf("可以吗？", "可以嗎", "你可以告诉我天气吗", "允许什么", "好像不对", "不可以吗")) assertNull(t, answer(t))
        for (t in listOf("好的", "拨打", "可以")) assertEquals(t, true, OwnerAsk.callAnswer(t))
        for (t in listOf("不要", "取消", "別打")) assertEquals(t, false, OwnerAsk.callAnswer(t))
        for (t in listOf("给花子打电话", "打电话给花子好吗", "可以吗")) assertNull(t, OwnerAsk.callAnswer(t))
        for (t in listOf("好的", "好的，怎么了？", "可以", "請說")) assertTrue(t, OwnerAsk.clearYes(t))
        for (t in listOf("不要", "等一下", "好的，等一下", "可以吗", "现在很忙", "取消")) assertFalse(t, OwnerAsk.clearYes(t))
    }
}
