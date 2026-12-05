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

    @Test fun bottomMirrorDarkensToItsEndAndStartsAsTheCover() {
        val st = Mirror.strips(flat(200), 400f, 400f, 600f, false, Mirror.IMM_BOTTOM_BLUR_SHARE, Mirror.IMM_DARK_END, Mirror.IMM_BG_BLUR, 2.625f)
        val small = st[0]
        assertEquals(160, small.width)
        assertEquals(Math.round(160 * 600f / 400f), small.height)
        val first = Color.red(small.getPixel(80, 0)); val last = Color.red(small.getPixel(80, small.height - 1))
        assertEquals("as the cover at its edge", 200f, first.toFloat(), 3f)
        assertEquals("darkened by IMM_DARK_END at its end", 200f * (1f - Mirror.IMM_DARK_END), last.toFloat(), 3f)
        val sharp = st[1]
        assertEquals(400, sharp.width)
        assertEquals("the sharp start covers SHARP_SHARE of the length", Math.round(400 * 600f * Mirror.SHARP_SHARE / 400f), sharp.height)
        assertEquals("whole at its start", 255, Color.alpha(sharp.getPixel(200, 0)))
        assertTrue("gone at its end", Color.alpha(sharp.getPixel(200, sharp.height - 1)) < 8)
    }
}
