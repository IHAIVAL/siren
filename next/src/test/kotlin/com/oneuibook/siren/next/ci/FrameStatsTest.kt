package com.oneuibook.siren.next.ci

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * P1: the debug frame recorder (old FrameStatsTest): sections are counted, the report reads back and starts over,
 * message names lose their ids. (The old test of the Spotify API's section names is not ported: Next's API calls are not
 * sections.)
 */
@RunWith(RobolectricTestRunner::class)
class FrameStatsTest {
    /** A stretch's own frames, the oldest first, also past the ring's end (the keyboard's rise in Settings > 디버그 > 검색 속도). */
    @Test fun framesOfAStretchAreToldApart() {
        for (i in 1L..700L) FrameStats.keep(i * 10, longArrayOf(i))
        assertEquals(listOf(600L, 601L, 602L), FrameStats.between(6_000, 6_025).map { it[0] })
        assertEquals("too old: gone", 0, FrameStats.between(0, 1_000).size)
    }

    @Test fun sectionsAreCountedAndTheReportStartsOver() {
        assertTrue("on in debug builds", FrameStats.enabled)
        FrameStats.report(true)
        val t = FrameStats.begin("test.section")
        FrameStats.end("test.section", t)
        FrameStats.mark("test.mark")
        val r = FrameStats.report(true)
        assertTrue(r, r.contains("Siren Next frame report"))
        assertTrue(r, r.contains("test.section: "))
        assertTrue(r, r.contains("test.mark: "))
        val again = FrameStats.report(false)
        assertTrue(again, !again.contains("test.section"))
    }

    /** A cover's key is worked out once for each picture, and the record says how long that took. */
    @Test fun theCoversKeyIsASection() {
        FrameStats.report(true)
        val b = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
        val k = com.oneuibook.siren.next.look.BlurBitmapCache.contentKey(b)
        assertEquals(k, com.oneuibook.siren.next.look.BlurBitmapCache.contentKey(b))
        val r = FrameStats.report(true)
        assertTrue(r, Regex("  cover\\.key: [0-9.]+, 1, ").containsMatchIn(r))
    }

    @Test fun messageNamesDropIds() {
        assertEquals("(android.view.ViewRootImpl\$ViewRootHandler) android.view.View\$PerformClick: 0",
            FrameStats.normalize("<<<<< Finished to Handler (android.view.ViewRootImpl\$ViewRootHandler) {9f3a2b1} android.view.View\$PerformClick@4c1d2e: 0"))
    }
}
