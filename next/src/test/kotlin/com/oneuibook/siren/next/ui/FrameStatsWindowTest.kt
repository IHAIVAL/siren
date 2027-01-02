package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.ci.WindowWays
import com.oneuibook.siren.next.layout.WindowKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Folds, turns and resizes as movements of the frame record (the adaptive mode's stage 2a): one each, with what was made for it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w960dp-h960dp-night-xhdpi")
class FrameStatsWindowTest : BehaviourRig() {
    @Before fun fresh() { Frames.fresh(); Frames.alone() }

    private fun of(name: String) = FrameStats.movesLine().lines().let { l -> l.indexOfFirst { it.startsWith("  $name x") }.let { i -> if (i < 0) null else l.drop(i).let { r -> listOf(r[0]) + r.drop(1).takeWhile { it.startsWith("    ") } } } }

    @Test fun aChangedWindowIsOneMovementWithItsNotes() {
        device("window", 933f, 704f)
        boot(704f, 933f)
        at(open = 1f, lyrics = 1f)
        resize(704f, 933f)
        assertFalse("nothing changed: " + FrameStats.movesLine(), "window " in FrameStats.movesLine())

        resize(933f, 704f)
        val turn = of("window turn")!!
        assertTrue(turn[0], turn[0].startsWith("  window turn x1:"))
        val note = turn.single { it.startsWith("    before it: ") }
        for (w in listOf("704 x 933 → ", "933 x 704 dp, lyrics open, first frame ", "backdrop", "pages composed ", "player ", "backdrops made ", "poured ", "lyric lines laid out "))
            assertTrue("\"$w\" in $note", w in note)
        assertFalse("something was composed for it: $note", "pages composed 0 (new 0), player 0," in note)

        resize(800f, 704f)
        assertEquals("  window resize x1:", of("window resize")!![0].take(19))
        device("window", 905f, 369f)
        resize(369f, 905f)
        // (the rig changes the display a moment before the window)
        val fold = of("window fold")!!
        assertTrue(fold[0], fold[0].startsWith("  window fold x1:"))
        // (the player beside the pages does not come along onto the cover screen: Passage.carry, user 12-06)
        assertTrue("$fold", fold.any { "fold_split 800 x 704 → phone 369 x 905 dp in 2 steps, player shut, " in it })
        assertTrue("no turn is told of it: " + FrameStats.movesLine(), of("window turn")!![0].startsWith("  window turn x1:"))
    }

    @Test fun whatAChangeIsCalled() {
        fun at(w: Float, h: Float, long: Float = 2000f, short: Float = 1500f, side: Boolean = w > h) = WindowWays.Stood(w, h, long, short, side, WindowKind.PHONE)
        assertNull(WindowWays.nameOf(at(700f, 900f), at(700f, 900f)))
        assertEquals("window turn", WindowWays.nameOf(at(700f, 900f), at(900f, 700f)))
        assertEquals("made lower than wide on a display that was not turned", "window resize", WindowWays.nameOf(at(500f, 600f, side = true), at(500f, 400f, side = true)))
        assertEquals("window fold", WindowWays.nameOf(at(700f, 900f), at(370f, 900f, 1900f, 800f)))
        assertEquals("window unfold", WindowWays.nameOf(at(370f, 900f, 1900f, 800f), at(700f, 900f)))
    }

    @Test fun howLongTheFirstFrameAndTheBackdropTook() {
        val ms = 1_000_000L
        val at = System.nanoTime() + 1_000_000 * ms
        // (one over before the change, the one it came in, and the next)
        FrameStats.keep(at - 40 * ms, longArrayOf(0, 0, 0, 5 * ms, 0, 0, 0, 0, 0, 12 * ms))
        assertNull(FrameStats.shownAfter(at))
        FrameStats.keep(at - 5 * ms, longArrayOf(ms, 0, 0, 30 * ms, 4 * ms, 0, 0, 0, 0, 53 * ms))
        FrameStats.keep(at + 60 * ms, longArrayOf(0, 0, 0, 3 * ms, 0, 0, 0, 0, 0, 9 * ms))
        assertEquals("first frame after 48 ms", WindowWays.first(FrameStats.shownAfter(at)))
        assertEquals("no backdrop drawn", WindowWays.backdrop(100, 90, 80, 85))
        assertEquals("its backdrop there at once", WindowWays.backdrop(100, 190, 80, 85))
        assertEquals("its backdrop after 7 ms", WindowWays.backdrop(100, 100 + 9 * ms, 100 + 5 * ms, 100 + 7 * ms))
        assertEquals("its backdrop not there yet", WindowWays.backdrop(100, 100 + 9 * ms, 100 + 9 * ms, 50))
    }
}
