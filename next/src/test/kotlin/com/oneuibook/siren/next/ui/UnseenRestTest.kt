package com.oneuibook.siren.next.ui

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 12-25 (battery): the shut player stays made under the window's foot (it opens at once that way), and a song playing on asked
 * for a frame at every refresh of the screen for its bar, its wave and its lyric line there, on the home page and everywhere
 * else in the app. What nobody can see does not move.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UnseenRestTest : PlayerRig() {
    /** Of [frames] frames at 120 a second, how many something changed in; each takes its time of the wall's clock too (delays go by it). */
    private fun changed(frames: Int): Int {
        var hit = false
        var n = 0
        val h = Snapshot.registerApplyObserver { set, _ -> if (set.isNotEmpty()) hit = true }
        try { repeat(frames) { hit = false; step(); Thread.sleep(7); if (hit) n++ } } finally { h.dispose() }
        return n
    }

    private fun shut() { motion.run(motion.open, 0f); settle(200); assertEquals(0f, motion.open.value, 0f) }
    private fun texts(): List<String> = all(root(act.window.decorView)!!.semanticsOwner.rootSemanticsNode)
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theShutPlayerAsksForNoFrames() {
        drawn = false
        open(12, 391f, 960f, 2.5f)
        // (a title that flows through its row, too)
        app.store.update { it.copy(track = it.track!!.copy(title = "A title far longer than the row it has to stand in, so that it flows")) }
        settle(60)
        val open = changed(240)
        assertTrue("open, the bar and the line move with every frame: $open", open > 230)
        shut()
        val rest = changed(360)
        assertTrue("shut, in 3 s: $rest frames", rest <= 12)
        // coming back, the time is right from the first frame it is seen in
        repeat(5000) { step() }
        val at = app.store.value.playback.let { p -> { p.positionAt(android.os.SystemClock.elapsedRealtime()) / 1000 } }
        fun clock(s: Long) = "%d:%02d".format(s / 60, s % 60)
        motion.run(motion.open, 1f)
        var n = 0
        while (motion.open.value <= 0f && n++ < 20) step()
        step()
        assertTrue("${clock(at())} in ${texts()}", texts().any { it == clock(at()) || it == clock(at() - 1) })
        settle(120)
        val again = changed(240)
        assertTrue("open again it moves as before: $again", again > 230)
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun underTheWholeSheetTheBlockRests() {
        drawn = false
        open(12, 391f, 960f, 2.5f)
        motion.run(motion.sheet, 1f); settle(200)
        val half = changed(240)
        motion.run(motion.tall, 1f); settle(200)
        val whole = changed(240)
        assertTrue("half up, the block over it moves on: $half", half > 230)
        assertTrue("under the whole sheet: $whole", whole <= 8)
        motion.run(motion.tall, 0f); settle(200)
        val again = changed(240)
        assertTrue("half up again: $again", again > 230)
    }
}
