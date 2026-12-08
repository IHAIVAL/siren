package com.mocharealm.accompanist.lyrics.ui.internal.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Siren 2.0.3 R1 (user "가사 끌어내려서 타임스탬프 이동 직후 버벅임"; 2.0.2 frame report "lines rasterized 538 (1267.5 MB)"
 * in 139 s): the line raster cache keeps the texture warm-up window whole, so a line made ahead is drawn before it goes.
 */
class RasterCachePolicyTest {
    private val cap = 16L * 1024 * 1024

    @Test fun theWarmWindowStays() {
        // (the lyrics page: 3 lines on screen, the window 8 lines ahead, every raster ~2.4 MB as on the 폴드 울트라)
        val order = (0 until 16).toList()
        val bytes = order.associateWith { 2_360_000L }
        val total = bytes.values.sum()
        val onScreen = setOf(13, 14, 15)
        val warm = (8..15).toSet()
        val gone = RasterCachePolicy.evict(order, bytes, total, warm, 24, cap) { it in onScreen }
        assertTrue("nothing of the window goes: $gone", gone.none { it in warm || it in onScreen })
        // (only lines outside the window, oldest first, and only as many as the budget (the window half again) needs)
        assertEquals(listOf(0, 1, 2, 3), gone)
        // (2.0.2's rule, no window: lines made ahead went before they were drawn)
        val old = RasterCachePolicy.evict(order, bytes, total, emptySet(), 24, cap) { it in onScreen }
        assertTrue("2.0.2 evicted the window's lines: $old", old.any { it in warm })
    }

    @Test fun smallRastersStayUnderTheOldBudget() {
        val order = (0 until 30).toList()
        val bytes = order.associateWith { 100_000L }
        val gone = RasterCachePolicy.evict(order, bytes, bytes.values.sum(), (20..27).toSet(), 24, cap) { false }
        // (30 lines over the 24-line cap: the 6 oldest go)
        assertEquals((0 until 6).toList(), gone)
        assertEquals(emptyList<Int>(), RasterCachePolicy.evict(order.take(10), bytes, 10 * 100_000L, emptySet(), 24, cap) { false })
    }
}
