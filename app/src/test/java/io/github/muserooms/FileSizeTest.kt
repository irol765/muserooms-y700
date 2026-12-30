package io.github.muserooms

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Keeps source files small enough to read: 500 lines at most.
 * The files that were larger when this rule came have their own limit, which may only go down.
 */
class FileSizeTest {
    private val limits = mapOf(
        "ui/MainActivity.kt" to 2210,
        "service/MuseRoomsRuntime.kt" to 1560,
        "ui/RoomView.kt" to 770,
        "service/BluetoothMusic.kt" to 720,
        "service/RoomControls.kt" to 580,
        "service/WidgetControls.kt" to 550,
        "service/AncsClient.kt" to 530,
    )

    private val root = File("src/main/java/io/github/muserooms")
    private val lines = root.walkTopDown().filter { it.extension == "kt" }
        .associate { it.relativeTo(root).invariantSeparatorsPath to it.readLines().size }

    @Test
    fun `no file grows past its limit`() {
        assertEquals(
            "Split the file by feature instead of raising the limit",
            emptyList<String>(),
            lines.filter { (name, size) -> size > (limits[name] ?: LIMIT) }.map { (name, size) -> "$name: $size lines" },
        )
    }

    /** Without this, a file could shrink and then grow back unseen. */
    @Test
    fun `a limit follows its file down`() {
        assertEquals(
            "Lower the limit to the new size, or remove it at $LIMIT lines or fewer",
            emptyList<String>(),
            limits.filter { (name, limit) -> (lines[name] ?: 0).let { it <= LIMIT || limit - it > SLACK } }
                .map { (name, limit) -> "$name: limit $limit, ${lines[name] ?: 0} lines" },
        )
    }

    private companion object {
        const val LIMIT = 500
        const val SLACK = 100
    }
}
