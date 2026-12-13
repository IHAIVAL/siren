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
        // (next-compare run 3: the old bottom mirror's curve over its length, on every side: the cover's colours run on at
        // the edge and the blur grows steadily; b30's steep start made the dark foggy band. No long sharp copy either:
        // a fifth of a cover out it is well blurred, more than a tenth of the full blur)
        for (t in listOf(0.1f, 0.25f, 0.5f, 0.75f)) assertEquals(Mirror.blurCurve(t), MirrorCanvas.at(0.5f, 1f + t * MirrorCanvas.LENGTH).blur, 1e-5f)
        assertTrue("blur under way a fifth of a cover out", MirrorCanvas.at(0.5f, 1.2f).blur > 0.1f)
        assertTrue("the mirror is still there where it starts to melt", MirrorCanvas.at(0.5f, 1f + MirrorCanvas.MELT_FROM).alpha > 0.99f)
        assertEquals(MirrorCanvas.DARK_END, MirrorCanvas.at(0.5f, 1f + MirrorCanvas.LENGTH).dark, 1e-4f)
        assertEquals(MirrorCanvas.DARK_END, MirrorCanvas.at(0.5f, -MirrorCanvas.LENGTH).dark, 1e-4f)
        assertEquals(0f, MirrorCanvas.at(0.5f, 1f).dark, 1e-4f)
    }

    /**
     * Old mirrorEnd (Ally QA 12-06, light theme: under the strip Next was far darker than 0.20.0): on a one-column
     * window the mirror under the cover melts into the album background over its whole length, so at the window's foot
     * there is the background alone, not the mirror at its darkest; right under the cover the mirror is whole.
     */
    @Test fun mirrorUnderTheCoverMeltsIntoTheBackgroundByTheWindowsFoot() {
        Stage.inline = true; MusicBackgroundEffect.inline = true
        val cov = flat(128)
        val sheet = MirrorCanvas.build(cov)
        val W = 240; val H = 400
        val pane = android.graphics.RectF(0f, 0f, W.toFloat(), H.toFloat())
        val art = android.graphics.RectF(0f, 0f, W.toFloat(), W.toFloat())
        fun shot(mirror: Boolean): Bitmap {
            val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            val st = Stage {}
            if (mirror) st.draw(c, cov, sheet, pane, art, 1f, 0f, phone = true, dark = false) else st.drawBack(c, cov, pane, 1f, dark = false)
            return b
        }
        val with = shot(true); val back = shot(false)
        fun lum(b: Bitmap, x: Int, y: Int) = Color.red(b.getPixel(x, y)) * 0.3f + Color.green(b.getPixel(x, y)) * 0.59f + Color.blue(b.getPixel(x, y)) * 0.11f
        assertEquals("the foot is the background", lum(back, W / 2, H - 2), lum(with, W / 2, H - 2), 6f)
        assertEquals("three quarters down too, nearly", lum(back, W / 2, W + (H - W) * 3 / 4), lum(with, W / 2, W + (H - W) * 3 / 4), 30f)
        assertEquals("whole under the cover's edge", 128f, lum(with, W / 2, W + 3), 14f)
    }

    /**
     * Old drawPlateauLyricsBg (Ally QA 12-06, 와이드 폴드 unfolded: the cover's columns showed down Next's whole card): the
     * card's ground is the background and, on one column, the mirror, never the cover; where the card lies over the cover
     * there is the background alone.
     */
    @Test fun plateauGroundIsBackgroundAndMirrorWithoutTheCover() {
        Stage.inline = true; MusicBackgroundEffect.inline = true
        val cov = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) for (x in 0 until 64) cov.setPixel(x, y, if ((x / 8) % 2 == 0) Color.rgb(250, 20, 20) else Color.rgb(20, 20, 250))
        val sheet = MirrorCanvas.build(cov)
        val W = 240; val H = 400
        val pane = android.graphics.RectF(0f, 0f, W.toFloat(), H.toFloat())
        val art = android.graphics.RectF(0f, 0f, W.toFloat(), W.toFloat())
        fun shot(draw: (Stage, android.graphics.Canvas) -> Unit) = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { draw(Stage {}, android.graphics.Canvas(it)) }
        val back = shot { st, c -> st.drawBack(c, cov, pane, 1f, dark = false) }
        val ground = shot { st, c -> st.drawGround(c, cov, sheet, pane, art, 1f, phone = true, dark = false) }
        val wide = shot { st, c -> st.drawGround(c, cov, sheet, pane, art, 1f, phone = false, dark = false) }
        // over the cover: the background, not the cover's stripes
        for (x in listOf(20, 100, 180)) assertEquals("over the cover at $x", back.getPixel(x, W - 30), ground.getPixel(x, W - 30))
        // under it on one column the mirror is there (it differs from the background alone), on two columns it is not
        var differs = 0
        for (x in 4 until W step 8) if (kotlin.math.abs(Color.red(back.getPixel(x, W + 6)) - Color.red(ground.getPixel(x, W + 6))) > 12) differs++
        assertTrue("mirror under the cover on one column", differs > 4)
        for (x in listOf(20, 100, 180)) assertEquals("two columns: background alone at $x", back.getPixel(x, W + 6), wide.getPixel(x, W + 6))
    }

    /**
     * 2.8.5, user 12-13 (폴드 울트라, a YouTube Music video: the singer stood turned over on both sides of the cover)
     * "미러 예외: 동영상 / 좌우를 그냥 원본 이미지 쓰자": beside a video's cover is the picture's own left and right, as
     * they are; the mirror starts at the picture's edge. Above and below are as for any cover.
     */
    @Test fun aVideosSheetHasThePicturesOwnSidesBesideTheCover() {
        // a 16:9 picture: its left band red, its right band blue, the middle square (the cover) grey with a green right edge
        val w = 320; val h = 180; val x0 = (w - h) / 2
        val pic = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) for (x in 0 until w) pic.setPixel(x, y, when {
            x < x0 -> Color.rgb(220, 20, 20)
            x >= x0 + h -> Color.rgb(20, 20, 220)
            x >= x0 + h - 30 -> Color.rgb(20, 220, 20)
            else -> Color.rgb(120, 120, 120)
        })
        val sh = MirrorCanvas.buildWide(pic)
        val c = sh.cell; val m = sh.margin; val b = sh.bitmap
        assertEquals("the same sheet as a cover's", c + 2 * m, b.width)
        fun px(x: Int, y: Int) = b.getPixel(x, y)
        val beside = MirrorCanvas.beside(w, h)
        assertEquals(70f / 180f, beside, 1e-4f)
        val o = (beside * c).toInt()
        // the cover cell is the picture's middle square
        assertEquals(120f, Color.red(px(m + c / 2, m + c / 2)).toFloat(), 4f)
        assertEquals("the cover's own right edge", 220f, Color.green(px(m + c - 8, m + c / 2)).toFloat(), 6f)
        // right of the cover: the picture's right band (blue), not the cover's green edge turned over
        for (dx in listOf(3, o / 2, o - 4)) {
            val p = px(m + c + dx, m + c / 2)
            assertEquals("the picture's own right, $dx px out", 220f, Color.blue(p).toFloat(), 6f)
            assertEquals("not the cover turned over, $dx px out", 20f, Color.green(p).toFloat(), 6f)
            assertEquals("as it is: not darkened, $dx px out", 20f, Color.red(p).toFloat(), 6f)
        }
        // left of the cover: the picture's left band (red), whole
        for (dx in listOf(3, o / 2, o - 4)) assertEquals("the picture's own left, $dx px out", 220f, Color.red(px(m - 1 - dx, m + c / 2)).toFloat(), 6f)
        // past the picture's edge the mirror: the picture turned over at its own edge (blue again), getting darker
        val past = px(m + c + o + o / 2, m + c / 2)
        assertTrue("the picture's edge turned over", Color.blue(past) > Color.red(past) + 60 && Color.blue(past) > Color.green(past) + 60)
        assertTrue("darkened from the picture's edge on", Color.blue(px(m + c + o + c / 2, m + c / 2)) < 200)
        // above the cover nothing changes: the cover turned over, blurred and darkened by its distance from the cover
        assertEquals(MirrorCanvas.at(0.5f, -0.3f), MirrorCanvas.at(0.5f, -0.3f, beside))
        assertEquals("no blur beside the cover, on the picture", 0f, MirrorCanvas.at(1f + beside * 0.9f, 0.5f, beside).blur, 1e-5f)
        assertEquals("the mirror's rule from the picture's edge", MirrorCanvas.at(1.2f, 0.5f).blur, MirrorCanvas.at(1.2f + beside, 0.5f, beside).blur, 1e-5f)
        // the sheet still ends at its rim
        assertTrue(Color.alpha(px(b.width - 1, m + c / 2)) < 8)
        assertEquals(MirrorCanvas.at(2.2f, 0.5f).alpha, MirrorCanvas.at(2.2f, 0.5f, beside).alpha, 1e-6f)
    }

    @Test fun aSquarePictureGetsACoversSheetEitherWay() {
        val cov = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) for (x in 0 until 64) cov.setPixel(x, y, Color.rgb(if (x < 32) 200 else 40, if (y < 32) 200 else 40, 120))
        val a = MirrorCanvas.build(cov, MirrorCanvas.QUICK_CELL); val b = MirrorCanvas.buildWide(cov, MirrorCanvas.QUICK_CELL)
        assertTrue(a.bitmap.sameAs(b.bitmap))
        assertEquals(0f, MirrorCanvas.beside(64, 64), 0f)
    }
}
