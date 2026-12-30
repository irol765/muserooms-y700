package io.github.muserooms.talk

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EndWordsTest {
    @Test fun endWordsAlone() {
        for (t in listOf("終わり", "終わり。", "終了", "終了ー", "もういいよ", "もういい", "終わり。終わり。", "バイバイバイバイ", "キャンセルです", "Stop.", "never mind", "バイバイ！", "バイバーイ", "じゃあね", "Bye-bye.")) {
            assertTrue(t, EndWords.matches(t))
        }
    }

    @Test fun laterOnlyGoodbyes() {
        assertTrue(EndWords.matches("バイバイ", first = false))
        assertTrue(EndWords.matches("終了します", first = false))
        assertFalse(EndWords.matches("ストップ", first = false))
        assertFalse(EndWords.matches("大丈夫", first = false))
    }

    @Test fun sentencesWithEndWordsAreNot() {
        for (t in listOf("終わりの時間を教えて", "今日の予定は？", "ストップウォッチ", "")) {
            assertFalse(t, EndWords.matches(t))
        }
    }

    @Test fun chinese() {
        for (t in listOf("再见", "再見！", "拜拜", "拜拜拜拜")) assertTrue(t, EndWords.matches(t, first = false))
        assertTrue(EndWords.matches("取消"))
        assertFalse(EndWords.matches("取消", first = false))
        assertFalse(EndWords.matches("什么时候结束"))
    }
}
