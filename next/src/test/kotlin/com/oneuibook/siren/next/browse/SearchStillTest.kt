package com.oneuibook.siren.next.browse

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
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
 * Search speed plan R8, R10: on the search tab of the whole app, neither the keyboard on its way up nor a letter typed
 * composes the page's frame or the bottom bar again; the bar stands over the keyboard and the page's foot leaves room.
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

    @Test fun theKeyboardAndTheLettersLeaveThePageBe() {
        boot(411f, 891f)
        // (paused: while a song plays the music bar's time moves the bar on four times a second, whatever is typed)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        // (the user's phone 12-22, 38 of 120 frames dropped: the keyboard comes up while the pill still turns into the
        // field, which made the whole bar again on every frame of its 280 ms; the checks below begin after it)
        settle(600)
        val before = Composed.bars
        app.browse.select(Tab.SEARCH)
        for (i in 1..20) keyboard(48 * i)
        assertTrue("bottom bars composed as search opens with the keyboard: ${Composed.bars - before}", Composed.bars - before in 1..4)
        assertTrue("the morph went on: the field shows", find(Dock.TAG_SEARCH_FIELD) != null)
        keyboard(0)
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

        for (q in listOf("a", "am", "amb", "ambe", "amber")) {
            val p = Composed.pages
            val b = Composed.bars
            find(Dock.TAG_SEARCH_FIELD)!!.config.getOrNull(SemanticsActions.SetText)!!.action!!.invoke(AnnotatedString(q))
            Frames.run(64)
            assertEquals(q, app.browse.search.text)
            assertEquals("page frames composed for \"$q\"", 0, Composed.pages - p)
            assertEquals("bottom bars composed for \"$q\"", 0, Composed.bars - b)
        }

        keyboard(0)
        settle(100)
        assertEquals("back down with it", at, find(Dock.TAG_SEARCH_FIELD)!!.boundsInRoot.top, 1f)
    }
}
