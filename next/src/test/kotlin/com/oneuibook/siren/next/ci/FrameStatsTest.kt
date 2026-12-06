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

    @Test fun messageNamesDropIds() {
        assertEquals("(android.view.ViewRootImpl\$ViewRootHandler) android.view.View\$PerformClick: 0",
            FrameStats.normalize("<<<<< Finished to Handler (android.view.ViewRootImpl\$ViewRootHandler) {9f3a2b1} android.view.View\$PerformClick@4c1d2e: 0"))
    }
}
