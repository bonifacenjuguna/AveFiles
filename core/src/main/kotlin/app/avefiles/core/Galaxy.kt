package app.avefiles.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/** One dot of File Galaxy, in a disc of radius 1, and the island it belongs to. */
data class Dot(val x: Float, val y: Float, val island: Int)

/**
 * File Galaxy draws a folder as one disc of equal dots, so each dot is the same amount of space.
 * Every big thing owns a patch of them, pulled slightly apart into an island. No lines are needed
 * and no two dots touch.
 */
object Galaxy {
    const val DOTS = 420
    private const val ISLANDS = 9
    private const val LEAST = 4
    private const val APART = 0.26f

    /**
     * How many dots each island gets, for [sizes] ordered biggest first. The first [named] islands are
     * one thing each; one more island after them, when there is one, holds everything smaller.
     */
    class Shares(val named: Int, val counts: List<Int>)

    fun shares(sizes: List<Long>): Shares {
        val total = sizes.sum()
        if (total <= 0) return Shares(0, emptyList())
        val named = sizes.takeWhile { it.toDouble() / total * DOTS >= LEAST }.take(ISLANDS).size
        val parts = sizes.take(named).toMutableList()
        val rest = sizes.drop(named).sum()
        if (rest > 0) parts += rest
        val exact = parts.map { it.toDouble() / total * DOTS }
        val counts = exact.map { it.toInt() }.toMutableList()
        exact.indices.sortedByDescending { exact[it] - counts[it] }.take(DOTS - counts.sum()).forEach { counts[it]++ }
        // A sliver still needs enough dots to see and tap; the biggest island pays for it.
        for (i in counts.indices) while (counts[i] < LEAST) {
            counts[counts.indices.maxByOrNull { counts[it] }!!]--
            counts[i]++
        }
        return Shares(named, counts)
    }

    private class Point(val x: Float, val y: Float)

    /** The distance between neighbouring dots before the disc is fitted. */
    private val gap = sqrt(2 * Math.PI / (sqrt(3.0) * DOTS)).toFloat()

    /** A honeycomb, cut to the [DOTS] places nearest the middle. */
    private val disc: List<Point> = (-16..16).flatMap { row ->
        (-16..16).map { column -> Point((column + abs(row % 2) * 0.5f) * gap, row * gap * 0.8660254f) }
    }.sortedWith(compareBy<Point> { hypot(it.x, it.y) }.thenBy { atan2(it.y, it.x) }).take(DOTS)

    /** The dots, island by island, and the distance between neighbours. [counts] must add up to [DOTS]. */
    fun layout(counts: List<Int>): Pair<List<Dot>, Float> {
        if (counts.isEmpty()) return emptyList<Dot>() to gap
        val patches = ArrayList<List<Point>>(counts.size)
        cut(disc, counts, patches)
        val dots = patches.flatMapIndexed { island, patch ->
            val dx = patch.map { it.x }.average().toFloat() * APART
            val dy = patch.map { it.y }.average().toFloat() * APART
            patch.map { Dot(it.x + dx, it.y + dy, island) }
        }
        val far = dots.maxOf { hypot(it.x, it.y) }
        return dots.map { Dot(it.x / far, it.y / far, it.island) } to gap / far
    }

    /** Halves the islands, then the dots along their longer side, until each island has its patch. */
    private fun cut(points: List<Point>, counts: List<Int>, out: MutableList<List<Point>>) {
        if (counts.size == 1) {
            out += points
            return
        }
        val half = counts.sum() / 2.0
        var first = 1
        var run = counts[0]
        while (first < counts.size - 1 && abs(half - run - counts[first]) < abs(half - run)) run += counts[first++]
        val wide = points.maxOf { it.x } - points.minOf { it.x } >= points.maxOf { it.y } - points.minOf { it.y }
        val ordered = points.sortedWith(if (wide) compareBy<Point>({ it.x }, { it.y }) else compareBy<Point>({ it.y }, { it.x }))
        cut(ordered.take(run), counts.take(first), out)
        cut(ordered.drop(run), counts.drop(first), out)
    }
}
