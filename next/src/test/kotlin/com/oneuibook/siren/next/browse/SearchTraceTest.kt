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

    @Before fun start() { SearchTrace.clear(); SearchTrace.clock = { t } }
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
            "requests spotify 1, ytm 2 · web player waited 150 ms · tap to sound 900 ms"), SearchTrace.lines())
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
        assertEquals(SearchTrace.Keyboard(frames = 6, dropped = 3, worstMs = 25), SearchTrace.keyboards().single())
        assertEquals("keyboard: 3 of 9 frames dropped, longest 25 ms", SearchTrace.lines().single())
    }

    /** A line holds numbers and source names only. */
    @Test fun nothingTypedIsKept() {
        SearchTrace.typed("Vaundy".length); SearchTrace.entered("Vaundy".length); SearchTrace.tapped("dQw4w9WgXcQ"); SearchTrace.sounded("dQw4w9WgXcQ")
        val all = SearchTrace.lines().joinToString("\n")
        assertFalse("Vaundy" in all || "dQw4w9WgXcQ" in all)
        assertTrue("only words of its own, numbers and source names: $all", Regex("[a-zA-Z0-9·,\\- :\n]+").matches(all))
    }
}
