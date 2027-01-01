package app.avefiles.core

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Calendar

enum class TransferKind { NEW, CLASH, DUPLICATE, TOO_BIG, BAD_NAME }

enum class TransferLayout { KEEP, DATE }

enum class TransferProblem { MISSING, SPACE, VERIFY, WRITE, KEPT }

data class TransferItem(val source: File, val target: File, val size: Long, val kind: TransferKind) {
    val goes: Boolean get() = kind == TransferKind.NEW || kind == TransferKind.CLASH
}

/** What a transfer would do. Making one writes nothing. */
data class TransferPlan(val items: List<TransferItem>) {
    val going: List<TransferItem> get() = items.filter { it.goes }
    val bytes: Long get() = going.sumOf { it.size }
    fun count(kind: TransferKind) = items.count { it.kind == kind }
    /** The plan with the files the person unticked left out. */
    fun without(sources: Set<String>) = TransferPlan(items.filterNot { it.source.path in sources })
    /** The files to leave out so that the rest fits in [room]. Earlier files are kept first. */
    fun overflow(room: Long): Set<String> {
        var left = room
        return going.filterNot { item -> (item.size <= left).also { if (it) left -= item.size } }.map { it.source.path }.toSet()
    }
    fun only(sources: Set<String>) = TransferPlan(items.filter { it.source.path in sources })
}

data class TransferOutcome(
    val sent: Int,
    val bytes: Long,
    val failed: List<Pair<String, TransferProblem>>,
    val cancelled: Boolean,
    /** The destination went away, so the rest was not tried. */
    val lost: Boolean,
    val touched: List<String>,
    /** Old and new path of each moved file, so that tags and favourites can follow. */
    val moved: List<Pair<String, String>> = emptyList(),
)

object Transfer {
    /** The largest file FAT32 can hold. */
    const val FAT_LIMIT = 4L * 1024 * 1024 * 1024 - 1
    private const val BUFFER = 256 * 1024
    private const val PART = ".avefiles-part"

    /** Every ordinary file at or under [roots]: no hidden items, links or Android's own folder. */
    fun files(roots: List<File>, cancelled: () -> Boolean = { false }): List<File> =
        roots.asSequence().flatMap { root ->
            root.walkTopDown().onEnter {
                !cancelled() && (it == root || !it.name.startsWith(".") && it.name != "Android" && !Files.isSymbolicLink(it.toPath()))
            }
        }.filter { it.isFile && !it.name.startsWith(".") && !Files.isSymbolicLink(it.toPath()) }
            .distinctBy { it.path }.toList()

    /** A download or temporary file that is not ready to be kept. */
    /**
     * What is hardest to replace goes first, so a pulled drive or a full one costs the least:
     * documents, then pictures, then the rest. Videos go last. Newest first within each.
     */
    fun important(files: List<File>): List<File> = files.sortedWith(
        compareBy<File> {
            when (FileKinds.of(it.name)) {
                FileKind.DOCUMENT -> 0
                FileKind.IMAGE -> 1
                FileKind.VIDEO -> 3
                else -> 2
            }
        }.thenByDescending { it.lastModified() },
    )

    fun unfinished(name: String) = name.lowercase().let { it == "thumbs.db" || it == "desktop.ini" || it.substringAfterLast('.') in setOf("tmp", "crdownload", "part", "partial") }

    /**
     * Decides where each file of [sources] would land under [destination]. A file whose contents are
     * already anywhere there is a duplicate. A taken name with other contents gets a number.
     * [strictNames] applies the naming rules of memory cards and USB drives.
     */
    fun plan(
        sources: List<File>,
        sourceRoot: File,
        destination: File,
        layout: TransferLayout = TransferLayout.KEEP,
        limit: Long? = null,
        strictNames: Boolean = false,
        cancelled: () -> Boolean = { false },
    ): TransferPlan {
        val present = files(listOf(destination), cancelled).groupBy { it.length() }
        val digests = HashMap<String, String?>()
        fun digest(file: File) = digests.getOrPut(file.path) { hash(file, cancelled) }
        val claimed = HashSet<String>()
        val going = HashMap<Long, MutableList<File>>()
        val items = sources.filterNot { unfinished(it.name) }.map { source ->
            val size = source.length()
            val wanted = File(destination, relative(source, sourceRoot, layout))
            // Empty files all look alike, so only one already at that very place counts.
            val same = if (size == 0L) wanted.isFile && wanted.length() == 0L else (present[size].orEmpty() + going[size].orEmpty()).any { other ->
                val mine = digest(source)
                mine != null && mine == digest(other)
            }
            val kind = when {
                same -> TransferKind.DUPLICATE
                limit != null && size > limit -> TransferKind.TOO_BIG
                strictNames && wanted.relativeTo(destination).invariantSeparatorsPath.split('/').any(::badName) -> TransferKind.BAD_NAME
                else -> null
            }
            if (kind != null) {
                TransferItem(source, wanted, size, kind)
            } else {
                val target = free(wanted, claimed)
                claimed += target.path.lowercase()
                going.getOrPut(size) { mutableListOf() } += source
                TransferItem(source, target, size, if (target == wanted) TransferKind.NEW else TransferKind.CLASH)
            }
        }
        return TransferPlan(items)
    }

