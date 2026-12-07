package com.oneuibook.siren.next.layout

import org.junit.Assert.assertEquals
import org.junit.Test

/** docs/CANVAS_PLAN.md V3: the four screens of the plan's table (px as on the devices), and clips that are not 9:16. */
class CanvasFitTest {
    private fun close(what: String, want: Float, got: Float, eps: Float = 0.005f) = assertEquals(what, want, got, eps)

    @Test fun phoneAndCoverScreenUpright() {
        val s = Box(0f, 0f, 968f, 2376f)
        val f = CanvasFit.box(s, 1080, 1920)
        assertEquals(Box(0f, 0f, 968f, f.b), f)
        close("72 % of the height", 0.72f, f.h / s.h)
    }

    @Test fun ultraSplitLeftPane() {
        val s = Box(0f, 0f, 928f, 2160f)
        val f = CanvasFit.box(s, 720, 1280)
        assertEquals(0f, f.t); assertEquals(928f, f.w)
        close("76 % of the height", 0.76f, f.h / s.h)
    }

    @Test fun ultraFullInnerStandsInTheMiddle() {
        val s = Box(0f, 0f, 1856f, 2160f)
        val f = CanvasFit.box(s, 1080, 1920)
        assertEquals(0f, f.t); assertEquals(2160f, f.b)
        close("65 % of the width", 0.65f, f.w / s.w)
        close("in the middle", s.cx, f.cx, 0.01f)
    }

    @Test fun ultraSideHalfFillsLosingAThinBandTopAndFoot() {
        val s = Box(1080f, 0f, 2160f, 1856f)
        val f = CanvasFit.box(s, 1080, 1920)
        assertEquals(1080f, f.l); assertEquals(2160f, f.r)
        val cut = (f.h - s.h) / 2f
        close("1.7 % cut at the top", 0.017f, cut / s.h, 0.001f)
        close("as much at the foot", f.b - s.b, cut, 0.01f)
    }

    @Test fun otherShapes() {
        // (a square clip on a phone: as wide, from the top)
        val phone = Box(0f, 0f, 400f, 880f)
        assertEquals(Box(0f, 0f, 400f, 400f), CanvasFit.box(phone, 600, 600))
        // (a wide clip on a wide stage: as tall, centred, bands left and right)
        val wide = Box(0f, 0f, 1600f, 800f)
        val f0 = CanvasFit.box(wide, 1080, 810)
        close("as tall", 800f, f0.h); close("centred", 800f, f0.cx, 0.01f); close("4:3 kept", 1080f / 810f, f0.w / f0.h)
        // (just over the thin band: stays standing, never stretched)
        val s = Box(0f, 0f, 100f, 160f)
        val f = CanvasFit.box(s, 9, 16)
        assertEquals(160f, f.h); close("9:16 kept", 9f / 16f, f.w / f.h)
        // (nothing to place: the stage)
        assertEquals(s, CanvasFit.box(s, 0, 0))
    }
}
