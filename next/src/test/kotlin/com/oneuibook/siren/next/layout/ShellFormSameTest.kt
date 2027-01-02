package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.PlayBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/DESIGN.md §9 "창이 바뀔 때": the one table of what stands round the pages ([ShellForm]) says what the rules it has taken the place of said, kept here as they were on 2027-01-02. */
class ShellFormSameTest {
    private fun tabletDock(w: Float, h: Float) = w >= 600f && h >= 480f && w >= 840f
    private fun folds(w: Float, h: Float) = w < 700f && !tabletDock(w, h)
    private fun column(win: WindowSpec) = win.sideForms && WindowKind.of(win) == WindowKind.TABLET_WIDE
    private fun named(win: WindowSpec) = WindowKind.of(win) == WindowKind.TABLET_WIDE && !LibraryColumn.leaves(win)
    private fun stands(win: WindowSpec): Boolean {
        if (!win.sideForms) return false
        val kind = WindowKind.of(win)
        if (kind != WindowKind.PHONE_SIDE && kind != WindowKind.SHORT_SIDE) return false
        return win.h - win.insets.top - 10f - maxOf(win.insets.bottom, 10f) >= 7f + 5 * 40f + 88f
    }

    private val seen = mutableSetOf<ShellForm>()
    private fun same(win: WindowSpec) {
        val f = ShellForm.of(win); val at = "${win.w} x ${win.h}, ${WindowKind.of(win)}, rail ${win.rail}, ${win.insets}: $f"; seen += f
        assertEquals(at, tabletDock(win.w, win.h), f.foot == ShellForm.Bar.TABLET_ROW); assertEquals(at, folds(win.w, win.h), f.foot == ShellForm.Bar.PILL)
        assertEquals(at, stands(win), f.bar == ShellForm.Bar.STAND); assertEquals(at, column(win), f.bar == ShellForm.Bar.PLAY_BAR); assertEquals(at, column(win), f.panel)
        assertEquals(at, named(win), f.menu == ShellForm.Menu.NAMED); assertEquals(at, WindowKind.of(win).split, f.player == ShellForm.Player.BESIDE)
        if (!stands(win) && !column(win)) assertEquals(at, f.foot, f.bar)
        // (and what reads it)
        assertEquals(at, tabletDock(win.w, win.h), Classic.tabletDock(win.w, win.h)); assertEquals(at, folds(win.w, win.h), Dock.folds(win.w, win.h)); assertEquals(at, stands(win), Dock.stands(win))
        assertEquals(at, column(win), Cards.on(win)); assertEquals(at, column(win), PlayBar.on(win)); assertEquals(at, f.menu, ShellForm.menu(win))
    }

    /** Every window of every display, as it is by its size and as it is held in the margins of its borders; the phone app's and the PC's. */
    @Test fun theTableSaysWhatTheRulesSaid() {
        val sizes = ((320..1500 step 20) + listOf(479, 481, 599, 601, 699, 701, 839, 841, 1199, 1201)).map { it.toFloat() }
        val displays = listOf(Triple(1400f, 876f, PcView.AUTO), Triple(1400f, 876f, PcView.OFF), Triple(1400f, 876f, PcView.ALWAYS), Triple(1100f, 900f, PcView.OFF), Triple(1100f, 900f, PcView.AUTO), Triple(891f, 411f, PcView.AUTO))
        for ((long, short, view) in displays) for (i in listOf(Insets(0f, 0f), Insets(30f, 24f))) for (w in sizes) for (h in sizes) {
            val win = WindowSpec(w, h, i, long, short, sideForms = true, pcView = view)
            same(win); same(win.copy(sideForms = false))
            val m = WindowKind.MARGIN - 1f
            for (was in listOf(w - m to h, w + m to h, w to h - m, w to h + m)) same(WindowKind.settled(win, WindowKind.Held(WindowKind.settled(win.copy(w = was.first, h = was.second), null))))
        }
        // (none of its rows is left out)
        for (b in ShellForm.Bar.entries) assertTrue("$b", seen.any { it.bar == b }); for (n in ShellForm.Menu.entries) assertTrue("$n", seen.any { it.menu == n }); for (p in ShellForm.Player.entries) assertTrue("$p", seen.any { it.player == p })
    }
}
