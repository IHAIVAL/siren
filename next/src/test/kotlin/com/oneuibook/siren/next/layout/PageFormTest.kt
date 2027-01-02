package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.ui.Dock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** An album's and a playlist's page in two columns (user card 12-24 23:45 KST): which pages, and where the parts of their heads are. */
class PageFormTest {
    private val top = 24f
    private val nav = 14.857f

    @Test fun whichPages() {
        fun form(pageW: Float, w: Float, h: Float) = PageForm.of(pageW, h, w, h, true)
        assertEquals("phone on its side", PageForm.LOW, form(811f, 891f, 411f))
        assertEquals("폴드 울트라, cover screen on its side", PageForm.LOW, form(825f, 905f, 369f))
        assertEquals("와이드 폴드, cover screen on its side", PageForm.LOW, form(671f, 751f, 475f))
        assertEquals("폴드 울트라 unfolded, on its side", PageForm.TALL, form(823f, 823f, 707f))
        assertEquals("beside the player there", PageForm.NARROW, form(410f, 823f, 707f))
        assertEquals("unfolded, upright", PageForm.WIDE, form(707f, 707f, 823f))
        assertEquals("tablet on its side", PageForm.TALL, form(1400f, 1400f, 876f))
        assertEquals("beside the player", PageForm.TALL, form(933f, 1400f, 876f))
        assertEquals("beside a larger player", PageForm.NARROW, form(466f, 1400f, 876f))
        assertEquals("tablet upright", PageForm.WIDE, form(876f, 876f, 1400f))
        assertEquals("phone upright", PageForm.NARROW, form(411f, 411f, 891f))
        // (a PC's window: as it was)
        assertEquals(PageForm.WIDE, PageForm.of(823f, 707f, 823f, 707f, false))
        assertEquals(PageForm.WIDE, PageForm.of(811f, 411f, 891f, 411f, false))
    }

    /** What the bottom bar covers of a page's foot in the window [w] × [h]. */
    private fun bar(w: Float, h: Float) = Dock.chrome(Dock.geometry(w, h, nav, Classic.tabletDock(w, h), 1, 1f, 0f, w), h)

    @Test fun theHeadStandsBetweenTheBars() {
        // (pages at the smallest and at large; names in one line and in two with an artist and a year; notes or none)
        for ((w, h) in listOf(823f to 707f, 933f to 704f, 1400f to 876f, 900f to 520f, 640f to 600f)) for (names in listOf(29f, 57f, 107f)) for (note in listOf(0f, 60f)) {
            val b = bar(w, h)
            val s = SidePage.tall(w, h, top, b, names, note)
            val what = "$w x $h, names $names, notes $note: $s"
            assertEquals(what, top + 72f, s.cover.t, 0.01f); assertEquals(what, 30f, s.cover.l, 0.01f)
            assertTrue("$what: the cover's size", s.cover.w in 160f..380f && s.cover.r <= SidePage.column(w))
            assertTrue("$what: over the bar", s.foot <= h - b || s.cover.w == 160f)
            assertTrue("$what: one under the other", s.namesY >= s.cover.b && s.buttons.t >= s.namesY + names && (s.notes?.let { it.t >= s.namesY + names && it.b <= s.buttons.t } != false))
            assertTrue("$what: the buttons in the column", s.buttons.l == s.cover.l && s.buttons.r <= SidePage.column(w))
            // the cover gives way first; the notes are there only where nothing has to
            if (s.notes != null) assertEquals(what, SidePage.wish(w), s.cover.w, 0.01f)
        }
        // the picture the user saw: the cover as wide as its column less 44, the buttons under it as wide
        val inner = SidePage.tall(823f, 707f, top, bar(823f, 707f), 80f, 0f)
        assertEquals(823f * 0.4f - 44f, inner.cover.w, 0.01f); assertEquals(inner.cover.w, inner.buttons.w, 0.01f)
        assertEquals(18f, inner.namesY - inner.cover.b, 0.01f); assertEquals(14f, inner.buttons.t - inner.namesY - 80f, 0.01f)
        val tab = SidePage.tall(1400f, 876f, top, bar(1400f, 876f), 80f, 60f)
        assertEquals(380f, tab.cover.w, 0.01f); assertNotNull(tab.notes)
        assertNull("no room for the notes", SidePage.tall(823f, 707f, top, bar(823f, 707f), 80f, 60f).notes)
        assertTrue("a low page: a smaller cover", SidePage.tall(900f, 520f, top, bar(900f, 520f), 80f, 0f).cover.w < SidePage.wish(900f))
    }

