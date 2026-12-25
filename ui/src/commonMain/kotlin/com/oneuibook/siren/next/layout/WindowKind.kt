package com.oneuibook.siren.next.layout

/**
 * Which layout a window gets: the old app's rules (ScreenClass, NowPlaying.computeSlots: [Classic]), user 12-05 "옛 앱
 *그대로". Reference windows at 420 dpi (Tab S10+ 320 dpi): phone 411×891, 폴드 울트라 cover 369×905 / inner 707×823,
 * 와이드 폴드 cover 475×751 / inner 704×933, Tab S10+ 876×1400. The same screens at another display size land elsewhere
 * (the 폴드 울트라 inner at 843×982 is a split), as in the old app.
 */
enum class WindowKind {
    /** Phone upright (and the 폴드 울트라 cover screen): one column, cover edge to edge (old fullBleed). */
    PHONE,
    /** Short upright phone window (와이드 폴드 cover, 16:10, old Ui.cover()): the same with the cover screen's sizes. */
    SHORT_COVER,
    /** Phone / cover screen on its side: cover at full height on the left, the block at the foot on the right (old phoneSide). */
    PHONE_SIDE,
    /** 와이드 폴드 cover screen on its side: as [PHONE_SIDE] with the cover column at 40 % (user 12-05, 4:6). */
    SHORT_SIDE,
    /** Tall unfolded inner screen upright (와이드 폴드 inner) and a tablet upright: full window, one column (old fullBleed). */
    UPRIGHT_SINGLE,
    /** Wide, not split, not two columns (폴드 울트라 inner at 420 dpi): cover ≤ 560dp centred, card under it (old v4). */
    WIDE_SINGLE,
    /** Wide on its side, not split (폴드 울트라 inner on its side at 420 dpi): two columns (old landStage, landB). */
    WIDE_SIDE,
    /** A foldable's inner screen as a split (pages | player 5:5, user 12-03 / 12-05), handle to the full window. */
    FOLD_SPLIT,
    /** Wide window (Tab S10+ on its side): pages | player, ratio by the handle, remembered. */
    TABLET_SPLIT;

    val split: Boolean get() = this == FOLD_SPLIT || this == TABLET_SPLIT

    companion object {
        const val WIDE_MIN_W = 600f
        const val WIDE_MIN_H = 480f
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
            if (Classic.splitWindow(w, h))
                return if (win.displayLong / win.displayShort < NEAR_SQUARE_MAX) FOLD_SPLIT else TABLET_SPLIT
            if (!wide) {
                if (w > h) return if (w / h < SHORT_COVER_MAX_RATIO) SHORT_SIDE else PHONE_SIDE
                return if (Classic.shortCover(w, h)) SHORT_COVER else PHONE
            }
            if (Classic.uprightSingle(w, h)) return UPRIGHT_SINGLE
            return if (Classic.twoColumnPlayer(w, h) && w > h) WIDE_SIDE else WIDE_SINGLE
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

    /**
     * 2.0.0 b68 item 27 (user "딱 붙는게 애니메이션 유리할듯" / "삼분할선 두개"): where the tablet's handle settles when let
     * go, the two third lines: player 1/3 (pages 2/3) or player 2/3 (pages 1/3). None elsewhere (the 폴드 울트라 keeps 5:5,
     * a narrower tablet window stays free).
     */
    fun snaps(kind: WindowKind, w: Float): List<Float> =
        if (kind == WindowKind.TABLET_SPLIT && w >= THIRDS_MIN_W) listOf(clamp(1f / 3f, w), clamp(2f / 3f, w)) else emptyList()

    /** The pages' widths beside the player on each of the [snaps] in a window [w] wide, dp. */
    fun pageWidths(kind: WindowKind, w: Float): List<Float> = snaps(kind, w).map { (w - BAND) * (1f - it) }

    /** A flick faster than this (dp/s) picks the third line it goes towards, else the nearer one. */
    const val SNAP_FLING = 600f

    /** Where a share let go at [share], the handle moving at [vx] dp/s (left negative: the player widens), settles; null: where it is. */
    fun snap(kind: WindowKind, w: Float, share: Float, vx: Float): Float? {
        val s = snaps(kind, w)
        if (s.isEmpty()) return null
        if (vx <= -SNAP_FLING) return s.firstOrNull { it > share + 1e-4f } ?: s.last()
        if (vx >= SNAP_FLING) return s.lastOrNull { it < share - 1e-4f } ?: s.first()
        return s.minByOrNull { kotlin.math.abs(it - share) }
    }

    /**
     * Where a share stands at rest (user 12-23, the Tab S10+ with the pages at 26 %: "1대2아닌데"): on the nearer third
     * line where there are any, whatever was remembered or a drag on its way to the full window left; else as it is.
     */
    fun rest(kind: WindowKind, w: Float, share: Float): Float = snap(kind, w, share, 0f) ?: share

    /**
     * A tablet's player pane at least this wide beside the pages is in its wide form where there are no third lines (12-25;
     * from b68 item 21 Y1 the width for two columns, user "태블릿 이상태, 가사 좌우분할이 아님": the lyrics, the queue and the
     * song info in its right half, the cover, the plateau and the strip in its left).
     */
    const val PANE_WIDE_MIN = 800f

    /**
     * How far a tablet's pane beside the pages is from its one column (0) to its wide form (1) with the handle at [share]:
     * between the two third lines as far as the handle is; with none, the form of a pane that wide.
     */
    fun wide(kind: WindowKind, w: Float, share: Float): Float {
        if (kind != WindowKind.TABLET_SPLIT) return 0f
        val s = snaps(kind, w)
        if (s.size < 2) return if ((w - BAND) * share >= PANE_WIDE_MIN) 1f else 0f
        return ((share - s[0]) / (s[1] - s[0])).coerceIn(0f, 1f)
    }

    /** A place the pane rests in: the [share], how far in its [wide] form (0 or 1), and how much of it a pane between two is. */
    class End(val share: Float, val wide: Float, val weight: Float)

    /** The resting places round the pane at [share], [wide] as [Layout.compute]'s: itself at rest, else the two it is between. */
    fun ends(kind: WindowKind, w: Float, share: Float, wide: Float? = null): List<End> {
        val k = wide ?: wide(kind, w, share)
        if (k <= 0f || k >= 1f) return listOf(End(share, k, 1f))
        val s = snaps(kind, w).takeIf { it.size == 2 } ?: listOf(share, share)
        return listOf(End(s[0], 0f, 1f - k), End(s[1], 1f, k))
    }

    private fun clamp(share: Float, w: Float): Float {
        val span = w - BAND
        val lo = SIDE_MIN / span
        val hi = 1f - SIDE_MIN / span
        return if (lo > hi) 0.5f else share.coerceIn(lo, hi)
    }
}
