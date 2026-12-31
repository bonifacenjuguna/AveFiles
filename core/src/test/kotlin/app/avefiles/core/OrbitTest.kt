package app.avefiles.core

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OrbitTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun biggestFirstWithFolderTotals() {
        val root = temp.root
        File(root, "a.bin").writeBytes(ByteArray(10))
        File(root, "deep/er").mkdirs()
        File(root, "deep/one").writeBytes(ByteArray(20))
        File(root, "deep/er/two").writeBytes(ByteArray(30))
        val orbit = Orbit()
        val bodies = orbit.look(root)
        assertEquals(listOf("deep" to 50L, "a.bin" to 10L), bodies.map { it.name to it.size })
        assertEquals(listOf("er" to 30L, "one" to 20L), orbit.look(File(root, "deep")).map { it.name to it.size })
    }

    @Test
    fun stoppedLookRemembersNothingHalfDone() {
        File(temp.root, "d").mkdirs()
        File(temp.root, "d/f").writeBytes(ByteArray(5))
        val orbit = Orbit()
        var asked = 0
        orbit.look(temp.root, stop = { ++asked > 1 })
        assertEquals(5L, orbit.look(temp.root).single().size)
    }
}
