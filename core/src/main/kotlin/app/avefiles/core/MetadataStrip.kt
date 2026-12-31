package app.avefiles.core

import java.io.ByteArrayOutputStream

/** Removes hidden details from JPEG, PNG and WebP without re-encoding, so pixels stay exactly the same. */
object MetadataStrip {
    /** Null when the bytes are not a whole file of a supported kind. [turn] is the EXIF orientation to keep. */
    fun strip(data: ByteArray, turn: Int = 1): ByteArray? = runCatching {
        when {
            data.size > 4 && u(data, 0) == 0xFF && u(data, 1) == 0xD8 -> jpeg(data, turn)
            data.size > 8 && u(data, 0) == 0x89 && text(data, 1, 3) == "PNG" -> png(data)
            data.size > 12 && text(data, 0, 4) == "RIFF" && text(data, 8, 4) == "WEBP" -> webp(data)
            else -> null
        }
    }.getOrNull()

    /** Whether a JPEG, PNG or WebP says where it was taken, in its EXIF or its XMP block. */
    fun hasLocation(data: ByteArray): Boolean = runCatching {
        blocks(data).any { block ->
            val words = String(block, Charsets.ISO_8859_1)
            "GPSLatitude" in words || gps(if (words.startsWith("Exif")) block.copyOfRange(6, block.size) else block)
        }
    }.getOrDefault(false)

    /** The hidden blocks of a picture, without the picture itself. */
    private fun blocks(d: ByteArray): List<ByteArray> {
        val found = ArrayList<ByteArray>()
        fun take(from: Int, size: Int) { if (size > 0 && from + size <= d.size) found += d.copyOfRange(from, from + size) }
        if (d.size > 4 && u(d, 0) == 0xFF && u(d, 1) == 0xD8) {
            var i = 2
            while (i + 4 <= d.size && u(d, i) == 0xFF) {
                val marker = u(d, i + 1)
                if (marker == 0xFF) { i++; continue }
                if (marker == 0xDA || marker == 0xD9) break
                val length = (u(d, i + 2) shl 8) or u(d, i + 3)
                if (marker == 0xE1) take(i + 4, length - 2)
                i += 2 + length
            }
        } else if (d.size > 8 && u(d, 0) == 0x89 && text(d, 1, 3) == "PNG") {
            var i = 8
            while (i + 12 <= d.size) {
                val length = big(d, i)
                if (length !in 0..d.size) break
                if (text(d, i + 4, 4) in setOf("eXIf", "iTXt", "tEXt")) take(i + 8, length)
                i += length + 12
            }
        } else if (d.size > 12 && text(d, 0, 4) == "RIFF" && text(d, 8, 4) == "WEBP") {
            var i = 12
            while (i + 8 <= d.size) {
                val length = u(d, i + 4) or (u(d, i + 5) shl 8) or (u(d, i + 6) shl 16) or (u(d, i + 7) shl 24)
                if (length !in 0..d.size) break
                if (text(d, i, 4) in setOf("EXIF", "XMP ")) take(i + 8, length)
                i += 8 + length + (length and 1)
            }
        }
        return found
    }

    /** Whether an EXIF block's GPS table holds a latitude or longitude. */
    private fun gps(t: ByteArray): Boolean {
        if (t.size < 8 || text(t, 0, 2) !in setOf("II", "MM")) return false
        val little = text(t, 0, 2) == "II"
        fun two(i: Int) = if (little) u(t, i) or (u(t, i + 1) shl 8) else (u(t, i) shl 8) or u(t, i + 1)
        fun four(i: Int) = if (little) two(i) or (two(i + 2) shl 16) else (two(i) shl 16) or two(i + 2)
        fun entries(table: Int) = (0 until two(table)).map { table + 2 + it * 12 }
        val pointer = entries(four(4)).firstOrNull { two(it) == 0x8825 } ?: return false
        return entries(four(pointer + 8)).any { two(it) == 2 || two(it) == 4 }
    }

