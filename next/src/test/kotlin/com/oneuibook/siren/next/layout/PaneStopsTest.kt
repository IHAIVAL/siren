package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.ui.SidePane
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Where the grip of the panel beside the pages catches ([PaneStops]; user 2027-01-02 "미디어 화면비를 보라고", "폴드나 탭이다 1:1까진 안가", "18:9도 가끔 있다"). */
class PaneStopsTest {
    /** The pictures each of the user's devices can have on its side: narrowest, widest, height (docs/DESIGN.md §9). */
    private class On(val name: String, val least: Float, val most: Float, val h: Float)
    private val tab = On("tablet", 300f, 616f, 636f)
    private val ultra = On("fold ultra", 300f, 369.5f, 555f)
    private val wide = On("wide fold", 300f, 424.5f, 552f)
    private val all = listOf(tab, ultra, wide, On("fold ultra, small", 300f, 394f, 598f), On("tablet, its own size", 300f, 694f, 733f))
    private fun On.stops(clip: Float = Float.NaN) = PaneStops.of(least, most, h, clip)

    @Test fun theWidthsOfTheClips() {
        assertEquals(listOf(357.75f, 477f, 616f), tab.stops())
        assertEquals("3:4 does not fit there", listOf(312.1875f, 369.5f), ultra.stops())
        assertEquals("its widest is 3:4 as good as", listOf(310.5f, 424.5f), wide.stops())
        for (d in all) assertTrue("${d.name}: never a square", d.most < d.h)
    }

    /** The narrow one is at the clip's own shape; where that is narrower than the panel can be, at its narrowest. */
    @Test fun aNarrowerClip() {
        assertEquals(listOf(318f, 477f, 616f), tab.stops(0.5f))
        for (d in listOf(ultra, wide)) assertEquals(d.name, listOf(300f, d.most), d.stops(0.5f))
        for (shape in listOf(9f / 16f, 0.75f, 1f, 16f / 9f, 0.1f)) for (d in all) assertEquals("${d.name} $shape", d.stops(), d.stops(shape))
    }

    /** From end to end and back the edge goes one way without a jump, stands still at each stop, and is at the finger between them; the one the pull began at does not hold it. */
    @Test fun underTheFinger() {
        for (d in all) for (clip in listOf(Float.NaN, 0.5f)) {
            val stops = d.stops(clip)
            assertTrue("${d.name}: apart $stops", stops.zipWithNext().all { (a, b) -> b - a >= PaneStops.APART })
            val at = generateSequence(d.least) { (it + 0.5f).takeIf { x -> x <= d.most } }.toList()
            val edges = at.map { PaneStops.edge(stops, it) }
            for ((a, b) in edges.zipWithNext()) assertTrue("${d.name}: $a -> $b", b >= a && b - a < 2f)
            for (s in stops) assertTrue("${d.name}: held at $s", edges.count { it == s } >= 20)
            for ((x, e) in at zip edges) if (stops.all { abs(it - x) >= PaneStops.REACH }) assertEquals(x, e, 0f)
            for (s in stops) { assertEquals(s + 5f, PaneStops.edge(stops, s + 5f, free = s), 0f); assertTrue(!PaneStops.away(stops, s, s - 5f)); assertTrue(PaneStops.away(stops, s, s - PaneStops.REACH)) }
        }
    }

    @Test fun letGo() {
        val s = tab.stops()
        assertEquals(477f, PaneStops.rest(s, 470f)!!, 0f); assertEquals(477f, PaneStops.rest(s, 488f)!!, 0f)
        assertEquals("free between", null, PaneStops.rest(s, 420f)); assertEquals(null, PaneStops.rest(s, 500f))
    }

    /** As the panel has them in the windows themselves: the picture's widths and the same round each. */
    @Test fun inTheWindows() {
        val bars = Insets(top = 24f)
        for (win in listOf(WindowSpec(1244f, 779f, bars, density = 2.25f, sideForms = true), WindowSpec(933f, 704f, bars), WindowSpec(823f, 707f, bars))) {
            val round = SidePane.room(win) - SidePane.box(win).w
            val stops = SidePane.stops(win)
            assertEquals("${win.w}", SidePane.box(win).h * PaneStops.TALL, stops.first() - round, 0.01f)
            assertEquals("${win.w}: and the widest", stops.last(), SidePane.caught(win, 9000f), 0f)
        }
    }
}
