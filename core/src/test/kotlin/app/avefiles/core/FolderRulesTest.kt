package app.avefiles.core

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderRulesTest {
    @Test
    fun movesKeepsBothAndUndoes() {
        val root = Files.createTempDirectory("rules").toFile()
        val file = File(root, "Download/a.pdf").apply { parentFile!!.mkdirs(); writeText("new"); setLastModified(1_000_000L) }
        File(root, "Documents/a.pdf").apply { parentFile!!.mkdirs(); writeText("old") }
        val done = FolderRules.run(FolderRules.plan(root, listOf(Rule(1, "PDF"))))
        assertEquals(1, done.size)
        assertEquals("old", File(root, "Documents/a.pdf").readText())
        assertEquals(1, FolderRules.undo(done).size)
        assertTrue(file.isFile)
        root.deleteRecursively()
    }
}
