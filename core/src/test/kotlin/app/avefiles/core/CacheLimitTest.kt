package app.avefiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CacheLimitTest {
    private val folder = Files.createTempDirectory("cache").toFile()
    private val now = 100L * 86_400_000L

    private fun file(name: String, size: Int, age: Long) = File(folder, name).apply {
        writeBytes(ByteArray(size))
        setLastModified(now - age)
    }

    @Test fun longestUnusedGoFirstUntilAQuarterIsFree() {
        val files = (1..5).map { file("$it", 100, (6 - it) * 1000L) }
        CacheLimit.trim(files, emptyList(), 400, now)
        assertEquals(listOf("3", "4", "5"), files.filter { it.exists() }.map { it.name })
    }

    @Test fun underTheLimitOnlyTheForgottenGo() {
        val old = file("old", 10, CacheLimit.UNUSED + 1000)
        val new = file("new", 10, 1000)
        CacheLimit.trim(listOf(old, new), emptyList(), 400, now)
        assertFalse(old.exists())
        assertTrue(new.exists())
    }

    @Test fun workingCopiesGoAfterADay() {
        val left = file("left", 10, CacheLimit.LEFT_OVER + 1000)
        val busy = file("busy", 10, 1000)
        CacheLimit.trim(emptyList(), listOf(left, busy), 400, now)
        assertFalse(left.exists())
        assertTrue(busy.exists())
    }

    @Test fun aFullPhoneGetsASmallerLimit() {
        assertEquals(CacheLimit.SMALL_LIMIT, CacheLimit.limit(CacheLimit.LOW_SPACE - 1))
        assertEquals(CacheLimit.LIMIT, CacheLimit.limit(CacheLimit.LOW_SPACE))
    }
}
