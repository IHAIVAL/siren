package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.PageFoot
import com.oneuibook.siren.next.browse.TAG_FOOT_BACK
import com.oneuibook.siren.next.browse.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * [com.oneuibook.siren.next.browse.PageFootTest]'s rule in the whole app, with its own home and its own bar: the page's
 * foot goes with the pill as the bar draws it, on every frame of the fold and of the keyboard's way up, on the phone, in
 * the 폴드 울트라 split and on the tablet; and nothing of the list is left in the gap under the pill.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1400dp-h1400dp-xhdpi")
class PageFootShellTest : BehaviourRig() {
    /** The backing's top edge over the window's foot, dp. */
    private fun edge(): Float = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_FOOT_BACK }.let { h - it.boundsInRoot.top / density() }
    private fun density() = act.resources.displayMetrics.density
    /** The pill's. */
    private fun pillTop(): Float = h - Dock.drawn!!.pill.t

    private fun follows(what: String) {
        shot().recycle()
        assertEquals("$what: the backing begins ${PageFoot.CLEAR_IN}dp under the pill's top", pillTop() - PageFoot.CLEAR_IN, edge(), 1f)
    }

    /** No edge of a card, a cover or a letter in the gap under the pill, over the pages' [w] dp. */
    private fun gapIsPlain(what: String, w: Float) {
        val b = shot()
        File("build/outputs/ui-screens").apply { mkdirs() }.resolve("foot_${what.replace(' ', '_')}.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        // (along one row near the window's foot, 2dp to the next: the bar's own soft shadow and the page's wash change by
        // little there, a letter's or a cover's edge by much)
        val y = ((h - 4f) * density()).toInt()
        fun grey(x: Float) = b.getPixel((x * density()).toInt(), y).let { ((it shr 16 and 255) + (it shr 8 and 255) + (it and 255)) / 3 }
        val worst = (2 until (w / 2f).toInt() - 2).maxOf { kotlin.math.abs(grey(it * 2f) - grey(it * 2f + 2f)) }
        assertTrue("$what: something stands out by $worst in the gap under the pill", worst <= 6)
    }

    private fun keyboard(px: Int) {
        val v = act.window.decorView
        val now = ViewCompat.getRootWindowInsets(v)
        val b = if (now != null) WindowInsetsCompat.Builder(now) else WindowInsetsCompat.Builder()
        ViewCompat.dispatchApplyWindowInsets(v, b.setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px)).setVisible(WindowInsetsCompat.Type.ime(), px > 0).build())
        Frames.run(16)
    }

    @Test fun thePagesFootGoesWithTheBar() {
        boot(411f, 891f)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        settle(300)
        follows("phone, open")
        val open = pillTop()
        gapIsPlain("phone open", 411f)

        // the list scrolled: the bar folds, and the page's edge is at the pill's on every frame of it
        press(200f, 600f, 200f, 400f, steps = 2).let { t ->
            var between = 0
            repeat(30) {
                Frames.run(16)
                follows("phone, folding, frame $it")
                if (pillTop() < open - 1f && pillTop() > open - Dock.TABS_H + Dock.FOLD_BTN + 1f) between++
            }
            assertTrue("the fold was seen on its way ($between frames)", between >= 5)
            cancel(t, 200f, 400f)
        }
        assertEquals("folded", open - Dock.TABS_H + Dock.FOLD_BTN, pillTop(), 0.5f)
        gapIsPlain("phone folded", 411f)

        // search: over the keyboard, without composing the page or the bar
        app.browse.select(Tab.SEARCH)
        settle(1200)
        val rest = edge()
        val pages = Composed.pages
        // (the navigation inset, which the keyboard's height takes in)
        val nav = h - Dock.drawn!!.pill.b - Dock.RAISE
        for (i in 1..8) {
            keyboard((40 * i * density()).toInt())
            shot().recycle()
            val up = (40f * i - nav).coerceAtLeast(0f)
            assertEquals("keyboard ${40 * i}dp up", rest + up, edge(), 1f)
        }
        assertEquals("page frames composed for it", 0, Composed.pages - pages)
        keyboard(0)
        app.browse.closeSearch()

        // the 폴드 울트라 split, the player beside the pages
        device("fold_ultra", 872f, 750f)
        app.browse.select(Tab.HOME)
        resize(750f, 872f)
        at(open = 1f)
        follows("split")
        // (less the round corner the split's black band has at the pages' foot)
        gapIsPlain("fold ultra split", (lay().pages?.w ?: error("no pages beside the player")) - com.oneuibook.siren.next.layout.Layout.SPLIT_R - 2f)

        // the tablet's row, as wide as the window
        device("tablet", 1400f, 876f)
        at(open = 0f)
        resize(1400f, 876f)
        // (12-28: the page ends over the row, whose place it leaves; there is no backing, and nothing to back)
        assertTrue("nothing backs the row", nodes().none { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_FOOT_BACK })
        gapIsPlain("tablet row", 1400f)
    }
}
