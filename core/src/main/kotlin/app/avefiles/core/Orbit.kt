package app.avefiles.core

import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap

/** One thing circling in Orbit: a file, or a folder with everything inside it. */
data class Body(val path: String, val name: String, val size: Long, val folder: Boolean)

/** Measures a folder's children. Folder totals are remembered, so flying into one is quick. */
class Orbit {
    private val totals = ConcurrentHashMap<String, Long>()

    /**
     * The children of [folder], biggest first. [step] gets the list so far while folders are
     * still being measured; [stop] is asked often, and a stopped look remembers nothing half done.
     */
    fun look(folder: File, stop: () -> Boolean = { false }, step: (List<Body>) -> Unit = {}): List<Body> {
        val found = ArrayList<Body>()
        // Files first: they cost nothing, so something is on screen at once.
        val (folders, files) = folder.listFiles().orEmpty().filterNot(::link).partition { it.isDirectory }
        files.forEach { found += Body(it.path, it.name, it.length(), false) }
        var shown = System.nanoTime()
        step(order(found))
        for (child in folders) {
            if (stop()) break
            val size = size(child, stop)
            if (stop()) break
            found += Body(child.path, child.name, size, true)
            if (System.nanoTime() - shown > 120_000_000) {
                shown = System.nanoTime()
                step(order(found))
            }
        }
        return order(found)
    }

    private fun order(bodies: List<Body>) = bodies.sortedWith(compareByDescending<Body> { it.size }.thenBy { it.name.lowercase() })

    /** Links are left alone, or a loop of them would never end. */
    private fun link(file: File) = runCatching { Files.isSymbolicLink(file.toPath()) }.getOrDefault(false)

    private fun size(folder: File, stop: () -> Boolean): Long {
        totals[folder.path]?.let { return it }
        var sum = 0L
        for (child in folder.listFiles().orEmpty()) {
            if (stop()) return sum
            if (link(child)) continue
            sum += if (child.isDirectory) size(child, stop) else child.length()
        }
        if (!stop()) totals[folder.path] = sum
        return sum
    }
}
