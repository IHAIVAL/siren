@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class, androidx.compose.runtime.InternalComposeApi::class)

package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/ALBUM_STUTTER_PLAN.md S6: the pages under the player standing open over all of the window stay made, so that nothing of
 * them is made again on its way down. They were thrown away there: about 1,300 composables in the first four frames of every
 * closing. Nobody sees, reads or touches them there, and Back is the player's.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionBeneathTest : SmallMotionRig() {
    private var made = 0
    private var on = false

    /** What each of the next [n] frames composed, laid out too. */
    private fun frames(n: Int): List<Int> = List(n) { made = 0; on = true; frame(); nodes(); on = false; made }

    /** Until what waits for a rest has been done: that goes by the clock on the wall. */
    private fun rest() = repeat(30) { settle(100); Thread.sleep(50) }

    /** Whether a field has the keys, also where nobody sees it. */
    private fun focused(): Boolean {
        fun any(n: SemanticsNode): Boolean = n.config.getOrNull(SemanticsProperties.Focused) == true && n.config.contains(SemanticsProperties.EditableText) || n.children.any(::any)
        nodes()
        return any(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
    }

    @Test fun nothingOfThePagesIsMadeAgain() {
        start(); settle(1500)
        look(Box(0f, 0f, 391f, 960f))
        val bar = Dock.drawn!!.mini!!
        val m = app.browse
        val home = nodes().size
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = on
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { made++ }
            override fun traceEventEnd() {}
        })
        // an album under it, and its Back
        m.open(Route.Detail(BrowseItem("album", "under", "spotify:album:under", "Under")))
        settle(1500)
        val stack = m.stack().size
        assertEquals(1, stack)

        press(bar.cx to bar.cy)
        frames(70); rest()
        assertEquals(1f, motion.open.value)
        assertTrue("the page under it stays", m.flow!!.beneath)
        // what plays goes on without them: not the bar's line of time, nor the next song's colours, before all is at rest
        app.store.update { it.copy(playback = it.playback.copy(playing = true)) }; rest()
        val bars = Composed.bars
        settle(1000)
        assertEquals("the bar is not made for the time going on", bars, Composed.bars)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; rest()

        act.onBackPressedDispatcher.onBackPressed()
        val down = frames(70)
        assertEquals("Back is the player's", 0f, motion.open.targetValue)
        assertEquals("not the page's under it", stack, m.stack().size)
        assertTrue("the first frames of the way down compose next to nothing: ${down.take(8)}", down.take(8).sum() <= 120)
        assertEquals(0f, motion.open.value)
        settle(300)
        assertTrue(!m.flow!!.beneath)
        act.onBackPressedDispatcher.onBackPressed(); settle(900)
        assertEquals("and Back is the page's again", 0, m.stack().size)
        assertEquals(Tab.HOME, m.tab)
        assertTrue("home as before: $home, ${nodes().size}", nodes().size >= home / 2)

        // the search field gives the keys away, and has them again with the next touch only (user 2027-01-02)
        m.select(Tab.SEARCH); settle(900)
        assertTrue("typed in", focused())
        motion.run(motion.open, 1f); settle(1500)
        assertTrue("not under the player", !focused())
        motion.run(motion.open, 0f); settle(1500)
        assertTrue("not typed in by itself", !focused())
    }
}
