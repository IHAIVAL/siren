package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 3.8.0 (user 12-22 "가운데 분할선이 걍 직선이네. 라운딩이 없어"): the panes' corners at the band, [PlayerLayout.bandR]. */
class SplitCornersTest {
    private val windows = listOf(
        "폴드 울트라" to WindowSpec(750f, 872f, Insets(top = 30f, bottom = 16f)),
        "폴드 울트라 옆" to WindowSpec(872f, 750f, Insets(top = 30f, bottom = 16f)),
        "와이드 폴드 옆" to WindowSpec(933f, 704f, Insets(top = 24f, bottom = 16f)),
        "태블릿 옆" to WindowSpec(1400f, 876f, Insets(top = 24f, bottom = 16f)),
        "태블릿" to WindowSpec(876f, 1400f, Insets(top = 24f, bottom = 24f)),
    ).filter { WindowKind.of(it.second).split }
        // (each on screens of several corner radii; 0: the device tells none)
        .flatMap { (n, w) -> listOf(0f, 9f, 28f, 48f).map { "$n, screen corner $it" to w.copy(corner = it) } }

    private fun whole(w: WindowSpec) = if (w.corner > 0f) w.corner else Layout.SPLIT_R

    /** User 12-22 22:29 KST "이거 폰마다 다른데 이게 맞나, 지금 20dp는 폰이랑 엄청 다름": the screen's own radius, 20 where none is told. */
    @Test fun theScreensOwnRadius() {
        val w = WindowSpec(750f, 872f, Insets(top = 30f, bottom = 16f))
        fun r(c: Float) = Layout.compute(w.copy(corner = c), Progress(open = 1f)).bandR
        assertEquals(20f, r(0f), 0.001f)
        assertEquals(9f, r(9f), 0.001f)
        assertEquals(34f, r(34f), 0.001f)
        assertEquals("a device's odd answer", Layout.SPLIT_R_MAX, r(400f), 0.001f)
    }

    /** Nothing that is read or touched goes under the corners, whatever their radius: a box with corners [rr] inside the arc. */
    @Test fun nothingIsCut() {
        for ((n, w) in windows) for (ly in listOf(0f, 1f)) for (show in listOf(StripShow.ON, StripShow.OFF)) for (face in listOf(true, false)) {
            val l = Layout.compute(w, Progress(open = 1f, lyrics = ly), stripShow = show, face = face)
            fun check(what: String, b: Box, left: Float, right: Float, rr: Float) {
                val r = l.bandR
                val side = if (left == l.pane.l) b.l - left else right - b.r
                for ((end, up) in listOf("head" to b.t, "foot" to w.h - b.b)) {
                    val x = maxOf(0f, r - side - rr); val y = maxOf(0f, r - up - rr)
                    if (x > 0f && y > 0f) assertTrue("$n, lyrics $ly, strip $show, face $face: $what $b at the $end, ${kotlin.math.hypot(x, y) + rr} of $r", kotlin.math.hypot(x, y) + rr <= r + 0.5f)
                }
            }
            // (on the lyrics page the strip is down past the foot, its top edge peeking)
            if (l.stripAlpha > 0f && ly == 0f) check("the strip's cover", Box(l.strip.l + Layout.STRIP_ART_IN, l.strip.t + 8f, l.strip.r, l.strip.b - 8f), l.pane.l, l.pane.r, 6f)
            check("the plateau", l.plateau, l.pane.l, l.pane.r, 20f)
            if (ly == 1f) { check("the title's cover", l.header, l.pane.l, l.pane.r, Layout.THUMB_R); check("the lyrics", l.lyrics, l.pane.l, l.pane.r, 0f) }
            val pages = l.pages!!
            val g = com.oneuibook.siren.next.ui.Dock.geometry(pages.w, w.h, w.insets.bottom, Classic.tabletDock(w.w, w.h), 4, 0f, 0f, w.w)
            check("the bottom bar", g.pill, Float.NaN, pages.r, 20f)
        }
    }

    @Test fun roundBesideThePages() {
        assertTrue("splits among the windows: ${windows.map { it.first }}", windows.size >= 4)
        for ((n, w) in windows) for (ly in listOf(0f, 1f)) {
            val l = Layout.compute(w, Progress(open = 1f, lyrics = ly))
            assertEquals(n, whole(w), l.bandR, 0.001f)
            assertEquals(n, 1f, l.bandCorner, 0.001f)
            assertEquals("$n: the pane itself is not cut", 0f, maxOf(l.paneR, l.paneRL), 0.001f)
        }
    }

    /** To the full window and back the corners close with no step, and none is left at the window's edge. */
    @Test fun closesToNothingOnTheWayToTheFullWindow() {
        for ((n, w) in windows) {
            var last = whole(w)
            for (i in 0..1000) {
                val l = Layout.compute(w, Progress(open = 1f, expand = i / 1000f))
                assertTrue("$n $i: only smaller", l.bandR <= last + 0.001f)
                // (they close with the gap, over the first [Layout.BAND_WAY] of the player's way since 12-28)
                assertTrue("$n $i: no step, $last → ${l.bandR}", last - l.bandR < 0.9f)
                assertTrue("$n $i: inside the pages left", l.bandR <= l.band!!.l + 0.001f)
                last = l.bandR
            }
            assertEquals(n, 0f, last, 0.001f)
            // (just before the end, where the band stops being drawn: nothing left to pop)
            assertTrue(n, Layout.compute(w, Progress(open = 1f, expand = 0.999f)).bandR < 0.05f)
        }
    }

    /** Growing out of the music bar the pane's corners never go under the band's, which are whole when it is there. */
    @Test fun opensIntoTheSameCorners() {
        for ((n, w) in windows) {
            var lastR = -1f; var lastK = -1f
            for (i in 1..1000) {
                val l = Layout.compute(w, Progress(open = i / 1000f))
                if (i < 1000) assertTrue("$n $i: ${l.paneRL}", l.paneRL >= whole(w) - 0.001f)
                if (lastR >= 0f && i < 1000) assertTrue("$n $i: no step, $lastR → ${l.paneRL}", abs(l.paneRL - lastR) < 0.6f)
                assertTrue("$n $i: the band's corners only come in, $lastK → ${l.bandCorner}", l.bandCorner >= lastK && (lastK < 0f || l.bandCorner - lastK < 0.12f))
                // (while the band's corners show, the pane's are the same arc)
                if (l.bandCorner > 0f && i < 1000) assertEquals("$n $i", l.bandR, l.paneRL, 0.001f)
                lastR = l.paneRL; lastK = l.bandCorner
            }
            assertEquals(n, 1f, lastK, 0.001f)
        }
    }

    @Test fun noneWithoutASplit() {
        val l = Layout.compute(WindowSpec(411f, 891f, Insets(top = 24f, bottom = 24f)), Progress(open = 1f))
        assertEquals(0f, l.bandR, 0f)
    }
}
