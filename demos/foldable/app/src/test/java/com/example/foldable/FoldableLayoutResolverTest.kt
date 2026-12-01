package com.example.foldable

import androidx.compose.ui.geometry.Rect
import com.example.foldable.fold.FoldPosture
import com.example.foldable.fold.FoldableLayoutInfo
import com.example.foldable.fold.FoldableLayoutResolver
import com.example.foldable.fold.HingeInfo
import com.example.foldable.fold.HingeOcclusion
import com.example.foldable.fold.HingeOrientation
import com.example.foldable.fold.HingeState
import com.example.foldable.fold.PlayerLayoutMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldableLayoutResolverTest {

    private val d = 2.625f

    private fun info(wDp: Float, hDp: Float, hinge: HingeInfo? = null, hasHinge: Boolean = true, displaySmallestDp: Float = 750f) =
        FoldableLayoutInfo((wDp * d).toInt(), (hDp * d).toInt(), d, hinge, hasHinge, displaySmallestDp)

    private fun vertical(xDp: Float, state: HingeState, separating: Boolean = state == HingeState.HALF_OPENED, hDp: Float = 872f) =
        HingeInfo(Rect(xDp * d, 0f, xDp * d, hDp * d), HingeOrientation.VERTICAL, state, separating, HingeOcclusion.NONE)

    private fun horizontal(yDp: Float, state: HingeState, wDp: Float = 872f) =
        HingeInfo(Rect(0f, yDp * d, wDp * d, yDp * d), HingeOrientation.HORIZONTAL, state, state == HingeState.HALF_OPENED, HingeOcclusion.NONE)

    @Test
    fun coverScreenIsFoldedAndCompact() {
        val s = FoldableLayoutResolver.resolve(info(391f, 905f, displaySmallestDp = 391f))
        assertEquals(FoldPosture.FOLDED, s.posture)
        assertEquals(PlayerLayoutMode.COMPACT, s.layoutMode)
    }

    @Test
    fun noFoldingFeatureOnInnerSplitScreenIsNotFolded() {
        // Split screen on the inner display: no fold in this window, but the display is large.
        val s = FoldableLayoutResolver.resolve(info(372f, 872f, displaySmallestDp = 750f))
        assertEquals(FoldPosture.NORMAL, s.posture)
        assertEquals(PlayerLayoutMode.COMPACT, s.layoutMode)
    }

    @Test
    fun plainPhoneIsNormal() {
        assertEquals(FoldPosture.NORMAL, FoldableLayoutResolver.posture(info(411f, 891f, hasHinge = false, displaySmallestDp = 411f)))
    }

    @Test
    fun widthClasses() {
        assertEquals(PlayerLayoutMode.COMPACT, FoldableLayoutResolver.widthClass(599.9f))
        assertEquals(PlayerLayoutMode.MEDIUM, FoldableLayoutResolver.widthClass(600f))
        assertEquals(PlayerLayoutMode.MEDIUM, FoldableLayoutResolver.widthClass(839f))
        assertEquals(PlayerLayoutMode.EXPANDED, FoldableLayoutResolver.widthClass(840f))
    }

    @Test
    fun flatUnfoldedUsesWidthNotPosture() {
        val s = FoldableLayoutResolver.resolve(info(750f, 872f, vertical(375f, HingeState.FLAT)))
        assertEquals(FoldPosture.NORMAL, s.posture)
        assertEquals(PlayerLayoutMode.MEDIUM, s.layoutMode)
        assertFalse(s.isSeparating)
    }

    @Test
    fun halfOpenedVerticalIsBook() {
        val s = FoldableLayoutResolver.resolve(info(750f, 872f, vertical(375f, HingeState.HALF_OPENED)))
        assertEquals(FoldPosture.BOOK, s.posture)
        assertEquals(PlayerLayoutMode.BOOK, s.layoutMode)
        assertTrue(s.isSeparating)
    }

    @Test
    fun halfOpenedHorizontalIsTabletop() {
        val s = FoldableLayoutResolver.resolve(info(872f, 750f, horizontal(375f, HingeState.HALF_OPENED)))
        assertEquals(FoldPosture.TABLETOP, s.posture)
        assertEquals(PlayerLayoutMode.TABLETOP, s.layoutMode)
    }

    @Test
    fun widthAloneNeverGivesBookOrTabletop() {
        for (w in listOf(300f, 700f, 1200f)) {
            val m = FoldableLayoutResolver.resolve(info(w, 800f)).layoutMode
            assertTrue(m != PlayerLayoutMode.BOOK && m != PlayerLayoutMode.TABLETOP)
        }
    }

    @Test
    fun foldNearTheEdgeDoesNotSplit() {
        // Window mostly on one side of the fold (e.g. a pop-up window): half open, but no usable split.
        val s = FoldableLayoutResolver.resolve(info(750f, 872f, vertical(60f, HingeState.HALF_OPENED)))
        assertEquals(FoldPosture.HALF_OPENED, s.posture)
        assertEquals(PlayerLayoutMode.MEDIUM, s.layoutMode)
    }

    @Test
    fun flatDualScreenWithGapUsesSplitLayout() {
        val gap = HingeInfo(Rect(540 * d, 0f, 574 * d, 720 * d), HingeOrientation.VERTICAL, HingeState.FLAT, true, HingeOcclusion.FULL)
        val s = FoldableLayoutResolver.resolve(info(1114f, 720f, gap))
        assertEquals(FoldPosture.NORMAL, s.posture)
        assertEquals(PlayerLayoutMode.BOOK, s.layoutMode)
    }
}
