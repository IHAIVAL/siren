package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bar standing at the right of a low window on its side (user card 12-24 23:45 KST; at the right since 12-25 17:27 KST): which windows have it, and where its parts are. */
class StandBarTest {
    private val nav = 14.857f
    private fun win(w: Float, h: Float, left: Float = 0f, right: Float = 0f, long: Float = maxOf(w, h), short: Float = minOf(w, h), phone: Boolean = true) =
        WindowSpec(w, h, Insets(top = 24f, bottom = nav, gesture = 32f, left = left, right = right), long, short, 2.625f, sideForms = phone)
    private val low = listOf(win(891f, 411f), win(905f, 369f, long = 905f, short = 369f), win(751f, 475f, long = 751f, short = 475f))
    private fun geo(s: WindowSpec, slots: Int, mini: Float = 1f) = Dock.geometry(s.w, s.h, s.insets.bottom, false, slots, mini, 0f, stand = s.insets)

    @Test fun onlyInLowWindowsOnTheirSide() {
        for (s in low) assertTrue("${s.w}x${s.h}", Dock.stands(s))
        for (s in listOf(win(411f, 891f), win(369f, 905f), win(475f, 751f), win(707f, 823f), win(823f, 707f), win(704f, 933f), win(933f, 704f), win(876f, 1400f), win(1400f, 876f)))
            assertFalse("${s.w}x${s.h}", Dock.stands(s))
        // a PC's window has a frame of its own
        for (s in low) assertFalse("PC ${s.w}x${s.h}", Dock.stands(s.copy(sideForms = false)))
        // too low for the smallest tabs over the cover: the bar at the foot, as before
        assertFalse(Dock.stands(win(780f, 320f)))
        assertTrue(Dock.stands(win(780f, 360f)))
    }

    @Test fun itsPartsNeverMeet() {
        for (s in low + win(780f, 360f)) for (slots in 2..NavTabs.MAX + 1) {
            val what = "${s.w}x${s.h}, $slots"
            val g = geo(s, slots)
            val stand = g.stand!!
            assertEquals(what, LBox(s.w - 72f, 34f, s.w - 8f, s.h - nav), g.pill)
            assertTrue("$what: a tab ${stand.cell}", stand.cell in Dock.STAND_CELL_MIN..Dock.STAND_CELL)
            assertEquals("$what: named from 50 on", stand.cell >= 50f, stand.named)
            val art = Dock.standArt(g.mini!!)
            assertEquals("$what: the cover", 44f, art.w, 0.01f); assertEquals(44f, art.h, 0.01f); assertEquals(g.pill.cx, art.cx, 0.01f)
            assertTrue("$what: the last tab ends over the cover", g.cellY(slots - 0.5f) <= art.t - Dock.STAND_GAP + 0.01f)
            val y = Dock.standGlyphY(g.mini!!)
            assertEquals("$what: ⏯ under the cover", 10f, y - 11f - art.b, 0.01f)
            assertEquals("$what: over the bar's foot", 12f, g.pill.b - (y + 11f), 0.01f)
            assertTrue("$what: ⏯ is touched there, not on the cover", g.onGlyph(g.pill.cx, y) && !g.onGlyph(art.cx, art.cy) && !g.onGlyph(art.cx, art.b))
        }
        // (the phone's four are the picture's, and so are the cover screen's; five there are pictures without names)
        assertEquals(60f, geo(low[0], 4).stand!!.cell, 0.01f)
        assertTrue(geo(low[0], 5).stand!!.named)
        assertTrue(geo(low[1], 4).stand!!.named)
        assertEquals(43.4f, geo(low[1], 5).stand!!.cell, 0.1f)
        assertFalse(geo(low[1], 5).stand!!.named)
    }

    @Test fun aSongChangesNothingButItsOwnPlace() {
        for (s in low) {
            val with = geo(s, 4); val none = geo(s, 4, mini = 0f)
            assertNull(none.mini); assertNotNull(with.mini)
            assertEquals(with.pill, none.pill); assertEquals(with.stand, none.stand)
        }
    }

    @Test fun thePagesHaveTheWholeHeight() {
        for (s in low) assertEquals(0f, Dock.chrome(geo(s, 4), s.h), 0f)
        // (at the foot it covers them as before)
        assertTrue(Dock.chrome(Dock.geometry(891f, 411f, nav, false, 4, 1f, 0f), 411f) > 80f)
    }

