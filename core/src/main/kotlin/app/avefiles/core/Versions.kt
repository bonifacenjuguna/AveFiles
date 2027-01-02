package app.avefiles.core

import java.io.File

/** Releases of one thing, such as App-1.2.zip and App-1.10 (1).zip. */
object Versions {
    data class Release(val family: String, val numbers: List<Long>, val stage: Int)

    /** [older] go to Trash; [differing] share a version with a kept file but not its bytes, so they stay. */
    data class Family(val key: String, val name: String, val latest: List<File>, val older: List<File>, val differing: List<File>)

    private val shape = Regex("""^(.+?)[-_ ]v?(\d+(?:[._]\d+)+)(?:[-_ ]?(alpha|beta|rc)\d*)?(?: ?\(\d+\))?\.[A-Za-z0-9]+$""", RegexOption.IGNORE_CASE)
    private val copy = Regex("""\(\d+\)\.[^.]+$""")

    fun read(name: String): Release? {
        val m = shape.matchEntire(name) ?: return null
        val numbers = m.groupValues[2].split('.', '_').map { it.toLongOrNull() ?: return null }
        val stage = listOf("alpha", "beta", "rc", "").indexOf(m.groupValues[3].lowercase())
        return Release(m.groupValues[1], numbers, stage)
    }

    private val order = Comparator<Release> { a, b ->
        for (i in 0 until maxOf(a.numbers.size, b.numbers.size)) {
            val c = a.numbers.getOrElse(i) { 0 }.compareTo(b.numbers.getOrElse(i) { 0 })
            if (c != 0) return@Comparator c
        }
        a.stage - b.stage
    }

    /** Where the family lives: beside its files, or above them once they are filed. */
    private fun home(file: File, release: Release): File {
        val parent = file.absoluteFile.parentFile!!
        return if (parent.name.equals(release.family, ignoreCase = true)) parent.parentFile ?: parent else parent
    }

    fun families(files: List<File>, keep: (String) -> Int = { 3 }): List<Family> =
        // Releases only: dated photos and documents must never be taken for versions.
        files.filter { it.extension.lowercase() in setOf("zip", "apk", "apks", "xapk", "7z", "rar", "jar", "exe", "html") }
            .mapNotNull { file -> read(file.name)?.let { file to it } }
            // Different file types are different families: an APK never replaces a ZIP.
            .groupBy { Triple(home(it.first, it.second).path.lowercase(), it.second.family.lowercase(), it.first.extension.lowercase()) }.values
            .mapNotNull { members ->
                val key = File(home(members[0].first, members[0].second), members[0].second.family).path.lowercase() + "." + members[0].first.extension.lowercase()
                val kept = keep(key).coerceAtLeast(1)
                val releases = members.groupBy { it.second.numbers.dropLastWhile { n -> n == 0L } to it.second.stage }.values
                    .sortedWith { a, b -> order.compare(b[0].second, a[0].second) }
                val latest = mutableListOf<File>()
                val older = mutableListOf<File>()
                val differing = mutableListOf<File>()
                releases.forEachIndexed { at, same ->
                    val sorted = same.map { it.first }.sortedWith(compareBy<File> { copy.containsMatchIn(it.name) }.thenByDescending { it.lastModified() })
                    if (at >= kept) older += sorted else {
                        latest += sorted[0]
                        sorted.drop(1).forEach { if (identical(it, sorted[0])) older += it else differing += it }
                    }
                }
                if (members.size < 2) null else Family(key, members[0].second.family, latest, older, differing)
            }.sortedBy { it.name.lowercase() }

    private fun identical(a: File, b: File): Boolean = a.length() == b.length() && runCatching {
        a.inputStream().buffered().use { x -> b.inputStream().buffered().use { y ->
            var left: Int
            do { left = x.read() } while (left == y.read() && left >= 0)
            left < 0
        } }
    }.getOrDefault(false)
}
