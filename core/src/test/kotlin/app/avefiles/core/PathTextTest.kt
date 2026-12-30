package app.avefiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PathTextTest {
    private val roots = listOf("/storage/emulated/0")
    private val there = setOf("/storage/emulated/0", "/storage/emulated/0/Documents")

    @Test fun tellsAPathFromASearch() {
        assertNull(PathText.of("holiday photos"))
        assertEquals("/storage/emulated/0/Documents", PathText.of(" \"/storage/emulated/0/Documents/\" "))
    }

    @Test fun fallsBackToTheClosestFolder() {
        assertEquals("/storage/emulated/0/Documents", PathText.closest("/storage/emulated/0/Documents/gone/x", roots) { it in there })
        assertNull(PathText.closest("/system/bin", roots) { true })
    }
}
