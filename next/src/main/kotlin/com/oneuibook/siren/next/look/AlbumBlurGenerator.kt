package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Rect
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * MusicBackgroundEffect, layer 1: the cover blurred for the whole background.
 *
 * 1. the cover as it is (never changed: the sharp cover in front is the caller's own bitmap);
 * 2.-3. the middle of it cropped to the background's shape (a tall screen takes a tall strip, a wide one a wide band),
 *    so the blur is not the square cover squeezed;
 * 4. scaled down to a small working copy ([WORK_PX] on its long side): at this blur the detail of a bigger copy cannot
 *    be seen, and the copy is drawn scaled up to cover the screen with filtering;
 * 5. blurred [BLUR_DP] (three box passes, about a Gaussian) and dithered against banding;
 * 6.-7. kept in [BlurBitmapCache] by cover, shape and blur.
 *
 * Runs on the module's worker thread ([MusicBackgroundEffect]), never in a draw.
 */
object AlbumBlurGenerator {
    /** The blur (dp on screen). */
    const val BLUR_DP = 45f
    /** Long side of the blurred copy (px). */
    const val WORK_PX = 160

    /** The cache key of the blur of [coverKey] for a background [w] x [h] px at [density]. */
    @JvmStatic
    fun key(coverKey: String, w: Int, h: Int, density: Float): String =
        "$coverKey|${aspectStep(w, h)}|${radius(w, h, density)}"

    /** The background's shape in steps of 5% (a few px of difference in size makes no new blur). */
    private fun aspectStep(w: Int, h: Int): Int = (w.coerceAtLeast(1) * 20f / h.coerceAtLeast(1)).roundToInt()

    /** [BLUR_DP] in pixels of the working copy. */
    @JvmStatic
    fun radius(w: Int, h: Int, density: Float): Int {
        val pxPerWork = max(w, h).coerceAtLeast(1) / WORK_PX.toFloat()
        return (BLUR_DP * density / pxPerWork).roundToInt().coerceIn(1, WORK_PX / 2)
    }

    /** The blurred copy of [cover] for [w] x [h] (from the cache when made before). */
    @JvmStatic
    fun blurFor(cover: Bitmap, coverKey: String, w: Int, h: Int, density: Float): Bitmap {
        val key = key(coverKey, w, h, density)
        BlurBitmapCache.blurs.get(key)?.let { return it }
        val out = generate(cover, w, h, density)
        BlurBitmapCache.blurs.put(key, out)
        return out
    }

    /** Builds the blurred copy (no cache). */
    @JvmStatic
    fun generate(cover: Bitmap, w: Int, h: Int, density: Float): Bitmap {
        val ww = w.coerceAtLeast(1)
        val hh = h.coerceAtLeast(1)
        val aspect = aspectStep(ww, hh) / 20f
        // the largest centred part of the cover with the background's shape
        val cw = cover.width
        val ch = cover.height
        val crop = if (cw / ch.toFloat() > aspect) {
            val nw = (ch * aspect).roundToInt().coerceIn(1, cw)
            Rect((cw - nw) / 2, 0, (cw - nw) / 2 + nw, ch)
        } else {
            val nh = (cw / aspect).roundToInt().coerceIn(1, ch)
            Rect(0, (ch - nh) / 2, cw, (ch - nh) / 2 + nh)
        }
        val outW = if (aspect >= 1f) WORK_PX else (WORK_PX * aspect).roundToInt().coerceAtLeast(8)
        val small = Blur.downscale(cover, crop, outW)
        val sw = small.width
        val sh = small.height
        val px = IntArray(sw * sh)
        small.getPixels(px, 0, sw, 0, 0, sw, sh)
        Blur.box3(px, sw, sh, radius(ww, hh, density))
        Blur.dither(px, sw)
        val out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, sw, 0, 0, sw, sh)
        BlurBitmapCache.blurBuilds++
        return out
    }
}
