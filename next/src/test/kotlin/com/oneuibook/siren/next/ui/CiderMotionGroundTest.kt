package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.Grow
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_BAR_BACK
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.TAG_GROUND
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.CoverGround
import com.oneuibook.siren.next.look.Through
import com.oneuibook.siren.next.look.WindowGround
import com.oneuibook.siren.next.settings.Ground
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * The playing cover behind the pages (Settings > 바탕 > 커버 그림, browse/PagesGround), frame by frame: it stands still while
 * the pages come, go and grow over it, nothing of the page under another is seen through it, and one song's goes over into the next
 * without a page being composed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionGroundTest : SmallMotionRig() {
    private val wide = 390.8f
    private val all = LBox(0f, 0f, wide, 960f)
    private val m get() = app.browse
    private val ground get() = m.ground.window
    /** Above the bottom bar, whose glass is not looked at here. */
    private val foot get() = Dock.drawn!!.mini!!.t - 30f

    private fun until(what: String, there: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000
        while (!there()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(5); frame() }
    }

    /** [g] alone, as large as the window. */
    private fun alone(g: CoverGround, dark: Boolean = true): Look {
        val b = Bitmap.createBitmap((all.w * dd).toInt(), (all.h * dd).toInt(), Bitmap.Config.ARGB_8888)
        val r = ground.room; val side = maxOf(r.width, r.height) * CoverGround.OVER
        val l = (r.width - side) / 2f; val t = (r.height - side) / 2f
        Canvas(b).drawBitmap(g.picture(Through.NOTHING, dark).asAndroidBitmap(), null, RectF(l, t, l + side, t + side), Paint(Paint.FILTER_BITMAP_FLAG))
        return Look(all, b, dd)
    }

    private fun Look.like(o: Look, by: Int): BooleanArray {
        val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        val q = IntArray(p.size); o.b.getPixels(q, 0, b.width, 0, 0, b.width, b.height)
        return BooleanArray(p.size) { apart(p[it], q[it]) <= by }
    }
    /** The rows of pixels above the bar where nothing but the ground is seen, in both of [a] and [b]. */
    private fun bare(a: BooleanArray, b: BooleanArray, w: Int): List<Int> = (0 until (foot * dd).toInt()).filter { y -> (y * w until (y + 1) * w).all { a[it] && b[it] } }

    /** (one activity a class: Compose's clock stays with the first) */
    @Test fun theCoverStandsStillUnderThePages() { begin(); atRest(); aside(); scrolled(); outOfATile(); ownColours(); anotherSong(); underThePlayer(); everyMode() }

    private fun begin() {
        start(); settle(1500)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        assertNull("not picked: none is made", ground.next)
        assertTrue(nodes().none { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_GROUND })
        Ground.set(m.prefs, Ground.PICTURE)
        until("no ground") { ground.shown != null }
        settle(1500)
    }

    // the page lies on it without a colour of its own; as a picture of itself, for the way, it looks the same
    private fun atRest() {
        val g = alone(ground.shown!!)
        val home = look(all)
        val on = home.like(g, 6)
        assertTrue("of home ${on.count { it } * 100 / on.size} % is the cover", on.count { it } > on.size / 5)
        // (the bar's row beside the account picture, the gaps between the parts)
        assertTrue("rows with nothing on them: ${bare(on, on, home.b.width).size}", bare(on, on, home.b.width).size > 20)
    }

    // from the side, and back: where neither page has anything the cover is seen on every frame, where it always is
    private fun aside() {
        val g = alone(ground.shown!!)
        val home = look(all)
        m.open(Route.Settings("main")); frame()
        while (m.flow!!.still) { assertTrue("made ready: ${home.off(look(all))}", home.like(look(all), 9).all { it }); frame() }
        val on = ArrayList<Look>()
        while (!m.flow!!.still) { on += look(all); frame(3) }
        settle(900)
        val there = look(all)
        val rows = bare(home.like(g, 6), there.like(g, 6), g.b.width)
        assertTrue("rows to look at: ${rows.size}", rows.size > 10)
        assertTrue("frames: ${on.size}", on.size > 8)
        for ((i, l) in on.withIndex()) l.like(g, 9).let { a -> rows.forEach { y -> assertTrue("step $i, row $y", (y * g.b.width until (y + 1) * g.b.width).all { a[it] }) } }
        m.back(); frame()
        var n = 0
        while (!m.flow!!.still || n == 0) { look(all).like(g, 9).let { a -> rows.forEach { y -> assertTrue("back, step $n, row $y", (y * g.b.width until (y + 1) * g.b.width).all { a[it] }) } }; n++; frame(3) }
        settle(900)
        assertTrue("home again: ${look(all).off(home)}", look(all).like(home, 3).all { it })
    }

    // rows that go under the page's bar are hidden there on the way too, though the bar's back is not part of the picture
    private fun scrolled() {
        down(200f to 600f); move(0f, -330f, 24); frame(4); up(); settle(1500)
        val home = look(all)
        m.open(Route.Settings("main")); frame()
        var n = 0
        while (m.flow!!.still) { val now = look(all); assertEquals("made ready, frame $n", 0, home.like(now, 9).count { !it }); n++; frame() }
        assertTrue("no wait to look at", n > 0)
        settle(1200); m.back(); settle(1200)
        assertEquals("home again", 0, look(all).like(home, 3).count { !it })
        down(200f to 300f); move(0f, 400f, 24); frame(4); up(); settle(1500)
    }

    // the liked songs grow out of their tile: round the page home is as it was, under it nothing of home is seen, and what is seen of the cover stands where it does
    private fun outOfATile() {
        val g = alone(ground.shown!!)
        val home = look(all)
        val name = str(com.oneuibook.siren.next.R.string.lib_liked)
        val at = nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == name } == true }.boundsInRoot
        press(at.center.x / dd to at.center.y / dd); frame()
        assertEquals(Route.Listing::class, m.stack().last()::class)
        while (m.grow.move == null) frame()
        val on = ArrayList<Pair<LBox, Look>>()
        while (m.grow.move != null) {
            val s = m.grow.move!!.spot
            assertFalse("it has its tile", s.lost)
            val q = grown()
            if (q > Grow.TILE_GONE + 0.05f && q < 0.999f) Grow.box(s.at, s.round, wide * dd, 960f * dd, q).at.let { on += LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) to look(all) }
            frame(2)
        }
        settle(1200)
        val there = look(all)
        val page = there.like(g, 6)
        assertTrue("steps to look at: ${on.size}", on.size > 5)
        for ((i, p) in on.withIndex()) {
            val (b, l) = p
            var out = 0; var bad = 0
            l.each { x, y, c -> if (y < foot && (x < b.l - 1f || x > b.r + 1f || y < b.t - 1f || y > b.b + 1f)) { out++; if (apart(c, home.at(x, y)) > 9) bad++ } }
            assertTrue("step $i: $bad of $out px of home round the page $b", bad <= out / 500)
            // (within: the page's upper part, drawn smaller, its bar's row with nothing on it at the right)
            val k = b.w / wide
            var seen = 0; bad = 0
            l.each { x, y, c ->
                val px = (x - b.l) / k; val py = (y - b.t) / k
                if (y < foot && px in 200f..wide - 20f && py in 2f..18f && x in b.l + 24f..b.r - 24f && page[there.index(px, py)]) { seen++; if (apart(c, g.at(x, y)) > 12) bad++ }
            }
            assertTrue("step $i: $bad of $seen px of the cover in the page", seen > 100 && bad <= seen / 100)
        }
        m.back(); settle(1500)
        assertEquals("home again", 0, look(all).like(home, 3).count { !it })
    }
    private fun Look.index(x: Float, y: Float) = ((y * dd).toInt().coerceIn(0, b.height - 1)) * b.width + (x * dd).toInt().coerceIn(0, b.width - 1)
    private fun grown(): Float {
        val s = m.grow.move!!.spot
        val r = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BAR_BACK }.map { it.boundsInRoot }.firstOrNull { kotlin.math.abs(it.width - wide * dd) > 1f } ?: return 1f
        return (r.right - s.at.right) / (wide * dd - s.at.right)
    }

    // an album has its own cover's colours, picked or not
    private fun ownColours() {
        val album = Route.Detail(com.oneuibook.siren.next.browse.BrowseItem("album", "b1", "spotify:album:b1", "I've IVE", image = "https://example.invalid/b1.png"))
        fun open(): Look { m.open(album); settle(2500); return look(all).also { m.back(); settle(1200) } }
        val on = open()
        Ground.set(m.prefs, Ground.COLOUR); settle(900)
        val was = open()
        Ground.set(m.prefs, Ground.PICTURE); settle(900)
        assertEquals("the album's page", 0, on.like(was, 3).filterIndexed { i, same -> !same && i / on.b.width < foot * dd }.size)
    }

    // the next song's goes over into its place in 450 ms, together with the cover; no page is composed for it
    private fun anotherSong() {
        until("still") { ground.shown != null }
        val was = ground.shown!!
        val a = alone(was)
        val b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFF20A050.toInt()) }
        val new = runBlocking { ground.of(b) }
        assertNotSame(was, new)
        val c = alone(new)
        val pages = Composed.pages
        val rows = look(all).like(a, 6).let { bare(it, it, a.b.width) }
        val x = wide / 2f; val y = (rows[rows.size / 2] + 0.5f) / dd
        ground.next = new; frame(2)
        assertTrue(ground.going)
        fun part(): Float { val p = look(all).at(x, y); val f = a.at(x, y); val t = c.at(x, y)
            return listOf(0, 8, 16).maxByOrNull { kotlin.math.abs((t shr it and 255) - (f shr it and 255)) }!!.let { ((p shr it and 255) - (f shr it and 255)).toFloat() / ((t shr it and 255) - (f shr it and 255)) } }
        var last = part(); var n = 0
        while (ground.going) { frame(); val now = part(); assertTrue("$now after $last", now >= last - 0.06f); last = now; assertTrue(n++ < 80) }
        assertTrue("${n * FRAME_MS} ms", n * FRAME_MS in 400..WindowGround.MS + 50)
        assertEquals("the new one", 1f, last, 0.06f)
        assertEquals("pages composed", pages, Composed.pages)
        ground.next = was; settle(900)
    }

    // while the player covers the pages the next song's is there at once, and nothing of it is seen as the player goes
    private fun underThePlayer() {
        motion.run(motion.open, 1f); settle(1200)
        val was = ground.shown!!
        val new = runBlocking { ground.of(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { it.eraseColor(0xFFA02050.toInt()) }) }
        ground.next = new; frame(2)
        assertSame("at once", new, ground.shown)
        ground.next = was; frame(2)
        motion.run(motion.open, 0f); settle(1200)
        assertSame(was, ground.shown)
    }

    // what is behind home, the library and the settings in each of the three, in either theme
    private fun everyMode() {
        for (theme in listOf("dark", "light")) {
            m.app.setTheme(theme)
            val dark = theme == "dark"
            val bg = com.oneuibook.siren.next.browse.Look(dark).bg.let { android.graphics.Color.rgb((it.red * 255).roundToInt(), (it.green * 255).roundToInt(), (it.blue * 255).roundToInt()) }
            for (tab in listOf(Tab.HOME, Tab.LIBRARY, Tab.SETTINGS)) {
                m.select(tab)
                /** The window's upper edge: nothing stands on it on any page. */
                fun edge(): List<Int> { settle(1200); val l = look(LBox(0f, 0f, wide, 12f)); return (0 until 39).map { l.at(it * 10f + 5f, 6f) } }
                Ground.set(m.prefs, Ground.NONE)
                assertTrue("$theme $tab, none", edge().all { apart(it, bg) <= 1 })
                Ground.set(m.prefs, Ground.COLOUR)
                assertEquals("$theme $tab, the cover's colours", tab == Tab.HOME, edge().any { apart(it, bg) > 6 })
                Ground.set(m.prefs, Ground.PICTURE)
                until("no ground") { ground.shown != null }
                val e = edge(); val g = alone(ground.shown!!, dark)
                assertTrue("$theme $tab, the cover", e.withIndex().all { (i, c) -> apart(c, g.at(i * 10f + 5f, 6f)) <= 6 })
                Ground.setStrength(m.prefs, 0)
                assertTrue("$theme $tab, the cover at nothing", edge().all { apart(it, bg) <= 1 })
                Ground.setStrength(m.prefs, Ground.FULL)
            }
        }
        Ground.set(m.prefs, Ground.NONE)
    }
}
