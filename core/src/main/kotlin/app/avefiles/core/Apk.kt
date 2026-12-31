package app.avefiles.core

import java.io.File
import java.security.MessageDigest
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** One file inside an APK: its size once unpacked and the room it takes in the APK. */
data class ApkEntry(val path: String, val size: Long, val packed: Long)

/** A row when browsing an APK: a folder with everything under it, or one file. */
data class ApkNode(val name: String, val path: String, val isFolder: Boolean, val size: Long, val files: Int)

/** What takes the room in an APK. */
enum class ApkPart { CODE, NATIVE, RESOURCES, ASSETS, OTHER }

/** Reading and bundling APK files. Nothing here needs Android. */
object Apk {
    fun entries(file: File): List<ApkEntry> = ZipFile(file).use { zip ->
        zip.entries().asSequence().filterNot { it.isDirectory }
            .map { ApkEntry(it.name, it.size.coerceAtLeast(0), it.compressedSize.coerceAtLeast(0)) }
            // A badly made APK can list a name twice.
            .distinctBy { it.path }.toList()
    }

    /** What sits directly inside [folder] ("" is the top): folders first, then files, each by name. */
    fun level(entries: List<ApkEntry>, folder: String): List<ApkNode> {
        val prefix = if (folder.isEmpty()) "" else "$folder/"
        val folders = LinkedHashMap<String, LongArray>()
        val files = ArrayList<ApkNode>()
        for (entry in entries) {
            if (!entry.path.startsWith(prefix)) continue
            val rest = entry.path.substring(prefix.length)
            val slash = rest.indexOf('/')
            if (slash < 0) files += ApkNode(rest, entry.path, false, entry.size, 1)
            else folders.getOrPut(rest.substring(0, slash)) { LongArray(2) }.let { it[0] += entry.size; it[1]++ }
        }
        return folders.map { (name, sum) -> ApkNode(name, prefix + name, true, sum[0], sum[1].toInt()) }
            .sortedWith(compareBy(Letters.order) { it.name }) + files.sortedWith(compareBy(Letters.order) { it.name })
    }

    fun part(path: String): ApkPart = when {
        path.startsWith("lib/") -> ApkPart.NATIVE
        path.startsWith("assets/") -> ApkPart.ASSETS
        path.startsWith("res/") || path == "resources.arsc" -> ApkPart.RESOURCES
        !path.contains('/') && path.endsWith(".dex") -> ApkPart.CODE
        else -> ApkPart.OTHER
    }

    /** The room each part takes in the APK, largest first. Empty parts are left out. */
    fun parts(entries: List<ApkEntry>): List<Pair<ApkPart, Long>> =
        entries.groupBy { part(it.path) }.map { (part, list) -> part to list.sumOf { it.packed } }
            .filter { it.second > 0 }.sortedByDescending { it.second }

    /** The processor types there is native code for, such as arm64-v8a. */
    fun abis(entries: List<ApkEntry>): List<String> =
        entries.mapNotNull { it.path.split('/').takeIf { p -> p.size >= 3 && p[0] == "lib" }?.get(1) }.distinct().sorted()

    /** Unpacks one file to [target]. The caller chooses the name, so a path inside the APK cannot escape. */
    fun extract(apk: File, path: String, target: File) {
        ZipFile(apk).use { zip ->
            val entry = zip.getEntry(path) ?: throw java.io.IOException("Not in the APK: $path")
            zip.getInputStream(entry).use { input -> target.outputStream().use { input.copyTo(it) } }
        }
    }

    /** Puts a split app's APKs into one .apks archive. APKs are already compressed, so they are only stored. */
    fun bundle(parts: List<File>, target: File) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            zip.setLevel(Deflater.NO_COMPRESSION)
            parts.forEach { part ->
                zip.putNextEntry(ZipEntry(part.name))
                part.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** A digest as AA:BB:CC, the form signing fingerprints are published in. */
    fun fingerprint(bytes: ByteArray, algorithm: String = "SHA-256"): String =
        MessageDigest.getInstance(algorithm).digest(bytes).joinToString(":") { "%02X".format(it.toInt() and 0xFF) }

    /** The SHA-256 of a whole file, as plain lower-case hex. */
    fun checksum(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 16)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    /**
     * Whether [pasted] holds [known], however either is written: with or without colons, spaces or
     * capitals, and with a label such as "SHA-256:" in front.
     */
    fun matches(pasted: String, known: String): Boolean {
        fun hex(text: String) = text.lowercase().replace(Regex("sha-?(256|1)"), "").filter { it in "0123456789abcdef" }
        val want = hex(known)
        return want.isNotEmpty() && hex(pasted) == want
    }

    /** A file name made only of letters, digits, dot, dash and underscore. */
    fun safeName(text: String): String =
        text.replace(Regex("[^\\p{L}\\p{M}\\p{N}._-]"), "_").trimStart('.').take(80).ifEmpty { "app" }
}
