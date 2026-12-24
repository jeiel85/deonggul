package com.jeiel85.deonggul

import com.jeiel85.deonggul.core.Growing
import com.jeiel85.deonggul.core.Trellis
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CoreTest {
    private val trellises = (1..45).map { Trellis(it) }

    @Test fun `the vines a trellis was grown with cover it, run cell to cell, never beside themselves, and end in the flowers`() = trellises.forEach { t ->
        assertEquals("trellis ${t.number}", (0 until t.cells).toList(), t.stems.flatMap { it.asList() }.sorted())
        assertTrue("trellis ${t.number} has ${t.pairs} pairs", t.pairs in 3..Trellis.KINDS)
        for ((k, stem) in t.stems.withIndex()) {
            assertTrue("trellis ${t.number} vine $k", stem.size >= 3)
            assertTrue(stem.asList().zipWithNext().all { (a, b) -> t.near(a, b) })
            val at = stem.withIndex().associate { (i, c) -> c to i }
            for ((i, c) in stem.withIndex()) for (n in t.around(c)) at[n]?.let { assertTrue("trellis ${t.number} vine $k runs beside itself", it == i - 1 || it == i + 1) }
            assertEquals(k, t.flower[stem.first()]); assertEquals(k, t.flower[stem.last()])
        }
        assertEquals(2 * t.pairs, t.flower.count { it >= 0 })
    }

    @Test fun `a trellis is the same every time and later ones are bigger`() {
        for (n in listOf(1, 10, 31)) assertEquals(Trellis(n).stems.map { it.asList() }, Trellis(n).stems.map { it.asList() })
        assertEquals(25, trellises[0].cells); assertEquals(90, trellises.last().cells)
        assertTrue(trellises.zipWithNext().all { (a, b) -> a.cells <= b.cells })
        assertTrue(trellises.map { it.stems.map { s -> s.asList() } }.toSet().size == trellises.size)
    }

    @Test fun `a vine is drawn from a flower cell by cell, taken back along itself, and stops at its second flower`() {
        val t = trellises[6]; val g = Growing(t); val k = t.stems.indices.first { t.stems[it].size >= 5 }; val stem = t.stems[k]
        assertEquals(-1, g.grasp(stem[1])); assertFalse(g.draw(k, stem[1]))   // nothing to draw from yet
        assertEquals(k, g.grasp(stem[0])); assertEquals(listOf(stem[0]), g.vine(k)); assertFalse(g.joined(k))
        val far = (0 until t.cells).first { !t.near(stem[0], it) && it != stem[0] }
        assertFalse(g.draw(k, far)); assertFalse(g.draw(k, -1)); assertFalse(g.draw(99, stem[1]))
        for (c in stem.drop(1).dropLast(1)) assertTrue(g.draw(k, c))
        assertEquals(stem.dropLast(1), g.vine(k)); assertEquals(stem.size - 1, g.covered); assertEquals(k, g.at(stem[1]))
        // One step back, and from the middle all the way back to there.
        assertTrue(g.draw(k, stem[stem.size - 3])); assertEquals(stem.dropLast(2), g.vine(k)); assertEquals(-1, g.at(stem[stem.size - 2]))
        assertEquals(k, g.grasp(stem[1])); assertEquals(stem.take(2), g.vine(k))
        for (c in stem.drop(2)) assertTrue(g.draw(k, c))
        assertTrue(g.joined(k)); assertEquals(1, g.joins)
        // At its second flower it is done growing; back along itself it still goes.
        assertTrue(t.around(stem.last()).filter { it != stem[stem.size - 2] }.none { g.draw(k, it) })
        assertTrue(g.draw(k, stem[stem.size - 2])); assertFalse(g.joined(k))
        // Taking hold of a flower starts its vine anew from there, from either end.
        assertEquals(k, g.grasp(stem.last())); assertEquals(listOf(stem.last()), g.vine(k)); assertEquals(1, g.covered)
        assertEquals(k, g.grasp(stem.last())); assertEquals(listOf(stem.last()), g.vine(k))
    }

    @Test fun `a vine cuts off another where it crosses it, and never enters the flower of another pair`() = trellises.take(20).forEach { t ->
        // Two vines that lie side by side somewhere: the second is drawn as grown, the first then steps into it.
        val g = Growing(t)
        val (a, b, from, into) = t.stems.indices.firstNotNullOf { a -> t.stems.indices.firstNotNullOfOrNull { b ->
            if (a == b) null else t.stems[a].dropLast(1).firstNotNullOfOrNull { c -> t.around(c).firstOrNull { it in t.stems[b].drop(1).dropLast(1) }?.let { listOf(a, b, c, it) } }
        } }
        g.grasp(t.stems[b][0]); for (c in t.stems[b].drop(1)) assertTrue(g.draw(b, c)); assertTrue(g.joined(b))
        val lead = t.stems[a].takeWhile { it != from } + from; g.grasp(lead[0]); for (c in lead.drop(1)) assertTrue(g.draw(a, c))
        assertTrue("trellis ${t.number}", g.draw(a, into))
        assertEquals(a, g.at(into)); assertEquals(t.stems[b].takeWhile { it != into }, g.vine(b)); assertFalse(g.joined(b))
        assertTrue(t.stems[b].dropWhile { it != into }.drop(1).all { g.at(it) == -1 })
        // Beside a flower of another pair: no way in.
        val other = t.stems[b][0]; val beside = t.around(other).first { it != t.stems[b][1] }
        val h = Growing(t); val k = t.stems.indices.first { it != b }
        // Any vine led next to that flower by cutting through what is there.
        h.grasp(t.stems[k][0]); var tip = t.stems[k][0]; var guard = 0
        while (tip != beside && guard++ < 400) { val next = t.around(tip).filter { t.flower[it] < 0 || it == beside }.minByOrNull { kotlin.math.abs(it % t.wide - beside % t.wide) + kotlin.math.abs(it / t.wide - beside / t.wide) } ?: break; if (!h.draw(k, next)) break; tip = h.vine(k).last() }
        if (tip == beside && !h.joined(k)) { val before = h.log; assertFalse(h.draw(k, other)); assertEquals(before, h.log) }
    }

    @Test fun `a trellis is done only when every pair is joined and no cell is bare`() = trellises.forEach { t ->
        val g = Growing(t)
        for ((k, stem) in t.stems.withIndex()) {
            assertFalse(g.done); assertEquals(k, g.joins)
            // Every other vine from its far flower: the way round does not matter.
            val way = if (k % 2 == 0) stem.asList() else stem.reversed()
            assertEquals(k, g.grasp(way[0])); for (c in way.drop(1)) assertTrue(g.draw(k, c))
        }
        assertTrue("trellis ${t.number}", g.done); assertEquals(t.cells, g.covered); assertFalse(g.hint())
        g.grasp(t.stems[0][1]); assertFalse(g.done); assertEquals(t.pairs - 1, g.joins)
        g.clear(); assertEquals(0, g.covered); assertEquals(0, g.joins); assertFalse(g.done)
    }

    @Test fun `a trellis comes back from its log, and a log that could not have been drawn is not used`() {
        val t = trellises[12]; val g = Growing(t)
        g.grasp(t.stems[1][0]); for (c in t.stems[1].drop(1)) g.draw(1, c)
        g.grasp(t.stems[2].last()); g.draw(2, t.stems[2][t.stems[2].size - 2])
        val back = Growing(t, g.log)
        assertEquals(g.log, back.log); assertTrue(back.joined(1)); assertFalse(back.joined(2)); assertEquals(g.covered, back.covered)
        assertEquals(t.pairs - 1, g.log.count { it == ';' })
        val empty = Growing(t).log
        val s = t.stems
        for (bad in listOf("", "x", "${s[0][1]}" + empty, "${s[1][0]}" + empty, "${s[0][0]},${s[0][2]}" + empty, "${s[0][0]},999" + empty, "${s[0][0]},${s[0][1]};${s[0][1]}" + empty.drop(1), g.log + ";")) {
            val b = Growing(t, bad); assertEquals("log $bad", empty, b.log); assertEquals(0, b.covered)
        }
        val whole = Growing(t, s.joinToString(";") { it.joinToString(",") }); assertTrue(whole.done)
    }

    @Test fun `help draws a vine as it was grown, and ends any trellis from any tangle`() {
        val random = Random(17)
        for (t in trellises.filter { it.number % 2 == 1 }) repeat(4) { round ->
            val g = Growing(t)
            // A tangle: vines begun anywhere and led about blindly, across each other.
            if (round > 0) repeat(30) {
                val k = g.grasp(random.nextInt(t.cells))
                if (k >= 0) repeat(random.nextInt(12)) { g.draw(k, t.around(g.vine(k).last()).random(random)) }
            }
            // No cell holds two vines, and every vine still starts at one of its flowers and runs cell to cell.
            for (k in t.stems.indices) { val v = g.vine(k); if (v.isNotEmpty()) assertEquals(k, t.flower[v[0]]); assertTrue(v.zipWithNext().all { (a, b) -> t.near(a, b) }); assertTrue(v.all { g.at(it) == k }); assertEquals(v.size, v.toSet().size) }
            assertEquals(g.covered, t.stems.indices.sumOf { g.vine(it).size })
            var presses = 0
            while (!g.done) { assertTrue(g.hint()); presses++; assertTrue("trellis ${t.number} is not done after $presses presses", presses <= t.pairs) }
            assertFalse(g.hint())
        }
        val g = Growing(trellises[3]); assertTrue(g.hint()); assertTrue(g.joined(0)); assertEquals(trellises[3].stems[0].asList(), g.vine(0))
    }
}
