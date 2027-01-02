package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.PcView
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The library's column and the song rows' columns beside it (user card 2026-12-27 10:32 KST): in which windows, and how wide. */
class SongColsTest {
    private fun on(w: Float, h: Float, long: Float = maxOf(w, h), short: Float = minOf(w, h)) =
        LibraryColumn.on(WindowKind.of(WindowSpec(w, h, displayLong = long, displayShort = short, sideForms = true, pcView = PcView.before(long, short))))

    @Test fun theColumnIsATabletsOnItsSide() {
        assertTrue(on(1400f, 876f)); assertTrue(on(1200f, 800f))
        // (until 2027-01-02 not under 1200dp: the player stood beside the pages there)
        assertTrue(on(1199f, 800f)); assertTrue(on(1100f, 876f, 1400f, 876f)); assertTrue(on(840f, 700f, 1400f, 876f))
        // (narrower, upright, half of the screen beside another app, the folds, a phone)
        assertFalse(on(839f, 700f, 1400f, 876f)); assertFalse(on(876f, 1400f)); assertFalse(on(698f, 876f, 1400f, 876f))
        assertFalse(on(823f, 707f)); assertFalse(on(932f, 704f)); assertFalse(on(707f, 823f)); assertFalse(on(891f, 411f)); assertFalse(on(411f, 891f))
    }

    /** An unfolded foldable has it on its side while the player is down (user 12-28); upright, half of its screen, or shut it has none. */
    @Test fun aFoldableHasItUntilThePlayerComes() {
        fun leaves(w: Float, h: Float, long: Float = maxOf(w, h), short: Float = minOf(w, h), on: Boolean = true) =
            WindowSpec(w, h, displayLong = long, displayShort = short, sideForms = true, pcView = if (on) PcView.AUTO else PcView.before(long, short)).let { v -> LibraryColumn.leaves(v).also { assertEquals(it, WindowKind.of(v) == WindowKind.TABLET_WIDE && v.displayLong / v.displayShort < WindowKind.NEAR_SQUARE_MAX) } }
        assertTrue(leaves(872.7f, 749.9f)); assertTrue(leaves(933f, 704f)); assertTrue(leaves(982f, 843f))
        assertFalse(leaves(750f, 872f)); assertFalse(leaves(704f, 933f)); assertFalse(leaves(843f, 982f)); assertFalse(leaves(436f, 750f, 873f, 750f)); assertFalse(leaves(905f, 369f)); assertFalse(leaves(751f, 475f))
        assertFalse("a tablet's keeps its names beside what plays", leaves(1400f, 876f))
        // (never chosen since there is PC 보기, by who never had its switch on)
        assertEquals(PcView.OFF, PcView.before(873f, 750f)); assertFalse(leaves(872.7f, 749.9f, on = false)); assertFalse(leaves(933f, 704f, on = false))
        fun offered(w: Float, h: Float) = LibraryColumn.offered(WindowSpec(w, h))
        assertTrue(offered(872.7f, 749.9f)); assertTrue(offered(704f, 933f)); assertTrue("a tablet", offered(1244f, 779f)); assertFalse("a phone", offered(411f, 891f)); assertFalse("the screen outside", offered(905f, 369f)); assertFalse(offered(751f, 475f))
    }

    private fun win(w: Float, h: Float = w * 876f / 1400f, top: Float = 24f) = WindowSpec(w, h, com.oneuibook.siren.next.layout.Insets(top))

    /** With its names where the player alone leaves the pages the room, icons beside 2/3; the page has the rest. */
    @Test fun howWideItIs() {
        // (the user's Tab S10+, and the drawings' window; a lower, narrower one has no room for the names beside the player)
        for ((v, names) in listOf(win(1244.4f, 778.7f, 34.2f) to true, win(1400f) to true, win(1200f, 800f) to false)) {
            val (one, two) = SplitShare.pageWidths(WindowKind.TABLET_SPLIT, v)
            assertEquals("${v.w}, the player alone", names, LibraryColumn.named(one)); assertFalse("${v.w}, two thirds", LibraryColumn.named(two))
        }
        val (one, two) = SplitShare.pageWidths(WindowKind.TABLET_SPLIT, win(1400f))
        assertEquals(603f, LibraryColumn.page(one, LibraryColumn.NAMED_W), 1f)
        assertEquals(555f, LibraryColumn.page(SplitShare.pageWidths(WindowKind.TABLET_SPLIT, win(1244.4f, 778.7f, 34.2f))[0], LibraryColumn.NAMED_W), 1f)
        assertEquals("a third of what the column leaves (12-28; 389 of it before)", 440f, LibraryColumn.page(two, LibraryColumn.RAIL_W), 1f)
        // (between two of the handle's lines it is as far as the handle is, and the page never turns back on the way)
        for (w in listOf(1200f, 1280f, 1400f, 1680f)) {
            val lines = SplitShare.pageWidths(WindowKind.TABLET_SPLIT, win(w))
            for (a in lines) assertEquals("$w, $a", if (LibraryColumn.named(a)) 1f else 0f, LibraryColumn.names(a, lines), 0f)
            val way = (0..200).map { lines.first() + 20f - it * (lines.first() - lines.last() + 40f) / 200f }
            val names = way.map { LibraryColumn.names(it, lines) }; val pages = way.zip(names) { a, n -> LibraryColumn.page(a, LibraryColumn.width(n)) }
            assertTrue("$w: $names", names.zipWithNext().all { (a, b) -> b <= a + 1e-4f && a - b < 0.05f }); assertTrue("$w: $pages", pages.zipWithNext().all { (a, b) -> b <= a + 1e-3f })
        }
        // (never narrower than a side of the split may be)
        assertEquals(SplitShare.SIDE_MIN, LibraryColumn.page(330f, LibraryColumn.RAIL_W), 0f)
    }

    @Test fun fromWhichWidth() {
        assertEquals(SongCols.NONE, SongCols.of(389f, true))
        assertEquals(SongCols(album = false, length = true), SongCols.of(465f, true))
        for (w in listOf(622f, 667f, 1136f)) {
            assertEquals(SongCols(album = true, length = true), SongCols.of(w, true))
            assertEquals("an album's own songs", SongCols(album = false, length = true), SongCols.of(w, false))
            // (its part of the row goes with the row, as the handle does)
            assertEquals(w * 0.27f, SongCols.of(w, true).copy(row = { w }).albumW(), 0f)
        }
    }
}
