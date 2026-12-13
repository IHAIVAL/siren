package com.oneuibook.siren.next.ci

import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2.0.1 b69 item 2 L4 (a): the frame report says which hidden web pages were alive and what the lyrics library drew
 * (captions drawn and reading the clock, line layers, lines rasterized).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WebPagesTest {
    @After fun reset() { WebPages.clearForTest(); FrameStats.lyricsLine(reset = true) }

    @Test fun pagesAliveByName() {
        assertFalse(WebPages.any())
        WebPages.opened(WebPages.GOOGLE)
        WebPages.opened(WebPages.GOOGLE)
        WebPages.opened(WebPages.YOUTUBE)
        assertEquals("google search, youtube", WebPages.names())
        WebPages.closed(WebPages.GOOGLE)
        assertEquals("one search page still open", "google search, youtube", WebPages.names())
        WebPages.closed(WebPages.GOOGLE)
        WebPages.closed(WebPages.YOUTUBE)
        WebPages.closed(WebPages.YOUTUBE)
        assertFalse(WebPages.any())
        assertEquals("", WebPages.names())
    }

    @Test fun lyricsDrawingLine() {
        FrameStats.lyricsLine(reset = true)
        LyricsHooks.captionDraws = 70; LyricsHooks.captionClockReads = 10
        LyricsHooks.rasterized.set(3); LyricsHooks.rasterBytes.set(2_500_000)
        val l = FrameStats.lyricsLine(reset = true)
        assertTrue(l, l.startsWith("lyrics drawing: captions drawn 70 (reading the clock 10), line layers now "))
        assertTrue(l, l.endsWith("lines rasterized 3 (2.5 MB)"))
        assertEquals(0L, LyricsHooks.captionDraws)
        assertEquals(0L, LyricsHooks.rasterized.get())
    }
}
