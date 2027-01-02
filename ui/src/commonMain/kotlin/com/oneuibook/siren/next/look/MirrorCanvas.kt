package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The cover and its mirrors as ONE picture per track (docs/APP_REWRITE.md §3.1; user 12-05 "미러 네면의 미러라는게
 * 모서리도 포함한거지? 생성 순서"): a 3×3 sheet with the cover in the middle, each side the cover turned over toward it,
 * each corner turned over both ways, so every seam meets itself. Blur and darkening grow with the distance from the
 * cover's edge and are laid over the whole sheet in one pass, so there is no seam and no hard line anywhere; the sheet
 * melts to nothing at its rim, where the album background under it takes over. Made once per track (with the cover,
 * two songs ahead); every layout shows a window of it, and a transition only moves that window.
 *
 * Same on every side, and the old bottom mirror's look (user 12-05: the blur and the darkening start at the cover's edge
 * and are the same above, below, beside and at the corners; next-compare run 3: b30's steep rise made a dark, foggy
 * band right under the cover where 0.20.0 runs the cover's colours on and lets them melt): the distance from the cover
 * goes along the old curve ([Mirror.blurCurve], gentle at the edge, whole near the end) over [LENGTH], the old mirror's
 * length (the window's foot under the cover: about 1.1 covers on a phone, 1.2 on the unfolded split); the blur reaches
 * the old bottom mirror's 2.6 × 40 dp ([BLUR_MAX] covers) and the darkening its 70 %. Only the cover itself is sharp.
 *
 * One exception, a video's picture (2.8.5, user 12-13 with a 폴드 울트라 screenshot of a YouTube Music video, the singer
 * turned over on both sides of the cover: "미러 예외: 동영상 / 좌우를 그냥 원본 이미지 쓰자"). The cover of a video is the
 * middle square of a wider picture, so what belongs beside it is the picture itself: [buildWide] lays the picture's own
 * left and right beside the cover, as they are, sharp and not darkened, and the mirror (the same rule, blur and
 * darkening) starts at the picture's edge instead of the cover's. Above and below nothing changes.
 */
object MirrorCanvas {
    /** The cover's cell in the sheet (px) and how far the mirrors reach beyond it, in covers. */
    const val CELL = 320
    /** The cell of the quick sheet made with the cover (b65 G11): a quarter of [CELL], a few ms to build. */
    const val QUICK_CELL = CELL / 4
    const val REACH = 1.25f
    /** The full blur, in covers (old bottom 2.6 × 40dp over a ~400dp cover), and how far from the edge it is reached. */
    const val BLUR_MAX = 0.26f
    const val LENGTH = 1.15f
    /** Where the sheet starts to melt into the album background under it, in covers from the cover's edge (to [REACH]). */
    const val MELT_FROM = 0.85f
    /** The darkening at [LENGTH] (old bottom mirror's 70 %), on every side. */
    const val DARK_END = Mirror.IMM_DARK_END
    /** Blurred copies the sheet mixes between: enough that a point mixes two close blurs, never sharp with blurred. */
    private const val LEVELS = 9

    /** The sheet: [bitmap] with the cover's cell at ([margin], [margin]) [cell] px square. */
    class Sheet(val bitmap: Bitmap, val cell: Int, val margin: Int)

    /** Turns [x] back and forth inside 0 until [n] (a mirror of a mirror is the picture again). */
    fun reflect(x: Int, n: Int): Int {
        val p = 2 * n
        val m = ((x % p) + p) % p
        return if (m < n) m else p - 1 - m
    }

    /** How far the blur, the darkening and the melt have come at a sheet point [u], [v] (in covers, the cover at 0..1). */
    data class At(val blur: Float, val dark: Float, val alpha: Float)

    /**
     * [beside]: how far the picture itself runs on beside the cover, in covers (a video's picture, [buildWide]; 0 for a
     * cover): the blur and the darkening count from there. The melt counts from the cover always: the sheet ends where
     * it ends.
     */
    fun at(u: Float, v: Float, beside: Float = 0f): At {
        val dx = max(0f, max(-u, u - 1f))
        val dy = max(0f, max(-v, v - 1f))
        // (the distance from the picture, the same rule on every side and round the corners)
        val far = max(0f, dx - beside)
        val d = sqrt(far * far + dy * dy)
        val k = Mirror.blurCurve(d / LENGTH)
        fun melt(e: Float): Float { val t = ((e - MELT_FROM) / (REACH - MELT_FROM)).coerceIn(0f, 1f); return 1f - t * t * (3f - 2f * t) }
        return At(k, DARK_END * k, melt(dx) * melt(dy))
    }

    /** How far a [w]×[h] picture runs on beside its middle square, in squares, each side (never past where the melt starts). */
    fun beside(w: Int, h: Int): Float = if (h <= 0 || w <= h) 0f else min(MELT_FROM, (w - h) / (2f * h))

    /** The sheet's margin around a [cell]-px cover cell. */
    fun margin(cell: Int = CELL): Int = (cell * REACH).roundToInt()

    /**
     * Builds the sheet for [cover] (centre-cropped to a square), its cover cell [cell] px (one recipe, [sheet], for this
     * and for a video's picture). Off the UI thread: ~1120 px
     * square at [CELL]. A smaller cell is the same picture at less detail, drawn the same way (the layout scales the
     * sheet by its own cell): [com.oneuibook.siren.next.art.TrackArtStore] makes one at [QUICK_CELL] with the cover so a
     * cover is never shown without its mirror, and swaps the full one in when it is ready (0.0.15 b65 G11).
     */
    fun build(cover: Bitmap, cell: Int = CELL): Sheet = sheet(cover, cell, wide = false)

    /**
     * The sheet of a video's [picture], wider than tall, whose middle square is the cover (the class note's exception):
     * the picture's own left and right beside the cover as they are, the mirror from the picture's edges on. A picture
     * not wider than tall is a cover ([build]).
     */
    fun buildWide(picture: Bitmap, cell: Int = CELL): Sheet = sheet(picture, cell, wide = picture.width > picture.height)

    private fun sheet(picture: Bitmap, cell: Int, wide: Boolean): Sheet {
        val c = cell
        val m = margin(c)
        val s = c + 2 * m
        // 1) the cover in the middle, as a c × c square; of a video's picture the whole band, the cover its middle
        // (o px of the picture on each side of the cover)
        val side = min(picture.width, picture.height)
        val beside = if (wide) beside(picture.width, picture.height) else 0f
        val o = (beside * c).roundToInt()
        val pw = c + 2 * o
        val srcW = (side * (1f + 2f * beside)).roundToInt().coerceAtMost(picture.width)
        val sq = Bitmap.createBitmap(pw, c, Bitmap.Config.ARGB_8888)
        Canvas(sq).drawBitmap(picture, android.graphics.Rect((picture.width - srcW) / 2, (picture.height - side) / 2,
            (picture.width + srcW) / 2, (picture.height + side) / 2), RectF(0f, 0f, pw.toFloat(), c.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        val cp = IntArray(pw * c)
        sq.getPixels(cp, 0, pw, 0, 0, pw, c)
        sq.recycle()
        // 2) + 3) sides turned over toward their side, corners both ways: one reflection rule for the whole sheet (a
        // video's picture is turned over at its own edges, not at the cover's)
        val base = IntArray(s * s)
        for (y in 0 until s) {
            val ry = reflect(y - m, c) * pw
            val row = y * s
            for (x in 0 until s) base[row + x] = cp[ry + reflect(x - m + o, pw)] or (0xFF shl 24)
        }
        // 4) blur and darkening by the distance from the cover's edge, over the whole sheet at once: a few blurred copies,
        // each point taking the two whose blur brackets its own. The copies are spaced by the square of their place, so
        // near the cover, where the blur is small, two neighbours differ by a pixel or two (a sharp copy mixed with a
        // much blurred one read as a ghost)
        val rMax = BLUR_MAX * c
        val levels = Array(LEVELS) { k ->
            val q = k / (LEVELS - 1f)
            if (k == 0) base else blurredCopy(base, s, rMax * q * q)
        }
        val out = IntArray(s * s)
        for (y in 0 until s) {
            if (y and 31 == 0) Moving.breath()
            val v = (y - m + 0.5f) / c
            val row = y * s
            for (x in 0 until s) {
                val u = (x - m + 0.5f) / c
                val a = at(u, v, beside)
                val f = sqrt(a.blur) * (LEVELS - 1)
                val k = min(LEVELS - 2, f.toInt())
                val p = Blur.mix(levels[k][row + x], levels[k + 1][row + x], f - k)
                val d = 1f - a.dark
                val al = (a.alpha * 255f).roundToInt().coerceIn(0, 255)
                // premultiplied-free ARGB: the colour darkened, the melt in the alpha
                out[row + x] = (al shl 24) or (((p shr 16 and 255) * d).roundToInt() shl 16) or
                    (((p shr 8 and 255) * d).roundToInt() shl 8) or ((p and 255) * d).roundToInt()
            }
        }
        Blur.dither(out, s)
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, s, 0, 0, s, s)
        return Sheet(bmp, c, m)
    }

    /** [px] blurred by [r] px: shrunk so the blur is a few px there, blurred, grown back (smooth, and quick). */
    private fun blurredCopy(px: IntArray, s: Int, r: Float): IntArray {
        if (r < 0.5f) return px
        val f = max(1f, r / 6f)
        val sw = max(2, (s / f).roundToInt())
        val full = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).apply { setPixels(px, 0, s, 0, 0, s, s) }
        val small = Bitmap.createScaledBitmap(full, sw, sw, true)
        full.recycle()
        val sp = IntArray(sw * sw)
        small.getPixels(sp, 0, sw, 0, 0, sw, sw)
        Blur.box3(sp, sw, sw, max(1, (r / f).roundToInt()))
        small.setPixels(sp, 0, sw, 0, 0, sw, sw)
        val big = Bitmap.createScaledBitmap(small, s, s, true)
        small.recycle()
        val out = IntArray(s * s)
        big.getPixels(out, 0, s, 0, 0, s, s)
        big.recycle()
        return out
    }

    /** What one [Stage] draws its sheet with: its own, stages being drawn on more than one thread. */
    class Pen {
        internal val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        internal val m = Matrix()
    }

    /** [m]: where [sheet]'s picture lies with its cover cell on [cover] (px). */
    internal fun lay(sheet: Sheet, cover: RectF, m: Matrix) {
        val k = cover.width() / sheet.cell
        val ky = cover.height() / sheet.cell
        m.setScale(k, ky)
        m.postTranslate(cover.left - sheet.margin * k, cover.top - sheet.margin * ky)
    }

    /** Draws [sheet] so its cover cell lands on [cover] (px): the window a layout shows is whatever the canvas clips. */
    fun draw(c: Canvas, sheet: Sheet, cover: RectF, alpha: Float, pen: Pen) {
        if (alpha <= 0.004f || cover.width() < 1f) return
        lay(sheet, cover, pen.m)
        pen.paint.alpha = (255f * min(1f, alpha)).roundToInt()
        c.drawBitmap(sheet.bitmap, pen.m, pen.paint)
    }
}
