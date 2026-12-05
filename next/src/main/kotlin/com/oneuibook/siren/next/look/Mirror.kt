package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The old player's mirrors, ported line for line from NowPlaying.mirrorStrips / blurCurve and the constants beside them
 * (app/, 0.20.0). Every value here is the old one; the comments in the old file say why each is what it is.
 */
object Mirror {
    /** The top mirror blurs to this share of the full blur at the window's top edge, and darkens by this much there. */
    const val IMM_TOP_BLUR_SHARE = 1.2f
    const val IMM_TOP_DARK_END = 0.35f
    /** How much of the background's blur the bottom mirror reaches at its far end. */
    const val IMM_BOTTOM_BLUR_SHARE = 2.6f
    /** The bottom mirror darkens by this much at its far end (the title and controls sit on it). */
    const val IMM_DARK_END = 0.7f
    /** The background's blur, dp (old IMM_BG_BLUR_DEFAULT). */
    const val IMM_BG_BLUR = 40f
    /** The plain darkening over the stand-in background (old IMM_DARK_TOP / MID / BOTTOM). */
    const val IMM_DARK_TOP = 0.08f
    const val IMM_DARK_MID = 0.25f
    const val IMM_DARK_BOTTOM = 0.85f

    const val BLUR_HOLD = 0f
    const val BLUR_FULL_AT = 0.9f
    const val BLUR_EVEN = 0.1f
    const val SHARP_HOLD = 0.2f
    const val SHARP_SHARE = 0.2f
    const val MIRROR_STRETCH = 1f

    /** A mirror is gone (melted into the background) at this share of its length; the phone's over its whole length. */
    const val MIRROR_MELT = 0.7f
    const val MIRROR_MELT_PHONE = 1f

    /** Side mirrors (old v4): the share of the empty strip beside the cover they reach, kept whole over, minimum room. */
    const val SIDE_REACH = 0.62f
    const val SIDE_HOLD = 0.55f
    const val SIDE_MIN_GAP_DP = 24f
    const val SIDE_DARK_END = 0.3f

    /** 1 - smoothstep over 9 stops (old SMOOTH_FADE_COLS / POS). */
    val SMOOTH_FADE_COLS = IntArray(9)
    val SMOOTH_FADE_POS = FloatArray(9)
    /** Whole to [SIDE_HOLD], then 1 - smoothstep (old SIDE_FADE_COLS / POS). */
    val SIDE_FADE_COLS = IntArray(10)
    val SIDE_FADE_POS = FloatArray(10)

    init {
        for (i in 0 until 9) {
            val t = i / 8f
            SMOOTH_FADE_POS[i] = t
            SMOOTH_FADE_COLS[i] = Ui.alpha(0xFF000000.toInt(), 1f - t * t * (3f - 2f * t))
        }
        SIDE_FADE_COLS[0] = 0xFF000000.toInt(); SIDE_FADE_POS[0] = 0f
        for (i in 0 until 9) {
            val t = i / 8f
            SIDE_FADE_POS[i + 1] = SIDE_HOLD + (1f - SIDE_HOLD) * t
            SIDE_FADE_COLS[i + 1] = Ui.alpha(0xFF000000.toInt(), 1f - t * t * (3f - 2f * t))
        }
    }

    /** How far the blur (and the darkening) has come at [t0] of the mirror's length. */
    fun blurCurve(t0: Float): Float {
        var t = max(0f, min(1f, t0))
        t = max(0f, (t - BLUR_HOLD) / (1f - BLUR_HOLD))
        val u = min(1f, t / BLUR_FULL_AT)
        val q = 1f - u
        return (1f - BLUR_EVEN) * u * u * (3f - 2f * u) + BLUR_EVEN * (1f - q * q)
    }

