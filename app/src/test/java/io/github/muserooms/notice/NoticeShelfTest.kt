package io.github.muserooms.notice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The iPhone notices on screen: newest first, two at most. */
class NoticeShelfTest {
    private fun n(uid: Int, title: String = "t$uid") = PhoneNotice(uid, "a.b", "App", title, "")

    @Test fun keepsTheNewestTwoNewestFirst() {
        val shelf = NoticeShelf()
        shelf.add(n(1)); shelf.add(n(2)); shelf.add(n(3))
        assertEquals(listOf(3, 2), shelf.shown.map { it.uid })
    }

    @Test fun aNoticeSentAgainReplacesItself() {
        val shelf = NoticeShelf()
        shelf.add(n(1)); shelf.add(n(2)); shelf.add(n(1, "again"))
        assertEquals(listOf(1, 2), shelf.shown.map { it.uid })
        assertEquals("again", shelf.shown.first().title)
    }

    @Test fun removesOneAndSaysWhetherItWasShown() {
        val shelf = NoticeShelf()
        shelf.add(n(1)); shelf.add(n(2))
        assertTrue(shelf.remove(2))
        assertFalse(shelf.remove(9))
        assertEquals(listOf(1), shelf.shown.map { it.uid })
        shelf.clear()
        assertTrue(shelf.shown.isEmpty())
    }
}
