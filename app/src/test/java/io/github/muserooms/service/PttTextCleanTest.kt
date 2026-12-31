package io.github.muserooms.service

import org.junit.Assert.assertEquals
import org.junit.Test

class PttTextCleanTest {

    @Test
    fun `a reference at the end comes off, the words stay`() {
        assertEquals(
            "What is the weather today",
            PttTextClean.clean("What is the weather today [file:audio/wav workspace/user/files/voice_note-9928b77b.wav]"),
        )
    }

    @Test
    fun `a reference alone leaves nothing`() {
        assertEquals(
            "",
            PttTextClean.clean("[file:audio/wav workspace/user/files/voice_note-9928b77b.wav]"),
        )
    }

    @Test
    fun `a reference in the middle comes out and the spacing closes up`() {
        assertEquals(
            "Look at this please",
            PttTextClean.clean("Look at this [image:cat.jpg] please"),
        )
    }

    @Test
    fun `every reference in the line goes, whatever its kind`() {
        assertEquals(
            "Hello world",
            PttTextClean.clean("[file:a.wav] Hello [audio:b.mp3] world [video:c.mp4] [image:d.png]"),
        )
    }

    @Test
    fun `words without a reference pass through untouched, brackets and all`() {
        assertEquals(
            "Just words, [really] plain ones",
            PttTextClean.clean("Just words, [really] plain ones"),
        )
    }

    @Test
    fun `a reference on its own line leaves the lines around it joined`() {
        assertEquals(
            "First line\nSecond line",
            PttTextClean.clean("First line\n[file:audio/wav workspace/user/files/voice_note-1.wav]\nSecond line"),
        )
    }
}
