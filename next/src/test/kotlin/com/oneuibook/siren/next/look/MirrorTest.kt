package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The mirrors are the old player's (NowPlaying.mirrorStrips / blurCurve), value for value. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MirrorTest {
    private fun flat(v: Int) = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(v, v, v)) }

    @Test fun blurCurveIsTheOldOne() {
        assertEquals(0f, Mirror.blurCurve(0f), 1e-4f)
        assertEquals(1f, Mirror.blurCurve(1f), 1e-4f)
        assertEquals(1f, Mirror.blurCurve(Mirror.BLUR_FULL_AT), 1e-4f)
        var last = -1f
        for (i in 0..100) { val v = Mirror.blurCurve(i / 100f); assertTrue("never goes back at $i", v >= last); last = v }
        // (old 0.20.0 values: smoothstep plus a tenth of the fast curve, whole at 90%)
        val u = 0.5f / 0.9f; val q = 1f - u
        assertEquals(0.9f * u * u * (3f - 2f * u) + 0.1f * (1f - q * q), Mirror.blurCurve(0.5f), 1e-5f)
    }

    // (replaces the old per-size strips' test: b27 the mirrors are one 3×3 sheet per track, user 12-05)
    @Test fun sheetIsTheCoverWithAllFourSidesAndCornersTurnedOver() {
        // a cover with a different colour in each quarter: each mirror must meet the cover edge it hangs off
        val cov = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) for (x in 0 until 64) cov.setPixel(x, y, Color.rgb(if (x < 32) 200 else 40, if (y < 32) 200 else 40, 120))
        val sh = MirrorCanvas.build(cov)
        val c = sh.cell; val m = sh.margin; val b = sh.bitmap
        assertEquals(c + 2 * m, b.width)
        fun px(x: Int, y: Int) = b.getPixel(x, y)
        // the cover cell is the cover, whole
        assertEquals(200f, Color.red(px(m + 4, m + 4)).toFloat(), 4f)
        assertEquals(255, Color.alpha(px(m + c / 2, m + c / 2)))
        // just past each edge the mirror is the cover's own edge colour (turned over toward that side), not a jump
        assertEquals("below, left half stays red", 200f, Color.red(px(m + 8, m + c + 2)).toFloat(), 8f)
        assertEquals("below, the bottom half's green", 40f, Color.green(px(m + 8, m + c + 2)).toFloat(), 8f)
        assertEquals("right of the right half", 40f, Color.red(px(m + c + 2, m + 8)).toFloat(), 8f)
        assertEquals("above the top half", 200f, Color.green(px(m + 8, m - 2)).toFloat(), 8f)
        // corner: both ways (the bottom-right corner touches the cover's bottom-right quarter)
        assertEquals(40f, Color.red(px(m + c + 2, m + c + 2)).toFloat(), 8f)
        assertEquals(40f, Color.green(px(m + c + 2, m + c + 2)).toFloat(), 8f)
        // melting to nothing at the rim
        assertTrue(Color.alpha(px(m + c / 2, b.height - 1)) < 8)
        assertTrue(Color.alpha(px(0, 0)) < 8)
        // (b30, user "블러가 아래만 더 큰것도 문제야": the same blur and darkening on every side and at the same corner distance)
        val below = MirrorCanvas.at(0.5f, 1.2f); val above = MirrorCanvas.at(0.5f, -0.2f)
        val left = MirrorCanvas.at(-0.2f, 0.5f); val right = MirrorCanvas.at(1.2f, 0.5f)
        for (a in listOf(above, left, right)) { assertEquals(below.blur, a.blur, 1e-5f); assertEquals(below.dark, a.dark, 1e-5f) }
        // (b30 "미러 꼬라지": no sharp copy beside the cover; a few % of a cover out the blur is already well on its way)
        assertTrue("blurred right at the edge", MirrorCanvas.at(0.5f, 1.03f).blur > 0.18f)
        assertEquals(MirrorCanvas.DARK_END, MirrorCanvas.at(0.5f, 1f + MirrorCanvas.LENGTH).dark, 1e-4f)
        assertEquals(MirrorCanvas.DARK_END, MirrorCanvas.at(0.5f, -MirrorCanvas.LENGTH).dark, 1e-4f)
        assertEquals(0f, MirrorCanvas.at(0.5f, 1f).dark, 1e-4f)
    }
}
