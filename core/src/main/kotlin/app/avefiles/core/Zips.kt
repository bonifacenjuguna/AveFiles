package app.avefiles.core

import java.io.File
import java.io.IOException
import java.nio.charset.Charset
import java.util.zip.ZipFile

data class ZipItem(val name: String, val size: Long, val isFolder: Boolean)

object Zips {
    private class Part(val name: String, val size: Long, val isDirectory: Boolean, val open: () -> java.io.InputStream)

    /**
     * Opens a zip whatever its names are written in. Older Windows stores them in the
     * local code page without saying so, which fails or shows broken letters when read
     * as UTF-8. Entries marked as UTF-8 are still read as UTF-8.
     */
    fun open(zip: File): ZipFile {
        val utf = runCatching { ZipFile(zip) }
        val file = utf.getOrNull()
        if (file != null && runCatching { file.entries().asSequence().none { '\uFFFD' in it.name } }.getOrDefault(false)) return file
        val old = runCatching { ZipFile(zip, legacy(zip)) }.getOrNull()
            ?: return file ?: throw utf.exceptionOrNull()!!
        file?.close()
        return old
    }

    private fun legacy(zip: File): Charset {
        // Latin-1 keeps every byte as one character, so the raw names can be looked at.
        val raw = ZipFile(zip, Charsets.ISO_8859_1).use { file -> file.entries().asSequence().joinToString("\n") { it.name } }
            .toByteArray(Charsets.ISO_8859_1)
        val name = when {
            Legacy.chinese() -> "GB18030"
            Legacy.cyrillic(raw) { it in 0x80..0xAF || it in 0xE0..0xF1 } -> "IBM866"
            else -> Legacy.latin(Legacy.language(), windows = false)
        }
        return Legacy.charset(name) ?: Charsets.ISO_8859_1
    }

    fun list(zip: File): List<ZipItem> = if (ZipLock.locked(zip)) ZipLock.items(zip).map { ZipItem(it.name, it.size, it.folder) } else open(zip).use { file ->
        file.entries().asSequence().map { ZipItem(it.name, it.size.coerceAtLeast(0L), it.isDirectory) }.toList()
    }

    /**
     * Unpacks into a new folder, beside the archive unless [into] is given, and never overwrites. A failed or
     * cancelled run removes that folder, so no half-written files remain.
     */
    fun extract(zip: File, cancelled: () -> Boolean, progress: (Float) -> Unit, unnamed: String = "Extracted", password: CharArray? = null, into: File? = null): List<File> {
        val parent = into ?: zip.absoluteFile.parentFile ?: throw IOException("No parent folder")
        (if (password == null) open(zip) else null).use { file ->
            val entries = if (file == null) ZipLock.items(zip).map { item -> Part(item.name, item.size, item.folder) { ZipLock.open(zip, item, password) } }
            else file.entries().asSequence().map { e -> Part(e.name, e.size, e.isDirectory) { file.getInputStream(e) } }.toList()
            val total = entries.sumOf { it.size.coerceAtLeast(0L) }.coerceAtLeast(1L)
            if (total > parent.usableSpace) throw IOException("Not enough space")
            val target = FileNames.free(parent, zip.name.substringBeforeLast('.').ifEmpty { unnamed }, true)
            if (!target.mkdirs()) throw IOException("Cannot create folder")
            val root = target.canonicalPath + File.separator
            val made = mutableListOf<File>()
            // "Trip.zip" holding only "Trip/" unpacks to Trip, not Trip/Trip.
            val top = zip.name.substringBeforeLast('.') + "/"
            val strip = if (entries.all { it.name.startsWith(top) }) top else ""
            var written = 0L
            var finished = false
            try {
                val buffer = ByteArray(64 * 1024)
                for (entry in entries) {
                    if (cancelled()) return emptyList()
                    val inside = entry.name.removePrefix(strip)
                    if (inside.isEmpty()) continue
                    var out = File(target, inside)
                    // A crafted name such as "../x" must not escape the new folder.
                    if (!(out.canonicalPath + File.separator).startsWith(root)) throw IOException("Unsafe entry")
                    if (entry.isDirectory) {
                        out.mkdirs()
                        continue
                    }
                    out.parentFile?.mkdirs()
                    // "A.txt" and "a.txt" are one name on shared storage: keep both.
                    if (out.exists()) out = FileNames.free(out.parentFile ?: target, out.name, false)
                    entry.open().use { input ->
                        out.outputStream().use { output ->
                            while (true) {
                                if (cancelled()) return emptyList()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                written += read
                                progress((written.toFloat() / total).coerceAtMost(1f))
                            }
                        }
                    }
                    made += out
                }
                finished = true
                return made
            } finally {
                if (!finished) target.deleteRecursively()
            }
        }
    }
}
