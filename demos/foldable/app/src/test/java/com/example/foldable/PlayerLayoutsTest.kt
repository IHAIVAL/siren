package com.example.foldable

import androidx.compose.ui.geometry.Rect
import com.example.foldable.fold.HingeInfo
import com.example.foldable.fold.HingeOcclusion
import com.example.foldable.fold.HingeOrientation
import com.example.foldable.fold.HingeState
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.layout.HingeAwareLayout
import com.example.foldable.layout.LayoutGeometry
import com.example.foldable.layout.PlayerLayoutSpec
import com.example.foldable.layout.PlayerLayouts
import com.example.foldable.ui.cropSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PlayerLayoutsTest {

    private val d = 2.625f

    private fun geometry(wDp: Float, hDp: Float, hinge: HingeInfo? = null): LayoutGeometry {
        val w = wDp * d
        val h = hDp * d
        return LayoutGeometry(w, h, d, Rect(0f, 40 * d, w, h - 24 * d), hinge)
    }

    private fun overlaps(a: Rect, b: Rect) = a.width > 0 && a.height > 0 && a.overlaps(b) &&
        a.intersect(b).let { it.width > 0.5f && it.height > 0.5f }

    private fun visible(s: PlayerLayoutSpec) = buildList {
        add(s.artwork); add(s.info); add(s.progress); add(s.controls); add(s.navigation)
        if (s.sideAlpha > 0f) add(s.side)
    }

    private fun assertInside(g: LayoutGeometry, s: PlayerLayoutSpec) {
        val window = Rect(0f, 0f, g.width, g.height)
        for (r in visible(s)) assertTrue("$r outside the safe area", r.left >= g.safe.left - 0.5f && r.right <= g.safe.right + 0.5f &&
            r.top >= g.safe.top - 0.5f && r.bottom <= g.safe.bottom + 0.5f && window.contains(r.center))
    }

    @Test
    fun compactCentersTheArtworkAndText() {
        val g = geometry(391f, 905f)
        val s = PlayerLayouts.spec(PlayerLayoutMode.COMPACT, g, sidePanel = false)
        assertEquals(g.width / 2, s.artwork.center.x, 1f)
        assertEquals(0f, s.contentBias)
        assertEquals(0f, s.navRail)
        assertEquals(0f, s.sideAlpha)
        assertTrue(s.artwork.width > 300 * d)
        assertInside(g, s)
        assertFalse(overlaps(s.artwork, s.info))
    }

    @Test
    fun unfoldedPutsArtAndInfoSideBySide() {
        val g = geometry(750f, 872f)
        val s = PlayerLayouts.spec(PlayerLayoutMode.MEDIUM, g, sidePanel = false)
        assertTrue(s.info.left >= s.artwork.right)
        assertEquals(-1f, s.contentBias)
        assertEquals(1f, s.navRail)
        assertInside(g, s)
        val e = PlayerLayouts.spec(PlayerLayoutMode.EXPANDED, geometry(1280f, 800f), sidePanel = false)
        assertEquals(1f, e.sideAlpha)
        assertFalse(overlaps(e.side, e.controls))
    }

    @Test
    fun bookKeepsEverythingOffTheFold() {
        for (x in listOf(375f, 300f, 450f)) {
            val hinge = HingeInfo(Rect(x * d, 0f, x * d, 872 * d), HingeOrientation.VERTICAL, HingeState.HALF_OPENED, true, HingeOcclusion.NONE)
            val g = geometry(750f, 872f, hinge)
            val s = PlayerLayouts.spec(PlayerLayoutMode.BOOK, g, sidePanel = false)
            val keepOut = Rect((x - HingeAwareLayout.GUTTER_DP) * d + 1, 0f, (x + HingeAwareLayout.GUTTER_DP) * d - 1, g.height)
            for (r in visible(s)) assertFalse("$r crosses the fold at $x", overlaps(r, keepOut))
            assertTrue(s.artwork.right <= x * d)
            assertTrue(s.info.left >= x * d)
            assertInside(g, s)
        }
    }

    @Test
    fun tabletopUsesTheRealFoldPosition() {
        for (y in listOf(375f, 330f)) {
            val hinge = HingeInfo(Rect(0f, y * d, 872 * d, (y + 20) * d), HingeOrientation.HORIZONTAL, HingeState.HALF_OPENED, true, HingeOcclusion.FULL)
            val g = geometry(872f, 750f, hinge)
            val s = PlayerLayouts.spec(PlayerLayoutMode.TABLETOP, g, sidePanel = false)
            for (r in visible(s)) assertFalse("$r crosses the fold", overlaps(r, hinge.bounds))
            assertTrue(s.artwork.bottom <= y * d)
            assertTrue(s.controls.top >= (y + 20) * d)
            assertEquals(0f, s.mirrorFraction)
        }
    }

    @Test
    fun bookWithoutFoldFallsBackToExpanded() {
        val s = PlayerLayouts.spec(PlayerLayoutMode.BOOK, geometry(1000f, 800f), sidePanel = false)
        assertEquals(PlayerLayoutMode.EXPANDED, s.mode)
    }

    @Test
    fun cropKeepsTheCentre() {
        val (off, size) = cropSource(640, 640, 200f, 100f)
        assertEquals(640, size.width)
        assertEquals(320, size.height)
        assertEquals(160, off.y)
        val (off2, size2) = cropSource(640, 640, 300f, 300f)
        assertEquals(0, off2.x)
        assertEquals(640, size2.width)
        assertTrue(abs(size2.height - 640) <= 1)
    }
}
