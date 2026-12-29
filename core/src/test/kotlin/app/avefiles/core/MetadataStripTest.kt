package app.avefiles.core

import org.junit.Assert.assertEquals
import org.junit.Test

class MetadataStripTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private val start = intArrayOf(0xFF, 0xD8)
    private val exif = intArrayOf(0xFF, 0xE1, 0, 4, 1, 2)
    private val image = intArrayOf(0xFF, 0xDA, 0, 2, 7, 0xFF, 0, 8, 0xFF, 0xD9)

    @Test fun jpegLosesExifAndTrailingExtras() {
        val result = MetadataStrip.strip(bytes(*start, *exif, *image, 9, 9, 9))!!
        assertEquals(bytes(*start, *image).toList(), result.toList())
    }

    @Test(timeout = 2_000) fun damagedPngLengthIsRefused() {
        // A chunk length of -12 used to leave the reader on the same spot for ever.
        val png = bytes(0x89, 0x50, 0x4E, 0x47, 13, 10, 26, 10, 0xFF, 0xFF, 0xFF, 0xF4, 0x61, 0x62, 0x63, 0x64, 0, 0, 0, 0)
        assertEquals(null, MetadataStrip.strip(png))
    }

    @Test fun cutOffFileIsRefused() {
        assertEquals(null, MetadataStrip.strip(bytes(*start, *exif)))
    }
}
