package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Now-playing bar §4 (user 12-20 "이거 우측 플래토 세로로 중앙부터 정렬인거 어색하지 않나?", card 02:20 KST "1안"): on two
 * columns the right block's strip ends on the cover's foot line, the card right over the strip, the lyric preview right
 * over the card; the cover stays centred in the window. Was: the block centred, the cover centred on the block.
 */
class LandRightBlockTest {
    private fun rest(w: Float, h: Float, top: Float = 0f, nav: Float = 0f, share: Float = 0f) =
        Classic.rest(w, h, top, nav, 0f, false, 2.625f, coverShare = share)

    @Test fun theStripsFootIsOnTheCoversFoot() {
        // (폴드 울트라 inner, 와이드 폴드 inner and the tablet on their side, with and without the bars)
        for ((w, h, share) in listOf(Triple(822.9f, 706.7f, 0f), Triple(933f, 704f, 0f), Triple(1400f, 876f, 0.4f))) for (bars in listOf(false, true)) {
            val top = if (bars) 24f else 0f; val nav = if (bars) 20f else 0f
            val r = rest(w, h, top, nav, share)
            assertEquals("$w×$h two columns", Classic.Form.TWO_COL, r.form)
            assertEquals("$w×$h strip foot on the cover's foot", r.cover.b, r.strip.b, 0.01f)
            assertEquals("$w×$h card right over the strip", r.strip.t - Classic.STRIP_DOCK_GAP, r.card.b, 0.01f)
            assertEquals("$w×$h preview right over the card", r.card.t - 12f, r.preview.b, 0.01f)
            val bottomY = h - nav - Classic.STRIP_NAV_GAP
            assertEquals("$w×$h cover centred between the status bar and the strip's foot line", (top + bottomY) / 2f, r.cover.cy, 0.01f)
            assertTrue("$w×$h the block under the status bar", r.preview.t >= top + 8f - 0.01f)
        }
    }

    @Test fun aShortWindowStopsTheBlockUnderTheStatusBar() {
        // (a short window with a tall status area: the block on the cover's foot would rise over the status bar + 8; it
        // stops there, its foot that much under the cover's, never under the strip's own foot line)
        val r = rest(800f, 496f, top = 40f)
        assertEquals(Classic.Form.TWO_COL, r.form)
        assertEquals("the block's top at the status bar + 8", 40f + 8f, r.preview.t, 0.01f)
        assertTrue("its foot under the cover's", r.strip.b > r.cover.b)
        assertTrue("never under the strip's own foot line", r.strip.b <= 496f - Classic.STRIP_NAV_GAP + 0.01f)
    }
}
