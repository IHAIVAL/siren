package com.oneuibook.siren.next.ui

import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.PageFlow
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_BAR_BACK
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import kotlin.math.abs

/**
 * docs/ALBUM_STUTTER_PLAN.md S1 (user 12-24, the recording: an opening album was first seen 40 % on its way): a page's
 * way starts when the page is made and a frame has come on time, not while its first picture still holds the frames up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionStartTest : SmallMotionRig() {
    private val wide = 390.8f
    private val m get() = app.browse
    private fun pages(): List<LBox> = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BAR_BACK }.map { n -> n.boundsInRoot.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) } }
    private fun moving(): LBox? = pages().firstOrNull { abs(it.w - wide) > 0.01f || abs(it.l) > 0.01f }
    private fun tile(): LBox = nodes().first { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { ", " in it } &&
        n.boundsInRoot.let { it.width / dd in 120f..260f && it.left >= 0f && it.right / dd <= wide && it.top / dd > 200f && it.bottom / dd < 780f } }
        .boundsInRoot.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) }
    /** How far the page [p] is on its way out of the tile. */
    private fun share(p: LBox): Float { val r = m.grow.move!!.spot.at.right / dd; return (p.r - r) / (wide - r) }
    /** The next frame comes [ms] late: something held the thread up. */
    private fun late(ms: Long) { ShadowSystemClock.advanceBy(Duration.ofMillis(ms)); frame() }

    @Test fun theWayStartsWhenThePageIsReady() {
        start(); settle(1500)
        m.grow.clock = { SystemClock.uptimeNanos() }
        // (home's slowly breathing glow, the clip, the wave and the clock stand still for the pictures)
        m.prefs.edit().putBoolean(com.oneuibook.siren.next.browse.AlbumWash.PREF, false).commit()
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(900)
        heldUp(); neverInTime(); backWhileItWaits(); anotherWhileItWaits(); aTapWhileItWaits(); backWaitsToo()
    }

    private fun open(from: LBox) { press(from.cx to from.cy) }

    // one of the first frames after the tap is 60 ms late: the way is seen from its start all the same, and nothing is made on it
    private fun heldUp() = listOf(3, 1, 2, 4).forEach { slow ->
        val from = tile()
        open(from)
        var n = 0; var first: Float? = null; var made = 0
        while (first == null) {
            n++; if (n == slow) late(60) else frame()
            val p = moving()
            if (p != null && share(p) > 1e-4f) first = share(p) else made = Composed.pages
            assertTrue("it never starts", n < 30)
        }
        assertTrue("frame $slow late: first seen on its way at $first", first!! <= 0.02f)
        // (nor the first time, when its songs and its picture's colours are not known yet: they come in as it ends)
        n = 0
        while (true) { frame(); pages(); if (m.flow!!.still) break; assertEquals("frame $n: pages made on the way", made, Composed.pages); assertTrue(n++ < 120) }
        settle(600); assertEquals(1, m.stack().size); assertEquals(1, pages().size)
        m.back(); settle(1200); assertEquals(1, pages().size)
    }

    // the frames stay late: it goes a quarter of a second after the tap
    private fun neverInTime() {
        val from = tile()
        open(from); val t = SystemClock.uptimeMillis()
        var n = 0
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(40))
        while (m.grow.move == null) { frame(5); assertTrue("it never starts", n++ < 30) }
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        assertTrue("after ${SystemClock.uptimeMillis() - t} ms", SystemClock.uptimeMillis() - t in 240..330)
        settle(1200); m.back(); settle(1200)
    }

    /** The page's frames until all is at rest again: whether anything moved. */
    private fun moved(): Boolean { var any = false; repeat(90) { frame(); if (moving() != null) any = true }; settle(500); return any }

    // Back before it starts: nothing moves
    private fun backWhileItWaits() {
        val before = look(LBox(0f, 0f, wide, 960f))
        open(tile()); frame()
        assertEquals(1, m.stack().size); assertNull(m.grow.move)
        act.onBackPressedDispatcher.onBackPressed()
        assertFalse(moved())
        assertEquals(0, m.stack().size); assertEquals(1, pages().size); assertNull(m.grow.move)
        assertEquals("the window as before", 0f, look(LBox(0f, 0f, wide, 960f)).off(before), 0.02f)
        // and the same tile opens as ever
        open(tile()); assertTrue(moved()); assertEquals(1, m.stack().size); assertEquals(1, pages().size)
        m.back(); settle(1200)
    }

    // another page asked for before it starts: only that one comes
    private fun anotherWhileItWaits() {
        open(tile()); frame()
        val album = m.stack().single()
        m.back(); m.open(Route.Settings("main"))
        frame()
        assertTrue(moved())
        assertEquals(listOf<Route>(Route.Settings("main")), m.stack()); assertEquals(1, pages().size)
        assertTrue(album is Route.Detail)
        m.back(); settle(1200); assertEquals(1, pages().size)
    }

    // a second tap while the page asked for by the first is made ready opens no other
    private fun aTapWhileItWaits() {
        val from = tile()
        open(from); val album = m.stack().single()
        frame(); touchTwice(from)
        settle(1500)
        assertEquals(listOf(album), m.stack()); assertEquals(1, pages().size)
        m.back(); settle(1200)
    }
    private fun touchTwice(from: LBox) { down(from.cx to from.cy); ShadowSystemClock.advanceBy(Duration.ofMillis(30)); up() }

    // the way back waits for the page under it as well
    private fun backWaitsToo() {
        val from = tile()
        open(from); settle(1500)
        for (slow in 1..4) {
            act.onBackPressedDispatcher.onBackPressed()
            var n = 0; var first: Float? = null
            while (first == null) {
                n++; if (n == slow) late(60) else frame()
                moving()?.let { p -> if (1f - share(p) > 1e-4f) first = 1f - share(p) }
                assertTrue("it never starts", n < 30)
            }
            assertTrue("frame $slow late: first seen on its way back at $first", first!! <= 0.02f)
            settle(1200); assertEquals(0, m.stack().size); assertEquals(1, pages().size)
            open(tile()); settle(1500)
        }
        m.back(); settle(1200)
    }

    @Test fun aFrameOnTime() {
        fun on(gap: Double, before: Double, hz: Float) = PageFlow.onTime((gap * 1e6).toLong(), (before * 1e6).toLong(), hz)
        assertTrue(on(8.3, 0.0, 120f)); assertFalse(on(16.7, 0.0, 120f)); assertFalse(on(60.0, 0.0, 120f)); assertTrue(on(16.7, 0.0, 60f))
        // (a display that has slowed down for the moment: even frames are on time, though not two late ones)
        assertTrue(on(16.7, 16.6, 120f)); assertFalse(on(50.0, 50.0, 120f)); assertFalse(on(16.7, 24.9, 120f))
    }
}
