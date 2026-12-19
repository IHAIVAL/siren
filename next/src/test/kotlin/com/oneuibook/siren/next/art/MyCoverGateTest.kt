package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.art.MyCoverGate.Rule
import com.oneuibook.siren.next.art.MyCoverGate.Shape
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** 3.3.0 E1 (docs/COVER_EDIT_PLAN.md 2, 3, 5): a photo crop's rules at their edges, and the edit screen's arithmetic. */
class MyCoverGateTest {
    @Test fun shapes() {
        assertEquals(Shape.SQUARE, MyCoverGate.shapeOf(1000, 1029))
        assertEquals(Shape.TALL, MyCoverGate.shapeOf(1000, 1040))
        assertEquals(Shape.WIDE, MyCoverGate.shapeOf(1040, 1000))
        assertEquals(Shape.TALL, MyCoverGate.shapeOf(900, 1600))
        assertEquals(Shape.WIDE, MyCoverGate.shapeOf(1600, 900))
    }

    @Test fun ratioEdges() {
        assertTrue(MyCoverGate.check(900, 1600).isEmpty()) // 9:16
        assertTrue(MyCoverGate.check(1600, 900).isEmpty()) // 16:9
        assertTrue(MyCoverGate.check(899, 1600).isEmpty()) // a pixel's rounding
        assertEquals(listOf(Rule.SHAPE), MyCoverGate.check(800, 1600)) // 1:2
        assertEquals(listOf(Rule.SHAPE), MyCoverGate.check(2000, 1000)) // 2:1
    }

    @Test fun sizeEdges() {
        assertTrue(MyCoverGate.check(480, 480).isEmpty())
        assertEquals(listOf(Rule.SIZE), MyCoverGate.check(479, 479))
        assertEquals(listOf(Rule.SIZE), MyCoverGate.check(853, 479))
        assertEquals(listOf(Rule.SHAPE, Rule.SIZE), MyCoverGate.check(1000, 400))
    }

    @Test fun representativeSquare() {
        // (tall: along its height, at [at]; wide: always its middle; square: itself)
        assertArrayEquals(intArrayOf(0, 0, 900), MyCoverGate.square(900, 1600, 0f))
        assertArrayEquals(intArrayOf(0, 700, 900), MyCoverGate.square(900, 1600, 1f))
        assertArrayEquals(intArrayOf(0, 350, 900), MyCoverGate.square(900, 1600, 0.5f))
        assertArrayEquals(intArrayOf(350, 0, 900), MyCoverGate.square(1600, 900, 0f))
        assertArrayEquals(intArrayOf(0, 0, 1000), MyCoverGate.square(1000, 1000, 0.2f))
    }

    @Test fun readSizes() {
        assertEquals(1, MyCoverGate.sample(2560, 1440))
        assertEquals(2, MyCoverGate.sample(5120, 2880))
        assertEquals(1, MyCoverGate.sample(4032, 3024)) // 2016 would be under 2560
        assertArrayEquals(intArrayOf(1440, 810), MyCoverGate.fitLong(2560, 1440, 1440))
        assertArrayEquals(intArrayOf(800, 600), MyCoverGate.fitLong(800, 600, 1440))
    }

    private fun near(a: Float, b: Float) = assertTrue("$a vs $b", abs(a - b) < 0.002f)

    @Test fun fitFramesOfEachShape() {
        val sq = CropMath.fit(4000, 3000, 1f)
        near(sq.w(4000), 3000f); near(sq.h(3000), 3000f); near(sq.l, 0.125f)
        val tall = CropMath.fit(4000, 3000, 3f / 4f)
        near(tall.h(3000), 3000f); near(tall.w(4000), 2250f)
        // (asked wider than 16:9: 16:9)
        val wide = CropMath.fit(4000, 1000, 4f)
        near(wide.w(4000) / wide.h(1000), 16f / 9f)
        near(CropMath.original(4000, 1000), 16f / 9f)
        near(CropMath.original(3000, 4000), 0.75f)
    }

    @Test fun panStaysInThePhoto() {
        val c = CropMath.fit(4000, 3000, 1f)
        val left = CropMath.pan(c, 4000, 3000, 10_000f, 0f) // photo dragged far right: box at the left edge
        near(left.l, 0f); near(left.w(4000), 3000f)
        val right = CropMath.pan(c, 4000, 3000, -10_000f, 0f)
        near(right.r, 1f)
        val moved = CropMath.pan(c, 4000, 3000, -100f, 0f)
        near(moved.l * 4000, 600f)
    }

    @Test fun zoomKeepsRatioAndFloor() {
        val c = CropMath.fit(4000, 3000, 1f)
        val z = CropMath.zoom(c, 4000, 3000, 2f)
        near(z.w(4000), 1500f); near(z.h(3000), 1500f)
        // (the box's middle stays)
        near((z.l + z.r) / 2f, 0.5f)
        val far = CropMath.zoom(c, 4000, 3000, 100f)
        near(far.w(4000), 480f)
        val out = CropMath.zoom(z, 4000, 3000, 0.01f)
        near(out.h(3000), 3000f)
    }

    @Test fun cornerDragChangesShapeWithinRange() {
        val c = CropMath.fit(4000, 3000, 1f) // 3000 square, l = 500
        val wider = CropMath.corner(c, 4000, 3000, right = true, bottom = true, dx = 400f, dy = 0f)
        near(wider.w(4000), 3400f); near(wider.l * 4000, 500f)
        val narrow = CropMath.corner(c, 4000, 3000, right = true, bottom = true, dx = -2500f, dy = 0f)
        // (narrower than 9:16 gives way: the height follows)
        val r = narrow.w(4000) / narrow.h(3000)
        assertTrue(r >= MyCoverGate.MIN_RATIO - 0.002f)
        assertTrue(narrow.w(4000) >= 479.5f)
        val topLeft = CropMath.corner(c, 4000, 3000, right = false, bottom = false, dx = 200f, dy = 300f)
        near(topLeft.r * 4000, 3500f); near(topLeft.b, 1f)
    }

    @Test fun squareGuideMoves() {
        val tall = CropMath.fit(3000, 4000, 9f / 16f)
        val down = CropMath.moveSquare(tall, 3000, 4000, 10_000f)
        near(down.sq, 1f)
        val up = CropMath.moveSquare(down, 3000, 4000, -10_000f)
        near(up.sq, 0f)
        val sq = CropMath.fit(3000, 4000, 1f)
        near(CropMath.moveSquare(sq, 3000, 4000, 500f).sq, 0.5f)
        assertArrayEquals(intArrayOf(500, 0, 3000, 3000), CropBox(0.125f, 0f, 0.875f, 1f).px(4000, 3000))
    }
}
