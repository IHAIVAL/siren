package com.oneuibook.siren.next.ui

import androidx.activity.BackEventCompat
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Grow
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.TAG_BAR_BACK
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

/**
 * An album opened from its tile (user 12-23 "앨범 여는 애니메이션", docs/CIDER_MOTION_PLAN.md 8-2), frame by frame: the page
 * grows out of the tile to the whole pane while home stands still behind it, and Back takes it into the tile again.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionAlbumTest : SmallMotionRig() {
    private val window = LBox(0f, 0f, 390.8f, 960f)
    /** The window's width, dp (its pixels are whole). */
    private val wide = 390.8f
    private val m get() = app.browse
    private fun dp(r: Rect) = LBox(r.left / dd, r.top / dd, r.right / dd, r.bottom / dd)
    private fun says(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    /** Every page on the screen, where its whole background is drawn (dp; under a page on its way: larger than what is seen of it). */
    private fun pages(): List<LBox> = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BAR_BACK }.map { dp(it.boundsInRoot) }
    /** The page that is not in its place; null when none is. */
    private fun moving(): LBox? = pages().firstOrNull { abs(it.w - window.w) > 0.01f || abs(it.l) > 0.01f }
    /** A tile of home with the words on its picture, well in sight. */
    private fun tile(): LBox = nodes().first { n -> says(n).any { ", " in it } && n.boundsInRoot.let { dp(it) }.let { it.w in 120f..260f && it.l >= 0f && it.r <= wide && it.t > 200f && it.b < 780f } }
        .let { dp(it.boundsInRoot) }

    /** (one activity a class: Compose's clock stays with the first) */
    @Test fun anAlbumOpensOutOfItsTile() { still(); outAndBack(); aBackOnTheWay(); aFingerSwipingBack(); otherWays(); aTileThatIsGone() }

    private fun still() {
        start(); settle(1500)
        // (home's slowly breathing glow, the clip, the wave and the clock stand still for the pictures)
        m.prefs.edit().putBoolean(com.oneuibook.siren.next.browse.AlbumWash.PREF, false).commit()
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(1500)
    }

    /** What is seen of the page [p] on its way out of [from]. */
    private fun box(p: LBox, from: LBox): LBox {
        val q = (p.r - from.r) / (window.r - from.r)
        return Grow.box(Rect(from.l, from.t, from.r, from.b), 0f, window.w, window.h, q).at.let { LBox(it.left, it.top, it.right, it.bottom) }
    }
    private fun same(what: String, a: Look, b: Look, out: LBox) {
        var off = 0; var n = 0
        a.each { x, y, c -> if (x < out.l - 1f || x > out.r + 1f || y < out.t - 1f || y > out.b + 1f) { n++; if (SmallMotionRig.apart(c, b.at(x, y)) > 6) off++ } }
        assertEquals("$what: home beside the page, of $n px", 0, off)
    }

    // the page grows out of the tile, one way only, and goes back into it
    private fun outAndBack() {
        val before = look(window)
        val from = tile()
        val bar = Dock.drawn!!.mini!!
        press(from.cx to from.cy)
        // the first frame is the tile itself: its place and its picture (it is held 4 % smaller by the finger). It comes
        // once the page is made and a frame has come on time (docs/ALBUM_STUTTER_PLAN.md S1, CiderMotionStartTest)
        frame()
        assertTrue("open ${m.stack()}", m.stack().size == 1)
        var last = begins()
        assertTrue("out of the tile: $last of $from", abs(last.l - from.l) < 0.05f * from.w && abs(last.t - from.t) < 0.05f * from.w && abs(last.w - from.w) < 0.05f * from.w)
        val first = look(from)
        assertTrue("the tile's own picture: ${first.off(Look(from, before.part(from), dd))}", first.off(Look(from, before.part(from), dd)) < 14f)
        var frames = 0; var half = 0
        while (true) {
            frame(); frames++
            val p = moving() ?: break
            assertTrue("one way only: $p after $last", p.l <= last.l + 0.05f && p.t <= last.t + 0.05f && p.r >= last.r - 0.05f && p.l >= -0.01f && p.t >= -0.01f && p.r <= wide + 0.01f)
            if (half == 0 && p.w - from.w > (wide - from.w) / 2f) half = frames
            // (home is as it was around it, the music bar over both)
            if (frames in setOf(2, 5, 9, 14)) {
                val b = box(p, from)
                if (b.b < bar.t - 8f) same("frame $frames", before, look(window), b)
                assertEquals("home stands still", 1, pages().count { it.l == 0f && it.t == 0f && abs(it.w - wide) < 0.01f })
            }
            last = p
            assertTrue("it never ends", frames < 90)
        }
        assertTrue("half way after ${half * 8} ms, there after ${frames * 8} ms", half * 8 in 70..115 && frames * 8 in 300..620)
        settle(900)
        assertEquals("home is gone from under it", 1, pages().size)
        assertNull(m.grow.move)

        act.onBackPressedDispatcher.onBackPressed()
        last = begins(); frames = 0
        while (true) {
            frame(); frames++
            val p = moving() ?: break
            assertTrue("one way back: $p after $last", p.l >= last.l - 0.05f && p.t >= last.t - 0.05f && p.r <= last.r + 0.05f)
            assertEquals("not aside: the tile is there", false, m.grow.move?.spot?.lost)
            if (frames in setOf(14, 20, 30)) box(p, from).let { b -> if (b.b < bar.t - 8f) same("back, frame $frames", before, look(window), b) }
            last = p
            assertTrue("it never ends", frames < 90)
        }
        assertTrue("into the tile: $last of $from", abs(last.l - from.l) < 1f && abs(last.t - from.t) < 1f && abs(last.w - from.w) < 1f)
        settle(900)
        assertEquals("the window as before", 0f, look(window).off(before), 0.02f)
        // (the frame record a tester sends has a line for each way)
        com.oneuibook.siren.next.ci.FrameStats.movesLine().let { assertTrue(it, "page out of its tile x1" in it && "page into its tile x1" in it) }
    }

    // Back while it still grows: it turns round where it is
    private fun aBackOnTheWay() {
        val before = look(window)
        val from = tile()
        press(from.cx to from.cy); frame(10)
        val at = moving()!!
        act.onBackPressedDispatcher.onBackPressed()
        frame(); val next = moving()!!
        assertTrue("no jump: $next after $at", abs(next.w - at.w) < 30f && next.w < wide)
        settle(1200)
        assertEquals(0, m.stack().size)
        assertEquals("the window as before", 0f, look(window).off(before), 0.02f)
        // the page that leaves takes no taps: not on its big play button, nor on its back button
        press(from.cx to from.cy); settle(1200); act.onBackPressedDispatcher.onBackPressed(); frame(9)
        val leaving = moving()!!
        press(leaving.l + 32f * leaving.w / wide to leaving.t + 37f * leaving.w / wide); frame(2)
        assertEquals(0, m.stack().size)
        // home does, as soon as it shows: the same tile again, and the page turns round once more
        settle(1200)
        press(from.cx to from.cy); settle(1200); act.onBackPressedDispatcher.onBackPressed(); frame(40)
        val small = moving()!!
        assertTrue("home's next card is in sight", small.r < 200f)
        press(230f to from.cy); frame(2)
        assertEquals("the next card opens", 1, m.stack().size)
        settle(1200); m.back(); settle(1200)
        assertEquals("the window as before", 0f, look(window).off(before), 0.02f)
    }

    // a finger swiping back: a little of the way with it, then on or back again
    private fun aFingerSwipingBack() {
        val before = look(window)
        val from = tile()
        press(from.cx to from.cy); settle(1200)
        val there = look(window)
        val d = act.onBackPressedDispatcher
        fun at(p: Float) = BackEventCompat(10f, 500f * dd, p, BackEventCompat.EDGE_LEFT)
        fun share() = 1f - moving().let { if (it == null) 1f else (it.r - from.r) / (wide - from.r) }
        fun swipe() {
            d.dispatchOnBackStarted(at(0f)); frame(2)
            var last = 0f
            for (i in 1..20) { d.dispatchOnBackProgressed(at(i / 20f)); frame(); assertTrue("with the finger: ${share()} after $last", share() >= last - 1e-3f && share() <= Grow.PEEK + 1e-3f); last = share() }
            frame(2)
            assertEquals("no more than that", Grow.PEEK, share(), 2e-3f)
            assertEquals("home behind it", 2, pages().size)
            assertEquals("still open", 1, m.stack().size)
        }
        swipe()
        // taken back: the page is there again, and nothing was closed
        d.dispatchOnBackCancelled()
        var last = share()
        repeat(80) { frame(); assertTrue(share() <= last + 1e-3f); last = share() }
        settle(600)
        assertEquals(1, m.stack().size); assertEquals(1, pages().size); assertNull(m.grow.move)
        assertEquals("the page as it was", 0f, look(window).off(there), 0.02f)
        // let go: on into the tile from where it is
        swipe()
        last = share()
        d.onBackPressed()
        repeat(80) { frame(); val s = share(); if (moving() != null) { assertTrue("on from there: $s after $last", s >= last - 1e-3f); last = s } }
        assertTrue("into the tile: $last", last > 0.99f)
        settle(900)
        assertEquals("the window as before", 0f, look(window).off(before), 0.02f)
    }

    // everything that is not a tile, and a window of another size, as it was
    private fun otherWays() {
        val from = tile()
        // the window's size changed while the page was open: it goes aside, as before
        press(from.cx to from.cy); settle(1200)
        assertNotNull(m.grow.spotOf(com.oneuibook.siren.next.browse.Shown(Tab.HOME, 1, m.stack().last())))
        val album = m.stack().last()
        resize(391f, 900f); settle(600)
        act.onBackPressedDispatcher.onBackPressed(); frame(3)
        assertNull("aside", m.grow.move)
        repeat(12) { frame(); moving()?.let { assertEquals("as large as it is", wide - it.l, it.w, 0.6f); assertEquals(0f, it.t, 0.01f) } }
        settle(900)
        resize(391f, 960f); settle(600)
        // not from a tile (a row, a menu): from the side
        m.open(album); frame(3)
        assertNull(m.grow.move)
        settle(900); act.onBackPressedDispatcher.onBackPressed(); frame(3); assertNull(m.grow.move); settle(900)
        // settings and another tab
        m.open(Route.Settings("main")); frame(3); assertNull(m.grow.move); settle(900); m.back(); settle(900)
        m.select(Tab.LIBRARY); frame(3); assertNull(m.grow.move); settle(900)
        assertEquals(1, pages().size)
    }

    // the tile is no longer on the page under it
    private fun aTileThatIsGone() {
        m.select(Tab.HOME); settle(900)
        m.notePlaying("spotify:album:gone1", "Gone Album", null); settle(900)
        val t = nodes().first { n -> n.config.getOrNull(SemanticsProperties.TestTag) == com.oneuibook.siren.next.browse.TAG_RECENT }.let { dp(it.boundsInRoot) }
        // (what comes for the page as it is made ready holds its way back by a frame, [PageFlow.made]: the answer about this
        // one comes from a thread of its own, on whichever of the first frames)
        press(t.l + 80f to t.cy)
        for (i in 0 until 6) { frame(); if (m.grow.move != null) break }
        assertEquals("spotify:album:gone1", m.grow.move?.spot?.uri)
        settle(1200)
        // (the grid's newer places have pushed it out meanwhile)
        repeat(12) { m.notePlaying("spotify:album:new$it", "New $it", null) }
        settle(600)
        act.onBackPressedDispatcher.onBackPressed()
        // (looking lays the pages out, as every frame does on a device)
        repeat(6) { frame(); pages() }
        assertEquals("aside", true, m.grow.move?.spot?.lost)
        val p = moving()!!
        assertTrue("$p", p.l > 0f && p.t == 0f && p.l < 0.25f * wide)
        settle(1200)
        assertEquals(0, m.stack().size); assertEquals(1, pages().size); assertNull(m.grow.move)
    }

    @Test fun theBox() {
        val tile = Rect(20f, 300f, 200f, 480f)
        val a = Grow.box(tile, 16f, 400f, 900f, 0f); val z = Grow.box(tile, 16f, 400f, 900f, 1f)
        assertEquals(tile, a.at); assertEquals(16f, a.round, 0f); assertEquals(0.45f, a.scale, 1e-6f)
        assertEquals(Rect(0f, 0f, 400f, 900f), z.at); assertEquals(0f, z.round, 0f); assertEquals(1f, z.scale, 0f)
        // the page fills the box on the way, on a wide pane too (a tile of the same shape is relatively taller there)
        for (i in 0..20) for ((w, h) in listOf(400f to 900f, 1200f to 800f)) {
            val b = Grow.box(tile, 16f, w, h, i / 20f)
            assertTrue(b.scale * w >= b.at.width - 0.01f && b.scale * h >= b.at.height - 0.01f)
        }
        assertEquals(0f, Grow.page(0f), 0f); assertEquals(0f, Grow.page(Grow.PAGE_FROM), 0f); assertEquals(1f, Grow.page(Grow.TILE_GONE), 0f); assertEquals(1f, Grow.page(1f), 0f)
    }

    /** The first frame of a way: the page where it starts. */
    private fun begins(): LBox { repeat(8) { frame(); moving()?.let { return it } }; throw AssertionError("nothing moves: ${pages()}") }

    /** [box] of this picture. */
    private fun Look.part(box: LBox) = android.graphics.Bitmap.createBitmap(b, (box.l * d).toInt(), (box.t * d).toInt(), (box.w * d).toInt(), (box.h * d).toInt())
}
