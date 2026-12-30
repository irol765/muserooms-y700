package io.github.muserooms.ui.standby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WidgetHtmlTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun `the page's viewport gives way to the card's, after the doctype`() {
        val page = withViewport("<!DOCTYPE html><meta name='viewport' content='width=device-width'><p>Hi", 448)
        assertTrue(page.startsWith("<!DOCTYPE html><meta name=\"viewport\" content=\"width=448, user-scalable=no\">"))
        assertFalse(page.contains("device-width"))
        assertTrue(page.endsWith("<p>Hi"))
    }

    @Test fun `every page gets the policy and loses WebRTC before its own code`() {
        val page = withViewport("<script>mine()</script>", 448, setOf("api.example.com"))
        val policy = page.indexOf("Content-Security-Policy")
        assertTrue(policy in 0 until page.indexOf("mine()"))
        assertTrue(page.contains("api.example.com"))
        assertTrue(page.indexOf("RTCPeerConnection") in 0 until page.indexOf("mine()"))
    }

    @Test fun `each widget has a host of its own`() {
        assertNotEquals(widgetHost("a_b"), widgetHost("a-b"))
        assertTrue(Regex("w[0-9a-f]{16}\\.widget\\.local").matches(widgetHost("a_b")))
    }

    @Test fun `a page reaches the files of its own folder only`() {
        val root = tmp.newFolder("weather")
        val index = root.resolve("index.html").apply { writeText("page") }
        tmp.newFolder("weather2").resolve("secret.txt").writeText("no")
        assertEquals(index.canonicalFile, widgetFileAt(root, "/"))
        assertEquals(index.canonicalFile, widgetFileAt(root, null))
        assertEquals(index.canonicalFile, widgetFileAt(root, "/index.html"))
        assertNull(widgetFileAt(root, "/../weather2/secret.txt"))
        assertNull(widgetFileAt(root, "/missing.js"))
    }
}
