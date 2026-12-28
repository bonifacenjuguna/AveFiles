package app.avefiles.core

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmarterTest {
    @Test fun searchTakesWordsInAnyOrder() = assertTrue(Letters.contains("Report final 2024.pdf", "2024 report"))

    @Test fun copiesCountUp() {
        val folder = Files.createTempDirectory("names").toFile()
        File(folder, "photo (1).jpg").writeText("x")
        assertEquals("photo (2).jpg", FileNames.free(folder, "photo (1).jpg", isFolder = false).name)
        folder.deleteRecursively()
    }
}
