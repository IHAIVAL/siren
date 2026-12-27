package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.layout.LibraryColumn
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
        LibraryColumn.on(WindowKind.of(WindowSpec(w, h, displayLong = long, displayShort = short, sideForms = true)), w)

    @Test fun theColumnIsATabletsOnItsSide() {
        assertTrue(on(1400f, 876f)); assertTrue(on(1200f, 800f))
        // (narrower, upright, half of the screen beside another app, the folds, a phone)
        assertFalse(on(1199f, 800f)); assertFalse(on(876f, 1400f)); assertFalse(on(698f, 876f, 1400f, 876f))
        assertFalse(on(823f, 707f)); assertFalse(on(932f, 704f)); assertFalse(on(707f, 823f)); assertFalse(on(891f, 411f)); assertFalse(on(411f, 891f))
    }

    /** With its names from what a third of the narrowest such window leaves the pages; the page has the rest. */
    @Test fun howWideItIs() {
        for (w in listOf(1200f, 1280f, 1400f)) {
            val (one, half, two) = SplitShare.pageWidths(WindowKind.TABLET_SPLIT, w)
            assertTrue("$w, a third", LibraryColumn.named(one)); assertFalse("$w, a half", LibraryColumn.named(half)); assertFalse("$w, two thirds", LibraryColumn.named(two))
        }
        val (one, half, two) = SplitShare.pageWidths(WindowKind.TABLET_SPLIT, 1400f)
        assertEquals(667f, LibraryColumn.page(one, LibraryColumn.NAMED_W), 1f)
        assertEquals(622f, LibraryColumn.page(half, LibraryColumn.RAIL_W), 1f)
        assertEquals(389f, LibraryColumn.page(two, LibraryColumn.RAIL_W), 1f)
        // (between two of the handle's lines it is as far as the handle is, and the page never turns back on the way)
        for (w in listOf(1200f, 1280f, 1400f, 1680f)) {
            val lines = SplitShare.pageWidths(WindowKind.TABLET_SPLIT, w)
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
