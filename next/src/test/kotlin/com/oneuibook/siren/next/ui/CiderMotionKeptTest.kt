package com.oneuibook.siren.next.ui

import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.look.Without
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/STUTTER_ROUND3_PLAN.md U2, U3 (3.18.0's frame record): the pictures of the player's way are there before it, and stay
 * until it starts. A finger that dragged the music bar up had them made, let go of and made again on its first step (11
 * refreshes missed in a row); closing found the pages under the player never drawn and waited its whole tenth of a second.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionKeptTest : SmallMotionRig() {
    private val window = LBox(0f, 0f, 391f, 960f)
    private lateinit var bar: Pair<Float, Float>
    private fun open() = motion.open.value

    /** Home's own heading, also where nobody is told of it. */
    private fun heading(): LayoutInfo? {
        fun any(n: SemanticsNode): SemanticsNode? = if (n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.endsWith("오늘의 추천") } == true) n else n.children.firstNotNullOfOrNull(::any)
        nodes()
        return any(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)?.layoutInfo
    }
    /** The pages are drawn, as one picture. */
    private fun pictured(): Boolean {
        fun apart(layer: Any): Boolean = layer.javaClass.declaredFields.filter { it.type == GraphicsLayer::class.java }
            .any { it.isAccessible = true; (it.get(layer) as GraphicsLayer?)?.compositingStrategy == CompositingStrategy.Offscreen }
        var at = heading() ?: return false
        if (!at.isPlaced) return false
        while (true) { if (at.getModifierInfo().any { i -> i.extra?.let(::apart) == true }) return true; at = at.parentInfo ?: return false }
    }
    private fun rests() { repeat(30) { settle(100); Thread.sleep(5) } }

    @Test fun thePicturesAreThereBeforeTheWay() {
        start(); Moving.clock = { android.os.SystemClock.uptimeMillis() }; settle(1500)
        app.browse.prefs.edit().putBoolean(com.oneuibook.siren.next.browse.AlbumWash.PREF, false).commit()
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(1500)
        look(window)
        bar = Dock.drawn!!.mini!!.let { it.cx to it.cy }
        try { aFingerThatWaits(); aFingerThatGoesAway(); underTheOpenPlayer(); leftOut() } finally { Moving.clearForTest() }
    }

    // down on the music bar, held for a third of a second, then up with the player
    private fun aFingerThatWaits() {
        assertFalse(pictured())
        down(bar); frame(2)
        repeat(40) { i -> assertTrue("held, frame $i", pictured()); frame() }
        assertFalse("the player itself is back under the window's foot: a finger beside this one has the pages", motion.ahead)
        var n = 0
        move(0f, -200f, 20) { assertTrue("dragged, step ${n++}, ${open()}", pictured()) }
        assertTrue("${open()}", open() in 0.1f..0.5f)
        up(); settle(1500)
        motion.run(motion.open, 0f); settle(1500)
        assertEquals(0f, open(), 0f); assertFalse("shut, the pages are their own again", pictured())
    }

    // lifted without a way (a finger to the side, too short for the next song): they go soon after
    private fun aFingerThatGoesAway() {
        down(bar); frame(30); move(25f, 0f, 5); up()
        assertEquals(0f, motion.open.targetValue, 0f)
        frame(20); assertTrue("a moment longer", pictured())
        frame(40); assertFalse("then they are let go of", pictured()); assertFalse(motion.pictured)
        // (another finger takes them on)
        down(bar); frame(10); move(25f, 0f, 5); up(); frame(20); down(bar); frame(60)
        assertTrue("held again", pictured())
        up(); settle(1500); assertEquals("that was a tap", 1f, open(), 0f)
        motion.run(motion.open, 0f); settle(1500)
    }

    private fun underTheOpenPlayer() {
        press(bar); settle(600)
        assertEquals(1f, open(), 0f)
        assertFalse("not before all rests", heading()!!.isPlaced)
        rests()
        assertTrue("made while nothing moves", pictured())
        assertTrue("nobody is told of them", nodes().none { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.endsWith("오늘의 추천") } == true })
        val there = look(window)
        motion.run(motion.open, 0f)
        while (open() == 1f) { frame(); assertTrue(pictured()) }
        while (open() > 0f) { assertTrue("on its way down, ${open()}", pictured()); frame() }
        settle(600); assertFalse(pictured())
        // (nothing of them is let through)
        try {
            Without.set(Without.PAGE_UNDER, true)
            press(bar); settle(600); rests()
            assertEquals("the open player looks as without them", 0f, look(window).off(there), 0f)
        } finally { Without.set(Without.PAGE_UNDER, false) }
        // pulled down a little and let go: they are made again at the next rest
        rests(); assertTrue(pictured())
        motion.drag(motion.open, -0.05f); frame(2); motion.release(motion.open, 0f); settle(600)
        assertEquals(1f, open(), 0f); rests(); assertTrue(pictured())
        motion.run(motion.open, 0f); settle(1500)
    }

    private fun leftOut() {
        try {
            Without.set(Without.PAGE_UNDER, true); press(bar); settle(600); rests()
            assertEquals("the pages are not even made", null, heading())
        } finally { Without.set(Without.PAGE_UNDER, false) }
        motion.run(motion.open, 0f); settle(1500)
        try {
            Without.set(Without.AHEAD, true); down(bar); frame(10); assertFalse(pictured()); taken(); settle(300)
        } finally { Without.set(Without.AHEAD, false) }
    }
}
