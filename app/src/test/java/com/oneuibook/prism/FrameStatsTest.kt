package com.oneuibook.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The debug frame recorder: sections are counted, the report reads back and starts over, message names lose their ids. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FrameStatsTest {
    @Test fun sectionsAreCountedAndTheReportStartsOver() {
        FrameStats.report(true)
        val t = FrameStats.begin("test.section")
        FrameStats.end("test.section", t)
        FrameStats.mark("test.mark")
        val r = FrameStats.report(true)
        assertTrue(r, r.contains("Siren frame report"))
        assertTrue(r, r.contains("test.section: "))
        assertTrue(r, r.contains("test.mark: "))
        val again = FrameStats.report(false)
        assertTrue(again, !again.contains("test.section"))
    }

    @Test fun apiSectionsAreNamedByTheRequestsShape() {
        assertEquals("/albums/{id}/tracks", Spotify.apiShape("/albums/4aawyAB9vmqN3uQ7FjRGTy/tracks?limit=50"))
        assertEquals("/me/player/recently-played", Spotify.apiShape("/me/player/recently-played?limit=20"))
        assertEquals("/browse/categories/{id}/playlists", Spotify.apiShape("/browse/categories/0JQ5DAqbMKFQ00XGBls6ym/playlists"))
    }

    @Test fun messageNamesDropIds() {
        assertEquals("(android.view.ViewRootImpl\$ViewRootHandler) android.view.View\$PerformClick: 0",
            FrameStats.normalize("<<<<< Finished to Handler (android.view.ViewRootImpl\$ViewRootHandler) {9f3a2b1} android.view.View\$PerformClick@4c1d2e: 0"))
    }
}
