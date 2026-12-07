package com.oneuibook.siren.next.look

import com.oneuibook.siren.next.art.Pixels
import com.oneuibook.siren.next.art.PreviewInk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/CANVAS_PLAN.md V5 (the glow's colours run out from the clip and darken with the distance) and V8 (the preview ink). */
class AmbientTest {
    /** A 18 × 32 frame: red top half, blue bottom half. */
    private fun frame(): IntArray = IntArray(18 * 32) { i -> if (i / 18 < 16) Pixels.argb(220, 40, 40) else Pixels.argb(40, 60, 220) }

    private fun at(g: Ambient.Glow, sw: Float, sh: Float, x: Float, y: Float): Int {
        val gx = (x / sw * g.w).toInt().coerceIn(0, g.w - 1); val gy = (y / sh * g.h).toInt().coerceIn(0, g.h - 1)
        return g.px[gy * g.w + gx]
    }

    @Test fun phoneGlowBelowTheClipIsItsFootsColourDarkeningDownwards() {
        // (a phone: the clip on top, 72 % of the height, the glow below)
        val sw = 968f; val sh = 2376f
        val g = Ambient.make(frame(), 18, 32, sw, sh, 0f, 0f, sw, 1721f)
        assertEquals(Ambient.CELLS, g.h)
        val near = at(g, sw, sh, sw / 2, 1760f)
        val far = at(g, sw, sh, sw / 2, 2360f)
        // (the clip's foot is blue: the blue runs on below it)
        assertTrue(Pixels.b(near) > Pixels.r(near) * 2)
        assertTrue(Pixels.b(far) > Pixels.r(far) * 2)
        // (darker further away, never black)
        assertTrue(Pixels.b(far) < Pixels.b(near))
        assertTrue(Pixels.b(far) > 40)
        // (the top inside the clip is red, at the edge's brightness)
        val top = at(g, sw, sh, sw / 2, 200f)
        assertTrue(Pixels.r(top) > Pixels.b(top) * 2)
    }

    @Test fun wideStageGlowsAtBothSides() {
        val sw = 1856f; val sh = 2160f
        val l = (sw - 1215f) / 2f
        val g = Ambient.make(frame(), 18, 32, sw, sh, l, 0f, l + 1215f, sh)
        val left = at(g, sw, sh, 20f, 300f); val right = at(g, sw, sh, sw - 20f, 300f)
        assertTrue(Pixels.r(left) > Pixels.b(left)); assertTrue(Pixels.r(right) > Pixels.b(right))
        val leftLow = at(g, sw, sh, 20f, 1900f)
        assertTrue(Pixels.b(leftLow) > Pixels.r(leftLow))
    }

    @Test fun brightnessFallsFromNearToFarHalfWayAtAQuarter() {
        assertEquals(Ambient.NEAR, Ambient.light(0f, 1000f), 1e-4f)
        assertEquals((Ambient.NEAR + Ambient.FAR) / 2f, Ambient.light(250f, 1000f), 1e-4f)
        assertTrue(Ambient.light(5000f, 1000f) < Ambient.FAR + 0.02f)
        assertTrue(Ambient.light(100f, 1000f) > Ambient.light(200f, 1000f))
    }

    @Test fun saturationGrowsAroundGrey() {
        val c = Pixels.argb(150, 100, 100)
        val s = Ambient.saturate(c, Ambient.SATURATION)
        assertTrue(Pixels.r(s) - Pixels.g(s) > Pixels.r(c) - Pixels.g(c))
        val grey = Pixels.argb(120, 120, 120)
        assertEquals(grey, Ambient.saturate(grey, Ambient.SATURATION))
    }

    @Test fun previewInkOverAClipIsDecidedOnTheLoopsMean() {
        val w = 18; val h = 32
        val white = IntArray(w * h) { Pixels.argb(250, 250, 250) }
        val black = IntArray(w * h) { Pixels.argb(10, 10, 10) }
        val lw = PreviewInk.region(white, w, h, 0f, 0.7f, 1f, 0.9f)!!
        val lb = PreviewInk.region(black, w, h, 0f, 0.7f, 1f, 0.9f)!!
        assertTrue(PreviewInk.lightOver(listOf(lw, lw)))
        assertFalse(PreviewInk.lightOver(listOf(lb, lb)))
        // (a loop mostly dark with a bright flash: white text stays)
        assertFalse(PreviewInk.lightOver(listOf(lb, lb, lb, lb, lb, lb, lb, lw)))
        assertFalse(PreviewInk.lightOver(emptyList()))
        // (a preview not over the clip at all: nothing read)
        assertNull(PreviewInk.region(white, w, h, 0f, 1.2f, 1f, 1.4f))
    }
}