    @Test fun theLowHead() {
        for ((w, h) in listOf(811f to 411f, 825f to 369f, 671f to 475f)) for (more in listOf(false, true)) {
            val s = SidePage.low(w, h, top, 0f, 52f, SidePage.lowRow(more))
            assertEquals(69f, s.cover.l, 0f); assertEquals(top + 15f, s.cover.t, 0f)
            assertTrue("$w x $h: $s", s.cover.b <= h - 16f && s.cover.w <= w * 0.36f + 0.01f)
            assertEquals("the row ends 16 from the page's edge", w - 16f, s.buttons.r, 0.01f)
            assertEquals("the names in the row's middle", s.buttons.cy, s.namesY + 26f, 0.01f)
            assertTrue("room for the names: ${s.buttons.l - s.namesX}", s.buttons.l - SidePage.LOW_NAMES_END - s.namesX > 60f)
            // the songs start under the names, their first a little under the row
            assertEquals(s.namesX, SidePage.listX(PageForm.LOW, w, h, top, 0f, 16f, false) + 16f, 0.01f)
            assertTrue(SidePage.listTop(PageForm.LOW, top) + SidePage.LINE_ROOM >= s.buttons.b)
        }
        assertEquals(292f, SidePage.low(811f, 411f, top, 0f, 52f, 238f).cover.w, 0.1f)
        assertEquals(297f, SidePage.low(825f, 369f, top, 0f, 52f, 238f).cover.w, 0.1f)
        // where the names would have little room (a small phone, the 와이드 폴드's cover screen) play gives way, not they
        for ((w, h) in listOf(811f to 411f, 825f to 369f, 778f to 411f)) assertEquals("$w x $h", 110f, SidePage.lowPlay(w, h, top, 0f, true), 0f)
        for ((w, h) in listOf(671f to 475f, 700f to 360f, 670f to 360f, 640f to 330f, 600f to 360f)) {
            val play = SidePage.lowPlay(w, h, top, 0f, true)
            val s = SidePage.low(w, h, top, 0f, 52f, SidePage.lowRow(true, play))
            assertTrue("$w x $h: play $play", play == 52f || play in 84f..110f)
            assertTrue("$w x $h: the names' room ${s.buttons.l - SidePage.LOW_NAMES_END - s.namesX} of $s", s.buttons.l - SidePage.LOW_NAMES_END - s.namesX > 85f)
        }
        assertTrue(SidePage.lowPlay(671f, 475f, top, 0f, true).let { p -> SidePage.low(671f, 475f, top, 0f, 52f, SidePage.lowRow(true, p)).let { it.buttons.l - SidePage.LOW_NAMES_END - it.namesX } } > 130f)
        // (a bar left at the foot of a window too low for the standing one: the cover ends over it)
        val b = bar(780f, 320f)
        assertTrue(SidePage.low(780f, 320f, top, b, 52f, 238f).cover.b <= 320f - b)
    }

    @Test fun theSongsColumn() {
        // (an album's numbers 28 in, as the wide page's; an older page's rows at the column's edge)
        assertEquals(823f * 0.4f + 4f + 12f, SidePage.listX(PageForm.TALL, 823f, 707f, top, 0f, 16f, false), 0.01f)
        assertEquals(823f * 0.4f + 4f, SidePage.listX(PageForm.TALL, 823f, 707f, top, 0f, 20f, false), 0.01f)
        assertEquals(1400f * 0.4f + 4f, SidePage.listX(PageForm.TALL, 1400f, 876f, top, 0f, 16f, true), 0.01f)
        assertEquals(top + 64f, SidePage.listTop(PageForm.TALL, top), 0f)
        assertEquals(top + 64f, SidePage.listTop(PageForm.LOW, top), 0f)
    }

