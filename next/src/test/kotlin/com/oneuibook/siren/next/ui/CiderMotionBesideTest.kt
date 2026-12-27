@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)
package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import com.oneuibook.siren.next.browse.PAGE_MARGIN
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_AVATAR
import com.oneuibook.siren.next.browse.TAG_TRACK_COL
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.selftest.SelfTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The lyrics opened beside a page on a tablet take the handle from 1/3 to 2/3, so the page beside is another width on every
 * frame. It was composed anew for each, all of it and home under it: 3,000 to 5,000 composables a frame, 1,300 in the library
 * (the user's tablet, 12-27: 48 times an opening, 13.4 ms a frame; docs/STUTTER_ROUND5_PLAN.md W4). It is laid out for each of
 * them and composed as the handle leaves a line and comes to one; what is composed between is what has a size of its own by the
 * width, home's cards. And everything on it stands where that frame's width has it, no frame behind.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1000dp-night-mdpi")
class CiderMotionBesideTest : SidewaysPages() {
    private var on = false
    private val count = HashMap<String, Int>()

    /** What was composed on a frame: all of it, and the host of the pages with the page itself ([PAGES]). */
    private class Step(val width: Float, val all: Int, val pages: List<String>)

    @After fun untraced() = Composer.setTracer(null)

    /** Where the page ends on this frame, dp: at the band before the player's pane, as that is drawn. */
    private fun pageR(): Float = SelfTest.playerNow!!().lines().first { it.startsWith("pane: ") }.removePrefix("pane: ").substringBefore(',').toFloat() - SplitShare.BAND

    /** The lyrics' way [run] starts, frame by frame, [each] on every one of them. */
    private fun way(page: Set<String>, run: () -> Unit, each: (String) -> Unit): List<Step> {
        run()
        val steps = List(75) { i ->
            count.clear(); on = true; frame(); val width = pageR(); nodes(); each("frame $i, the page ${width}dp wide"); on = false
            Step(width, count.values.sum(), count.keys.filter { it in page })
        }
        settle(1500)
        return steps
    }

    private fun ways(what: String, page: Set<String>, most: Int, each: (String) -> Unit = {}) {
        at(1f); settle(1500)
        val rests = SplitShare.pageWidths(kind(), w)
        for (go in listOf("open", "close")) {
            val steps = way(page, { motion.toggleLyrics() }) { each("$what, $go, $it") }
            // (over 1/2, where an album goes from its two columns into one, the page may turn as it does at the ends)
            val between = steps.zipWithNext().filterIndexed { i, (a, b) -> i > 0 && a.width != b.width && rests.none { it in minOf(a.width, b.width) - 1f..maxOf(a.width, b.width) + 1f } }.map { it.second }
            println("$what, $go: ${steps.map { it.all }}")
            assertTrue("$what, $go: the page goes from line to line, ${between.size} frames between them", between.size > 15)
            assertEquals("$what, $go: the page is composed on none of them", emptyList<String>(), between.flatMap { it.pages }.distinct())
            assertTrue("$what, $go: ${between.maxOf { it.all }} composables a frame", between.all { it.all <= most })
        }
        at(0f); settle(1200)
    }

    @Test fun thePageBesideTheLyricsIsLaidOutAndNotComposed() {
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
        ways("home", PAGES, 1300) { at ->
            val r = pageR()
            assertEquals("$at: the account's button at the page's end", r, part(TAG_AVATAR).r, 1.01f)
            partIfMade(TAG_TRACK_COL)?.let { assertTrue("$at: the songs' cards $it end before the page does, $r", it.r <= r - PAGE_MARGIN + 1.01f) }
        }
    }

    private companion object {
        const val P = "com.oneuibook.siren.next"
        val PAGES = setOf("$P.browse.BrowseHost")
    }
}
