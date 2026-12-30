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
    fun closest(path: String, roots: List<String>, exists: (String) -> Boolean): String? {
        val root = roots.firstOrNull { path == it || path.startsWith("$it/") } ?: return null
        var at = path
        while (at != root && !exists(at)) at = at.substringBeforeLast('/')
        return at.takeIf(exists)
    }
}