    @Test fun clearOfTheCamerasHole() {
        // at the right, where the bar is: it stands beside the hole
        val s = win(891f, 411f, right = 34f)
        val g = geo(s, 4)
        assertEquals(891f - 42f, g.pill.r, 0f); assertEquals(64f, g.pill.w, 0f)
        assertEquals("the search field ends with the pages", 891f - 34f - Dock.STAND_ROOM, g.stand!!.field.r, 0f)
        assertEquals(g.pill.r, Dock.spot(s).bar.r, 0f)
        // turned the other way the hole is at the left: the bar has its place at the right edge
        val o = win(891f, 411f, left = 34f)
        assertEquals(geo(win(891f, 411f), 4), geo(o, 4))
    }

    @Test fun theSearchFieldAtThePagesFoot() {
        for (s in low) {
            val f = geo(s, 4).stand!!.field
            assertEquals(LBox(s.w - 540f, s.h - nav - Dock.RAISE - 48f, s.w - 80f, s.h - nav - Dock.RAISE), f)
            val at = Dock.fieldPlace(geo(s, 4).stand!!, s.h) { 200f }
            assertEquals("over a keyboard", s.h - f.b + 200f, at.foot(), 0.01f)
        }
        // (a window with less room: to its edge)
        assertEquals(10f, geo(win(540f, 360f), 4).stand!!.field.l, 0.01f)
        assertEquals("clear of the hole", 44f, geo(win(540f, 360f, left = 34f), 4).stand!!.field.l, 0.01f)
    }

    /** The player grows out of the cover on the bar and goes back into it. */
    @Test fun thePlayersStart() {
        for (s in low) {
            val g = geo(s, 4); val spot = Dock.spot(s)
            assertEquals(Dock.standArt(g.mini!!), spot.art)
            assertFalse("no name on it", spot.words)
            assertEquals(g.pill.l, spot.bar.l, 0f); assertEquals(g.pill.r, spot.bar.r, 0f); assertEquals(g.pill.b, spot.bar.b, 0f)
            assertEquals("as wide around the cover as at its sides", spot.art.l - spot.bar.l, spot.art.t - spot.bar.t, 0.01f)
        }
        assertTrue("the bar at the foot has one", Dock.spot(win(411f, 891f)).words)
    }

    /** On its way out of it the player fills the rect it is in, whose foot was black: it was drawn as wide as the rect only. */
    @Test fun thePlayerFillsItsRectOnTheWay() {
        for (s in low + win(411f, 891f) + win(823f, 707f) + win(1400f, 876f)) for (i in 1..19) {
            val l = Layout.compute(s, Progress(open = i / 20f))
            val what = "${s.w}x${s.h} at ${i / 20f}: ${l.pane}, ${l.scale}"
            assertTrue(what, l.frame!!.w * l.scale >= l.pane.w - 0.01f && l.frame!!.h * l.scale >= l.pane.h - 0.01f && l.scale <= 1.001f)
            // (a lying bar is wider than tall: there it is the rect's width, as it was)
            if (!Dock.stands(s)) assertEquals(what, l.pane.w / l.frame!!.w, l.scale, 1e-5f)
        }
    }

    /** The cover goes to its place in the player's left column with it: held at the bar on the right, it went behind the player's other column on the way. */
    @Test fun theCoverStaysInItsColumnOnTheWay() {
        for (s in low + win(891f, 411f, right = 34f)) {
            val open = Layout.compute(s, Progress(open = 1f)); val spot = Dock.spot(s)
            for (i in 1..99) {
                val l = Layout.compute(s, Progress(open = i / 100f))
                assertTrue("${s.w}x${s.h} at ${i / 100f}: ${l.cover} in ${open.cover}", l.cover.l >= open.cover.l - 0.5f && l.cover.r <= open.cover.r + 0.5f)
            }
            // (it sets out from the bar's)
            val l = Layout.compute(s, Progress(open = 0.001f))
            assertEquals(spot.art.l, l.pane.l + (l.cover.l - l.frame!!.l) * l.scale, 1.5f)
            assertEquals(spot.art.t, l.pane.t + (l.cover.t - l.frame!!.t) * l.scale, 1.5f)
        }
    }
}
