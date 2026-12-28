package app.avefiles.core

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

/** Reads password ZIPs: WinZip AES and the older ZipCrypto. java.util.zip refuses them. No ZIP64. */
object ZipLock {
    class Item(
        val name: String, val flags: Int, val method: Int, val time: Int, val crc: Int,
        val packed: Long, val size: Long, val offset: Long, val strength: Int, val inner: Int, val aesVersion: Int,
    ) {
        val folder get() = name.endsWith("/")
        val secret get() = flags and 1 != 0
    }

    private fun RandomAccessFile.block(at: Long, length: Int): ByteBuffer =
        ByteBuffer.wrap(ByteArray(length).also { seek(at); readFully(it) }).order(ByteOrder.LITTLE_ENDIAN)

    private fun ByteBuffer.u16(at: Int) = getShort(at).toInt() and 0xFFFF
    private fun ByteBuffer.u32(at: Int) = getInt(at).toLong() and 0xFFFFFFFFL

    fun items(zip: File): List<Item> = RandomAccessFile(zip, "r").use { file ->
        val tailSize = minOf(file.length(), 65557L).toInt()
        val tail = file.block(file.length() - tailSize, tailSize)
        val end = (tailSize - 22 downTo 0).firstOrNull { tail.getInt(it) == 0x06054b50 } ?: throw IOException()
        val count = tail.u16(end + 10)
        val length = tail.u32(end + 12)
        val start = tail.u32(end + 16)
        if (start == 0xFFFFFFFFL || length > 32_000_000L) throw IOException()
        val central = file.block(start, length.toInt())
        var at = 0
        List(count) {
            if (central.getInt(at) != 0x02014b50) throw IOException()
            val nameLength = central.u16(at + 28)
            val extraLength = central.u16(at + 30)
            val name = String(central.array(), at + 46, nameLength, Charsets.UTF_8)
            var strength = 0
            var inner = central.u16(at + 10)
            var version = 0
            var extra = at + 46 + nameLength
            while (extra + 4 <= at + 46 + nameLength + extraLength) {
                if (central.u16(extra) == 0x9901) {
                    version = central.u16(extra + 4)
                    strength = central.get(extra + 8).toInt()
                    inner = central.u16(extra + 9)
                }
                extra += 4 + central.u16(extra + 2)
            }
            Item(name, central.u16(at + 8), central.u16(at + 10), central.u16(at + 12), central.getInt(at + 16),
                central.u32(at + 20), central.u32(at + 24), central.u32(at + 42), strength, inner, version)
                .also { at += 46 + nameLength + extraLength + central.u16(at + 32) }
        }
    }

    fun locked(zip: File): Boolean = runCatching { items(zip).any { it.secret } }.getOrDefault(false)

    /** Proves the password by reading the smallest locked file to its end. */
    fun accepts(zip: File, password: CharArray): Boolean {
        val item = items(zip).filter { it.secret && !it.folder }.minByOrNull { it.packed } ?: return true
        return runCatching {
            open(zip, item, password).use { input -> val buffer = ByteArray(65536); while (input.read(buffer) >= 0) Unit }
        }.isSuccess
    }

    private class Keys(password: CharArray) {
        private val table = IntArray(256) { n -> var c = n; repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor -0x12477ce0 else c ushr 1 }; c }
        private var a = 0x12345678
        private var b = 0x23456789
        private var c = 0x34567890
        init { String(password).toByteArray(Charsets.UTF_8).forEach { update(it.toInt()) } }
        private fun crc(value: Int, byte: Int) = (value ushr 8) xor table[(value xor byte) and 0xFF]
        private fun update(byte: Int) {
            a = crc(a, byte)
            b = (b + (a and 0xFF)) * 134775813 + 1
            c = crc(c, b ushr 24)
        }
        fun plain(byte: Byte): Byte {
            val t = (c or 2) and 0xFFFF
            val out = (byte.toInt() xor ((t * (t xor 1)) ushr 8)) and 0xFF
            update(out)
            return out.toByte()
        }
    }

    fun open(zip: File, item: Item, password: CharArray?): InputStream {
        val file = RandomAccessFile(zip, "r")
        try {
            val head = file.block(item.offset, 30)
            var at = item.offset + 30 + head.u16(26) + head.u16(28)
            var left = item.packed
            var aes: ZipMaker.Aes? = null
            var keys: Keys? = null
            if (item.secret && item.method == 99) {
                if (item.strength !in 1..3) throw IOException()
                val saltSize = 4 + 4 * item.strength
                val lead = file.block(at, saltSize + 2).array()
                aes = ZipMaker.Aes(password ?: throw IOException(), lead.copyOf(saltSize), 8 + 8 * item.strength)
                if (!aes.check.contentEquals(lead.copyOfRange(saltSize, saltSize + 2))) throw IOException()
                at += saltSize + 2
                left -= saltSize + 12
            } else if (item.secret) {
                val lead = file.block(at, 12).array()
                keys = Keys(password ?: throw IOException())
                for (i in lead.indices) lead[i] = keys.plain(lead[i])
                val expected = if (item.flags and 8 != 0) item.time ushr 8 else item.crc ushr 24
                if (lead[11].toInt() and 0xFF != expected and 0xFF) throw IOException()
                at += 12
                left -= 12
            }
            file.seek(at)
            val raw = object : InputStream() {
                var done = false
                override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xFF }
                override fun read(data: ByteArray, off: Int, len: Int): Int {
                    if (left <= 0) {
                        if (!done) {
                            done = true
                            aes?.let { val tag = ByteArray(10); file.readFully(tag); if (!tag.contentEquals(it.mac.doFinal().copyOf(10))) throw IOException() }
                        }
                        return -1
                    }
                    val read = file.read(data, off, minOf(len.toLong(), left).toInt())
                    if (read < 0) throw IOException()
                    left -= read
                    aes?.unseal(data, off, read)
                    keys?.let { for (i in off until off + read) data[i] = it.plain(data[i]) }
                    return read
                }
                override fun close() = file.close()
            }
            val method = if (item.method == 99) item.inner else item.method
            if (method != 0 && method != 8) throw IOException()
            val inflater = if (method == 8) Inflater(true) else null
            val body: InputStream = if (inflater != null) InflaterInputStream(raw, inflater) else raw
            val sum = CRC32()
            val checkSum = item.aesVersion != 2
            return object : InputStream() {
                override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 0xFF }
                override fun read(data: ByteArray, off: Int, len: Int): Int {
                    val read = body.read(data, off, len)
                    if (read >= 0) sum.update(data, off, read) else {
                        val rest = ByteArray(1024)
                        while (raw.read(rest) >= 0) Unit
                        if (checkSum && sum.value.toInt() != item.crc) throw IOException()
                    }
                    return read
                }
                override fun close() { inflater?.end(); raw.close() }
            }
        } catch (e: Exception) {
            file.close()
            throw e
        }
    }
}