    /**
     * A mirror of [cover] ([aw] x [ah] px on screen, centre-cropped) [mh] px long from the edge it hangs off: the cover's
     * bottom rows mirrored down, or with [fromTop] its top rows mirrored up. Two bitmaps: the whole length 160px across,
     * blurred more and more along it and darkening by up to [darkEnd]; and its first [SHARP_SHARE] at the screen's
     * resolution, following the same curve, fading out. [blurDp]: the background's blur; [density]: px per dp.
     */
    fun strips(cover: Bitmap, aw: Float, ah: Float, mh: Float, fromTop: Boolean, blurShare: Float, darkEnd: Float,
               blurDp: Float, density: Float): Array<Bitmap> {
        val ss = SHARP_SHARE
        val m = Matrix()
        val bw = cover.width; val bh = cover.height
        val s = max(aw / bw, ah / bh)
        val cw = aw / s; val ch = ah / s; val cl = (bw - cw) / 2f; val ct = (bh - ch) / 2f; val cb = (bh + ch) / 2f
        val rows = min(ch, mh / s / MIRROR_STRETCH)
        val outW = 160
        val outH = max(4, (outW * mh / aw).roundToInt())
        val small = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val cv = Canvas(small)
        m.postTranslate(-cl, if (fromTop) -ct else -cb)
        m.postScale(outW / cw, (if (fromTop) 1f else -1f) * outH / rows)
        cv.drawBitmap(cover, m, Paint(Paint.FILTER_BITMAP_FLAG))
        var px = IntArray(outW * outH)
        small.getPixels(px, 0, outW, 0, 0, outW, outH)
        val pxDp = aw / outW / density
        val rMax = max(1f, blurDp * blurShare / max(0.1f, pxDp))
        val r = FloatArray(outH) { y -> rMax * blurCurve(y / max(1, outH - 1).toFloat()) }
        px = Blur.progressive(px, outW, outH, r)
        for (y in 0 until outH) {
            val d = 1f - darkEnd * blurCurve(y / max(1, outH - 1).toFloat())
            val row = y * outW
            for (x in 0 until outW) {
                val c = px[row + x]
                px[row + x] = (0xFF000000.toInt()) or ((((c shr 16) and 0xFF) * d).roundToInt() shl 16) or
                    ((((c shr 8) and 0xFF) * d).roundToInt() shl 8) or ((c and 0xFF) * d).roundToInt()
            }
        }
        Blur.dither(px, outW)
        small.setPixels(px, 0, outW, 0, 0, outW, outH)

        val sharpH = mh * ss
        val sw = max(8, min(1440, aw.roundToInt()))
        val sh = max(2, (sw * sharpH / aw).roundToInt())
        val sharp = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        val sc = Canvas(sharp)
        m.reset()
        m.postTranslate(-cl, if (fromTop) -ct else -cb)
        m.postScale(sw / cw, (if (fromTop) 1f else -1f) * sh / (rows * ss))
        sc.drawBitmap(cover, m, Paint(Paint.FILTER_BITMAP_FLAG))
        run {
            var sp = IntArray(sw * sh)
            sharp.getPixels(sp, 0, sw, 0, 0, sw, sh)
            val sDp = aw / sw / density
            val sMax = max(0f, blurDp * blurShare / max(0.1f, sDp))
            val sr = FloatArray(sh) { y -> sMax * blurCurve(ss * y / max(1, sh - 1).toFloat()) }
            sp = Blur.progressive(sp, sw, sh, sr)
            for (y in 0 until sh) {
                val d = 1f - darkEnd * blurCurve(ss * y / max(1, sh - 1).toFloat())
                val row = y * sw
                for (x in 0 until sw) {
                    val c = sp[row + x]
                    sp[row + x] = (c and 0xFF000000.toInt()) or ((((c shr 16) and 0xFF) * d).roundToInt() shl 16) or
                        ((((c shr 8) and 0xFF) * d).roundToInt() shl 8) or ((c and 0xFF) * d).roundToInt()
                }
            }
            Blur.dither(sp, sw)
            sharp.setPixels(sp, 0, sw, 0, 0, sw, sh)
        }
        val n = 17
        val fade = IntArray(n)
        val at = FloatArray(n)
        val hold = SHARP_HOLD
        for (i in 0 until n) {
            val u = i / (n - 1).toFloat()
            at[i] = u
            val v = max(0f, (u - hold) / (1f - hold))
            fade[i] = Ui.alpha(0xFF000000.toInt(), 1f - v * v * (3f - 2f * v))
        }
        val mask = Paint()
        mask.shader = LinearGradient(0f, 0f, 0f, sh.toFloat(), fade, at, Shader.TileMode.CLAMP)
        mask.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        sc.drawRect(0f, 0f, sw.toFloat(), sh.toFloat(), mask)
        return arrayOf(small, sharp)
    }

