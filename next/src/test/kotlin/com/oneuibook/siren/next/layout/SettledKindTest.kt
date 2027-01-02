package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/DESIGN.md §9 "창이 바뀔 때": what a window is, decided in one place ([WindowKind.settled]), with a margin at every border it is drawn along. */
class SettledKindTest {
    private fun tablet(w: Float, h: Float) = WindowSpec(w, h, displayLong = 1400f, displayShort = 876f, sideForms = true, columnInMedium = LibraryColumn.wanted(1400f, 876f, false))
    private fun fold(w: Float, h: Float, on: Boolean = false) = WindowSpec(w, h, displayLong = 1100f, displayShort = 900f, sideForms = true, columnInMedium = LibraryColumn.wanted(1100f, 900f, on))
    private fun held(win: WindowSpec) = WindowKind.Held(win)
    /** What a window is: its kind, and how its column stands. */
    private fun what(win: WindowSpec) = "${WindowKind.of(win)}" + if (LibraryColumn.leaves(win)) ", a rail" else ""
    private fun now(win: WindowSpec, was: WindowKind.Held?) = what(WindowKind.settled(win, was))
    /** What it is by turns as it is drawn through [sizes]. */
    private fun drawn(sizes: List<WindowSpec>): List<String> { var h: WindowKind.Held? = null; return sizes.map { v -> WindowKind.settled(v, h).also { h = WindowKind.Held(it) }.let(::what) } }
    private fun steps(from: Int, to: Int) = (if (from < to) from..to else from downTo to).map { it.toFloat() }

