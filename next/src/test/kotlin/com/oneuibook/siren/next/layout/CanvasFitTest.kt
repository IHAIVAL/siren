package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/CANVAS_PLAN.md V3 with 0.0.15 b65 G6 (user: the clip at least as wide as the plateau, cut at top / foot, never at
 * the sides; "가로는 위아래만 자르면 되겠네"): the four screens of the plan's table (px as on the devices), the wolf clip's
 * 0.46, and clips that are not 9:16.
 */
class CanvasFitTest {
    private fun close(what: String, want: Float, got: Float, eps: Float = 0.005f) = assertEquals(what, want, got, eps)

    /** As wide as the stage, from its top, its own shape kept. */
    private fun fills(s: Box, f: Box, cw: Int, ch: Int) {
        assertEquals("from the left", s.l, f.l); assertEquals("as wide", s.w, f.w, 0.01f); assertEquals("from the top", s.t, f.t)
        close("shape kept", cw.toFloat() / ch, f.w / f.h)
    }

    @Test fun phoneAndCoverScreenUpright() {
        val s = Box(0f, 0f, 968f, 2376f)
        val f = CanvasFit.box(s, 1080, 1920)
        fills(s, f, 1080, 1920)
        close("72 % of the height", 0.72f, f.h / s.h)
    }

    @Test fun ultraSplitLeftPane() {
        val s = Box(0f, 0f, 928f, 2160f)
        val f = CanvasFit.box(s, 720, 1280)
        fills(s, f, 720, 1280)
        close("76 % of the height", 0.76f, f.h / s.h)
    }

    @Test fun ultraFullInnerFillsTheWidthAndLosesItsFoot() {
        // (b65 G6: was as tall, in the middle, 65 % of the width, narrower than the plateau's 72.5 %)
        val s = Box(0f, 0f, 1856f, 2160f)
        val f = CanvasFit.box(s, 1080, 1920)
        fills(s, f, 1080, 1920)
        assertTrue("wider than the plateau (72.5 %)", f.w >= 0.725f * s.w)
        assertTrue("the cut is at the foot", f.b > s.b)
    }

    @Test fun ultraSideHalfFillsLosingItsFoot() {
        val s = Box(1080f, 0f, 2160f, 1856f)
        val f = CanvasFit.box(s, 1080, 1920)
        fills(s, f, 1080, 1920)
        close("3.4 % cut, all at the foot", 0.034f, (f.b - s.b) / s.h, 0.001f)
    }

    @Test fun wolfClipNarrowerThanNineSixteen() {
        // (the wolf clip of the b65 capture, 0.46 wide to tall, on the four screens: always as wide as the stage)
        for (s in listOf(Box(0f, 0f, 968f, 2376f), Box(0f, 0f, 928f, 2160f), Box(0f, 0f, 1856f, 2160f), Box(1080f, 0f, 2160f, 1856f))) {
            val f = CanvasFit.box(s, 460, 1000)
            fills(s, f, 460, 1000)
        }
    }

    @Test fun otherShapes() {
        // (a square clip on a phone: as wide, from the top, the rest below)
        val phone = Box(0f, 0f, 400f, 880f)
        assertEquals(Box(0f, 0f, 400f, 400f), CanvasFit.box(phone, 600, 600))
        // (a wide clip on a wide stage: as wide, from the top, no bands left and right)
        val wide = Box(0f, 0f, 1600f, 800f)
        val f0 = CanvasFit.box(wide, 1080, 810)
        fills(wide, f0, 1080, 810)
        // (nothing to place: the stage)
        val s = Box(0f, 0f, 100f, 160f)
        assertEquals(s, CanvasFit.box(s, 0, 0))
    }
}
