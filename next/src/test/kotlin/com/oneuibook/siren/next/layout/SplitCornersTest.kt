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
        "태블릿 옆" to WindowSpec(1400f, 876f, Insets(top = 24f)),
        "태블릿" to WindowSpec(876f, 1400f, Insets(top = 24f, bottom = 24f)),
    ).filter { WindowKind.of(it.second).split }

    @Test fun roundBesideThePages() {
        assertTrue("splits among the windows: ${windows.map { it.first }}", windows.size >= 4)
        for ((n, w) in windows) for (ly in listOf(0f, 1f)) {
            val l = Layout.compute(w, Progress(open = 1f, lyrics = ly))
            assertEquals(n, Layout.SPLIT_R, l.bandR, 0.001f)
            assertEquals(n, 1f, l.bandCorner, 0.001f)
            assertEquals("$n: the pane itself is not cut", 0f, maxOf(l.paneR, l.paneRL), 0.001f)
        }
    }

    /** To the full window and back the corners close with no step, and none is left at the window's edge. */
    @Test fun closesToNothingOnTheWayToTheFullWindow() {
        for ((n, w) in windows) {
            var last = Layout.SPLIT_R
            for (i in 0..1000) {
                val l = Layout.compute(w, Progress(open = 1f, expand = i / 1000f))
                assertTrue("$n $i: only smaller", l.bandR <= last + 0.001f)
                assertTrue("$n $i: no step, $last → ${l.bandR}", last - l.bandR < 0.6f)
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
                if (i < 1000) assertTrue("$n $i: ${l.paneRL}", l.paneRL >= Layout.SPLIT_R - 0.001f)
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
