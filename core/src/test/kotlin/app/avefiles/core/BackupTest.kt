package app.avefiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    @Test
    fun leftOutPartsAreNotTaken() {
        val values = mapOf("dark" to "true", "x.liked" to "/a", "unknown" to "1")
        assertEquals(mapOf("dark" to "true"), Backup.chosen(values, setOf(Backup.Part.LIKED)))
    }

    @Test
    fun dueByAge() {
        val day = 86_400_000L
        assertFalse(Backup.due(0, null, day))
        assertTrue(Backup.due(1, null, day))
        assertFalse(Backup.due(1, day, 7 * day))
        assertTrue(Backup.due(1, day, 8 * day))
        assertFalse(Backup.due(2, day, 8 * day))
    }

    @Test
    fun dailyGoesByTheCalendar() {
        val day = 86_400_000L
        val zone = java.time.ZoneOffset.UTC
        assertTrue(Backup.due(3, null, day, zone))
        assertFalse(Backup.due(3, day, day + 3_600_000, zone))
        assertTrue(Backup.due(3, 2 * day - 1, 2 * day, zone))
    }

    @Test
    fun tagsWithOneNameBecomeOne() {
        val here = TagBook().add(1, "Work", 0)
        val saved = TagBook().add(5, "work", 1).add(1, "Home", 2).mark(listOf("/a"), 5, true).mark(listOf("/b"), 1, true)
        val both = Backup.merge(here, saved)
        assertEquals(listOf("Work", "Home"), both.tags.map { it.name })
        assertEquals(setOf(1L), both.files["/a"])
        assertEquals(setOf(both.tags[1].id), both.files["/b"])
        assertEquals(both, Backup.merge(both, saved))
    }
}
