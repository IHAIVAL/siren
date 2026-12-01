package com.example.foldable

import androidx.compose.ui.geometry.Rect
import com.example.foldable.fold.PlayerLayoutMode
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

    private fun geometry(wDp: Float, hDp: Float): LayoutGeometry {
        val w = wDp * d
        val h = hDp * d
        return LayoutGeometry(w, h, d, Rect(0f, 40 * d, w, h - 24 * d))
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