    @Test fun aWindowSeenForTheFirstTimeIsWhatItsSizeSays() {
        for (w in 320..1500 step 20) for (h in 320..1500 step 20) for (v in listOf(tablet(w.toFloat(), h.toFloat()), fold(w.toFloat(), h.toFloat()), fold(w.toFloat(), h.toFloat(), true))) {
            assertEquals(WindowKind.fresh(v), WindowKind.settled(v, null).decided); assertEquals(what(v), now(v, null)); assertEquals("nothing decided: by its size", WindowKind.fresh(v), WindowKind.of(v))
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
        along("its rail", 840f) { tablet(it, 704f) }
        along("a foldable's column", 840f) { fold(it, 704f, true) }
        along("a phone's width", 600f) { tablet(it, 760f) }
        along("a foldable's split", 600f) { fold(it, 700f) }
        along("a low window", 480f) { tablet(900f, it) }
        along("the tablet's, low", 480f) { tablet(1400f, it) }
    }

    /** The play bar's two forms (user 2027-01-02 "그거 규칙을 정해봐"): by the window's width alone, 1000dp, on any device, with the same margin; where there is no such bar it is neither. */
    @Test fun thePlayBarsFormGoesByTheWidthAlone() {
        for (at in listOf<(Float) -> WindowSpec>({ tablet(it, 876f) }, { tablet(it, 600f) }, { fold(it, 704f, true) })) {
            fun wide(win: WindowSpec) = com.oneuibook.siren.next.ui.PlayBar.form(win).wide
            assertFalse(wide(WindowKind.settled(at(999f), null))); assertTrue(wide(WindowKind.settled(at(1000f), null))); assertFalse(wide(at(999f))); assertTrue(wide(at(1000f)))
            val there = steps(940, 1060); fun along(l: List<Float>): List<Boolean> { var h: WindowKind.Held? = null; return l.map { w -> WindowKind.settled(at(w), h).also { h = WindowKind.Held(it) }.let(::wide) } }
            val up = along(there); val down = along(there.reversed())
            assertEquals(1, up.zipWithNext().count { (a, b) -> a != b }); assertEquals(1, down.zipWithNext().count { (a, b) -> a != b })
            assertEquals("up", 1000f + WindowKind.MARGIN, there[up.indexOf(true)], 1f); assertEquals("down", 1000f - WindowKind.MARGIN, there.reversed()[down.indexOf(false)], 1f)
            // (asked again by what is laid out, it is what was decided)
            val held = WindowKind.settled(at(985f), held(WindowKind.settled(at(1010f), null))); assertTrue(wide(held)); assertEquals(true, held.lineWide); assertEquals(com.oneuibook.siren.next.ui.PlayBar.spot(at(1000f)).lift, com.oneuibook.siren.next.ui.PlayBar.spot(held).lift, 0f)
        }
        assertEquals("no such bar", false, WindowKind.settled(fold(1050f, 704f), null).lineWide)
    }

    /** (the probe's: 1150 → 1250 → 1150 dp) */
    @Test fun drawnToAndFroItTurnsTwice() {
        val sizes = steps(1150, 1250) + steps(1250, 1150); val k = drawn(sizes.map { tablet(it, 876f) })
        val turns = k.indices.filter { it > 0 && k[it] != k[it - 1] }
        assertEquals("$turns", 2, turns.size); assertTrue("not at one place: ${turns.map { sizes[it] }}", sizes[turns[0]] - sizes[turns[1]] > WindowKind.MARGIN)
        // (to and fro over the border itself it stays)
        assertEquals(1, drawn((0..40).map { tablet(if (it % 2 == 0) 1199f else 1201f, 876f) }).toSet().size)
    }

    /** A window made narrower than it is high on a display that lies has not been turned; one that fits only the other way has. */
    @Test fun aWindowThatOnlyGetsNarrowerIsNotTurned() {
        for (w in 320..1400 step 20) assertTrue("$w wide on a tablet that lies", WindowKind.lies(tablet(w.toFloat(), 876f), true))
        for (h in 900..1400 step 20) assertFalse("$h high on it held upright", WindowKind.lies(tablet(876f, h.toFloat()), false))
        // (the window's size comes a frame before the word of the turn)
        assertFalse(WindowKind.lies(tablet(876f, 1400f), true)); assertTrue(WindowKind.lies(tablet(1400f, 876f), false))
        // (a pop-up that fits either way tells nothing)
        for (told in listOf(true, false)) assertEquals(told, WindowKind.lies(tablet(600f, 700f), told))
    }

    /** A fold, a turn and the user's switch are never held back. */
    @Test fun whatIsShownAsAChangeIsTakenAtOnce() {
        // (the display)
        val was = held(tablet(1210f, 876f)); val now = tablet(1190f, 876f)
        assertEquals(WindowKind.TABLET_WIDE, was.kind); assertFalse(was.rail); assertEquals("held", "TABLET_WIDE", now(now, was))
        assertEquals("another display", "TABLET_WIDE, a rail", now(now.copy(displayLong = 1380f), was))
        // (the turn)
        val side = held(fold(610f, 600f)); val up = fold(590f, 600f)
        assertTrue(WindowKind.fresh(up) != side.kind); assertEquals(what(up), now(up, side))
        // (the switch, in a window as wide as the border)
        val off = held(fold(850f, 704f)); assertEquals(WindowKind.FOLD_SPLIT, off.kind); assertEquals("TABLET_WIDE, a rail", now(fold(850f, 704f, true), off))
        val on = held(fold(850f, 704f, true)); assertEquals("FOLD_SPLIT", now(fold(850f, 704f), on))
    }

    /** The windows of the user's devices are far enough from every border that none of them is ever held as another, whatever it was before. */
    @Test fun theDevicesAreWhatTheyWere() {
        for ((a, b) in listOf(369f to 905f, 707f to 823f, 750f to 872f, 475f to 751f, 704f to 933f, 411f to 891f)) for (on in listOf(false, true)) for ((w, h) in listOf(a to b, b to a)) {
            val v = WindowSpec(w, h, displayLong = b, displayShort = a, sideForms = true, columnInMedium = on)
            assertEquals("$w x $h", what(v), now(v, WindowKind.Held(v.copy(w = h, h = w))))
        }
    }

    /**
     * The mode goes by the window's size, not by the device (2027-01-02 12:12 KST "일반모드와 태블릿 모드 자동전환"): on its side from 1200dp the tablet's, from
     * 840 the same with a rail where the column is wanted, all else as on any phone or foldable of that size. No window has the player beside
     * its pages by a handle of the tablet's own any more; a foldable with the switch off is as it was.
     */
    @Test fun byTheWindowAndNotTheDevice() {
        for (w in 320..1500 step 10) for (h in 320..1500 step 10) {
            val t = tablet(w.toFloat(), h.toFloat()); val on = fold(w.toFloat(), h.toFloat(), true); val off = fold(w.toFloat(), h.toFloat()); val at = "$w x $h"
            assertEquals(at, what(t), what(on)); assertTrue(at, WindowKind.of(t) != WindowKind.TABLET_SPLIT && WindowKind.of(off) != WindowKind.TABLET_SPLIT)
            val side = Classic.splitWindow(t.w, t.h)
            assertEquals(at, if (side && w >= 1200) "TABLET_WIDE" else if (side && w > h && w >= 840) "TABLET_WIDE, a rail" else if (side) "FOLD_SPLIT" else "${WindowKind.fresh(t)}", what(t))
            if (w < 1200) { assertEquals(at, if (side) "FOLD_SPLIT" else what(t), what(off)); assertFalse(at, LibraryColumn.leaves(off)) }
        }
        // (the player over the whole window: a tablet's own, with its two panels where it has two columns, a foldable's where it has the column too)
        assertEquals(WindowKind.TABLET_WIDE, WindowKind.whole(tablet(1400f, 876f))); assertEquals(WindowKind.TABLET_WIDE, WindowKind.whole(tablet(1100f, 876f))); assertEquals(WindowKind.TABLET_WIDE, WindowKind.whole(tablet(876f, 690f)))
        assertEquals("one column", WindowKind.FOLD_SPLIT, WindowKind.whole(tablet(933f, 876f))); assertEquals(WindowKind.FOLD_SPLIT, WindowKind.whole(fold(1000f, 800f, true)))
        // (a display is as large as its window, whatever has been told of it: a fold's two come a frame apart)
        assertEquals(933f to 704f, WindowKind.display(933f, 704f, 751f to 475f)); assertEquals(905f to 707f, WindowKind.display(823f, 707f, 905f to 369f))
        assertEquals(1400f to 876f, WindowKind.display(1100f, 876f, 1400f to 876f)); assertEquals(933f to 704f, WindowKind.display(704.4f, 933.3f, 933f to 704f))
        // (whose display asks the user for it, and whose has it anyway)
        assertTrue(LibraryColumn.wanted(1400f, 876f, false)); assertFalse(LibraryColumn.wanted(873f, 750f, false)); assertTrue(LibraryColumn.wanted(873f, 750f, true))
    }

    /** What is asked of a held window goes by what it is held as, not by its width again. */
    @Test fun allOfItGoesByTheOneDecision() {
        val wide = tablet(1180f, 876f).copy(decided = WindowKind.TABLET_WIDE, rail = false)
        assertTrue(LibraryColumn.on(WindowKind.of(wide))); assertTrue(Cards.on(wide)); assertTrue(com.oneuibook.siren.next.ui.PlayBar.on(wide)); assertEquals(WindowKind.TABLET_WIDE, WindowKind.whole(wide)); assertFalse(LibraryColumn.leaves(wide))
        val rail = tablet(1215f, 876f).copy(decided = WindowKind.TABLET_WIDE, rail = true); assertTrue(LibraryColumn.leaves(rail)); assertEquals("the player over it has its two panels", WindowKind.TABLET_WIDE, WindowKind.whole(rail))
        val split = tablet(1215f, 876f).copy(decided = WindowKind.TABLET_SPLIT, rail = false)
        assertFalse(LibraryColumn.on(WindowKind.of(split))); assertFalse(Cards.on(split)); assertFalse(com.oneuibook.siren.next.ui.PlayBar.on(split)); assertTrue(SplitShare.lines(WindowKind.TABLET_SPLIT, split).isEmpty())
        // (a foldable's, at 840: with the column it is the one that leaves; held as the split it has the split's own)
        val leaves = fold(825f, 704f, true).copy(decided = WindowKind.TABLET_WIDE); assertTrue(LibraryColumn.leaves(leaves)); assertEquals(WindowKind.FOLD_SPLIT, WindowKind.whole(leaves))
        val stays = fold(855f, 704f, true).copy(decided = WindowKind.FOLD_SPLIT); assertFalse(LibraryColumn.leaves(stays)); assertFalse(Cards.on(stays)); assertEquals(WindowKind.FOLD_SPLIT, WindowKind.whole(stays))
    }
}
