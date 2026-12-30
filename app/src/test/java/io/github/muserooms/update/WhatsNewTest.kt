package io.github.muserooms.update

import org.junit.Assert.assertFalse
import org.json.JSONObject
import io.github.muserooms.muse.protocol.CommandFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WhatsNewTest {
    private val english = File("../docs/whats-new.md").readText()
    private val japanese = File("../docs/ja/whats-new.md").readText()

    @Test
    fun `versions with their changes and the commands behind them`() {
        val got = WhatsNew.parse("# T\n\nIntro\n\n## Next version\n\n- soon <!-- a.b, c.d -->\n\n## 0.3.1 - 2026-12-28\n\n- one\n- two\n\n## 0.3.0 - 2026-12-27\n\n- three\n")
        assertEquals(listOf(
            WhatsNew.Version("Next version", "", listOf(WhatsNew.Change("soon", listOf("a.b", "c.d")))),
            WhatsNew.Version("0.3.1", "2026-12-28", listOf(WhatsNew.Change("one"), WhatsNew.Change("two"))),
            WhatsNew.Version("0.3.0", "2026-12-27", listOf(WhatsNew.Change("three")))), got)
        assertEquals(emptyList<WhatsNew.Version>(), WhatsNew.parse("## Next version\n"))
    }

    private val sample = WhatsNew.parse("""
        |## 次のバージョン
        |
        |- one <!-- a.b -->
        |
        |<!-- in development: two | a.b, c.d -->
        |<!-- in development: three -->
        |
        |## 0.2.0 - 2026-12-28
        |
        |- four
        |
        |## 0.1.0 - 2026-12-27
        |
        |- five
        """.trimMargin())

    private fun told(version: String = "", since: String = "", takesCalls: Boolean = true) =
        WhatsNew.json(sample, "0.2.0", version, since, takesCalls)

    private fun JSONObject.versions() = getJSONArray("versions").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("version") } }

    @Test
    fun `Muse asks for all, one, or the versions since one`() {
        assertEquals(listOf("0.2.0", "0.1.0"), told().versions())
        assertEquals(listOf("0.1.0"), told(version = "v0.1.0").versions())
        assertEquals(listOf("0.2.0"), told(since = "0.1.0").versions())
        val e = runCatching { told(version = "9.9.9") }.exceptionOrNull() as CommandFailure
        assertEquals("not_found", e.code)
        assertTrue(e.message!!.contains("next, 0.2.0, 0.1.0"))
    }

    @Test
    fun `what is ahead of the release comes with the current version, and by its own name`() {
        for (got in listOf(told(), told(version = "0.2.0"), told(since = "0.1.0"), told(since = "0.2.0"), told(version = "next"), told(version = "次のバージョン"))) {
            assertEquals("次のバージョン", got.getJSONObject("next_version").getString("name"))
        }
        assertFalse(told(version = "0.1.0").has("next_version"))
        assertEquals(emptyList<String>(), told(version = "next").versions())
        assertFalse(WhatsNew.json(sample.filter { it.released }, "0.2.0").has("next_version"))
    }

    @Test
    fun `only Muse, on a device that takes calls, reads what is in development`() {
        assertEquals(listOf(WhatsNew.Change("one", listOf("a.b"))), WhatsNew.forPeople(sample).first().changes)
        val here = told().getJSONObject("next_version")
        assertEquals(1, here.getJSONArray("changes").length())
        assertEquals("two", here.getJSONArray("in_development").getJSONObject(0).getString("what"))
        assertEquals("c.d", here.getJSONArray("in_development").getJSONObject(0).getJSONArray("commands").getString(1))
        assertEquals(2, here.getJSONArray("in_development").length())
        assertFalse(told(takesCalls = false).getJSONObject("next_version").has("in_development"))
    }

    @Test
    fun `all languages tell the same`() {
        fun shape(text: String) = WhatsNew.parse(text).map { v -> Triple(v.name.takeIf { v.released }, v.date, v.changes.map { it.commands to it.inDevelopment }) }
        assertEquals(shape(english), shape(japanese))
        for (folder in listOf("zh-CN", "zh-TW")) assertEquals(folder, shape(english), shape(File("../docs/$folder/whats-new.md").readText()))
    }

    @Test
    fun `the commands named are there`() {
        val golden = javaClass.classLoader!!.getResourceAsStream("golden/960x480/commands.txt")!!.bufferedReader().readLines()
        val there = golden.filter { it.startsWith("## ") }.map { it.removePrefix("## ") }.toSet()
        val named = WhatsNew.parse(english).flatMap { v -> v.changes.flatMap { it.commands } }.toSet()
        assertEquals(emptySet<String>(), named - there)
    }

    @Test
    fun `every released version is there`() {
        val released = Regex("""(?m)^## \[(\d+\.\d+\.\d+)] - (\S+)""").findAll(File("../CHANGELOG.md").readText())
            .map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertTrue(released.isNotEmpty())
        assertEquals(released, WhatsNew.parse(english).filter { it.released }.map { it.name to it.date })
    }
}
