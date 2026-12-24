package com.jeiel85.deonggul.core

import kotlin.random.Random

/** Trellis [number]: pairs of flowers to be joined by vines that leave no cell bare. The number seeds it, so it is the same for everyone. */
class Trellis(val number: Int) {
    val wide: Int
    val tall: Int
    /** The vines as they were grown: every cell lies on one, and the flowers of a pair are at its two ends. */
    val stems: List<IntArray>
    /** Which pair the flower at a cell belongs to; -1 where there is none. */
    val flower: IntArray

    val cells get() = wide * tall
    val pairs get() = stems.size

    init {
        val (w, h) = SIZES[((number - 1) / 3).coerceAtMost(SIZES.lastIndex)]
        wide = w; tall = h
        var grown: List<IntArray>? = null; var tries = 0
        while (grown == null) grown = grow(Random(number * 7919L + 31 + 104729L * tries++))
        stems = grown
        flower = IntArray(cells) { -1 }
        for ((k, stem) in stems.withIndex()) { flower[stem.first()] = k; flower[stem.last()] = k }
    }

    /** The cells beside [cell]: up, right, down, left, as far as the trellis goes. */
    fun around(cell: Int): List<Int> {
        val x = cell % wide; val y = cell / wide; val out = ArrayList<Int>(4)
        if (y > 0) out += cell - wide; if (x < wide - 1) out += cell + 1; if (y < tall - 1) out += cell + wide; if (x > 0) out += cell - 1
        return out
    }
    fun near(a: Int, b: Int) = a in 0 until cells && b in around(a)

    /** A vine never runs beside itself: a cell touches only the cell before it and the one after it. Such a vine has no shorter way between its flowers. */
    private fun plain(stem: List<Int>): Boolean {
        val at = HashMap<Int, Int>(); stem.forEachIndexed { i, c -> at[c] = i }
        return stem.withIndex().all { (i, c) -> around(c).all { n -> at[n]?.let { it == i - 1 || it == i + 1 } ?: true } }
    }

    /** One try at covering the trellis with vines; null when a cell is left over, or the vines are too few or too many. */
    private fun grow(random: Random): List<IntArray>? {
        val of = IntArray(cells) { -1 }; val out = ArrayList<ArrayList<Int>>()
        fun bare(cell: Int) = around(cell).count { of[it] < 0 }
        val most = 2 * cells / ((wide + tall) / 2)
        while (true) {
            // A vine starts in the bare cell that has the fewest bare cells around it, so corners and pockets are not left over.
            val start = (0 until cells).filter { of[it] < 0 }.minByOrNull { bare(it) * 16 + random.nextInt(16) } ?: break
            val id = out.size; val stem = arrayListOf(start); of[start] = id
            val goal = 3 + random.nextInt(most - 2)
            // It grows at its tip, and when that is shut in, at its other end.
            for (end in 0..1) while (stem.size < goal) {
                val tip = if (end == 0) stem.last() else stem.first()
                val next = around(tip).filter { c -> of[c] < 0 && around(c).none { it != tip && of[it] == id } }
                if (next.isEmpty()) break
                val to = next.minBy { bare(it) * 8 + random.nextInt(8) }
                of[to] = id; if (end == 0) stem.add(to) else stem.add(0, to)
            }
            out += stem
        }
        // A vine too short to be worth joining becomes the end of a neighbour, where that keeps the neighbour plain.
        fun join(a: List<Int>, b: List<Int>) = if (near(a.last(), b.first())) (a + b).takeIf { plain(it) } else null
        while (true) {
            val short = out.firstOrNull { it.size < 3 } ?: break
            val joined = out.firstNotNullOfOrNull { long ->
                if (long === short) null else (join(long, short) ?: join(long, short.reversed()) ?: join(short, long) ?: join(short.reversed(), long))?.let { long to it }
            } ?: return null
            out.remove(short); out[out.indexOf(joined.first)] = ArrayList(joined.second)
        }
        val fit = (wide + tall) / 2
        if (out.any { it.size < 3 } || out.size !in fit - 1..fit + 2) return null
        return out.shuffled(random).map { it.toIntArray() }
    }

    companion object {
        /** More pairs than this have no flower of their own. */
        const val KINDS = 12
        private val SIZES = listOf(5 to 5, 5 to 6, 6 to 6, 6 to 7, 7 to 7, 7 to 8, 8 to 8, 8 to 9, 9 to 9, 9 to 10)
    }
}
