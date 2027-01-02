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
    private fun frame(vsync: Long, main: Long = 4, render: Long = 3, total: Long = 12, web: Boolean = false, late: Boolean = false, told: String = "?") =
        FrameStats.countMoves(vsync, longArrayOf(1 * ms, 0, main * ms / 2, 0, main * ms / 2, 1 * ms, (render - 1) * ms, 0, 2 * ms, total * ms), web, late) { told }
    /** What a line has of the frames' parts, as [frame] gives them. */
    private val parts = "avg wait 1.0, main 4.0 (input 0.0, anim 2.0, layout 0.0, draw 2.0), render 3.0, gpu 2.0"

    @Before @After fun clean() { FrameStats.report(true); WebPages.clearForTest() }

    @Test fun eachMovementHasItsOwnLine() {
        val t = 1_000_000_000L
        fun v(i: Int) = t + (i * every).toLong()
        // (opened as the frame of vsync 0 has begun; the refreshes 3 and 6, 7 had no frame)
        val a = FrameStats.began("lyrics open", t + ms)
        LyricsHooks.rasterized.addAndGet(5)
        for (i in listOf(0, 1, 2, 4, 5, 8, 9)) frame(v(i), web = i == 1, total = if (i == 8) 40 else 12, told = "frame $i")
        FrameStats.ended(a, v(9) + ms)
        LyricsHooks.rasterized.addAndGet(3)
        // (after it: one over two refreshes that was in time all the same, one past its deadline; the last too long after)
        frame(v(10)); frame(v(12), total = 50, told = "frame 12"); frame(v(13), total = 30, late = true); frame(v(100), late = true)
        val b = FrameStats.began("lyrics close", v(200))
        for (i in 201..204) frame(v(i))
        FrameStats.ended(b, v(204) + ms)
        val c = FrameStats.began("lyrics open", v(300))
        for (i in 301..303) frame(v(i))
        FrameStats.ended(c, v(303) + ms)
        val l = FrameStats.movesLine().lines()
        assertEquals("  lyrics open x2: 10 frames, missed 3 (23.1 %), 2 in a row | $parts, worst 40.0 ms, over 50 ms 0" +
            " | line pictures 5, blurs 0 | web at work in 1 | 0.5 s after: 3 frames, late 1, over 2 refreshes 1, longest frame 12", l[1])
        assertEquals("    2 in a row 82 to 132 ms from its start, ended by frame 8, after frame 5", l[2])
        assertEquals("    gpu ms: p50 2.0, p90 2.0, p99 2.0, longest 2.0", l[3])
        assertEquals("  lyrics close x1: 4 frames, missed 0 (0.0 %), 0 in a row | $parts, worst 12.0 ms, over 50 ms 0" +
            " | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 0 frames", l[4])
        val r = FrameStats.report(true)
        assertTrue(r, r.contains(l[1]) && r.contains("hidden web pages: none (open.spotify at work 0 times, 0.0 s)"))
        assertTrue("the report starts over", FrameStats.movesLine().startsWith("movements: none"))
    }

    /**
     * docs/ALBUM_STUTTER_PLAN.md S0, docs/PLAYER_STUTTER_PLAN.md T0: a movement from rest says how long after the tap it began
     * and how far on it was in its first picture, a browse page's also the pages new and those composed again since the tap.
     */
    @Test fun aMovementSaysHowItBegan() {
        val t = 1_000_000_000L
        fun v(i: Int) = t + (i * every).toLong()
        val c = com.oneuibook.siren.next.browse.Composed
        for ((i, way) in listOf(96L to 1, 173L to 24, 60L to 1).withIndex()) {
            val had = c.pages; val made = c.made
            // (made after the tap, before the way begins; and composed again on the way)
            if (i == 0) { c.pages++; c.made++ }
            val a = FrameStats.began("page out of its tile", v(100 * i))
            // (a hundredth of the way a refresh; its first frame is the clock's own: nothing has moved in it)
            FrameStats.moveStarted(a, v(100 * i + 1), way.first * ms, had, made, limit = 100 * ms) { ns -> Math.round(ns / every) / 100f }
            if (i == 1) c.pages++
            frame(v(100 * i + 1))
            for (k in 1 + way.second until 4 + way.second) frame(v(100 * i + k))
            FrameStats.ended(a, v(100 * i + 3 + way.second) + ms)
        }
        // (of a movement over, or none: nothing)
        FrameStats.moveStarted(0L, 1L, ms) { 1f }; FrameStats.moveStarted(5L, 1L, ms) { 1f }
        val l = FrameStats.movesLine().lines()
        assertEquals("  page out of its tile x3: 12 frames, missed 23 (65.7 %), 23 in a row | $parts, worst 12.0 ms, over 50 ms 0" +
            " | tap to start median 96, worst 173 ms, at the limit 1, first shown at median 1, worst 24 %, pages made 1, again 1" +
            " | line pictures 0, blurs 0 | web at work in 0 | 0.5 s after: 0 frames", l[1])
        assertEquals("    23 in a row at 0 to 24 % of its way, ended by ?, after ?", l[2])
    }

    /** docs/PLAYER_STUTTER_PLAN.md T0: the longest gap says where on the way it was, and which of the frames before it had the work. */
    @Test fun theLongestGapSaysWhereAndWho() {
        val t = 1_000_000_000L
        fun v(i: Int) = t + (i * every).toLong()
        fun way(at: Int, frames: List<Int>, from: Int = at) {
            val a = FrameStats.began("player open", v(at) + ms)
            FrameStats.moveStarted(a, v(from + 1), null) { ns -> Math.round(ns / every) / 20f }
            for (i in frames) frame(v(at + i), render = if (i == 5) 60 else 3, told = "frame $i")
            FrameStats.ended(a, v(at + 21) + ms)
        }
        // (the frame before the gap was drawn quickly, but had to wait for the one before it; a shorter gap later says nothing)
        way(0, listOf(1, 2, 3, 4, 5, 6, 11, 12, 13, 16, 17, 18, 19, 20, 21))
        assertEquals("    4 in a row at 25 to 50 % of its way, ended by frame 11, after frame 5", FrameStats.movesLine().lines()[2])
        // (a longer one before the clock has begun)
        way(100, listOf(8, 9, 10), from = 109)
        assertEquals("    7 in a row before its way, ended by frame 8, after frame 21", FrameStats.movesLine().lines()[2])
        assertFalse("not started from rest: no tap, no first picture", "tap to start" in FrameStats.movesLine())
    }

    /** docs/STUTTER_ROUND3_PLAN.md U0: how many of a movement's frames were long ones, and what most of each went into. */
    @Test fun theLongFramesAreCountedByKind() {
        val t = 1_000_000_000L
        val a = FrameStats.began("player close", t)
        // (delay, input, anim, layout, draw, sync, issue, swap, gpu, total)
        fun f(i: Int, vararg p: Long) = FrameStats.countMoves(t + (i * every).toLong(), p.map { it * ms }.toLongArray(), false)
        f(1, 1, 0, 2, 1, 2, 1, 3, 0, 2, 12)
        f(2, 2, 0, 2, 1, 2, 17, 93, 0, 9, 118)
        f(3, 2, 0, 3, 1, 2, 1, 2, 95, 102, 107); f(4, 2, 0, 3, 1, 2, 1, 2, 3, 102, 60); f(5, 1, 0, 2, 1, 2, 1, 3, 70, 60, 80)
        f(6, 60, 0, 2, 1, 2, 1, 3, 0, 2, 70)
        f(7, 1, 9, 18, 5, 21, 1, 3, 0, 2, 58)
        f(8, 1, 0, 40, 5, 4, 1, 3, 0, 2, 54)
        // (as long as fifty is none over it)
        f(9, 1, 0, 40, 1, 4, 1, 3, 0, 2, 50)
        FrameStats.ended(a, t + (9 * every).toLong() + ms)
        val l = FrameStats.movesLine().lines()[1]
        assertTrue(l, l.contains(" ms, over 50 ms 7 (swap/gpu 3, anim 2, issue 1, delay 1) | line pictures"))
    }

    /** docs/PLAYER_STUTTER_PLAN.md P9: a frame in another movement is not one after this, and each comes after the one that ended last. */
    @Test fun whatComesAfterIsCountedOnce() {
        val t = 1_000_000_000L
        fun v(i: Int) = t + (i * every).toLong()
        val a = FrameStats.began("player by finger", v(0))
        frame(v(1)); FrameStats.ended(a, v(1) + ms)
        val b = FrameStats.began("player open", v(2))
        for (i in 3..8) frame(v(i), late = true, total = 40)
        FrameStats.ended(b, v(8) + ms)
        frame(v(9), late = true); frame(v(10))
        fun after(name: String) = FrameStats.movesLine().lines().first { it.startsWith("  $name") }.substringAfter("0.5 s after: ")
        assertEquals("0 frames", after("player by finger"))
        assertEquals("2 frames, late 1, over 2 refreshes 0, longest ?", after("player open"))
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
        // (docs/PLAYER_STUTTER_PLAN.md T0: as long as what is asked of the user, not as long as the system would have it)
        val p = LyricsProbe.sampleParams()
        assertEquals(mapOf("KEY_DURATION_MS" to 10_000, "KEY_FREQUENCY_HZ" to 200), p.keySet().associateWith { p.getInt(it) })
    }
}
