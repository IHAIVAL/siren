package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The popover out of the player's output button: how it leaves (docs/SMALL_MOTION_PLAN.md 2). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionMenuTest : SmallMotionRig() {
    /** How much smaller than itself the card is drawn (1 whole), by one of its rows; null: not there. */
    private var whole = 0f
    private var rowText = R.string.open_spotify_app
    private fun row() = nodes().lastOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == str(rowText) } == true }
    private fun scale(): Float? = row()?.let { n -> n.boundsInRoot.height / n.size.height }

    private lateinit var under: Look
    private lateinit var full: Look
    private lateinit var spot: LBox
    /** How much of the card is seen where [spot] is: 0 the player alone, 1 the card as it stands open. */
    private fun seen(): Float = look(spot).off(under) / full.off(under)

    @Test fun thePopover() {
        start()
        at(1f); settle(900)
        // (the song stands still: nothing under the card moves by itself)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(900)
        val dev = lay().strip.let { it.r - 28f to it.cy }
        val out = lay().cover.let { it.cx - 60f to it.t + 70f }
        val shuffle = textAt(str(R.string.a11y_shuffle))!!

        press(dev); settle(900)
        val r = row()!!.boundsInRoot
        spot = LBox(r.left / dd, r.top / dd - 4f, r.left / dd + 60f, r.bottom / dd + 4f)
        full = look(spot)
        back(); settle(600); assertNull(row())
        under = look(spot)

        // it opens as it did: from nine tenths, no way past its size, whole within 300 ms
        press(dev); frame()
        val up = ArrayList<Float>(); repeat(45) { scale()?.let { up += it }; frame() }
        assertTrue("$up", up.first() in 0.899f..0.93f && up.zipWithNext().all { (a, b) -> b >= a - 1e-3f } && up.max() < 1.001f)
        assertTrue("whole by 300 ms: $up", up[37] > 0.998f)

        // it leaves where it stands as the finger goes down beside it: gone in 150 ms, never more than a hundredth
        // smaller, never more of it again
        down(out)
        val gone = ArrayList<Pair<Float, Float>>()
        while (gone.size < 60) { frame(); gone += (scale() ?: break) to seen() }
        assertTrue("gone after ${gone.size} frames", gone.size in 17..21)
        assertTrue("$gone", gone.all { it.first > 0.9885f } && gone.map { it.second }.zipWithNext().all { (a, b) -> b <= a + 0.01f })
        assertTrue("quick at first: $gone", gone[4].second < 0.55f)
        up()

        // broken off on its way in, it leaves from there: no jump
        press(dev); frame(8)
        val (s0, a0) = scale()!! to seen()
        assertTrue("on its way: $s0 $a0", s0 in 0.92f..0.99f && a0 > 0.2f)
        down(out)
        val off = ArrayList<Pair<Float, Float>>()
        while (off.size < 60) { frame(); off += (scale() ?: break) to seen() }
        // (the frame that learns of it still has the last step in)
        assertTrue("no jump: $s0 $a0, then $off", off[0].first > s0 - 0.001f && off[0].second in a0..a0 + 0.12f && off.all { it.first in off[0].first - 0.0105f..off[0].first + 0.001f })
        assertTrue("$off", off.map { it.second }.zipWithNext().all { (a, b) -> b <= a + 0.01f })
        up()
        settle(600); assertNull(row())

        // what is under it takes a tap from the moment it starts to leave
        press(dev); settle(900)
        press(out); frame(3)
        assertNotNull("still leaving", row())
        val was = app.store.value.shuffle
        press(shuffle); settle(600)
        assertEquals("shuffle was pressed", !was, app.store.value.shuffle)
        assertNull(row())

        // the same button while it leaves: that one comes back from where it is (by the quality line, whose popover is
        // there at the tap; the output's asks for the speakers first)
        rowText = R.string.snd_system
        val quality = nodes().last { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { app.getString(R.string.quality_remote, "Living room TV") in it } == true }
            .boundsInRoot.center.let { it.x / dd to it.y / dd }
        press(quality); settle(900)
        val q = row()!!.boundsInRoot
        spot = LBox(q.left / dd, q.top / dd - 4f, q.left / dd + 60f, q.bottom / dd + 4f)
        full = look(spot); back(); settle(600); under = look(spot)
        press(quality); settle(900)
        down(out); frame(2); up(); frame(2)
        var last = scale()!! to seen()
        down(quality); repeat(4) { frame(); last = scale()!! to seen() }; up()
        var least = last.second
        repeat(40) {
            frame()
            val now = scale()!! to seen()
            assertTrue("frame $it: $last, then $now", abs(now.first - last.first) < 0.004f && abs(now.second - last.second) < 0.3f)
            least = minOf(least, now.second); last = now
        }
        assertTrue("it never went: $least", least > 0.02f)
        assertTrue("whole again: $last", last.first > 0.999f && last.second > 0.97f)
    }
}
