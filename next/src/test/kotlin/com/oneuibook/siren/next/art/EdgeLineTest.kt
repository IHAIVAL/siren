package com.oneuibook.siren.next.art

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import com.oneuibook.siren.next.look.MirrorCanvas
import com.oneuibook.siren.next.look.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * User 12-23 20:47 KST, LOOM on the 폴드 울트라 cover screen: a thin dark line across the player where the cover meets the
 * mirror over it, and a faint one down its left edge. The cover file's own first row and column ([EdgeLine]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class EdgeLineTest {
    @Before fun inline() { Stage.inline = true }

    /** A soft picture, [n] px: light at the top left, darker to the foot; [dark]: its first row and column that much darker. */
    private fun cover(dark: Float, n: Int = 640): Bitmap {
        val px = IntArray(n * n) { i ->
            val x = i % n; val y = i / n
            val k = (if (y == 0) 1f - dark else 1f) * (if (x == 0) 1f - dark * 0.7f else 1f)
            fun c(v: Float) = (v * k).roundToInt().coerceIn(0, 255)
            (0xFF shl 24) or (c(190f - 60f * y / n) shl 16) or (c(130f + 20f * x / n) shl 8) or c(125f)
        }
        return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
    }

    private fun light(p: Int) = 0.299f * (p shr 16 and 255) + 0.587f * (p shr 8 and 255) + 0.114f * (p and 255)

    /** How much darker than the rows on either side the darkest row round the seam is, drawn as on the 폴드 울트라 cover screen. */
    private fun seam(c: Bitmap): Float {
        val d = 968f / 391f
        val out = Bitmap.createBitmap(968, 2376, Bitmap.Config.ARGB_8888)
        val top = 62.2f * d
        Stage { }.draw(Canvas(out), c, MirrorCanvas.build(c), RectF(0f, 0f, 968f, 2376f), RectF(0f, top, 968f, top + 968f), d, 30f * d, phone = true)
        fun row(y: Int) = (0 until 968 step 8).map { light(out.getPixel(it, y)) }.average().toFloat()
        val at = top.roundToInt()
        return (at - 4..at + 4).maxOf { y -> minOf(row(y - 3), row(y + 3)) - row(y) }
    }

    @Test fun theLineIsTakenOff() {
        val lined = cover(0.14f)
        assertEquals(listOf(EdgeLine.Side.TOP, EdgeLine.Side.LEFT), EdgeLine.sides(lined))
        val clean = EdgeLine.without(lined)
        assertTrue(EdgeLine.sides(clean).isEmpty())
        for (i in listOf(5, 300, 639)) { assertEquals(lined.getPixel(i, 1), clean.getPixel(i, 0)); assertEquals(clean.getPixel(1, i), clean.getPixel(0, i)) }
        assertEquals("the rest as it was", lined.getPixel(320, 320), clean.getPixel(320, 320))
        assertTrue("seen before: ${seam(lined)}", seam(lined) > 10f)
        assertTrue("gone: ${seam(clean)}", seam(clean) < 1.5f)
    }

    @Test fun aPictureWithNoLineIsLeftAlone() {
        val plain = cover(0f)
        assertSame(plain, EdgeLine.without(plain))
        // a frame wider than one pixel is the picture's own, and so is a side that darkens evenly toward its edge
        val n = 200
        val framed = Bitmap.createBitmap(IntArray(n * n) { i -> if (i / n < 3 || i % n < 3) 0xFF202020.toInt() else 0xFFD0D0D0.toInt() }, n, n, Bitmap.Config.ARGB_8888)
        assertTrue(EdgeLine.sides(framed).isEmpty())
        val fading = Bitmap.createBitmap(IntArray(n * n) { i -> val v = minOf(200, 40 + 12 * (i / n)); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }, n, n, Bitmap.Config.ARGB_8888)
        assertTrue(EdgeLine.sides(fading).isEmpty())
        // a busy picture: rows that differ pixel by pixel, not one way all along
        val r = java.util.Random(7)
        val busy = Bitmap.createBitmap(IntArray(n * n) { (0xFF shl 24) or r.nextInt(0xFFFFFF) }, n, n, Bitmap.Config.ARGB_8888)
        assertTrue(EdgeLine.sides(busy).isEmpty())
    }

    @Test fun aSheetMadeWithTheLineIsMadeAgain() {
        val lined = cover(0.14f); val clean = EdgeLine.without(lined); val at = EdgeLine.sides(lined)
        fun stale(c: Bitmap) = MirrorCanvas.build(c).let { EdgeLine.stale(it.bitmap, it.cell, it.margin, clean, at) }
        assertTrue(stale(lined))
        assertFalse("never again and again", stale(clean))
        val asIs = MirrorCanvas.build(lined)
        assertFalse("a cover without a line keeps its sheet", EdgeLine.stale(asIs.bitmap, asIs.cell, asIs.margin, clean, emptyList()))
    }
}
