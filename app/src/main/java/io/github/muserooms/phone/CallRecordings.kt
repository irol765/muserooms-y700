package io.github.muserooms.phone

import io.github.muserooms.muse.protocol.SecretSealer
import java.io.File

/**
 * The recorded calls, on this device only, for a day and never more than the last few. A call is a file for each part,
 * named after when it began, the part and its seconds: 1735440000000-0-93.sealed. The files are encrypted: the
 * device's storage is not.
 */
internal class CallRecordings(
    private val dir: File,
    private val sealer: SecretSealer,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Recording(val startedAt: Long, val seconds: Int, val parts: List<File>)

    /** When the call that is being recorded now began; null when none is. */
    private var recording: Long? = null

    private class Part(val file: File, val startedAt: Long, val number: Int, val seconds: Int)

    /** Newest first. */
    @Synchronized
    fun list(): List<Recording> {
        prune()
        return parts().groupBy { it.startedAt }.map { (at, parts) ->
            Recording(at, parts.sumOf { it.seconds }, parts.sortedBy { it.number }.map { it.file })
        }.sortedByDescending { it.startedAt }
    }

    /** A call that began at [startedAt] is being recorded, until [ended]. */
    @Synchronized
    fun began(startedAt: Long) { recording = startedAt }

    @Synchronized
    fun ended(startedAt: Long) { if (recording == startedAt) recording = null }

    @Synchronized
    fun save(startedAt: Long, part: Int, seconds: Int, ogg: ByteArray) {
        if (part > 0 || seconds >= SHORTEST_S) {
            dir.mkdirs()
            File(dir, "$startedAt-$part-$seconds.sealed").writeBytes(sealer.seal(ogg))
        }
        prune()
    }

    /** One of [Recording.parts] as it was recorded. */
    fun read(part: File): ByteArray = sealer.open(part.readBytes())

    /** Deletes one call; true when it was there. */
    @Synchronized
    fun delete(startedAt: Long): Boolean = parts().filter { it.startedAt == startedAt }.map { it.file.delete() }.any { it }

    @Synchronized
    fun clear() {
        val now = recording
        dir.listFiles()?.filter { now == null || !it.name.startsWith("$now-") }?.forEach { it.delete() }
    }

    /** Deletes what is too old or too many. */
    @Synchronized
    fun prune() {
        val all = parts()
        val keep = all.map { it.startedAt }.distinct().filter { clock() - it < KEEP_MS }.sortedDescending().take(MOST).toSet()
        all.filter { it.startedAt !in keep }.forEach { it.file.delete() }
    }

    private fun parts() = dir.listFiles().orEmpty().mapNotNull { f ->
        NAME.matchEntire(f.name)?.destructured?.let { (at, part, seconds) -> Part(f, at.toLong(), part.toInt(), seconds.toInt()) }
    }

    companion object {
        const val MOST = 5
        const val KEEP_MS = 24 * 60 * 60_000L
        /** Nobody said anything worth keeping. */
        const val SHORTEST_S = 3
        private val NAME = Regex("""(\d+)-(\d+)-(\d+)\.sealed""")
    }
}
