package com.oneuibook.siren.next.ui

import android.content.ComponentCallbacks2
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Composed
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.TAG_BAR_BACK
import com.oneuibook.siren.next.browse.TAG_RECENT
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.look.Without
import com.oneuibook.siren.next.settings.Ground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers
import kotlin.math.abs

/**
 * docs/ALBUM_STUTTER_PLAN.md S3 (user 12-24, the recording: most of the way back to home unseen, 100–454 ms of nothing): the
 * page under the one shown stays made, so that Back composes no page and moves within a few frames. Covered, it asks for
 * nothing and takes neither finger nor key; back on top it is brought up to date as when it was made anew.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionUnderTest : SmallMotionRig() {
    private val wide = 390.8f
    private val m get() = app.browse
    private val here get() = m.flow!!.here.keys
    private fun pages(): List<LBox> = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BAR_BACK }.map { n -> n.boundsInRoot.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) } }
    private fun moving(): LBox? = pages().firstOrNull { abs(it.w - wide) > 0.01f || abs(it.l) > 0.01f }
    private fun tiles(): List<LBox> = nodes().filter { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { ", " in it } &&
        n.boundsInRoot.let { it.width / dd in 120f..260f && it.left >= 0f && it.right / dd <= wide && it.top / dd > 200f && it.bottom / dd < 780f } }
        .map { n -> n.boundsInRoot.let { LBox(it.left / dd, it.top / dd, it.right / dd, it.bottom / dd) } }
    private fun goBack() = act.onBackPressedDispatcher.onBackPressed()

    /** Until all rests and [n] pages are made (one under the other is made at a rest; how often that is looked for goes by the real clock). */
    private fun rests(what: String, n: Int) { settle(1500); var k = 0; while (here.size != n && k++ < 40) { Thread.sleep(20); settle(200) }; assertEquals(what, n, here.size) }

    @Test fun thePageUnderStaysMade() {
        start(); Moving.clock = { android.os.SystemClock.uptimeMillis() }; settle(1500)
        Ground.set(m.prefs, Ground.NONE)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(1500)
        backAtOnce(); twoDeep(); fourDeep(); askedAgainOnce(); theRecentRow(); noKey(); memoryRunsShort(); switchedOff()
    }

    /** Back, watched to its end: no page is composed, and the way starts as soon as the two pictures are drawn in time. */
    private fun backMovesAtOnce(what: String) {
        rests("$what: the page on top and the one under it", 2); assertEquals(1, pages().size)
        val made = Composed.pages
        goBack()
        var n = 0
        while (moving() == null) { frame(); n++; assertTrue("$what: nothing moves after $n frames", n <= STARTS) }
        n = 0
        while (moving() != null) { frame(); n++; assertTrue("$what: it never ends", n < 120) }
        assertEquals("$what: pages composed", made, Composed.pages)
    }

    // the list stands where it was scrolled to; a tile's page goes back into it
    private fun backAtOnce() {
        down(200f to 700f); move(0f, -60f, 12); frame(4); up(); settle(1200)
        val before = tiles(); val from = before.first()
        press(from.cx to from.cy)
        backMovesAtOnce("an album")
        settle(300); assertEquals("home's tiles where they were", before, tiles()); assertEquals(0, m.stack().size)
        assertEquals("nothing under home", setOf(m.flow!!.state.targetState), here)
    }

    // home, an album, an artist's page from the side, and back twice
    private fun twoDeep() {
        val from = tiles().first()
        press(from.cx to from.cy); settle(1500)
        m.open(Route.Artist(BrowseItem("artist", "a1", "spotify:artist:a1", "IVE")))
        backMovesAtOnce("the artist"); assertEquals(1, m.stack().size)
        // (home is made again under the album, at the first rest)
        backMovesAtOnce("the album"); assertEquals(0, m.stack().size)
        settle(1200); assertEquals(1, here.size)
    }

    private fun fourDeep() {
        for (p in listOf("main", "general", "playback", "storage")) { m.open(Route.Settings(p)); settle(1500); assertEquals(p, setOf(m.stack().last(), m.stack().dropLast(1).lastOrNull()), here.map { it.route }.toSet()) }
        // (another tab: nothing is under its first page; and back, the one under is made again)
        m.select(Tab.LIBRARY); settle(1500); assertEquals(setOf(Tab.LIBRARY), here.map { it.tab }.toSet()); assertEquals(1, here.size)
        m.select(Tab.HOME); rests("the settings page and the one under it", 2); assertEquals(1, pages().size)
        m.select(Tab.HOME); settle(1500); assertEquals(0, m.stack().size); assertEquals(1, here.size)
    }

    /**
     * What is sent from now until nothing more is. The app asks on threads of its own, which go by the real clock: a busy
     * computer may let the first of them wait longer than [settle] does ([some]: there is one to wait for).
     */
    private fun sent(some: Boolean = true, act: () -> Unit): List<String> {
        f.sent.clear(); act()
        val end = System.nanoTime() + 10_000_000_000
        while (some && f.sent.isEmpty() && System.nanoTime() < end) settle(200)
        var n = -1
        while (n != f.sent.size) { n = f.sent.size; settle(1500); Thread.sleep(500); settle(200) }
        return f.sent.sorted()
    }
    /** What was kept is a day old and more. */
    private fun aDayLater() { f.clock += 26 * 3_600_000L }

    // nothing is asked while it is covered, whatever changes; what is asked on the way back is what was asked when home was made anew
    private fun askedAgainOnce() {
        fun round(): List<String> {
            aDayLater()
            m.open(Route.Settings("main")); settle(1500)
            aDayLater()
            val quiet = sent(some = false) { m.notePlaying("spotify:album:al_t5", "Album Hype Boy", null); settle(3000) }
            assertEquals("asked under another page", emptyList<String>(), quiet)
            return sent { goBack() }
        }
        assertTrue("the new place's album is asked by its page's address", "GET /albums/al_t5" in round())   // (that answer holds a week: not again below)
        val kept = round()
        assertTrue("home asks again", kept.isNotEmpty())
        assertEquals("each once", kept.distinct(), kept)
        Without.set(Without.PAGE_UNDER, true); settle(300)
        val anew = try { round() } finally { Without.set(Without.PAGE_UNDER, false) }
        assertEquals("as when home was made anew", anew, kept)
    }

    // a song played from an album: its tile is the first of "최근 재생" as home comes back into sight, not after
    private fun theRecentRow() {
        fun first() = nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_RECENT }.let { n ->
            fun texts(x: SemanticsNode): List<String> = x.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + x.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + x.children.flatMap(::texts)
            texts(n).joinToString("|")
        }
        m.open(Route.Settings("main")); settle(1500)
        m.notePlaying("spotify:album:al_t3", "Album of the moment", null); settle(300)
        goBack(); frame(3)
        assertTrue("first: ${first()}", "Album of the moment" in first())
        settle(1200)
        assertTrue("first: ${first()}", "Album of the moment" in first())
    }

    // Tab goes from button to button of the page on top, never into the page under it
    private fun noKey() {
        ReflectionHelpers.callInstanceMethod<Any>(act.window.decorView.let { ReflectionHelpers.callInstanceMethod<Any>(it, "getViewRootImpl") }, "ensureTouchModeLocally",
            ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, false))
        fun focused() = nodes().filter { it.config.getOrNull(SemanticsProperties.Focused) == true }
        fun tab() { for (a in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) act.dispatchKeyEvent(KeyEvent(a, KeyEvent.KEYCODE_TAB)); frame(2) }
        repeat(6) { tab() }
        assertEquals("home's own", 1, focused().size)
        m.open(Route.Settings("main")); settle(1500)
        // (Android, with keys in use, hands a focus let go of to the first button on the screen: one of the page on top)
        fun beneath(n: SemanticsNode): List<SemanticsNode> = n.children.flatMap { listOf(it) + beneath(it) }
        val covered = nodes().filter { it.config.isClearingSemantics }.flatMap(::beneath)
        assertTrue("home is under it: ${covered.size}", covered.size > 30)
        assertEquals("the page under has let go of it", 0, covered.count { it.config.getOrNull(SemanticsProperties.Focused) == true })
        repeat(60) { i -> tab(); assertEquals("after ${i + 1} steps", 1, focused().size) }
        goBack(); settle(1500)
    }

    private fun memoryRunsShort() {
        m.open(Route.Settings("main")); settle(1500); assertEquals(2, here.size)
        @Suppress("DEPRECATION") app.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        settle(2500); assertEquals("not made again either", 1, here.size)
        goBack(); settle(1500)
        assertEquals(0, m.stack().size); assertEquals(1, pages().size); assertNull(m.flow!!.making)
    }

    private fun switchedOff() {
        try {
            Without.set(Without.PAGE_UNDER, true)
            m.open(Route.Settings("main")); settle(1500); assertEquals(1, here.size)
            val made = Composed.pages
            goBack(); settle(1500); assertEquals("home is made anew", made + 1, Composed.pages); assertEquals(1, pages().size)
        } finally { Without.set(Without.PAGE_UNDER, false); Moving.clearForTest() }
    }

    private companion object {
        /** Back is taken; the pictures are drawn; one frame has come, the next one on time: the way's clock starts; the first step. */
        const val STARTS = 5
    }
}
