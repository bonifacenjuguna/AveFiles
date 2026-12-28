package app.avefiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartQueryTest {
    private fun read(line: String) = SmartQuery.read(line, mapOf("videos" to FileKind.VIDEO), mapOf("today" to (100L to 200L)))

    @Test fun readsKindSizeAndDay() {
        val asked = read("videos 100mb today trip")
        assertEquals("trip", asked.words)
        assertTrue(asked.matches("trip.mp4", false, 200L shl 20, 150L))
        assertFalse(asked.matches("trip.mp4", false, 1L, 150L))
        assertFalse(asked.matches("trip.jpg", false, 200L shl 20, 150L))
        assertFalse(asked.matches("trip.mp4", false, 200L shl 20, 250L))
    }

    @Test fun aNameIsNeverHiddenByAKeyword() {
        assertTrue(read("videos").matches("My videos list.txt", false, 1L, 1L))
    }
}
