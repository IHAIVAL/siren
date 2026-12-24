package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.SheetPull
import com.oneuibook.siren.next.browse.TAG_SHEET_HEAD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The sheet from below, by the player's ⋮ (docs/SMALL_MOTION_PLAN.md 3); it is the same one for every sheet of the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionSheetTest : SmallMotionRig() {
    /** The middle of the sheet's head, dp; null: no sheet. */
    private fun head(): Pair<Float, Float>? = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_SHEET_HEAD }?.let { (it.positionInRoot.x + it.size.width / 2f) / dd to (it.positionInRoot.y + it.size.height / 2f) / dd }
    private fun open(): Float { press(lay().more.cx to lay().more.cy); settle(900); return head()!!.second }

    @Test fun theSheet() {
        start()
        at(1f); settle(900)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(600)

        // it comes up on the spring: there in a quarter of a second, no way past its place
        press(lay().more.cx to lay().more.cy)
        val up = ArrayList<Float>(); repeat(60) { frame(); head()?.let { up += it.second } }
        val y = up.last()
        assertTrue("$up", up.zipWithNext().all { (a, b) -> b <= a + 0.05f } && up.min() >= y - 0.05f)
        val way = up.first() - y
        assertTrue("99 % in a quarter of a second: $up", up[33] - y < way * 0.01f)

        // pulled a little, slowly, and let go: it goes back, no way past
        down(head()!!); move(0f, 72f, 40)
        (head()!!.second - y).let { assertTrue("it follows the finger past the slop (16 dp here): $it", it in 53f..72f) }
        frame(15); up()
        val from = head()!!.second
        val back = ArrayList<Float>(); repeat(60) { frame(); back += head()!!.second }
        assertTrue("$from $back", back.first() <= from + 0.05f && back.zipWithNext().all { (a, b) -> b <= a + 0.05f } && back.min() >= y - 0.05f)
        assertEquals("in its place", y, back.last(), 0.5f)

        // far enough, but flicked back up: it stays
        down(head()!!); move(0f, 170f, 30); move(0f, -34f, 5); up(); settle(700)
        assertEquals("flicked up", y, head()!!.second, 0.5f)
        // far enough, and let rest there: it closes
        down(head()!!); move(0f, 130f, 30); frame(15); up(); settle(700)
        assertNull("past the line", head())

        // a short flick down closes it, at the finger's own speed and never slower at the start
        assertEquals("opened in the same place", y, open(), 0.5f)
        down(head()!!); frame(2); move(0f, 64f, 7); up()
        val gone = ArrayList<Float>(); while (gone.size < 90) { frame(); gone += (head() ?: break).second }
        assertTrue("$gone", gone.zipWithNext().all { (a, b) -> b >= a - 0.05f })
        assertTrue("on at the finger's speed (9 dp a frame): $gone", gone[1] - gone[0] > 6f)
        assertTrue("closed in ${gone.size} frames: $gone", gone.size < 30)

        // Back: gone in 213 ms, and what is under it takes touches again (⋮ of the same song opens it anew)
        assertEquals(y, open(), 0.5f)
        act.onBackPressedDispatcher.onBackPressed()
        val shut = ArrayList<Float>(); while (shut.size < 90) { frame(); shut += (head() ?: break).second }
        assertTrue("closed in ${shut.size} frames: $shut", shut.size in 25..30 && shut.zipWithNext().all { (a, b) -> b >= a - 0.05f })
        assertEquals("opened again at once", y, open(), 0.5f)
        back()

        // Back while it is still coming up: it slows, turns and goes down, with no jump
        press(lay().more.cx to lay().more.cy); frame(6)
        val mid = head()!!.second
        act.onBackPressedDispatcher.onBackPressed()
        val down = ArrayList<Float>(); while (down.size < 90) { frame(); down += (head() ?: break).second }
        assertTrue("from $mid: $down", (listOf(mid) + down).zipWithNext().all { (a, b) -> kotlin.math.abs(b - a) < 55f } && down.size < 40)
        val turn = down.indexOf(down.min())
        assertTrue("it turns once: $down", turn < 8 && down.drop(turn).zipWithNext().all { (a, b) -> b >= a - 0.05f })
        // and it opens again after all that
        assertEquals(y, open(), 0.5f)
        back(); assertNull(head())
    }

    @Test fun lettingGo() {
        // (dp down, the sheet's height, dp a second)
        assertTrue("a short flick", SheetPull.closes(64f, 600f, 800f))
        assertFalse("not a flick", SheetPull.closes(64f, 600f, 780f))
        assertTrue("past the line, at rest", SheetPull.closes(97f, 600f, 0f))
        assertFalse("short of it", SheetPull.closes(95f, 600f, 0f))
        assertTrue("a third of a small one", SheetPull.closes(61f, 180f, 0f))
        assertFalse("past the line, back up", SheetPull.closes(150f, 600f, -320f))
        assertTrue("past the line, hardly up", SheetPull.closes(150f, 600f, -200f))
    }
}
