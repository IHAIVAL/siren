package com.oneuibook.siren.next.ci

import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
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
 * 3.15.0 (docs/CIDER_MOTION_PLAN.md §7 step 4): the frame record keeps the player's movements apart, with the refreshes
 * each missed and what was made in it, and says of the hidden Spotify page whether it worked, not whether it was there.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MovesTest {
    private val ms = 1_000_000L
    /** A display of 60 a second here (no window): a frame is due every 16.67 ms. */
    private val every = 1e9 / 60
    private fun frame(vsync: Long, main: Long = 4, render: Long = 3, total: Long = 12, web: Boolean = false) =
        FrameStats.countMoves(vsync, longArrayOf(1 * ms, 0, main * ms / 2, 0, main * ms / 2, 1 * ms, (render - 1) * ms, 0, 2 * ms, total * ms), web)

    @Before @After fun clean() { FrameStats.report(true); WebPages.clearForTest() }

    @Test fun eachMovementHasItsOwnLine() {
        val t = 1_000_000_000L
        fun v(i: Int) = t + (i * every).toLong()
        // (opened as the frame of vsync 0 has begun; the refreshes 3 and 6, 7 had no frame)
        val a = FrameStats.began("lyrics open", t + ms)
        LyricsHooks.rasterized.addAndGet(5)
        for (i in listOf(0, 1, 2, 4, 5, 8, 9)) frame(v(i), web = i == 1, total = if (i == 8) 40 else 12)
        FrameStats.ended(a, v(9) + ms)
        LyricsHooks.rasterized.addAndGet(3)
        frame(v(10)); frame(v(12), total = 50); frame(v(100))
        val b = FrameStats.began("lyrics close", v(200))
        for (i in 201..204) frame(v(i))
        FrameStats.ended(b, v(204) + ms)
        val c = FrameStats.began("lyrics open", v(300))
        for (i in 301..303) frame(v(i))
        FrameStats.ended(c, v(303) + ms)
        val l = FrameStats.movesLine().lines()
        assertEquals("  lyrics open x2: 10 frames, missed 3 (23.1 %), 2 in a row | avg wait 1.0, main 4.0, render 3.0, gpu 2.0, worst 40.0 ms" +
            " | line pictures 5, blurs 0 | web at work in 1 | 0.5 s after: 2 frames, slow 1", l[1])
        assertEquals("  lyrics close x1: 4 frames, missed 0 (0.0 %), 0 in a row | avg wait 1.0, main 4.0, render 3.0, gpu 2.0, worst 12.0 ms" +
            " | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 0 frames, slow 0", l[2])
        val r = FrameStats.report(true)
        assertTrue(r, r.contains(l[1]) && r.contains("hidden web pages: none (open.spotify at work 0 times, 0.0 s)"))
        assertTrue("the report starts over", FrameStats.movesLine().startsWith("movements: none"))
    }

    /** docs/ALBUM_STUTTER_PLAN.md S0: a browse page's movement says how long after the tap it began, how far on it was in its first picture, and the pages composed since the tap. */
    @Test fun aPagesMovementSaysHowItBegan() {
        val t = 1_000_000_000L
        fun v(i: Int) = t + (i * every).toLong()
        for ((i, way) in listOf(96 to 0.021f, 173 to 0.4f, 60 to 0f).withIndex()) {
            val had = com.oneuibook.siren.next.browse.Composed.pages
            // (composed after the tap, before the way begins; and once on the way)
            if (i == 0) com.oneuibook.siren.next.browse.Composed.pages++
            val a = FrameStats.began("page out of its tile", v(100 * i))
            FrameStats.pageWaited(a, way.first * ms, had)
            FrameStats.pageShown(a, way.second)
            if (i == 1) com.oneuibook.siren.next.browse.Composed.pages++
            for (k in 1..4) frame(v(100 * i + k))
            FrameStats.ended(a, v(100 * i + 4) + ms)
        }
        // (of a movement over, or none: nothing)
        FrameStats.pageWaited(0L, ms, 0); FrameStats.pageShown(5L, 1f)
        assertEquals("  page out of its tile x3: 12 frames, missed 0 (0.0 %), 0 in a row | avg wait 1.0, main 4.0, render 3.0, gpu 2.0, worst 12.0 ms" +
            " | tap to start median 96, worst 173 ms, first shown at median 2, worst 40 %, pages composed 2" +
            " | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 0 frames, slow 0", FrameStats.movesLine().lines()[1])
    }

    /** A finger's movement goes on while its steps come, and is over soon after the last. */
    @Test fun aFingersStepsAreOneMovement() {
        repeat(5) { FrameStats.moveTouched("player by finger") }
        assertTrue(FrameStats.movesLine(), FrameStats.movesLine().contains("player by finger x1: "))
        Thread.sleep(130)
        FrameStats.moveTouched("player by finger")
        assertTrue(FrameStats.movesLine(), FrameStats.movesLine().contains("player by finger x2: "))
    }

    /** The hidden Spotify page there all the time is not at work; loading or asked it is, and half a second on. */
    @Test fun aPageThatIsOnlyThereIsNotAtWork() {
        WebPages.opened(WebPages.OPEN_SPOTIFY)
        assertEquals("open.spotify", WebPages.names())
        assertEquals("", WebPages.working())
        WebPages.began()
        assertEquals("open.spotify", WebPages.working())
        WebPages.began(); WebPages.done()
        assertEquals("one question still open", "open.spotify", WebPages.working(System.nanoTime() + 5_000 * ms))
        WebPages.done()
        assertEquals("open.spotify", WebPages.working(System.nanoTime() + 300 * ms))
        assertEquals("", WebPages.working(System.nanoTime() + 600 * ms))
        // (the other two are up only while they work)
        WebPages.opened(WebPages.GOOGLE)
        assertEquals("google search", WebPages.working(System.nanoTime() + 600 * ms))
        assertTrue(WebPages.line(), WebPages.line().startsWith("hidden web pages: google search, open.spotify (open.spotify at work 2 times, "))
    }

    /** A sample asked for waits for the player to move, and names what moved in it. */
    @Test fun theSampleWaitsForAMovement() {
        LyricsProbe.arm(org.robolectric.RuntimeEnvironment.getApplication())
        assertEquals(LyricsProbe.WAITING, LyricsProbe.sampleState.value)
        FrameStats.moveEnded(FrameStats.moveBegan("player open"))
        val until = System.currentTimeMillis() + 5_000
        while (LyricsProbe.sampleState.value == LyricsProbe.WAITING && System.currentTimeMillis() < until) Thread.sleep(10)
        assertFalse("asked for", LyricsProbe.sampleState.value == LyricsProbe.WAITING)
        assertTrue(LyricsProbe.line(), LyricsProbe.line().endsWith(", over player open x1"))
    }
}
