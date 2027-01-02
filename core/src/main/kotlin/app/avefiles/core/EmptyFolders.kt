package app.avefiles.core

import java.io.File
import java.nio.file.Files

/** Folders with no file anywhere inside them. */
object EmptyFolders {
    /**
     * The highest empty folder of each empty branch. The storage root and its own folders
     * (Download, Music and so on) stay, as do hidden folders, links and Android's app data.
     */
    fun find(roots: List<File>, at: (String) -> Unit = {}): List<File> {
        val found = mutableListOf<File>()
        for (root in roots) {
            fun empty(dir: File, depth: Int): Boolean {
                if (depth > 0 && (dir.name.startsWith(".") || Files.isSymbolicLink(dir.toPath()))) return false
                if (depth == 1 && dir.name == "Android") return false
                at(dir.name)
                // A folder that cannot be read may hold anything.
                val inside = dir.listFiles() ?: return false
                val bare = inside.filter { it.isDirectory && empty(it, depth + 1) }
                val all = bare.size == inside.size
                if (!all || depth <= 1) found += bare
                return all && depth > 1
            }
            empty(root, 0)
        }
        return found.sortedBy { it.path.lowercase() }
    }

    /** Removes the branches, deepest first. Only empty folders can go this way. Returns what went. */
    fun remove(branches: List<File>): List<File> = branches.flatMap { top ->
        top.walkBottomUp().filter { it.isDirectory && it.delete() }.toList()
    }
}
