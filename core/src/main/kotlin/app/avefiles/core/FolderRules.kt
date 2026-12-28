package app.avefiles.core

import java.io.File

data class Rule(
    val id: Long, val name: String, val from: String = "Download", val to: String = "Documents",
    val types: String = "pdf", val contains: String = "", val minMb: Int = 0, val olderDays: Int = 0, val on: Boolean = true,
) {
    private val extensions get() = types.lowercase().split(',', ' ', '.').filter { it.isNotBlank() }.toSet()

    fun matches(file: File, now: Long) = (extensions.isEmpty() || file.extension.lowercase() in extensions) &&
        file.name.contains(contains.trim(), ignoreCase = true) &&
        file.length() >= minMb * 1_000_000L && now - file.lastModified() >= maxOf(olderDays * 86_400_000L, 10_000L)
}

data class Planned(val file: File, val folder: File, val rule: Rule)

object FolderRules {
    private val partial = setOf("crdownload", "part", "partial", "tmp", "download")

    /** A folder inside [root], or null when the path is empty or leaves it. */
    fun inside(root: File, path: String): File? {
        val parts = path.split('/').filter { it.isNotBlank() }
        return if (parts.isEmpty() || parts.any { it == "." || it == ".." }) null else File(root, parts.joinToString("/"))
    }

    /** True when [b] already holds exactly the bytes of [a]. */
    fun same(a: File, b: File): Boolean = b.isFile && a.length() == b.length() && a.inputStream().buffered().use { x ->
        b.inputStream().buffered().use { y ->
            var next = x.read()
            while (next != -1 && next == y.read()) next = x.read()
            next == -1
        }
    }

    /** True when another enabled rule would send these files straight back. */
    fun loops(rule: Rule, others: List<Rule>) = others.any {
        it.on && it.id != rule.id && it.from.trim('/') == rule.to.trim('/') && it.to.trim('/') == rule.from.trim('/')
    }

    /** What would move. Rules run in order and the first match wins. Subfolders, hidden and unfinished files stay. */
    fun plan(root: File, rules: List<Rule>, now: Long = System.currentTimeMillis()): List<Planned> {
        val taken = HashSet<String>()
        return rules.filter { it.on }.flatMap { rule ->
            val from = inside(root, rule.from)
            val to = inside(root, rule.to)
            if (from == null || to == null || from == to) emptyList() else from.listFiles().orEmpty()
                .filter { it.isFile && !it.isHidden && it.extension.lowercase() !in partial && rule.matches(it, now) && taken.add(it.path) }
                .sortedBy { it.name.lowercase() }.map { Planned(it, to, rule) }
        }
    }

    /** Never overwrites: a clashing name is kept beside the old file. Returns (before, after). */
    fun run(moves: List<Planned>): List<Pair<File, File>> = moves.mapNotNull { (file, folder) ->
        if (!file.isFile || !(folder.isDirectory || folder.mkdirs())) return@mapNotNull null
        val target = FileNames.free(folder, file.name, isFolder = false)
        if (file.renameTo(target)) file to target else null
    }

    fun undo(done: List<Pair<File, File>>, restored: (File, File) -> Unit = { _, _ -> }): List<Pair<File, File>> = done.filter { (from, to) ->
        val home = from.parentFile ?: return@filter false
        if (!to.isFile || !(home.isDirectory || home.mkdirs())) return@filter false
        val target = FileNames.free(home, from.name, isFolder = false)
        to.renameTo(target).also { if (it) restored(to, target) }
    }
}
