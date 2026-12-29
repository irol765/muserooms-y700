package io.github.muserooms.service

import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayTextTest {
    @Test fun controlCharactersNeverReachTheScreen() =
        assertEquals("a[31mb\nc\td", sanitizeDisplayText("a\u001B[31mb\n\u0000c\td\u0007\r"))

    @Test fun wordsInAnyScriptStayAsTheyAre() =
        "夕食は7時、いい？ 好的 😀👍🏽".let { assertEquals(it, sanitizeDisplayText(it)) }
}
