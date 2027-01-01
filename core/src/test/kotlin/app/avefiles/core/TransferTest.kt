package app.avefiles.core

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferTest {
    private val base = Files.createTempDirectory("transfer").toFile()
    private val phone = File(base, "phone").apply { mkdirs() }
    private val drive = File(base, "drive").apply { mkdirs() }
    private fun write(root: File, path: String, text: String) = File(root, path).apply { parentFile?.mkdirs(); writeText(text) }
    private fun plan(limit: Long? = null) = Transfer.plan(Transfer.files(listOf(phone)), phone, drive, limit = limit, strictNames = true)

    @Test fun sortsNewDuplicateClashAndRefused() {
        write(phone, "Music/new.mp3", "new")
        write(phone, "Music/same.mp3", "same")
        write(phone, "Music/clash.mp3", "mine")
        write(phone, "Music/bad?.mp3", "question")
        write(phone, "Music/large.mp3", "0123456789012345")
        write(drive, "Elsewhere/kept.mp3", "same")
        write(drive, "Music/clash.mp3", "theirs!")
        val plan = plan(limit = 10)
        for (kind in TransferKind.entries) assertEquals(kind.name, 1, plan.count(kind))
    }

    @Test fun moveVerifiesThenRemovesAndNeverOverwrites() {
        val source = write(phone, "a.txt", "mine")
        val other = write(drive, "a.txt", "theirs")
        val outcome = Transfer.run(plan(), drive, move = true, verify = false)
        assertEquals(1, outcome.sent)
        assertFalse(source.exists())
        assertEquals("theirs", other.readText())
        assertEquals("mine", File(drive, "a (1).txt").readText())
    }

    @Test fun continuesAPartFile() {
        val source = write(phone, "b.txt", "abcdefgh")
        File(drive, ".8-${source.lastModified()}-${source.path.hashCode()}.avefiles-part").writeText("abcd")
        Transfer.run(plan(), drive, move = false, verify = true)
        assertEquals("abcdefgh", File(drive, "b.txt").readText())
    }

    @Test fun stopsWhenTheDriveGoes() {
        write(phone, "c.txt", "c")
        val outcome = Transfer.run(plan(), drive, move = true, verify = false, present = { false })
        assertTrue(outcome.lost)
        assertTrue(File(phone, "c.txt").exists())
    }

    @Test fun leavesOutUntickedFiles() {
        val kept = write(phone, "e.txt", "e")
        write(phone, "f.txt", "ff")
        assertEquals(1, plan().without(setOf(kept.path)).going.size)
        assertEquals(1, plan().only(setOf(kept.path)).going.size)
    }

    @Test fun skipsUnfinishedAndFitsWhatItCan() {
        write(phone, "g.crdownload", "half")
        write(phone, "h.txt", "12345")
        write(phone, "i.txt", "123")
        val plan = plan()
        assertEquals(2, plan.going.size)
        assertEquals(1, plan.overflow(5).size)
    }

    @Test fun sendsWhatIsHardestToReplaceFirst() {
        val names = listOf("a.mp4", "b.zip", "c.jpg", "d.pdf").map { File(it) }
        assertEquals(listOf("d.pdf", "c.jpg", "b.zip", "a.mp4"), Transfer.important(names).map { it.name })
    }

    @Test fun secondRunSendsNothing() {
        write(phone, "d.txt", "d")
        Transfer.run(plan(), drive, move = false, verify = false)
        assertEquals(0, plan().going.size)
    }
}
