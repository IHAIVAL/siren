package com.example.foldable

import com.example.foldable.split.AlbumGridLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home album grid: straight from the wide columns to the narrow columns, two tiles at a time, no 3-column step. */
class AlbumGridLayoutTest {

    // mdpi, so 1dp = 1px. Widths are the home's width closed / in split (SplitLayouts).
    private val s = AlbumGridLayout.Spec(pad = 16f, gap = 12f, rowGap = 16f, minTile = 150f, label = 46f)
    private val foldWide = 750f
    private val foldNarrow = 373f
    private val tabletWide = 896f
    private val tabletNarrow = 384f

    @Test
    fun wideCountIsAMultipleOfTheNarrowCount() {
        assertEquals(4 to 2, AlbumGridLayout.counts(foldWide, foldNarrow, s))
        // A 896dp home fits 5 by itself; it is rounded down to 4 so each row splits into whole pairs.
        assertEquals(5, AlbumGridLayout.columns(tabletWide, s))
        assertEquals(4 to 2, AlbumGridLayout.counts(tabletWide, tabletNarrow, s))
    }

    @Test
    fun endsAreTheTwoGrids() {
        assertEquals(AlbumGridLayout.cells(24, foldWide, 4, s), AlbumGridLayout.place(24, foldWide, foldWide, foldNarrow, s))
        assertEquals(AlbumGridLayout.cells(24, foldNarrow, 2, s), AlbumGridLayout.place(24, foldNarrow, foldWide, foldNarrow, s))
    }

    @Test
    fun neverPassesThroughThreeColumns() {
        for (k in 1..19) {
            val w = foldWide + (foldNarrow - foldWide) * k / 20f
            val r = AlbumGridLayout.place(24, w, foldWide, foldNarrow, s)
            // Pairs (1-2, 3-4, ...) stay side by side on one line and move as one block.
            for (i in 0 until 24 step 2) {
                assertEquals(r[i].top, r[i + 1].top, 0.01f)
                assertEquals(r[i].width + s.gap, r[i + 1].left - r[i].left, 0.5f)
            }
            // The second pair of a wide row is on its way down-left, below the first pair's line.
            assertTrue(r[2].top > r[0].top && r[2].left < AlbumGridLayout.cells(24, foldWide, 4, s)[2].left)
            // Everything stays inside the current width.
            assertTrue(r.all { it.right <= w - s.pad + 0.5f })
        }
    }
}