    /** Beside the player the head goes over the songs: the first of them is still seen over the bottom bar. */
    @Test fun theFirstSongStaysInSight() {
        val h = 707f; val b = bar(823f, 707f)
        val rest = SidePage.listTop(PageForm.TALL, top) + SidePage.LINE_ROOM
        for (names in listOf(29f, 57f, 107f)) for (note in listOf(0f, 60f)) {
            val head = SidePage.over(410f, 200f, names, 316f, note, 0.7f).foot
            val hid = SidePage.hid(head, rest, h, b)
            assertTrue("head $head, $hid of it hidden", head - hid + SidePage.SONG_H <= h - b + 0.01f && hid >= 0f)
        }
        // (a head with room to spare isn't scrolled at all)
        assertEquals(0f, SidePage.hid(300f, rest, h, b), 0f)
    }

    @Test fun theWayBetweenTwoHeads() {
        val a = SidePage.tall(823f, 707f, top, 90f, 80f, 0f); val z = SidePage.over(410f, 180f, 80f, 316f, 0f, 0.7f)
        val s = lerp(a, z, 0f); val e = lerp(a, z, 1f)
        assertEquals(a.cover, s.cover); assertEquals(a.buttons, s.buttons); assertEquals(z.cover, e.cover); assertEquals(z.buttons, e.buttons); assertEquals(z.foot, e.foot, 0f)
        assertEquals(Box.square(0f, 0f, 410f), z.cover)
    }

    /** In a low window the cover over the songs leaves the names and the buttons in sight (860 × 500, a pop-up: only the cover was seen). */
    @Test fun aLowWindowsCoverLeavesTheButtonsInSight() {
        // (the page, its window's height, what the bar covers of it and how far down it starts: a pop-up with the column, two beside a panel, half of a split window)
        for ((w, h, b, lead) in listOf(listOf(596f, 500f, 109f, 4f), listOf(510f, 500f, 109f, 4f), listOf(390f, 480f, 109f, 4f), listOf(400f, 480f, 90f, 0f))) for (names in listOf(57f, 77f, 106f)) {
            val s = SidePage.over(w, 200f, names, 316f, 0f, 0.7f, lead, h - b - lead); val what = "$w x $h, names $names: $s"
            assertTrue(what, s.buttons.b <= h - b - 8f); assertTrue(what, s.cover.w >= 120f && s.cover.t >= lead + 15f && s.namesY >= s.cover.b + 6f)
            assertEquals(what, w / 2f, s.cover.cx, 0.01f); assertEquals(what, SidePage.ROUND, s.round, 0f); assertEquals(what, 0f, s.melt, 0f)
        }
    }

    /** And it is from edge to edge as it was on a phone and on both folds, folded, unfolded and beside the player, with a name in two lines and larger letters too. */
    @Test fun noOtherCoverIsSmaller() {
        for ((w, h, b) in listOf(Triple(360f, 720f, 140f), Triple(373f, 905f, 150f), Triple(412f, 915f, 150f), Triple(475f, 751f, 140f), Triple(466f, 704f, 90f), Triple(437f, 750f, 90f), Triple(428f, 704f, 113f), Triple(398f, 750f, 113f), Triple(490f, 779f, 113f)))
            for (names in listOf(77f, 106f, 125f)) assertEquals("$w x $h, names $names", Box.square(0f, 0f, w), SidePage.over(w, 200f, names, 316f, 0f, 0.7f, 0f, h - b).cover)
    }

    /** As the window is drawn lower it gets smaller bit by bit, and nothing under it goes down again. */
    @Test fun theLowCoverComesBitByBit() {
        val l = (800 downTo 300).map { SidePage.over(500f, 200f, 77f, 316f, 0f, 0.7f, 4f, it.toFloat()) }
        for ((a, z) in l.zipWithNext()) { assertTrue("${a.cover} ${z.cover}", a.cover.w - z.cover.w in -0.01f..12f); assertTrue("${a.buttons} ${z.buttons}", a.buttons.t - z.buttons.t in -0.01f..12f) }
        assertEquals(500f, l.first().cover.w, 0f); assertEquals(SidePage.ROUND, l.last().round, 0f)
    }
}
