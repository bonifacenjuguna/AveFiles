package app.avefiles.core

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GalaxyTest {
    @Test
    fun everyDotIsSharedOut() {
        val shares = Galaxy.shares(listOf(500L, 300L, 200L, 1L, 1L))
        assertEquals(3, shares.named)
        assertEquals(4, shares.counts.size)
        assertEquals(Galaxy.DOTS, shares.counts.sum())
        assertTrue(shares.counts.all { it >= 4 })
    }

    @Test
    fun nothingToMeasureDrawsNothing() {
        assertTrue(Galaxy.shares(listOf(0L, 0L)).counts.isEmpty())
        assertTrue(Galaxy.layout(emptyList()).first.isEmpty())
    }

    @Test
    fun dotsNeverTouch() {
        listOf(listOf(420), listOf(200, 90, 60, 30, 20, 10, 6, 4), List(8) { 47 } + 44).forEach { counts ->
            val (dots, gap) = Galaxy.layout(counts)
            assertEquals(counts, counts.indices.map { i -> dots.count { it.island == i } })
            assertTrue(dots.all { hypot(it.x, it.y) <= 1.001f })
            for (i in dots.indices) for (j in i + 1 until dots.size) {
                assertTrue(hypot(dots[i].x - dots[j].x, dots[i].y - dots[j].y) > gap * 0.85f)
            }
        }
    }
}
