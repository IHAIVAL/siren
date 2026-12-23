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
        for (w in listOf("곡 12", "가수", "앨범", "keep12") + words) assertFalse("nothing of the song: $w", r.contains(w))
    }
}
