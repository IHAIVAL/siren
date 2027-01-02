package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Source
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The search times' record (search speed plan S0): what a line says, and that nothing typed or tapped is in it. */
class SearchTraceTest {
    private var t = 10_000L

    @Before fun start() { SearchTrace.clear(); SearchTrace.clock = { t }; SearchTrace.known = { false } }
    @After fun end() { SearchTrace.clear(); SearchTrace.clock = { android.os.SystemClock.elapsedRealtime() } }

    @Test fun aSearchIsOneLineOfTimes() {
        SearchTrace.typed(1); t += 300
        SearchTrace.typed(6); t += 180
        SearchTrace.suggested(); t += 20
        SearchTrace.previewed(Source.LOCAL); SearchTrace.sent(Source.SPOTIFY); SearchTrace.waitedForWeb(150); t += 600
        SearchTrace.previewed(Source.SPOTIFY); SearchTrace.previewed(Source.LOCAL); t += 1_000
        SearchTrace.entered(6); t += 16
        SearchTrace.shown(Source.SPOTIFY); SearchTrace.sent(Source.YTM); SearchTrace.sent(Source.YTM); t += 700
        SearchTrace.shown(Source.YTM); SearchTrace.tapped("dQw4w9WgXcQ"); t += 900
        SearchTrace.sounded("another"); SearchTrace.sounded("dQw4w9WgXcQ")
        assertEquals(listOf("6 letters · suggestions 180 ms · preview spotify 800 ms, local 200 ms · Enter spotify 16 ms, ytm 716 ms · " +
            "requests spotify 1, ytm 2 · web player waited 150 ms · tap to start 900 ms address asked"), SearchTrace.lines())
    }

    @Test fun theNextLetterAfterEnterOrAnEmptiedFieldIsAnotherSearch() {
        SearchTrace.typed(3); SearchTrace.entered(3); SearchTrace.typed(4)
        assertEquals(listOf(4, 3), SearchTrace.searches().map { it.letters })
        assertFalse(SearchTrace.searches()[0].entered)
        SearchTrace.typed(0); SearchTrace.sent(Source.SPOTIFY); SearchTrace.typed(1)
        assertEquals(listOf(1, 4, 3), SearchTrace.searches().map { it.letters })
        assertTrue("a request of no search is not counted", SearchTrace.searches().all { it.sent.isEmpty() })
        repeat(10) { SearchTrace.entered(2) }
        assertEquals(SearchTrace.KEEP, SearchTrace.searches().size)
    }

    @Test fun framesTheDisplayRepeatedAreDropped() {
        val f = SearchTrace.Frames(8_333_333)
        var at = 0L
        for (gap in listOf(0L, 8, 8, 25, 9, 17, 8)) { at += gap * 1_000_000; f.frame(at) }
        SearchTrace.rose(f.result())
        assertEquals(SearchTrace.Keyboard(frames = 6, dropped = 3, worstMs = 25, worstAtMs = 41, hz = 111), SearchTrace.keyboards().single())
        assertEquals("keyboard: 3 of 9 frames dropped, longest 25 ms at 41 ms, mostly 111 Hz", SearchTrace.lines().single())
    }

    /** 218 ms on the user's phone (12-22) did not say whether the song's address was there already: each start says it. */
    @Test fun aStartSaysWhetherTheAddressWasThere() {
        SearchTrace.entered(4)
        SearchTrace.tapped("aaaaaaaaaaa"); t += 1_500; SearchTrace.sounded("aaaaaaaaaaa"); SearchTrace.sounded("aaaaaaaaaaa")
        SearchTrace.known = { true }
        SearchTrace.tapped("bbbbbbbbbbb"); t += 200; SearchTrace.sounded("bbbbbbbbbbb")
        // (a song tapped away before it was ready is no start)
        SearchTrace.tapped("ccccccccccc"); t += 50; SearchTrace.tapped("aaaaaaaaaaa"); t += 90; SearchTrace.sounded("aaaaaaaaaaa")
        assertEquals(listOf(SearchTrace.Start(1_500, false), SearchTrace.Start(200, true), SearchTrace.Start(90, true)), SearchTrace.searches().single().starts)
    }

    /** What made the frames of a rise late, and what was on then. */
    @Test fun aRiseSaysWhereItsTimeWent() {
        fun frame(wait: Long, ui: Long, render: Long, gpu: Long) = longArrayOf(wait, 0, ui / 2, ui / 2, 0, render, 0, 0, gpu, wait + ui + render + gpu).map { it * 1_000_000 }.toLongArray()
        val cost = SearchTrace.Cost.of(listOf(frame(1, 4, 1, 3), frame(60, 30, 2, 9), frame(0, 10, 1, 12)), 8_333_333)
        assertEquals(SearchTrace.Cost(SearchTrace.Part(1, 60), SearchTrace.Part(2, 30), SearchTrace.Part(0, 2), SearchTrace.Part(2, 12)), cost)
        assertEquals(null, SearchTrace.Cost.of(emptyList(), 8_333_333))
        assertTrue(SearchTrace.opens()); assertFalse(SearchTrace.opens())
        assertEquals("1 of 9 frames dropped, longest 17 ms at 40 ms, mostly 120 Hz · over a frame: wait 1 max 60 ms, ui 2 max 30 ms, render 0 max 2 ms, gpu 2 max 12 ms · " +
            "first opening, empty page, playing", SearchTrace.Keyboard(8, 1, 17, 40, 120, cost, SearchTrace.Where(true, false, true)).line())
    }

    /** A line holds numbers and source names only. */
    @Test fun nothingTypedIsKept() {
        SearchTrace.typed("Vaundy".length); SearchTrace.entered("Vaundy".length); SearchTrace.tapped("dQw4w9WgXcQ"); SearchTrace.sounded("dQw4w9WgXcQ")
        val all = SearchTrace.lines().joinToString("\n")
        assertFalse("Vaundy" in all || "dQw4w9WgXcQ" in all)
        assertTrue("only words of its own, numbers and source names: $all", Regex("[a-zA-Z0-9·,\\- :\n]+").matches(all))
    }

    /** The self-test's numbers: how often each source could not answer, and how many questions were given up. No words. */
    @Test fun failuresAndGivenUpQuestionsAreCountedPerSource() {
        SearchTrace.failed(Source.YTM)
        SearchTrace.typed(4); SearchTrace.dropped(Source.SPOTIFY); SearchTrace.dropped(Source.SPOTIFY)
        SearchTrace.entered(4); SearchTrace.failed(Source.SPOTIFY); SearchTrace.dropped(Source.YTM)
        val l = SearchTrace.lines().single()
        assertTrue(l, l.endsWith(" · failed spotify 1 · given up spotify 2, ytm 1"))
        SearchTrace.typed(0); SearchTrace.entered(2)
        assertFalse("the next search counts its own", "failed" in SearchTrace.lines().first())
    }
}
