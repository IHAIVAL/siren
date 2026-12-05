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
 * Same on every side (b30, user "블러가 아래만 더 큰것도 문제야", "미러 꼬라지": the flipped copies looked sharp, an ink
 * blot): the blur and the darkening start at the cover's edge and rise at once ([rise], steep at 0), growing with the
 * distance from the cover the same way above, below, left, right and at the corners, to [BLUR_MAX] and 0.7 dark by
 * [LENGTH]. Only the cover itself is sharp.
 */
object MirrorCanvas {
    /** The cover's cell in the sheet (px) and how far the mirrors reach beyond it, in covers. */
    const val CELL = 320
    const val REACH = 1.25f
    /** The full blur, in covers (old bottom 2.6 × 40dp over a ~400dp cover), and how far from the edge it is reached. */
    const val BLUR_MAX = 0.26f
    const val LENGTH = 0.45f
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

    /** Rises at once from the edge (no flat start that left a sharp copy there): 1 − (1 − t)³. */
    fun rise(t: Float): Float { val q = 1f - t.coerceIn(0f, 1f); return 1f - q * q * q }

    fun at(u: Float, v: Float): At {
        val dx = max(0f, max(-u, u - 1f))
        val dy = max(0f, max(-v, v - 1f))
        // (the distance from the cover, the same rule on every side and round the corners)
        val d = sqrt(dx * dx + dy * dy)
        val k = rise(d / LENGTH)
        fun melt(e: Float): Float { val t = min(1f, e / REACH); return 1f - t * t * (3f - 2f * t) }
        return At(k, DARK_END * k, melt(dx) * melt(dy))
    }

    /** Builds the sheet for [cover] (centre-cropped to a square). Off the UI thread: ~1120 px square. */
    fun build(cover: Bitmap): Sheet {
        val c = CELL
        val m = (c * REACH).roundToInt()
        val s = c + 2 * m
        // 1) the cover in the middle, as a c × c square
        val side = min(cover.width, cover.height)
        val sq = Bitmap.createBitmap(c, c, Bitmap.Config.ARGB_8888)
        Canvas(sq).drawBitmap(cover, android.graphics.Rect((cover.width - side) / 2, (cover.height - side) / 2,
            (cover.width + side) / 2, (cover.height + side) / 2), RectF(0f, 0f, c.toFloat(), c.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        val cp = IntArray(c * c)
        sq.getPixels(cp, 0, c, 0, 0, c, c)
        sq.recycle()
        // 2) + 3) sides turned over toward their side, corners both ways: one reflection rule for the whole sheet
        val base = IntArray(s * s)
        for (y in 0 until s) {
            val ry = reflect(y - m, c) * c
            val row = y * s
            for (x in 0 until s) base[row + x] = cp[ry + reflect(x - m, c)] or (0xFF shl 24)
        }
        // 4) blur and darkening by the distance from the cover's edge, over the whole sheet at once: a few blurred copies,
        // each point taking the two whose blur brackets its own
        val rMax = BLUR_MAX * c
        val levels = Array(LEVELS) { k ->
            if (k == 0) base else blurredCopy(base, s, rMax * k / (LEVELS - 1))
        }
        val out = IntArray(s * s)
        for (y in 0 until s) {
            val v = (y - m + 0.5f) / c
            val row = y * s
            for (x in 0 until s) {
                val u = (x - m + 0.5f) / c
                val a = at(u, v)
                val f = a.blur * (LEVELS - 1)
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

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val m = Matrix()

    /** Draws [sheet] so its cover cell lands on [cover] (px): the window a layout shows is whatever the canvas clips. */
    fun draw(c: Canvas, sheet: Sheet, cover: RectF, alpha: Float) {
        if (alpha <= 0.004f || cover.width() < 1f) return
        val k = cover.width() / sheet.cell
        val ky = cover.height() / sheet.cell
        m.setScale(k, ky)
        m.postTranslate(cover.left - sheet.margin * k, cover.top - sheet.margin * ky)
        paint.alpha = (255f * min(1f, alpha)).roundToInt()
        c.drawBitmap(sheet.bitmap, m, paint)
    }
}
