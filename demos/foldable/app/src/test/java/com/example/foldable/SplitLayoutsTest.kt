package com.example.foldable

import androidx.compose.ui.geometry.Rect
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.split.HomeMotion
import com.example.foldable.split.PanelEntry
import com.example.foldable.split.ShellFrame
import com.example.foldable.split.ShellGeometry
import com.example.foldable.split.SplitLayouts
import com.example.foldable.ui.cropSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitLayoutsTest {

    private val d = 2.625f
    private fun geo(wDp: Float, hDp: Float, mode: PlayerLayoutMode): ShellGeometry {
        val w = wDp * d
        val h = hDp * d
        return ShellGeometry(w, h, d, Rect(0f, 32 * d, w, h - 24 * d), mode)
    }

    private val fold = geo(750f, 872f, PlayerLayoutMode.MEDIUM)
    private val tablet = geo(1280f, 800f, PlayerLayoutMode.EXPANDED)
    private val cover = geo(391f, 905f, PlayerLayoutMode.COMPACT)

    private fun frame(g: ShellGeometry, open: Float, full: Float = 0f, entry: PanelEntry = PanelEntry.MORPH, home: HomeMotion = HomeMotion.HOLD, settled: Boolean = false) =
        SplitLayouts.frame(g, entry, home, open, full, settled)

    private fun inside(inner: Rect, outer: Rect) =
        inner.left >= outer.left - 1 && inner.top >= outer.top - 1 && inner.right <= outer.right + 1 && inner.bottom <= outer.bottom + 1

    private fun playerParts(f: ShellFrame) = listOf(f.art.bounds, f.info.bounds, f.progress.bounds, f.controls.bounds, f.buttons.bounds)

    @Test
    fun unfoldedBottomRowIsFixedHalfAndHalf() {
        val closed = frame(fold, 0f)
        val split = frame(fold, 1f, settled = true)
        assertEquals(closed.tabs.bounds, split.tabs.bounds)
        assertEquals(closed.bar, split.bar)
        assertTrue(closed.tabs.bounds.right <= fold.width / 2)
        assertTrue(closed.bar.left >= fold.width / 2)
    }

    @Test
    fun unfoldedSplitIsHomeLeftPanelRightWithAThinLine() {
        val f = frame(fold, 1f, settled = true)
        assertEquals(fold.width / 2 + 2 * d, f.panel.left, 1f)
        assertEquals(fold.width / 2 - 2 * d, f.homeClip.right, 1f)
        assertEquals(fold.width, f.panel.right, 0.5f)
        // device edge corners are left square, only the split-line side is rounded
        assertEquals(0f, f.panelCornerEnd, 0.01f)
        assertEquals(10 * d, f.panelCornerStart, 0.1f)
        for (r in playerParts(f)) assertTrue("$r outside panel", inside(r, f.panel))
    }

    @Test
    fun tabletGoesMenu3Home7ToHome3Player7() {
        val closed = frame(tablet, 0f)
        assertEquals(tablet.width * 0.3f, closed.menu.bounds.right + 2 * d, 1f)
        assertEquals(0f, closed.tabs.alpha, 0.01f)
        val split = frame(tablet, 1f, settled = true)
        assertTrue(split.menu.bounds.right <= 0f)
        assertEquals(1f, split.tabs.alpha, 0.01f)
        assertEquals(tablet.width * 0.3f - 2 * d, split.homeClip.right, 1f)
        assertEquals(tablet.width * 0.3f + 2 * d, split.panel.left, 1f)
    }

    @Test
    fun fullScreenCoversTheWindow() {
        for (g in listOf(fold, tablet, cover)) {
            val f = frame(g, 1f, 1f)
            assertEquals(Rect(0f, 0f, g.width, g.height), f.panel)
            assertEquals(0f, f.panelCornerStart, 0.01f)
        }
    }

    @Test
    fun phoneWidthOpensStraightToFull() {
        assertEquals(frame(cover, 1f, 0f).panel, frame(cover, 1f, 1f).panel)
        assertEquals(Rect(0f, 0f, cover.width, cover.height), frame(cover, 1f).panel)
    }

    @Test
    fun morphStartsAsTheMusicBar() {
        for (g in listOf(fold, tablet, cover)) {
            val f = frame(g, 0f)
            assertEquals(f.bar, f.panel)
            assertTrue(inside(f.art.bounds, f.bar))
            assertTrue(inside(f.info.bounds.copy(right = f.info.bounds.left + 1), f.bar))
            assertEquals(0f, f.controls.alpha, 0.01f)
            assertEquals(0f, f.barCardAlpha, 0.01f)
            assertEquals(1f, f.barButtonsAlpha, 0.01f)
        }
    }

    @Test
    fun morphMovesContinuously() {
        val a = frame(fold, 0f).art.bounds
        val m = frame(fold, 0.5f).art.bounds
        val b = frame(fold, 1f).art.bounds
        assertTrue(m.width > a.width && m.width < b.width)
        assertTrue(m.left > minOf(a.left, b.left) - 1 && m.left < maxOf(a.left, b.left) + 1)
    }

    @Test
    fun morphFadeFliesTheCoverButFadesTheText() {
        val mf = PanelEntry.MORPH_FADE
        for (g in listOf(fold, tablet)) {
            val start = frame(g, 0f, entry = mf)
            assertEquals(start.bar, start.panel)
            assertEquals(frame(g, 0f).art, start.art)
            assertEquals(1f, start.info.alpha, 0.01f)
            assertTrue(inside(start.info.bounds.copy(right = start.info.bounds.left + 1), start.bar))
            // Around the swap the text is hidden, so its jump into the panel is never seen.
            assertEquals(0f, frame(g, 0.35f, entry = mf).info.alpha, 0.01f)
            assertEquals(frame(g, 0.5f).art, frame(g, 0.5f, entry = mf).art)
            val mid = frame(g, 0.7f, entry = mf)
            for (e in listOf(mid.info, mid.progress, mid.controls)) assertTrue(inside(e.bounds, mid.panel))
            val end = frame(g, 1f, entry = mf)
            val morphEnd = frame(g, 1f)
            assertEquals(morphEnd.info.bounds.topLeft.x, end.info.bounds.topLeft.x, 0.5f)
            assertEquals(morphEnd.controls.bounds.topLeft.y, end.controls.bounds.topLeft.y, 0.5f)
            assertEquals(1f, end.controls.alpha, 0.01f)
            assertEquals(0f, end.barCardAlpha, 0.01f)
        }
    }

    @Test
    fun otherEntriesStartHidden() {
        assertEquals(0f, frame(fold, 0f, entry = PanelEntry.RISE).panel.height, 0.5f)
        assertEquals(0f, frame(fold, 0f, entry = PanelEntry.FADE).panelAlpha, 0.01f)
        assertTrue(frame(fold, 0f, entry = PanelEntry.SLIDE).panel.left >= fold.width - 1)
        for (e in listOf(PanelEntry.RISE, PanelEntry.FADE, PanelEntry.SLIDE)) {
            assertEquals(1f, frame(fold, 0f, entry = e).barCardAlpha, 0.01f)
            assertEquals(frame(fold, 1f, entry = PanelEntry.MORPH).panel, frame(fold, 1f, entry = e).panel)
        }
    }

    @Test
    fun heldHomeKeepsItsWidthUntilThePanelSettles() {
        val closedW = frame(fold, 0f).homeContent.width
        assertEquals(closedW, frame(fold, 0.5f).homeContent.width, 0.5f)
        assertEquals(closedW, frame(fold, 1f, settled = false).homeContent.width, 0.5f)
        assertEquals(frame(fold, 1f, settled = true).homeClip.width, frame(fold, 1f, settled = true).homeContent.width, 0.5f)
        assertTrue(frame(fold, 1f, settled = true).homeContent.width < closedW)
    }

    @Test
    fun squeezedHomeNarrowsAlong() {
        val w0 = frame(fold, 0f, home = HomeMotion.SQUEEZE).homeContent.width
        val w5 = frame(fold, 0.5f, home = HomeMotion.SQUEEZE).homeContent.width
        val w1 = frame(fold, 1f, home = HomeMotion.SQUEEZE).homeContent.width
        assertTrue(w5 < w0 && w5 > w1)
    }

    @Test
    fun blendIsContinuous() {
        val a = frame(cover, 1f, 1f)
        val b = frame(fold, 1f, 1f)
        val m = ShellFrame.lerp(a, b, 0.5f)
        assertEquals((a.panel.width + b.panel.width) / 2, m.panel.width, 1f)
    }

    @Test
    fun cropKeepsTheCentre() {
        val (off, size) = cropSource(640, 640, 200f, 100f)
        assertEquals(640, size.width)
        assertEquals(320, size.height)
        assertEquals(160, off.y)
    }
}
