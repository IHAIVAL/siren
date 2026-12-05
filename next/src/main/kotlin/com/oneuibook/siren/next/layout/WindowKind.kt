package com.oneuibook.siren.next.layout

/**
 * Which layout a window gets (docs/APP_REWRITE.md §3.2, §3.5). Thresholds are the old app's ScreenClass / SplitRatio
 * values (dp). Reference windows at the user's display size (420 dpi; Tab S10+ 320 dpi):
 * phone 411×891, 폴드 울트라 cover 369×905 / inner 707×823, 와이드 폴드 cover 475×751 / inner 704×933, Tab S10+ 876×1400.
 */
enum class WindowKind {
    /** Phone upright (and the 폴드 울트라 cover screen): one column, cover edge to edge. */
    PHONE,
    /** Short upright phone window (와이드 폴드 cover, 16:10): one column, cover shrunk until the plateau does not cover it. */
    SHORT_COVER,
    /** Phone / cover screen on its side: two columns 5:5, cover at full height flush with the middle. */
    PHONE_SIDE,
    /** 와이드 폴드 cover screen on its side: two columns 4:6, cover fits the left column, centred. */
    SHORT_SIDE,
    /** Tall unfolded inner screen upright (와이드 폴드 inner) and a tablet upright: full window, one column, no split. */
    UPRIGHT_SINGLE,
    /**
     * A foldable's inner screen on its side (폴드 울트라 either way up, 와이드 폴드 on its side — user 12-05 "울트라 가로처럼"):
     * pages | player 5:5 fixed, handle to the full window.
     */
    FOLD_SPLIT,
    /** Wide window (Tab S10+ on its side): pages | player, ratio by the handle, remembered. */
    TABLET_SPLIT;

    val split: Boolean get() = this == FOLD_SPLIT || this == TABLET_SPLIT

    companion object {
        const val WIDE_MIN_W = 600f
        const val WIDE_MIN_H = 480f
        const val UPRIGHT_MIN_RATIO = 1.25f
        const val SHORT_COVER_MAX_RATIO = 1.75f
        /**
         * A display whose long side is under this many times its short side is a foldable's inner screen, not a tablet
         * (폴드 울트라 1.16, 와이드 폴드 1.32; Tab S10+ 1.6).
         */
        const val NEAR_SQUARE_MAX = 1.45f

        fun of(win: WindowSpec): WindowKind {
            val w = win.w
            val h = win.h
            val wide = w >= WIDE_MIN_W && h >= WIDE_MIN_H
            if (!wide) {
                if (w > h) return if (w / h < SHORT_COVER_MAX_RATIO) SHORT_SIDE else PHONE_SIDE
                return if (h / w <= SHORT_COVER_MAX_RATIO) SHORT_COVER else PHONE
            }
            if (h >= UPRIGHT_MIN_RATIO * w) return UPRIGHT_SINGLE
            if (win.displayLong / win.displayShort < NEAR_SQUARE_MAX) return FOLD_SPLIT
            return TABLET_SPLIT
        }
    }
}

/** Where the boundary between the pages and the player pane rests (share of the window given to the player). */
object SplitShare {
    /** Each side of a split stays at least this wide. */
    const val SIDE_MIN = 320f
    /** The black band between the pages and the player pane. */
    const val BAND = 4f
    /** At least this wide, a tablet split defaults to pages 2/3 : player 1/3 (user 12-05). */
    const val THIRDS_MIN_W = 1200f

    /** Default player share for [kind] in a window [w] wide. */
    fun default(kind: WindowKind, w: Float): Float = when (kind) {
        WindowKind.FOLD_SPLIT -> 0.5f
        WindowKind.TABLET_SPLIT -> if (w >= THIRDS_MIN_W) 1f / 3f else 0.6f
        else -> 1f
    }

    /**
     * A share the user dragged to ([picked], remembered per window width), kept so both sides stay [SIDE_MIN] wide. The
     * 폴드 울트라 stays 5:5 (user 12-03); dragging to the end is the full window, which is [Progress.expand], not a share.
     */
    fun resolve(kind: WindowKind, w: Float, picked: Float?): Float {
        if (!kind.split) return 1f
        if (kind == WindowKind.FOLD_SPLIT || picked == null) return clamp(default(kind, w), w)
        return clamp(picked, w)
    }

    /** The largest player share in a window [w] wide (pages keep [SIDE_MIN]). */
    fun max(w: Float): Float = clamp(1f, w)

    /**
     * One step of a drag on the handle, [dx] dp (left is negative): on a tablet split the band first moves the share,
     * and past the largest share it covers the pages (expand); back the other way the expand gives way first. The
     * 폴드 울트라 split keeps 5:5, so there the handle only expands. Returns the new share and the expand change.
     */
    fun drag(kind: WindowKind, w: Float, share: Float, expand: Float, dx: Float, expandSpan: Float): Pair<Float, Float> {
        val toExpand = -dx / expandSpan.coerceAtLeast(1f)
        if (kind != WindowKind.TABLET_SPLIT) return share to toExpand
        val hi = max(w)
        if (expand > 0f || (dx < 0f && share >= hi - 1e-4f)) return share to toExpand
        val next = clamp(share - dx / (w - BAND), w)
        return next to 0f
    }

    private fun clamp(share: Float, w: Float): Float {
        val span = w - BAND
        val lo = SIDE_MIN / span
        val hi = 1f - SIDE_MIN / span
        return if (lo > hi) 0.5f else share.coerceIn(lo, hi)
    }
}