    /** The side mirrors' strips (old v4SideStrips): the cover's left / right columns mirrored outward [sw] px. */
    fun sideStrips(cover: Bitmap, w: Float, h: Float, sw: Float, density: Float): Pair<Array<Bitmap>, Array<Bitmap>> {
        val m = Matrix()
        m.setRotate(-90f)
        val rl = Bitmap.createBitmap(cover, 0, 0, cover.width, cover.height, m, true)
        m.setRotate(90f)
        val rr = Bitmap.createBitmap(cover, 0, 0, cover.width, cover.height, m, true)
        val l = strips(rl, h, w, sw, false, IMM_BOTTOM_BLUR_SHARE, SIDE_DARK_END, IMM_BG_BLUR, density)
        val r = strips(rr, h, w, sw, false, IMM_BOTTOM_BLUR_SHARE, SIDE_DARK_END, IMM_BG_BLUR, density)
        rl.recycle(); rr.recycle()
        return l to r
    }

    /** The cover blurred for the whole player (old immBg): 128px across, blurred [IMM_BG_BLUR] dp at [w] x [h]. */
    fun background(cover: Bitmap, w: Float, h: Float, density: Float): Bitmap {
        val outW = 128
        val px = max(w, h) / outW
        val r = max(0, (IMM_BG_BLUR * density / px).roundToInt())
        return if (r > 0) Blur.soft(cover, outW, r) else Blur.downscale(cover, Rect(0, 0, cover.width, cover.height), outW)
    }

    /** A small, softened copy of [cover] (old softCover): halved step by step to 8px, then 8x up. */
    fun softCover(cover: Bitmap): Bitmap {
        var tiny = cover
        while (tiny.width > 8) {
            val h = Bitmap.createScaledBitmap(tiny, max(1, tiny.width / 2), max(1, tiny.height / 2), true)
            if (tiny !== cover) tiny.recycle()
            tiny = h
        }
        val out = Bitmap.createScaledBitmap(tiny, tiny.width * 8, tiny.height * 8, true)
        if (tiny !== out && tiny !== cover) tiny.recycle()
        return out
    }

    /** The side mirror's stand-in until its strips are built (old v4Soft). */
    fun sideSoft(cover: Bitmap): Bitmap = runCatching { Blur.soft(cover, 96, 5) }.getOrDefault(cover)

    /** A stand-in for the mirror under the cover, made at once (old quickMirror). */
    const val QUICK_CELLS = 10
    const val QUICK_FADE_MS = 260L
    fun quick(cover: Bitmap, aw: Float, ah: Float, mh: Float): Bitmap {
        val w = cover.width; val h = cover.height
        val slot = aw / max(1f, ah)
        var cw = w; var ch = (w / slot).roundToInt()
        if (ch > h) { ch = h; cw = (h * slot).roundToInt() }
        val cx = (w - cw) / 2; val cy = (h - ch) / 2
        val rows = max(2, min(ch, (ch * mh / max(1f, ah)).roundToInt()))
        val small = Blur.downscale(cover, Rect(cx, cy + ch - rows, cx + cw, cy + ch), QUICK_CELLS)
        val out = Bitmap.createBitmap(small.width * 4, max(2, small.height * 4), Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val flip = Matrix()
        flip.setScale(out.width / small.width.toFloat(), -1f * out.height / small.height.toFloat())
        flip.postTranslate(0f, out.height.toFloat())
        cv.drawBitmap(small, flip, Paint(Paint.FILTER_BITMAP_FLAG))
        val dark = Paint()
        dark.shader = LinearGradient(0f, 0f, 0f, out.height.toFloat(), 0x00000000, Ui.alpha(0xFF000000.toInt(), IMM_DARK_END), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), dark)
        return out
    }
}
