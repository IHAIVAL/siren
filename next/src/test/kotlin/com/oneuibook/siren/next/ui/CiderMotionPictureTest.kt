package com.oneuibook.siren.next.ui

import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.PageFlow
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Shown
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.TileGrow
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Without
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/ALBUM_STUTTER_PLAN.md S2: a page on its way, and the one under it, is one picture that is moved. Nothing on them
 * moves by itself meanwhile, and nothing of what is seen changes as the picture gives way to the page and back.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionPictureTest : SmallMotionRig() {
    private val wide = 390.8f
    private val m get() = app.browse
    private fun tile(): LBox = nodes().first { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { ", " in it } &&
        n.boundsInRoot.let { it.width / dd in 120f..260f && it.left >= 0f && it.right / dd <= wide && it.top / dd > 200f && it.bottom / dd < 780f } }
        .boundsInRoot.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) }
    private fun same(what: String, a: Look, b: Look, but: LBox?) {
        var off = 0
        a.each { x, y, c -> if ((but == null || x < but.l - 1f || x > but.r + 1f || y < but.t - 1f || y > but.b + 1f) && SmallMotionRig.apart(c, b.at(x, y)) > 0) off++ }
        assertEquals("$what: px that differ", 0, off)
    }

    @Test fun aPageOnItsWayIsAPicture() {
        start(); settle(1500)
        nothingBreathes()
        m.prefs.edit().putBoolean(com.oneuibook.siren.next.browse.AlbumWash.PREF, false).commit()
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(1500)
        nothingChanges()
    }

    // home's glow holds from the tap on until home stands again, and under the player too
    private fun nothingBreathes() {
        // (the breath's own pause between two steps is real time, 40 ms)
        fun steps(): Int { val b = Composed.breaths; repeat(150) { Thread.sleep(2); frame() }; return Composed.breaths - b }
        fun breathes(): Boolean { val b = Composed.breaths; repeat(1000) { Thread.sleep(2); frame(2); if (Composed.breaths - b >= 2) return true }; return false }
        assertTrue("it breathes", breathes())
        val from = tile()
        press(from.cx to from.cy); frame(2)
        assertEquals("from the wait to the way's end and on", 0, steps())
        assertEquals(1, m.stack().size)
        act.onBackPressedDispatcher.onBackPressed(); frame()
        while (m.grow.move == null) frame()
        val b = Composed.breaths
        while (m.grow.move != null) { Thread.sleep(2); frame() }
        assertEquals("on the way back", 0, Composed.breaths - b)
        settle(900)
        assertTrue("home breathes again", breathes())
        motion.run(motion.open, 0.5f); frame(80)
        assertEquals("the player half over it", 0, steps())
        motion.run(motion.open, 0f); settle(900)
        assertTrue("and again", breathes())
    }

    // the page shown looks the same to a pixel as a picture (while the next is made ready) and as itself; so does the page that has come
    private fun nothingChanges() {
        val all = LBox(0f, 0f, wide, 960f)
        val before = look(all)
        val from = tile()
        press(from.cx to from.cy); frame()
        same("home, the album being made ready under it", look(all), before, from)
        var last = look(all); var n = 0
        while (m.grow.move == null) { frame(); assertTrue(n++ < 20) }
        while (m.grow.move != null) { last = look(all); frame(); assertTrue(n++ < 120) }
        val there = look(all)
        assertTrue("the last step: ${there.off(last)}", there.off(last) < 0.5f)
        settle(900)
        same("the album, at rest", look(all), there, null)
        m.back(); settle(1200)
        same("home again", look(all), before, null)
    }

    @Test fun whichPageIsAPicture() {
        val home = Shown(Tab.HOME, 0, null); val set = Shown(Tab.HOME, 1, Route.Settings("main"))
        val f = PageFlow(home, TileGrow())
        assertEquals(CompositingStrategy.Auto, f.picture(home))
        f.want(set)
        // (while it is made ready already: the pictures are made before the way starts)
        assertEquals(CompositingStrategy.Offscreen, f.picture(home)); assertEquals(CompositingStrategy.Offscreen, f.picture(set))
        try { Without.set(Without.PAGE_PICTURE, true); assertEquals(CompositingStrategy.Auto, f.picture(set)); assertEquals("page picture", Without.names()) }
        finally { Without.set(Without.PAGE_PICTURE, false) }
        f.want(home)
        assertEquals("turned back", CompositingStrategy.Auto, f.picture(home))
        f.peek(set)
        assertEquals("a finger swiping back", CompositingStrategy.Offscreen, f.picture(home))
    }
}
