package app.avefiles.core

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ZipMakerTest {
    @Test
    fun plainZipReadsBackAndPasswordHidesText() {
        val root = Files.createTempDirectory("zip").toFile()
        val file = File(root, "in/a.txt").apply { parentFile!!.mkdirs(); writeText("hello hello hello") }
        val entries = ZipMaker.collect(listOf(file.parentFile!!), hidden = false)
        val plain = File(root, "plain.zip")
        ZipMaker.write(plain, entries, 6, null)
        ZipFile(plain).use { assertEquals("hello hello hello", it.getInputStream(it.getEntry("in/a.txt")).reader().readText()) }
        val locked = File(root, "locked.zip")
        ZipMaker.write(locked, entries, 0, "secret".toCharArray())
        assertFalse(locked.readText(Charsets.ISO_8859_1).contains("hello"))
        root.deleteRecursively()
    }
}
