package com.oneuibook.siren.next.playback

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2.0.1 b69 item 3 P2 ("버벅이면 노래가 3초쯤에서 이상해짐"): a song starting in the in-app player has 5 s before a new
 * hidden web page (Google search, YouTube, open.spotify) may start; a page asked for meanwhile waits for it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HeavyPagesTest {
    private var now = 1_000_000L

    @Before fun clock() { HeavyPages.clock = { now }; HeavyPages.onInAppGone(); HeavyPages.probeHold = false }
    @After fun back() { HeavyPages.clock = android.os.SystemClock::elapsedRealtime; HeavyPages.onInAppGone(); HeavyPages.probeHold = false }

    @Test fun songStartHoldsNewPagesFiveSeconds() {
        assertTrue("nothing playing here", HeavyPages.mayOpen())
        HeavyPages.onInApp("a", paused = false)
        assertEquals(5_000L, HeavyPages.holdLeft())
        assertFalse(HeavyPages.mayOpen())
        now += 2_000
        // (the same song's states while it plays do not start the hold over)
        HeavyPages.onInApp("a", paused = false)
        assertEquals(3_000L, HeavyPages.holdLeft())
        now += 3_000
        assertTrue(HeavyPages.mayOpen())
        // (the next song starts it again; a pause ends it; playing again after a pause starts it)
        HeavyPages.onInApp("b", paused = false)
        assertEquals(5_000L, HeavyPages.holdLeft())
        HeavyPages.onInApp("b", paused = true)
        assertTrue(HeavyPages.mayOpen())
        HeavyPages.onInApp("b", paused = false)
        assertEquals(5_000L, HeavyPages.holdLeft())
        HeavyPages.onInAppGone()
        assertTrue("playback left this phone", HeavyPages.mayOpen())
    }

    @Test fun aPageWaitsForTheSongStart() {
        HeavyPages.onInApp("a", paused = false)
        now += 1_000
        var slept = 0L
        val before = HeavyPages.waited
        // (a worker thread: on the main thread it never waits)
        var ok = false
        val t = Thread { ok = HeavyPages.awaitOpen { ms -> slept += ms; now += ms } }
        t.start(); t.join()
        assertTrue(ok)
        assertEquals(4_000L, slept)
        assertEquals(before + 1, HeavyPages.waited)
        // (the lyrics measurement's probe: no page at all)
        HeavyPages.probeHold = true
        assertFalse(HeavyPages.awaitOpen { ms -> now += ms })
        HeavyPages.probeHold = false
        HeavyPages.onInApp("b", paused = false)
        assertTrue("the main thread is never held", HeavyPages.awaitOpen { error("slept on the main thread") })
    }
}
