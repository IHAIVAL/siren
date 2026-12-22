package com.oneuibook.siren.next.browse

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.oneuibook.siren.next.ui.BehaviourRig
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Search speed plan R8: on the search tab of the whole app, the keyboard on its way up does not
 * compose the page's frame or the bottom bar again; the bar stands over the keyboard and the page's foot leaves room.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class SearchStillTest : BehaviourRig() {
    private fun find(tag: String): SemanticsNode? = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

    /** The keyboard [px] tall over the window's foot. */
    private fun keyboard(px: Int) {
        val v = act.window.decorView
        val now = ViewCompat.getRootWindowInsets(v)
        val b = if (now != null) WindowInsetsCompat.Builder(now) else WindowInsetsCompat.Builder()
        ViewCompat.dispatchApplyWindowInsets(v, b.setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px)).setVisible(WindowInsetsCompat.Type.ime(), px > 0).build())
        Frames.run(16)
    }

    @Test fun theKeyboardLeavesThePageBe() {
        boot(411f, 891f)
        app.browse.select(Tab.SEARCH)
        settle(1500)
        val field = find(Dock.TAG_SEARCH_FIELD)
        assertTrue("the field has the focus", field?.config?.getOrNull(SemanticsProperties.Focused) == true)
        val at = field!!.boundsInRoot.top

        val pages = Composed.pages
        val bars = Composed.bars
        for (i in 1..12) keyboard(80 * i)
        settle(100)
        val up = at - find(Dock.TAG_SEARCH_FIELD)!!.boundsInRoot.top
        assertTrue("the bar went up with the keyboard: $up", up in 700f..960f)
        assertEquals("page frames composed on the keyboard's way up", 0, Composed.pages - pages)
        assertEquals("bottom bars composed on the keyboard's way up", 0, Composed.bars - bars)

        keyboard(0)
        settle(100)
        assertEquals("back down with it", at, find(Dock.TAG_SEARCH_FIELD)!!.boundsInRoot.top, 1f)
    }
}
