package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.look.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * docs/CIDER_MOTION_PLAN.md §7 step 3 (frame record of 3.13.0: the poured cover page blurred 13 times in 45 s on the main
 * thread, the stage up to 15.8 ms): one blur for a cover at a place, made while nothing moves. The real player, every
 * frame of its movements drawn, the blurs counted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PouredAheadTest : PlayerRig() {
    private val said = StringBuilder()

    /** Blurs made while [what] ran, each of its frames drawn. */
    private fun blurs(what: String, frames: Int = 70, run: () -> Unit): Int {
        val before = Stage.pouredMade.get()
        run()
        repeat(frames) { step(); draw() }
        settle(60)
        return (Stage.pouredMade.get() - before).also {
            said.append(what).append(": ").append(it).append('\n')
            File("build/outputs").mkdirs()
            File("build/outputs/poured_$name.txt").writeText(said.toString())
        }
    }
    private var name = ""

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theCoverScreen() {
        name = "cover"
        open(44, 391f, 960f, 2.5f)
        val ways = listOf(
            blurs("lyrics open") { motion.toggleLyrics() }, blurs("lyrics close") { motion.toggleLyrics() },
            blurs("lyrics open 2") { motion.toggleLyrics() },
            blurs("queue up") { motion.toggleSheet() }, blurs("queue down") { motion.toggleSheet() },
            blurs("player down") { motion.run(motion.open, 0f) }, blurs("player up") { motion.run(motion.open, 1f) },
            blurs("lyrics close 2") { motion.toggleLyrics() })
        assertEquals("nothing is blurred while it moves\n$said", 0, ways.sum())
    }

    @Config(sdk = [35], qualifiers = "ko-w933dp-h704dp-320dpi")
    @Test fun theSplitAndTheWholeWindow() {
        name = "split"
        open(44, 933f, 704f, 2f)
        val ways = listOf(
            blurs("lyrics open") { motion.toggleLyrics() },
            blurs("to the whole window") { motion.run(motion.expand, 1f) }, blurs("back to the split") { motion.run(motion.expand, 0f) },
            blurs("lyrics close") { motion.toggleLyrics() })
        assertEquals("nothing is blurred while it moves\n$said", 0, ways.sum())
    }
}
