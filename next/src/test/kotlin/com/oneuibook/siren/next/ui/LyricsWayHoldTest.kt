package com.oneuibook.siren.next.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The rest of LYRICS_FLICKER_BRIEF.md's list for the preview on its way between the split and the full window (user 12-25,
 * "전환시 가사 깜빡임, 크기 전환 어색함"): a finger that stops half way, the line changing meanwhile, and that a player come to an end
 * stands there as one opened there does (T7).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsWayHoldTest : LyricsWayRig() {
    /** The finger takes the way to [to] in [n] frames. */
    private fun finger(to: Float, n: Int): List<Seen> {
        val from = motion.expand.value
        return List(n) { i -> motion.dragTo(motion.expand, from + (to - from) * (i + 1) / n); frame() }
    }

    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-400dpi")
    @Test fun aFingerThatStops() {
        drawn = false
        open(20, 707f, 823f, DENSITY, at = SHORT * EACH + 500, ms = 20 * EACH)
        for (line in listOf(SHORT, LONG)) {
            standsAt(line)
            val split = look()
            // held at three places, the last where the full window's own line takes over: as large as it is far, and still
            for (at in listOf(0.3f, 0.6f, 0.93f)) {
                finger(at, 20)
                val held = List(60) { frame() }
                assertEquals(at, held.first().e, 0.001f)
                assertEquals("line $line at $at: the line moves under a finger that does not", 0, held.count { !it.picture.contentEquals(held.first().picture) })
                assertEquals("line $line at $at: pictures made under the finger", split.made, held.last().made)
                if (line == SHORT) assertEquals("line $line at $at: the letters' size", (26f + 6f * at) / 26f, held.last().sungTall / split.sungTall.toFloat(), 0.04f)
            }
            // let go there, it goes on to the full window from the size it has
            motion.release(motion.expand, 0f)
            val on = List(200) { frame() }
            assertEquals(1f, on.last().e)
            assertTrue("line $line: a jump as the finger lets go", abs(on.first().sungTall - look().sungTall) <= 4)
            rest()

            // (T7) a player opened in the full window has the same line, to the pixel
            val came = look()
            fresh(1f); standsAt(line)
            assertEquals("the new player stands in the full window", 1f, motion.expand.value)
            same("line $line in the full window", came, look())
            finger(0.4f, 20); motion.release(motion.expand, 0f)
            repeat(200) { frame() }
            assertEquals(0f, motion.expand.value)
            rest()
            same("line $line back in the split", split, look())
        }
    }

    private fun same(what: String, a: Seen, b: Seen) {
        val n = a.picture.indices.count { a.picture[it] != b.picture[it] }
        assertEquals("$what: pixels that differ\n$a\n$b", 0, n)
    }

    /** The song goes on from the end of line [line], 60 ms before the next one, and the player to [to]. */
    private fun change(line: Int, to: Float): List<Seen> {
        standsAt(line)
        val before = look()
        app.store.update { it.copy(playback = it.playback.copy(playing = true, positionMs = (line + 1) * EACH - 60, reportedAtMs = android.os.SystemClock.elapsedRealtime())) }
        if (motion.expand.value != to) motion.run(motion.expand, to)
        val seen = List(140) { frame() }
        assertEquals(to, seen.last().e)
        println("LyricsWayHoldTest line $line to $to\nbefore $before\n" + seen.take(80).joinToString("\n"))
        return listOf(before) + seen
    }

    /** The song's line changes in the middle of the way: the one that goes and the one that comes are there as they are with the player at rest. */
    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-400dpi")
    @Test fun theLineChangesOnTheWay() {
        drawn = false
        open(20, 707f, 823f, DENSITY, at = 7 * EACH + 500, ms = 20 * EACH)
        // (the least there is of the letters as one line fades into the next, of what there is before it)
        fun least(l: List<Seen>) = l.minOf { it.dim } / l.first().dim.toFloat()
        val still = least(change(7, 0f))
        assertTrue("at rest a line fades into the next: $still", still in 0.2f..1f)
        for ((k, to) in listOf(1f, 0f, 1f, 0f).withIndex()) {
            val on = change(8 + k, to)
            // (narrower, the letters get smaller too)
            val small = if (to == 0f) 26f * 26f / (32f * 32f) else 1f
            assertTrue("line ${8 + k} to $to: ${least(on)} of the letters are left on the way, $still at rest", least(on) >= still * small * 0.85f)
        }
    }
}
