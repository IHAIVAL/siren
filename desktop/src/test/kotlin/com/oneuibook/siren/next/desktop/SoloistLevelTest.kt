package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.spotify.soloist.SoloistLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Soloist's level in Windows' mixer, over a clock of the test's. */
class SoloistLevelTest {
    private var now = 0L
    private val due = ArrayList<Pair<Long, () -> Unit>>()
    private val out = ArrayList<Float>()
    private val level = SoloistLevel({ out += it }, { now }) { ms, f -> due += (now + ms) to f }
    private fun run(ms: Long) {
        val until = now + ms
        while (true) { val d = due.filter { it.first <= until }.minByOrNull { it.first } ?: break; due -= d; now = maxOf(now, d.first); d.second() }
        now = until
    }

    @Test fun `a fade goes smoothly there, under the app's own level`() {
        level.over(0.5f)
        val ends = ArrayList<Boolean>()
        level.fade(0f, 200) { ends += it }
        run(100)
        assertEquals(0.25f, out.last(), 0.06f)
        run(150)
        assertEquals(0f, out.last(), 0f)
        assertEquals(listOf(true), ends)
        val steps = out.drop(1)
        assertTrue("$steps", steps.size > 10 && steps.zipWithNext().all { (a, b) -> b <= a && a - b < 0.08f })
        // (moved while it is silent: still silent)
        level.over(1f); assertEquals(0f, out.last(), 0f)
        level.set(1f); assertEquals(1f, out.last(), 0f)
    }

    @Test fun `another fade or a level of its own takes its place, and it says so`() {
        val ends = ArrayList<String>()
        level.fade(0f, 200) { ends += "out $it" }
        run(100)
        val at = out.last()
        level.fade(1f, 100) { ends += "in $it" }
        run(20)
        // (on from where the first had come to)
        assertTrue("$at ${out.last()}", out.last() >= at)
        run(300)
        assertEquals(1f, out.last(), 0f)
        level.fade(0f, 100) { ends += "again $it" }
        level.set(1f)
        run(300)
        assertEquals(listOf("out false", "in true", "again false"), ends)
        assertEquals(1f, out.last(), 0f)
    }
}
