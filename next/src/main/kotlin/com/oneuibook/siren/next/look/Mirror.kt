package com.oneuibook.siren.next.look

import android.graphics.Bitmap
import android.graphics.Rect
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The old player's mirror strengths (NowPlaying, app/ 0.20.0): how far the blur and darkening go above, below and beside
 * the cover, and the curve they grow along. [MirrorCanvas] builds the one sheet per track from these.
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

    /**
     * A mirror is gone (melted into the album background) at this share of its length to the pane's edge: under the
     * cover on two columns, over it, and under it on one column (old MIRROR_MELT / _TOP / _PHONE).
     */
    const val MELT = 0.7f
    const val MELT_TOP = 1f
    const val MELT_PHONE = 1f

    const val BLUR_HOLD = 0f
    const val BLUR_FULL_AT = 0.9f
    const val BLUR_EVEN = 0.1f

    /** Side mirrors: none in less room than this beside the cover; they darken to this at their end. */
    const val SIDE_MIN_GAP_DP = 24f
    const val SIDE_DARK_END = 0.3f

    /** How far the blur (and the darkening) has come at [t0] of the mirror's length. */
    fun blurCurve(t0: Float): Float {
        var t = max(0f, min(1f, t0))
        t = max(0f, (t - BLUR_HOLD) / (1f - BLUR_HOLD))
        val u = min(1f, t / BLUR_FULL_AT)
        val q = 1f - u
        return (1f - BLUR_EVEN) * u * u * (3f - 2f * u) + BLUR_EVEN * (1f - q * q)
    }

    /** The cover blurred for the whole player (old immBg): 128px across, blurred [IMM_BG_BLUR] dp at [w] x [h]. */
    fun background(cover: Bitmap, w: Float, h: Float, density: Float): Bitmap {
        val outW = 128
        val px = max(w, h) / outW
        val r = max(0, (IMM_BG_BLUR * density / px).roundToInt())
        return if (r > 0) Blur.soft(cover, outW, r) else Blur.downscale(cover, Rect(0, 0, cover.width, cover.height), outW)
    }
}
