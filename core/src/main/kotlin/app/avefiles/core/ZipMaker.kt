package app.avefiles.core

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.Calendar
import java.util.zip.CRC32
import java.util.zip.Deflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Writes ZIP files, with optional WinZip AES-256 (AE-2) passwords. No ZIP64, so 4 GB at most. */
object ZipMaker {
    class Entry(val file: File, val name: String)
    class TooBig : Exception()
    private val packedAlready = "jpg jpeg png gif webp heic mp4 mkv webm mov mp3 m4a aac ogg flac zip rar 7z gz xz apk docx xlsx pptx".split(' ').toSet()

    /** Everything under [roots], named from each root down. Two roots with one name are both kept. */
    fun collect(roots: List<File>, hidden: Boolean): List<Entry> {
        val tops = HashSet<String>()
        return roots.filter { it.exists() }.flatMap { root ->
            var top = root.name
            var n = 2
            while (!tops.add(top.lowercase())) {
                val dot = root.name.lastIndexOf('.').takeIf { it > 0 && root.isFile } ?: root.name.length
                top = root.name.substring(0, dot) + " (" + n++ + ")" + root.name.substring(dot)
            }
            root.walkTopDown().onEnter { hidden || it == root || !it.isHidden }
                .filter { hidden || it == root || !it.isHidden }
                .map {
                    val rest = it.relativeTo(root).invariantSeparatorsPath
                    val path = if (rest.isEmpty()) top else "$top/$rest"
                    Entry(it, if (it.isDirectory) "$path/" else path)
                }.toList()
        }
    }

    private fun le(size: Int, fill: ByteBuffer.() -> Unit): ByteArray =
        ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply(fill).array()

    internal class Aes(password: CharArray, salt: ByteArray, private val size: Int = 32) {
        private val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(PBEKeySpec(password, salt, 1000, (size * 2 + 2) * 8)).encoded
        private val cipher = Cipher.getInstance("AES/ECB/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, 0, size, "AES")) }
        val mac: Mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(key, size, size, "HmacSHA1")) }
        val check = key.copyOfRange(size * 2, size * 2 + 2)
        private val counter = ByteArray(16)
        private var pad = ByteArray(16)
        private var used = 16

        fun seal(data: ByteArray, length: Int) {
            xor(data, 0, length)
            mac.update(data, 0, length)
        }

        fun unseal(data: ByteArray, off: Int, length: Int) {
            mac.update(data, off, length)
            xor(data, off, length)
        }

        private fun xor(data: ByteArray, off: Int, length: Int) {
            for (i in off until off + length) {
                if (used == 16) {
                    var c = 0
                    while (++counter[c] == 0.toByte()) c++
                    pad = cipher.doFinal(counter)
                    used = 0
                }
                data[i] = (data[i].toInt() xor pad[used++].toInt()).toByte()
            }
        }
    }

    /** Returns false when cancelled. [out] is left partial on cancel or failure. */
    fun write(out: File, entries: List<Entry>, level: Int, password: CharArray?, cancelled: () -> Boolean = { false }, progress: (Long, String) -> Unit = { _, _ -> }): Boolean {
        if (entries.size > 65000 || entries.sumOf { if (it.file.isFile) it.file.length() else 0L } > 3_900_000_000L) throw TooBig()
        val central = java.io.ByteArrayOutputStream()
        var done = 0L
        val input = ByteArray(65536)
        val packed = ByteArray(65536)
        RandomAccessFile(out, "rw").use { zip ->
            zip.setLength(0)
            for (entry in entries) {
                if (cancelled()) return false
                val folder = entry.name.endsWith("/")
                val name = entry.name.toByteArray(Charsets.UTF_8)
                val secret = password != null && !folder
                val inner = if (folder || level == 0 || entry.file.extension.lowercase() in packedAlready) 0 else 8
                val method = if (secret) 99 else inner
                val flags = 0x800 or (if (secret) 1 else 0)
                val t = Calendar.getInstance().apply { timeInMillis = entry.file.lastModified() }
                val time = (t[Calendar.HOUR_OF_DAY] shl 11) or (t[Calendar.MINUTE] shl 5) or (t[Calendar.SECOND] / 2)
                val date = ((t[Calendar.YEAR] - 1980).coerceIn(0, 127) shl 9) or ((t[Calendar.MONTH] + 1) shl 5) or t[Calendar.DAY_OF_MONTH]
                val extra = if (!secret) ByteArray(0) else le(11) {
                    putShort(0x9901.toShort()); putShort(7); putShort(2); put('A'.code.toByte()); put('E'.code.toByte()); put(3); putShort(inner.toShort())
                }
                val offset = zip.filePointer
                zip.write(ByteArray(30)); zip.write(name); zip.write(extra)
                val start = zip.filePointer
                val crc = CRC32()
                var size = 0L
                if (!folder) {
                    val aes = if (secret) {
                        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
                        Aes(password!!, salt).also { zip.write(salt); zip.write(it.check) }
                    } else null
                    fun emit(data: ByteArray, length: Int) { aes?.seal(data, length); zip.write(data, 0, length) }
                    val deflater = if (inner == 8) Deflater(level, true) else null
                    try {
                        entry.file.inputStream().use { stream ->
                            while (true) {
                                if (cancelled()) return false
                                val read = stream.read(input)
                                if (read < 0) break
                                crc.update(input, 0, read)
                                size += read
                                done += read
                                if (deflater == null) emit(input, read) else {
                                    deflater.setInput(input, 0, read)
                                    while (!deflater.needsInput()) emit(packed, deflater.deflate(packed))
                                }
                                progress(done, entry.file.name)
                            }
                        }
                        if (deflater != null) {
                            deflater.finish()
                            while (!deflater.finished()) emit(packed, deflater.deflate(packed))
                        }
                    } finally {
                        deflater?.end()
                    }
                    aes?.let { zip.write(it.mac.doFinal(), 0, 10) }
                }
                val end = zip.filePointer
                if (end > 0xFFFF0000L) throw TooBig()
                val sum = if (secret) 0 else crc.value.toInt()
                fun ByteBuffer.common() {
                    putShort(if (secret) 51 else 20); putShort(flags.toShort()); putShort(method.toShort())
                    putShort(time.toShort()); putShort(date.toShort()); putInt(sum)
                    putInt((end - start).toInt()); putInt(size.toInt())
                    putShort(name.size.toShort()); putShort(extra.size.toShort())
                }
                zip.seek(offset)
                zip.write(le(30) { putInt(0x04034b50); common() })
                zip.seek(end)
                central.write(le(46) {
                    putInt(0x02014b50); putShort(51); common()
                    putShort(0); putShort(0); putShort(0); putInt(if (folder) 16 else 0); putInt(offset.toInt())
                })
                central.write(name); central.write(extra)
            }
            val at = zip.filePointer
            zip.write(central.toByteArray())
            zip.write(le(22) {
                putInt(0x06054b50); putInt(0); putShort(entries.size.toShort()); putShort(entries.size.toShort())
                putInt(central.size()); putInt(at.toInt()); putShort(0)
            })
        }
        return true
    }
}
