package app.avefiles.core

import java.io.File

/**
 * Keeps what the app remembers small. Pictures nobody has looked at lately go first;
 * working copies that were left behind go after a day. Nothing here is a person's own file.
 */
object CacheLimit {
    const val LIMIT = 200L * 1024 * 1024
    const val SMALL_LIMIT = 50L * 1024 * 1024

    /** Below this much free space the phone needs the room more than the app needs the pictures. */
    const val LOW_SPACE = 2L * 1024 * 1024 * 1024

    private const val DAY = 86_400_000L
    const val UNUSED = 30 * DAY
    const val LEFT_OVER = DAY

    fun limit(free: Long, chosen: Long = LIMIT) = if (free < LOW_SPACE) SMALL_LIMIT else chosen

    /**
     * [remembered] files carry the time of their last use as their modified time.
     * Over [limit], the longest unused go until a quarter is free again, so this is not done at every file.
     */
    fun trim(remembered: List<File>, working: List<File>, limit: Long, now: Long) {
        working.filter { now - it.lastModified() > LEFT_OVER }.forEach { it.delete() }
        val (stale, fresh) = remembered.partition { now - it.lastModified() > UNUSED }
        stale.forEach { it.delete() }
        // Read once: a file being used during the sort must not change its place.
        val aged = fresh.map { Triple(it, it.lastModified(), it.length()) }.sortedBy { it.second }
        var total = aged.sumOf { it.third }
        if (total <= limit) return
        for ((file, _, size) in aged) {
            if (total <= limit / 4 * 3) break
            if (file.delete()) total -= size
        }
    }
}
