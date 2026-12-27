@file:OptIn(androidx.compose.runtime.InternalComposeTracingApi::class)
package com.oneuibook.siren.next.ui

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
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
 * [CiderMotionBesideTest]'s way with a finger on the tablet's handle, pulled out of the player's own place, let go and back, then with the lyrics open to that place and back to 2/3: the page beside the library's
 * column is another width on every frame, and so is the column, which folds under it (12-27). Both are laid out for each of
 * them and composed for none between the two lines. Straight in the pages' box the column was composed on every one of them,
 * 460 composables, for a value it derives that had not changed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1000dp-night-mdpi")
class CiderMotionHandleTest : SidewaysPages() {
    private var on = false
    private val count = HashMap<String, Int>()

    private class Step(val width: Float, val all: Int, val made: List<String>)

    @After fun untraced() = Composer.setTracer(null)

    /** Where the page ends on this frame, dp: at the band before the player's pane, as that is drawn. */
    private fun pageR(): Float = SelfTest.playerNow!!().lines().first { it.startsWith("pane: ") }.removePrefix("pane: ").substringBefore(',').toFloat() - SplitShare.BAND

    private fun drag(what: String, page: Set<String>, most: Int, share: Float, lands: Float = share) {
        val from = lay().let { (it.band ?: it.handle)!!.cx } to h / 2f
        val to = (w - SplitShare.BAND) * (1f - share)
        val steps = ArrayList<Step>()
        down(from); frame(3)
        move(to - pageR(), 0f, 60) {
            count.clear(); on = true; frame(); val width = pageR(); nodes(); on = false
            steps += Step(width, count.values.sum(), count.keys.filter { it in page || it in COLUMN })
        }
        up(); settle(1500)
        assertEquals("$what: on its line", (w - SplitShare.BAND) * (1f - lands), pageR(), 1f)
        val rests = SplitShare.pageWidths(kind(), spec())
        val between = steps.zipWithNext().filter { (a, b) -> a.width != b.width && rests.none { it in minOf(a.width, b.width) - 3f..maxOf(a.width, b.width) + 3f } }.map { it.second }
        println("$what, the handle to $share: ${steps.map { it.all }}")
        assertTrue("$what: ${between.size} frames between two lines", between.size > 30)
        assertEquals("$what: composed on none of them", emptyList<String>(), between.flatMap { it.made }.distinct())
        assertTrue("$what: ${between.maxOf { it.all }} composables a frame", between.all { it.all <= most })
    }

    @Test fun thePageAndTheColumnGoWithTheHandleAndAreNotComposed() {
        begin(); device("tablet", 1400f, 876f); resize(1400f, 876f)
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(FRAME_MS))
        Composer.setTracer(object : CompositionTracer {
            override fun isTraceInProgress() = on
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) { count.merge(info.substringBefore(" ("), 1, Int::plus) }
            override fun traceEventEnd() {}
        })
        fun both(what: String, page: Set<String>, most: Int) {
            at(1f); settle(1500)
            val (own, two) = SplitShare.lines(kind(), spec())
            drag(what, page, most, 0.6f, lands = own)
            at(1f, lyrics = 1f); settle(1500)
            drag("$what, the lyrics open", page, most, own); drag("$what, the lyrics open", page, most, two)
            at(0f); settle(1200)
        }
        openAlbum(); both("album", PAGES + "$P.browse.DetailPage", 1300)
        while (m.stack().isNotEmpty()) m.back()
        m.select(Tab.LIBRARY); settle(900); both("library", PAGES + "$P.browse.LibraryPage", 350)
        m.select(Tab.HOME); settle(900); both("home", PAGES, 1300)
    }

    private companion object {
        const val P = "com.oneuibook.siren.next"
        val PAGES = setOf("$P.browse.BrowseHost")
        val COLUMN = setOf("$P.ui.LibrarySide", "$P.ui.Side", "$P.ui.Names", "$P.ui.Icons")
    }
}
