package com.oneuibook.siren.next.ci

import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.accompanist.lyrics.ui.internal.diagnostics.traceLyrics
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2.0.0 b68 item 13 K1–K2 (user "가사창 왤케 버벅대지"): the lyrics library's trace points reach the app's frame record
 * as named sections, and the lyrics page's frames are recorded under a name that says which suspect was switched off.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LyricsFramesTest {
    @After fun reset() {
        LyricsHooks.begin = null; LyricsHooks.end = null; LyricsHooks.probe = LyricsHooks.PROBE_NONE
        FrameStats.page(null)
    }

    @Test fun libraryTracePointsReachTheHook() {
        val seen = ArrayList<String>()
        LyricsHooks.begin = { n -> seen.add("+$n"); 7L }
        LyricsHooks.end = { n, t -> seen.add("-$n:$t") }
        val v = traceLyrics("Lyrics.rasterizeLine") { 42 }
        assertEquals(42, v)
        assertEquals(listOf("+Lyrics.rasterizeLine", "-Lyrics.rasterizeLine:7"), seen)
        // (an exception still closes the section)
        runCatching { traceLyrics("Lyrics.measure") { error("x") } }
        assertEquals("-Lyrics.measure:7", seen.last())
    }

    @Test fun pageNameCarriesTheProbe() {
        val was = FrameStats.enabled
        FrameStats.enabled = true
        try {
            FrameStats.page("lyrics page")
            assertEquals("lyrics page", FrameStats.pageName())
            LyricsHooks.probe = LyricsHooks.PROBE_NO_FADE
            FrameStats.page("lyrics page")
            assertEquals("lyrics page (fade layer off)", FrameStats.pageName())
            LyricsHooks.probe = LyricsHooks.PROBE_NO_CAPTION_FILL
            FrameStats.page("lyrics page")
            assertEquals("lyrics page (caption fill off)", FrameStats.pageName())
            FrameStats.page(null)
            assertNull(FrameStats.pageName())
        } finally { FrameStats.enabled = was }
    }
}