    private fun relative(source: File, root: File, layout: TransferLayout): String {
        if (layout == TransferLayout.DATE) {
            val date = Calendar.getInstance().apply { timeInMillis = source.lastModified() }
            val month = (date.get(Calendar.MONTH) + 1).toString().padStart(2, '0')
            return "AveFiles/${date.get(Calendar.YEAR)}/$month/${source.name}"
        }
        return if (source.path.startsWith(root.path + File.separator)) source.path.substring(root.path.length + 1) else source.name
    }

    fun badName(name: String) = name.any { it < ' ' || it in "\\:*?\"<>|" } || name.endsWith(".") || name.endsWith(" ")

    /** [wanted], or a numbered neighbour that is neither on disk nor promised to another file. */
    private fun free(wanted: File, claimed: Set<String>): File {
        val dot = wanted.name.lastIndexOf('.').takeIf { it > 0 } ?: wanted.name.length
        var candidate = wanted
        var number = 1
        while (candidate.exists() || candidate.path.lowercase() in claimed) {
            candidate = File(wanted.parentFile, "${wanted.name.substring(0, dot)} (${number++})${wanted.name.substring(dot)}")
        }
        return candidate
    }

    /**
     * Copies the plan. Each file is built under a hidden part name, which a later run continues.
     * A move compares the full contents before deleting the original.
     */
    fun run(
        plan: TransferPlan,
        destination: File,
        move: Boolean,
        verify: Boolean,
        cancelled: () -> Boolean = { false },
        present: () -> Boolean = { destination.isDirectory && destination.canWrite() },
        onProgress: (bytes: Long, done: Int, name: String) -> Unit = { _, _, _ -> },
    ): TransferOutcome {
        var sent = 0
        var bytes = 0L
        val failed = mutableListOf<Pair<String, TransferProblem>>()
        val touched = mutableListOf<String>()
        val moved = mutableListOf<Pair<String, String>>()
        fun outcome(stopped: Boolean = false, lost: Boolean = false) = TransferOutcome(sent, bytes, failed, stopped, lost, touched, moved)
        for (item in plan.going) {
            if (cancelled()) return outcome(stopped = true)
            if (!present()) return outcome(lost = true)
            val source = item.source
            val folder = item.target.parentFile ?: continue
            val part = File(folder, ".${source.length()}-${source.lastModified()}-${source.path.hashCode()}$PART")
            var problem = TransferProblem.WRITE
            fun stop(why: TransferProblem): Nothing {
                problem = why
                throw IOException()
            }
            try {
                if (!source.isFile) stop(TransferProblem.MISSING)
                if (!folder.isDirectory && !folder.mkdirs()) stop(TransferProblem.WRITE)
                if (destination.usableSpace < item.size - part.length()) stop(TransferProblem.SPACE)
                val start = bytes
                append(source, part, cancelled) { at -> onProgress(start + at, sent, source.name) }
                if (part.length() != source.length()) stop(TransferProblem.WRITE)
                if ((move || verify) && hash(source, cancelled).let { it == null || it != hash(part, cancelled) }) {
                    if (cancelled()) throw Stopped()
                    part.delete()
                    stop(TransferProblem.VERIFY)
                }
                val target = free(item.target, emptySet())
                if (!part.renameTo(target)) stop(TransferProblem.WRITE)
                target.setLastModified(source.lastModified())
                touched += target.path
                sent++
                bytes += item.size
                if (move) {
                    if (source.delete()) {
                        touched += source.path
                        moved += source.path to target.path
                    } else {
                        failed += source.path to TransferProblem.KEPT
                    }
                }
                onProgress(bytes, sent, source.name)
            } catch (_: Stopped) {
                part.delete()
                return outcome(stopped = true)
            } catch (_: IOException) {
                if (!present()) return outcome(lost = true)
                // A hidden half copy would only fill the drive. A pulled drive keeps it, to carry on later.
                part.delete()
                failed += source.path to problem
            } catch (_: SecurityException) {
                part.delete()
                failed += source.path to TransferProblem.WRITE
            }
        }
        return outcome()
    }

    private class Stopped : RuntimeException()

    private fun append(source: File, part: File, cancelled: () -> Boolean, onBytes: (Long) -> Unit) {
        RandomAccessFile(source, "r").use { input ->
            RandomAccessFile(part, "rw").use { output ->
                var at = output.length()
                // Continue only if the last piece already written really matches.
                if (at > 0 && (at > input.length() || !tailMatches(input, output, at))) at = 0
                output.setLength(at)
                output.seek(at)
                input.seek(at)
                val buffer = ByteArray(BUFFER)
                while (true) {
                    if (cancelled()) throw Stopped()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    at += read
                    onBytes(at)
                }
                output.fd.sync()
            }
        }
    }

    private fun tailMatches(a: RandomAccessFile, b: RandomAccessFile, end: Long): Boolean {
        val size = minOf(end, BUFFER.toLong()).toInt()
        val one = ByteArray(size)
        val two = ByteArray(size)
        a.seek(end - size)
        a.readFully(one)
        b.seek(end - size)
        b.readFully(two)
        return one.contentEquals(two)
    }

    /** Null when unreadable or cancelled. */
    private fun hash(file: File, cancelled: () -> Boolean): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER)
        file.inputStream().use { input ->
            while (true) {
                if (cancelled()) break
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        if (cancelled()) null else digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: IOException) {
        null
    }
}
