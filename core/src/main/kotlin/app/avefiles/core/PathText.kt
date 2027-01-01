package app.avefiles.core

import java.io.File

/** A full path typed or pasted into a search field. */
object PathText {
    /** The tidied path, or null when [text] is an ordinary search. */
    fun of(text: String): String? {
        val clean = text.trim().trim('"', '\'').removePrefix("file://")
        if (!clean.startsWith("/") || clean.length < 2) return null
        return File(clean).normalize().path.replace('\\', '/')
    }

    /** [path] itself, or the closest folder above it that [exists], never above the [roots]. */
    /**
     * Reads a typed or pasted address into the deepest folder that is really there and the name
     * still to be looked for inside it: "Download/report" or ".../DCIM/holiday.jpg".
     * Folder names may be in any capitals. Nothing outside [bases] is ever searched.
     */
    fun scoped(text: String, bases: List<String>): Pair<String, String>? {
        val clean = text.trim().trim('"', '\'').removePrefix("file://")
        if ('/' !in clean || clean.length > 1000) return null
        val parts = clean.split('/').filter { it.isNotEmpty() && it != "." && it != ".." }
        if (parts.isEmpty()) return null
        val absolute = clean.startsWith("/")
        for (start in if (absolute) listOf("/") else bases) {
            var at = File(start)
            var used = 0
            for (part in parts) {
                val next = File(at, part).takeIf { it.isDirectory }
                    ?: at.listFiles()?.firstOrNull { it.isDirectory && it.name.equals(part, ignoreCase = true) }
                    ?: break
                at = next
                used++
            }
            if (!absolute && used == 0) continue
            val path = at.path.replace('\\', '/')
            if (bases.none { path == it || path.startsWith("$it/") }) return null
            return path to if (used == parts.size) "" else parts.last()
        }
        return null
    }

    fun closest(path: String, roots: List<String>, exists: (String) -> Boolean): String? {
        val root = roots.firstOrNull { path == it || path.startsWith("$it/") } ?: return null
        var at = path
        while (at != root && !exists(at)) at = at.substringBeforeLast('/')
        return at.takeIf(exists)
    }
}
