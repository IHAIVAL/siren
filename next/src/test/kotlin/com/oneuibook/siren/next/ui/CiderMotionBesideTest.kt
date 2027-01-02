@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)
package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The panel opened beside a page on a tablet gives the page another width. It is laid out for that once, as the panel starts, and
 * what it was goes out as a picture over it ([PagesStep]); on the frames between nothing of the page is composed (docs/STUTTER_ROUND5_PLAN.md
 * W4: the lyrics opened in the player beside the page composed it anew for each frame, 3,000 to 5,000 composables, on the user's
 * tablet 48 times an opening, 13.4 ms a frame). Until 12-28 this was said of the player's own lyrics, whose pane went from line to line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1000dp-night-mdpi")
class CiderMotionBesideTest : SidewaysPages() {
    private var on = false
    private val count = HashMap<String, Int>()

    /** What was composed on a frame, the panel [at] so far: all of it, and the host of the pages with the page itself ([PAGES]). */
    private class Step(val at: Float, val all: Int, val pages: List<String>)

    @After fun untraced() = Composer.setTracer(null)

    /** The panel's way [run] starts, frame by frame, [each] on every one of them. */
    private fun way(page: Set<String>, run: () -> Unit, each: (String) -> Unit): List<Step> {
        run()
        val steps = List(75) { i ->
            count.clear(); on = true; frame(); val at = motion.aside.value; nodes(); each("frame $i, the panel at $at"); on = false
            Step(at, count.values.sum(), count.keys.filter { it in page })
        }
        settle(1500)
        return steps
    }

    private fun ways(what: String, page: Set<String>, most: Int, each: (String) -> Unit = {}) {
        at(0f); settle(1500)
        for (go in listOf("open", "close")) {
            val steps = way(page, { if (go == "open") motion.toggleAside(SideTab.LYRICS) else motion.toggleSide() }) { each("$what, $go, $it") }
            println("$what, $go: ${steps.map { it.all }}; the page ${steps.mapIndexedNotNull { i, x -> i.takeIf { x.pages.isNotEmpty() } }}")
            // (at the ends the page takes its other width)
            val between = steps.drop(3).filter { it.at > 0.02f && it.at < 0.98f }
            assertTrue("$what, $go: ${between.size} frames on the way", between.size > 8)
            assertEquals("$what, $go: the page is composed on none of them", emptyList<String>(), between.flatMap { it.pages }.distinct())
            assertTrue("$what, $go: ${between.maxOf { it.all }} composables a frame", between.all { it.all <= most })
        }
    }

    @Test fun thePageBesideThePanelIsLaidOutOnceAndNotComposed() {
        begin(); device("tablet", 1400f, 876f); resize(1400f, 876f)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(FRAME_MS))
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = on
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { count.merge(info.substringBefore(" ("), 1, Int::plus) }
            override fun traceEventEnd() {}
        })
        openAlbum()
        ways("album", PAGES + "$P.browse.DetailPage", 1300)
        while (m.stack().isNotEmpty()) m.back()
        settle(900); m.open(Route.Settings("main")); settle(1500)
        ways("settings", PAGES + "$P.settings.SettingsPage", 1300)
        m.back(); m.select(Tab.LIBRARY); settle(900)
        ways("library", PAGES + "$P.browse.LibraryPage", 350)
        m.select(Tab.HOME); settle(900)
        ways("home", PAGES, 1300)
    }

    private companion object {
        const val P = "com.oneuibook.siren.next"
        val PAGES = setOf("$P.browse.BrowseHost")
    }
}
