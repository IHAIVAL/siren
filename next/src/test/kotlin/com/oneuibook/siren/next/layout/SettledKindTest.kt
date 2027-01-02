package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/DESIGN.md §9 "창이 바뀔 때": what a window is, decided in one place ([WindowKind.settled]), with a margin at every border it is drawn along. */
class SettledKindTest {
    private fun tablet(w: Float, h: Float) = WindowSpec(w, h, displayLong = 1400f, displayShort = 876f, sideForms = true)
    private fun fold(w: Float, h: Float, on: Boolean = false) = WindowSpec(w, h, displayLong = 1100f, displayShort = 900f, sideForms = true, foldColumn = on)
    private fun held(win: WindowSpec) = WindowKind.Held(WindowKind.fresh(win), win)
    /** What it is by turns as it is drawn through [sizes]. */
    private fun drawn(sizes: List<WindowSpec>): List<WindowKind> { var h: WindowKind.Held? = null; return sizes.map { v -> WindowKind.settled(v, h).also { h = WindowKind.Held(it, v) } } }
    private fun steps(from: Int, to: Int) = (if (from < to) from..to else from downTo to).map { it.toFloat() }

    @Test fun aWindowSeenForTheFirstTimeIsWhatItsSizeSays() {
        for (w in 320..1500 step 20) for (h in 320..1500 step 20) for (v in listOf(tablet(w.toFloat(), h.toFloat()), fold(w.toFloat(), h.toFloat()), fold(w.toFloat(), h.toFloat(), true))) {
            assertEquals(WindowKind.fresh(v), WindowKind.settled(v, null)); assertEquals("nothing decided: by its size", WindowKind.fresh(v), WindowKind.of(v))
            for (k in WindowKind.entries) assertEquals(k, WindowKind.of(v.copy(decided = k)))
        }
    }

    /** Drawn over a border and back it changes once each way, a margin past the border, and never in between. */
    @Test fun eachBorderHasAMargin() {
        val m = WindowKind.MARGIN
        fun along(name: String, border: Float, at: (Float) -> WindowSpec) {
            val there = steps((border - 60f).toInt(), (border + 60f).toInt()); val up = drawn(there.map(at)); val down = drawn(there.reversed().map(at))
            assertEquals("$name, up: $up", 1, up.zipWithNext().count { (a, b) -> a != b }); assertEquals("$name, down: $down", 1, down.zipWithNext().count { (a, b) -> a != b })
            val low = up.first(); val high = up.last(); assertTrue(name, low != high); assertEquals(high, down.first()); assertEquals(low, down.last())
            assertEquals("$name: up it gives way", border + m, there[up.indexOf(high)], 1f); assertEquals("$name: down", border - m, there.reversed()[down.indexOf(low)], 1f)
        }
        along("the tablet's column", 1200f) { tablet(it, 876f) }
        along("a foldable's column", 840f) { fold(it, 704f, true) }
        along("a phone's width", 600f) { tablet(it, 760f) }
        along("a foldable's split", 600f) { fold(it, 700f) }
        along("a low window", 480f) { tablet(900f, it) }
        along("the tablet's, low", 480f) { tablet(1400f, it) }
    }

    /** (the probe's: 1150 → 1250 → 1150 dp) */
    @Test fun drawnToAndFroItTurnsTwice() {
        val sizes = steps(1150, 1250) + steps(1250, 1150); val k = drawn(sizes.map { tablet(it, 876f) })
        val turns = k.indices.filter { it > 0 && k[it] != k[it - 1] }
        assertEquals("$turns", 2, turns.size); assertTrue("not at one place: ${turns.map { sizes[it] }}", sizes[turns[0]] - sizes[turns[1]] > WindowKind.MARGIN)
        // (to and fro over the border itself it stays)
        assertEquals(1, drawn((0..40).map { tablet(if (it % 2 == 0) 1199f else 1201f, 876f) }).toSet().size)
    }

    /** A fold, a turn and the user's switch are never held back. */
    @Test fun whatIsShownAsAChangeIsTakenAtOnce() {
        // (the display)
        val was = held(tablet(1210f, 876f)); val now = tablet(1190f, 876f)
        assertEquals(WindowKind.TABLET_WIDE, was.kind); assertEquals("held", WindowKind.TABLET_WIDE, WindowKind.settled(now, was))
        assertEquals("another display", WindowKind.fresh(now), WindowKind.settled(now.copy(displayLong = 1380f), was))
        // (the turn)
        val side = held(fold(610f, 600f)); val up = fold(590f, 600f)
        assertTrue(WindowKind.fresh(up) != side.kind); assertEquals(WindowKind.fresh(up), WindowKind.settled(up, side))
        // (the switch, in a window as wide as the border)
        val off = held(fold(850f, 704f)); assertEquals(WindowKind.FOLD_SPLIT, off.kind); assertEquals(WindowKind.TABLET_WIDE, WindowKind.settled(fold(850f, 704f, true), off))
        val on = held(fold(850f, 704f, true)); assertEquals(WindowKind.FOLD_SPLIT, WindowKind.settled(fold(850f, 704f), on))
    }

    /** The windows of the user's devices are far enough from every border that none of them is ever held as another, whatever it was before. */
    @Test fun theDevicesAreWhatTheyWere() {
        for ((a, b) in listOf(369f to 905f, 707f to 823f, 750f to 872f, 475f to 751f, 704f to 933f, 411f to 891f)) for (on in listOf(false, true)) for ((w, h) in listOf(a to b, b to a)) {
            val v = WindowSpec(w, h, displayLong = b, displayShort = a, sideForms = true, foldColumn = on)
            assertEquals("$w x $h", WindowKind.fresh(v), WindowKind.settled(v, WindowKind.Held(WindowKind.fresh(v.copy(w = h, h = w)), h, w, b, a, on)))
        }
    }

    /** What is asked of a held window goes by what it is held as, not by its width again. */
    @Test fun allOfItGoesByTheOneDecision() {
        val wide = tablet(1180f, 876f).copy(decided = WindowKind.TABLET_WIDE)
        assertTrue(LibraryColumn.on(WindowKind.of(wide))); assertTrue(Cards.on(wide)); assertTrue(com.oneuibook.siren.next.ui.PlayBar.on(wide)); assertEquals(WindowKind.TABLET_WIDE, WindowKind.whole(wide)); assertFalse(LibraryColumn.leaves(wide))
        val split = tablet(1215f, 876f).copy(decided = WindowKind.TABLET_SPLIT)
        assertFalse(LibraryColumn.on(WindowKind.of(split))); assertFalse(Cards.on(split)); assertFalse(com.oneuibook.siren.next.ui.PlayBar.on(split)); assertTrue(SplitShare.lines(WindowKind.TABLET_SPLIT, split).isEmpty())
        // (a foldable's, at 840: with the column it is the one that leaves; held as the split it has the split's own)
        val leaves = fold(825f, 704f, true).copy(decided = WindowKind.TABLET_WIDE); assertTrue(LibraryColumn.leaves(leaves)); assertEquals(WindowKind.FOLD_SPLIT, WindowKind.whole(leaves))
        val stays = fold(855f, 704f, true).copy(decided = WindowKind.FOLD_SPLIT); assertFalse(LibraryColumn.leaves(stays)); assertFalse(Cards.on(stays)); assertEquals(WindowKind.FOLD_SPLIT, WindowKind.whole(stays))
    }
}
