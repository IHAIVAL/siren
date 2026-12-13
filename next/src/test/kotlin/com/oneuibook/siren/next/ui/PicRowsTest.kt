package com.oneuibook.siren.next.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** b68 item 1 B2': a banded clip's glow on a main screen is read from its picture's rows only, never the black bands. */
class PicRowsTest {
    @Test fun bandsAreLeftOut() {
        val w = ClipShow.FRAME_W
        val fh = 40
        // (rows 0–8 and 31–39 black, the picture between them white)
        val px = IntArray(w * fh) { i -> val y = i / w; if (y < 9 || y >= 31) 0 else 0xFFFFFF }
        val (rows, h) = ClipShow.picRows(px, fh, 0.21f, 0.21f)
        // (ceil(0.21 × 40) = 9 rows off each side: inwards, no band row read)
        assertEquals(22, h)
        assertEquals(w * 22, rows.size)
        assertEquals(0, rows.count { it == 0 })
        val (same, h2) = ClipShow.picRows(px, fh, 0f, 0f)
        assertEquals(fh, h2); assertArrayEquals(px, same)
    }
}