    private fun u(d: ByteArray, i: Int) = d[i].toInt() and 0xFF
    private fun text(d: ByteArray, at: Int, size: Int) = String(d, at, size, Charsets.ISO_8859_1)
    private fun big(d: ByteArray, i: Int) = (u(d, i) shl 24) or (u(d, i + 1) shl 16) or (u(d, i + 2) shl 8) or u(d, i + 3)

    private fun jpeg(d: ByteArray, turn: Int): ByteArray? {
        val out = ByteArrayOutputStream(d.size)
        out.write(d, 0, 2)
        if (turn in 2..8) {
            // The smallest possible EXIF block: only which way up the picture goes.
            val exif = intArrayOf(0xFF, 0xE1, 0, 34, 69, 120, 105, 102, 0, 0, 77, 77, 0, 42, 0, 0, 0, 8, 0, 1, 1, 18, 0, 3, 0, 0, 0, 1, 0, turn, 0, 0, 0, 0, 0, 0)
            exif.forEach(out::write)
        }
        var i = 2
        while (i + 1 < d.size) {
            if (u(d, i) != 0xFF) return null
            val marker = u(d, i + 1)
            if (marker == 0xFF) { i++; continue }
            // Stop at the end marker: motion-photo video and other extras after it are dropped.
            if (marker == 0xD9) { out.write(d, i, 2); return out.toByteArray() }
            val length = (u(d, i + 2) shl 8) or u(d, i + 3)
            var end = i + 2 + length
            val keep = when (marker) {
                0xE0, 0xEE -> true
                0xE2 -> length > 13 && text(d, i + 4, 11) == "ICC_PROFILE"
                in 0xE1..0xEF, 0xFE -> false
                else -> true
            }
            if (marker == 0xDA) {
                // Picture data runs until the next real marker.
                while (end + 1 < d.size && !(u(d, end) == 0xFF && u(d, end + 1) != 0 && u(d, end + 1) != 0xFF && u(d, end + 1) !in 0xD0..0xD7)) end++
            }
            if (keep) out.write(d, i, end - i)
            i = end
        }
        return null
    }

    private fun png(d: ByteArray): ByteArray? {
        val out = ByteArrayOutputStream(d.size)
        out.write(d, 0, 8)
        var i = 8
        while (i + 12 <= d.size) {
            val length = big(d, i)
            // A damaged length can come out as zero or less for the whole chunk and loop for ever.
            require(length in 0..d.size)
            val size = length + 12
            val type = text(d, i + 4, 4)
            if (type !in setOf("eXIf", "tEXt", "zTXt", "iTXt", "tIME")) out.write(d, i, size)
            if (type == "IEND") return out.toByteArray()
            i += size
        }
        return null
    }

    private fun webp(d: ByteArray): ByteArray {
        val body = ByteArrayOutputStream(d.size)
        var i = 12
        while (i + 8 <= d.size) {
            val length = u(d, i + 4) or (u(d, i + 5) shl 8) or (u(d, i + 6) shl 16) or (u(d, i + 7) shl 24)
            // A length past 2 GB reads as negative and could loop for ever.
            require(length in 0..d.size)
            val size = 8 + length + (length and 1)
            val type = text(d, i, 4)
            if (type != "EXIF" && type != "XMP ") {
                val chunk = d.copyOfRange(i, minOf(i + size, d.size))
                // Clear the "has EXIF" and "has XMP" flags.
                if (type == "VP8X") chunk[8] = (chunk[8].toInt() and 0x0C.inv()).toByte()
                body.write(chunk)
            }
            i += size
        }
        val total = body.size() + 4
        val head = "RIFF".toByteArray() + ByteArray(4) { (total shr (8 * it)).toByte() } + "WEBP".toByteArray()
        return head + body.toByteArray()
    }
}
