package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.ci.FrameStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 3.15.0: the real player's movements reach the frame record by name, and nothing of the song is in it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlayerMovesTest : PlayerRig() {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun everyMovementIsNamed() {
        drawn = false
        open(12, 391f, 960f, 2.5f)
        FrameStats.report(true)
        fun way(run: () -> Unit) { run(); settle(80) }
        way { motion.toggleLyrics() }; way { motion.toggleSheet() }; way { motion.toggleSheet() }; way { motion.toggleLyrics() }
        way { motion.toggleLyrics() }; way { motion.toggleLyrics() }
        way { motion.drag(motion.open, -0.2f); motion.drag(motion.open, -0.2f); motion.release(motion.open, -3f) }
        way { motion.run(motion.open, 1f) }
        val r = FrameStats.report(true)
        val names = r.lines().filter { it.contains(" | line pictures ") }.map { it.trim().substringBefore(":") }
        assertEquals(listOf("lyrics open x2", "panel up x1", "panel down x1", "lyrics close x2", "player by finger x1", "player close x1", "player open x1"), names)
        // (docs/PLAYER_STUTTER_PLAN.md T0: from rest, how long after the tap it started; let go by a finger, there is no tap)
        fun line(name: String) = r.lines().first { it.startsWith("  $name x") }
        for (n in listOf("lyrics open", "panel up", "player open")) org.junit.Assert.assertTrue(line(n), " | tap to start median " in line(n))
        for (n in listOf("player by finger", "player close")) assertFalse(line(n), "tap to start" in line(n))
        for (w in listOf("곡 12", "가수", "앨범", "keep12") + words) assertFalse("nothing of the song: $w", r.contains(w))
    }

    /** The player goes on without each thing a record can be taken without (look/Without), and the record names it. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun withoutEachInTurn() {
        drawn = true
        open(12, 391f, 960f, 2.5f)
        FrameStats.report(true)
        try {
            for (w in com.oneuibook.siren.next.look.Without.entries) {
                com.oneuibook.siren.next.ci.LyricsProbe.without(w, true)
                motion.toggleLyrics(); settle(50); motion.toggleLyrics(); settle(50)
                com.oneuibook.siren.next.ci.LyricsProbe.without(w, false)
            }
            val r = FrameStats.report(true)
            for (w in com.oneuibook.siren.next.look.Without.entries.map { it.note }) for (m in listOf("lyrics open", "lyrics close"))
                org.junit.Assert.assertTrue("$m, $w: $r", r.contains("  $m, without $w x1: "))
        } finally { com.oneuibook.siren.next.ci.LyricsProbe.withAll() }
    }
}
