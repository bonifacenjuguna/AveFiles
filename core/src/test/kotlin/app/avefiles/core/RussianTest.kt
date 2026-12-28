package app.avefiles.core

import java.io.File
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RussianTest {
    @Test fun yoSortsAfterYe() {
        val names = listOf("жук", "ёж", "ель", "яблоко")
        assertEquals(listOf("ель", "ёж", "жук", "яблоко"), names.sortedWith(NaturalOrder))
        assertEquals(listOf("ель", "ёж", "жук", "яблоко"), names.sortedBy(Letters::sortKey))
    }

    @Test fun searchTreatsYoAsYe() {
        assertTrue(Letters.contains("Ёлка.jpg", "елка"))
    }

    @Test fun oldSubtitleEncodings() {
        val russian = "Привет, как дела?"
        assertEquals(russian, Subtitles.decode(russian.toByteArray(Charset.forName("windows-1251"))))
        val french = "Voilà, c'est déjà prêt"
        assertEquals(french, Subtitles.decode(french.toByteArray(Charsets.ISO_8859_1)))
        assertEquals(russian, Subtitles.decode(russian.toByteArray()))
    }

    @Test fun zipNamesFromRussianWindows() {
        val folder = Files.createTempDirectory("zip").toFile()
        val zip = File(folder, "a.zip")
        ZipOutputStream(zip.outputStream(), Charset.forName("IBM866")).use {
            it.putNextEntry(ZipEntry("Отчёт.txt")); it.write(1); it.closeEntry()
        }
        assertEquals("Отчёт.txt", Zips.list(zip).single().name)
        assertEquals("Отчёт.txt", Zips.extract(zip, { false }, {}).single().name)
    }
}
