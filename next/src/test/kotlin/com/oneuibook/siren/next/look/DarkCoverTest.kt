package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * User 12-15 "블러 색 확인좀. 내 생각엔 까만톤이 되어야 하는데" (phone on its side, Spider-Verse soundtrack: a black cover
 * with two red-rimmed lavender eyes gave a pink and purple background): a mostly black cover keeps a black background,
 * its colours as hints; a coloured cover keeps its glows as they were.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DarkCoverTest {
    /** Black, two eyes: red rims around lavender, about a quarter of the cover. */
    private fun eyes(ground: Int = Color.BLACK): Bitmap {
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        b.eraseColor(ground)
        val c = Canvas(b)
        val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(226, 18, 30) }
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(214, 208, 246) }
        c.drawOval(RectF(8f, 10f, 44f, 56f), red); c.drawOval(RectF(52f, 10f, 88f, 56f), red)
        c.drawOval(RectF(13f, 15f, 39f, 51f), white); c.drawOval(RectF(57f, 15f, 83f, 51f), white)
        return b
    }

    private fun back(cover: Bitmap, dark: Boolean): Bitmap {
        Stage.inline = true; MusicBackgroundEffect.inline = true
        val w = 400; val h = 180
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Stage {}.drawBack(Canvas(out), cover, RectF(0f, 0f, w.toFloat(), h.toFloat()), 1f, dark = dark)
        return out
    }

    /** Mean of the right half (where the lyrics and the plateau are, beside the cover). */
    private fun rightMean(b: Bitmap): IntArray {
        var r = 0L; var g = 0L; var bl = 0L; var n = 0
        for (y in 0 until b.height) for (x in b.width / 2 until b.width) {
            val p = b.getPixel(x, y); r += Color.red(p); g += Color.green(p); bl += Color.blue(p); n++
        }
        return intArrayOf((r / n).toInt(), (g / n).toInt(), (bl / n).toInt())
    }

    @Test fun aMostlyBlackCoverKeepsABlackBackground() {
        val cov = eyes()
        val colors = AlbumColorExtractor.extract(cov)
        assertTrue("the cover reads as mostly black: ${colors.dark}", colors.dark > 0.6f)
        for (dark in listOf(true, false)) {
            val m = rightMean(back(cov, dark))
            val v = maxOf(m[0], m[1], m[2])
            // (before 12-15: 121, 70, 97 here, a pink and purple background)
            assertTrue("black, not pink or purple (theme dark=$dark): ${m.toList()}", v <= 72)
        }
    }

    @Test fun aColouredCoverKeepsItsGlowsWhole() {
        // the same eyes on a coloured ground: nothing near black, glows as before
        val cov = eyes(Color.rgb(40, 120, 200))
        val colors = AlbumColorExtractor.extract(cov)
        assertTrue("nothing black: ${colors.dark}", colors.dark < 0.05f)
        assertEquals(1f, GlowGradientGenerator.lit(colors.dark), 0f)
        val g = GlowGradientGenerator.generate(colors)
        assertEquals(GlowGradientGenerator.PRIMARY_ALPHA, g.portrait[0].alpha, 0f)
        assertEquals(GlowGradientGenerator.luminous(colors.primary), g.portrait[0].color)
        val m = rightMean(back(cov, dark = true))
        assertTrue("a coloured background, lit: ${m.toList()}", maxOf(m[0], m[1], m[2]) > 70)
    }

    @Test fun glowsFadeWithTheBlackShare() {
        assertEquals(1f, GlowGradientGenerator.lit(0.3f), 0f)
        assertEquals(GlowGradientGenerator.DARK_MIN_LIT, GlowGradientGenerator.lit(0.95f), 1e-5f)
        val mid = GlowGradientGenerator.lit(0.7f)
        assertTrue(mid > GlowGradientGenerator.DARK_MIN_LIT && mid < 1f)
    }
}
