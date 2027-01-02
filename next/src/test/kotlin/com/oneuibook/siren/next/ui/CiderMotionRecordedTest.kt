package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.look.Trial
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/STUTTER_ROUND5_PLAN.md §10-4: what is drawn anew, frame by frame, of the parts whose letters throw a blurred shadow (the face
 * off): each time one is, its blur is made again. The strip was on every frame of the lyrics' way, for its place alone; the
 * plateau's rows are not while only the bar's wave and the quality's rainbow move.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CiderMotionRecordedTest : PlayerRig() {
    /** The strip and the plateau of the cover screen, px. */
    private val strip = "938x180"; private val plateau = "938x550"

    @After fun back() = Trial.set(emptySet())

    /** In [n] frames, how often each was drawn anew. */
    private fun anew(n: Int): Map<String, Int> {
        val times = HashMap<String, Int>()
        repeat(n) {
            step(); Thread.sleep(2)
            val seen = RecordedLayers.of(act.window.decorView)
            assertTrue("the layers are found: ${seen.layers}", seen.layers > 20)
            draw()
            for (s in seen.anew().toSet()) times.merge(s, 1, Int::plus)
        }
        return times
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun whatThrowsAShadowIsDrawnAnewOnlyWhereItIsAnother() {
        drawn = false
        open(40, 391f, 960f, 2.5f, at = 20 * 60_000L + 2_000, ms = 40 * 60_000L)
        rest(); anew(4)
        val still = anew(60)
        assertTrue("something moves by itself: $still", still.values.any { it >= 55 })
        assertEquals("the rows under the moving wave: $still", 0, (still[plateau] ?: 0) + (still[strip] ?: 0))
        for (old in listOf(false, true)) {
            Trial.set(if (old) setOf(Trial.STRIP_AGAIN) else emptySet())
            rest(); anew(4)
            for (way in listOf("open", "close")) {
                motion.toggleLyrics()
                val m = anew(40)
                assertTrue("lyrics $way: the plateau's rows do move, $m", (m[plateau] ?: 0) > 20)
                // (as it was, too: so it is this strip that is looked at)
                if (old) assertTrue("lyrics $way, the strip as in 3.22.0: $m", (m[strip] ?: 0) > 20)
                else assertTrue("lyrics $way, the strip: $m", (m[strip] ?: 0) <= 2)
                rest()
            }
        }
    }
}
