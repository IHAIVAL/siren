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
        WindowKind.TABLET_SPLIT -> if (w >= THIRDS_MIN_W) (MergeMock.stop ?: (1f / 3f)) else 0.6f   // MOCK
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
     * Every place the tablet's handle rests in, the player's narrowest first: 1/3 (pages 2/3), 1/2 and 2/3 (2.0.0 b68 item 27,
     * user "딱 붙는게 애니메이션 유리할듯" / "삼분할선 두개"; 1/2: user 12-26 on 1:2, "전체 플레이어 좌우 버리는게 많아서 별로", the
     * card's "1:1 자리 추가" 12-27). Which of them it may rest in now: [snaps]. None elsewhere (the 폴드 울트라 keeps 5:5, a
     * narrower tablet window stays free).
     */
    fun lines(kind: WindowKind, w: Float): List<Float> =
        if (kind == WindowKind.TABLET_SPLIT && w >= THIRDS_MIN_W) (MergeMock.stop?.let { listOf(clamp(it - 0.002f, w), clamp(it, w), clamp(2f / 3f, w)) }   // MOCK
            ?: listOf(clamp(1f / 3f, w), clamp(1f / 2f, w), clamp(2f / 3f, w))) else emptyList()

    /**
     * The two of the [lines] the pane has a form of its own at: one column at the first, its wide form from the second on
     * ([wide]). Not the two it rests in ([snaps]): with a panel open it passes the second by.
     */
    fun forms(kind: WindowKind, w: Float): List<Float> = lines(kind, w).take(2)

    /**
     * Where the handle rests: the player alone at 1/3 or 1/2; with a [panel] beside or over it, the lyrics, the queue or the
     * song info, at 1/3 or 2/3 (a third each for the pages, the player and the panel). Empty where there are no [lines].
     */
    fun snaps(kind: WindowKind, w: Float, panel: Boolean): List<Float> =
        lines(kind, w).let { if (it.isEmpty()) it else listOf(it[0], it[if (panel) 2 else 1]) }

    /** The pages' widths beside the player on each of the [lines] in a window [w] wide, dp. */
    fun pageWidths(kind: WindowKind, w: Float): List<Float> = lines(kind, w).map { pages(w, it) }

    /** The pages' width beside a player of [share]. */
    fun pages(w: Float, share: Float): Float = (w - BAND) * (1f - share)

    /** A flick faster than this (dp/s) picks the line it goes towards, else the nearer one. */
    const val SNAP_FLING = 600f

    /** Where a share let go at [share], the handle moving at [vx] dp/s (left negative: the player widens), settles; null: where it is. */
    fun snap(kind: WindowKind, w: Float, share: Float, vx: Float, panel: Boolean): Float? {
        val s = snaps(kind, w, panel)
        if (s.isEmpty()) return null
        if (vx <= -SNAP_FLING) return s.firstOrNull { it > share + 1e-4f } ?: s.last()
        if (vx >= SNAP_FLING) return s.lastOrNull { it < share - 1e-4f } ?: s.first()
        return rest(kind, w, share, panel)
    }

    /**
     * The handle flicked on to the left by a finger that took it at 1/2, the player alone ([from], [share] and [vx] as [snap]'s):
     * the next place that way is the whole window. The way there by a drag is as long as the pages are wide, 698dp on the Tab
     * S10+, where it was 465 from 2/3 (12-27; my addition, the user has not judged it).
     */
    fun flicksWhole(kind: WindowKind, w: Float, from: Float, share: Float, vx: Float, panel: Boolean): Boolean {
        val half = snaps(kind, w, panel).lastOrNull() ?: return false
        return !panel && vx <= -SNAP_FLING && kotlin.math.abs(from - half) < 0.02f && share >= half - 1e-4f
    }

    /**
     * Where a share stands at rest (user 12-23, the Tab S10+ with the pages at 26 %: "1대2아닌데"): on the nearer of the [snaps]
     * where there are any, whatever was remembered or a drag on its way to the full window left; else as it is. (1/2, where a
     * player alone rests, is as far from 1/3 as from 2/3: a panel opened there widens it)
     */
    fun rest(kind: WindowKind, w: Float, share: Float, panel: Boolean): Float {
        val (one, two) = snaps(kind, w, panel).ifEmpty { return share }
        return if (share >= (one + two) / 2f - 1e-4f) two else one
    }

    /**
     * A tablet's player pane at least this wide beside the pages is in its wide form where there are no [lines] (12-25;
     * from b68 item 21 Y1 the width for two columns, user "태블릿 이상태, 가사 좌우분할이 아님": the lyrics, the queue and the
     * song info in its right half, the cover, the plateau and the strip in its left).
     */
    const val PANE_WIDE_MIN = 800f

    /**
     * How far a tablet's pane beside the pages is from its one column (0) to its wide form (1) with the handle at [share]:
     * between 1/3 and 1/2 as far as the handle is, and all of the way past that; with no [lines], the form of a pane that wide.
     */
    fun wide(kind: WindowKind, w: Float, share: Float): Float {
        if (kind != WindowKind.TABLET_SPLIT) return 0f
        val s = forms(kind, w)
        if (s.isEmpty()) return if ((w - BAND) * share >= PANE_WIDE_MIN) 1f else 0f
        return ((share - s[0]) / (s[1] - s[0])).coerceIn(0f, 1f)
    }

    /**
     * A panel opened beside the tablet's player has widened its pane with it, from [from], where the player stands alone, to [to]
     * (12-27, user "자동전개할때 너무 팍팍 바뀌는데", "이상하게 닫혀서": the share had a clock of its own, and closing waited for the
     * panel to be gone). The share is the panel's own progress all the way, in and out. [straight]: the player stood at rest
     * alone as it began, so its pane goes straight between those two places ([Layout.coming]); else, a sheet pulled part of its
     * way up by a finger or one already there, its form is where the share is, as under a finger on the handle.
     */
    data class Widened(val from: Float, val to: Float, val straight: Boolean = true) {
        /** The share with the panel [k] of its way in. */
        fun share(k: Float): Float = if (k <= 0f) from else if (k >= 1f) to else from + (to - from) * k
    }

    /** A place the pane rests in: the [share], how far in its [wide] form (0 or 1; null: as far as it is there), and how much of it a pane between two is. */
    class End(val share: Float, val wide: Float?, val weight: Float)

    /** The resting places round the pane at [share], [wide] as [Layout.compute]'s: itself at rest or past them all, else the two it is between. */
    fun ends(kind: WindowKind, w: Float, share: Float, wide: Float? = null): List<End> {
        val s = lines(kind, w)
        if (s.isEmpty()) {
            val k = wide ?: wide(kind, w, share)
            return if (k <= 0f || k >= 1f) listOf(End(share, k, 1f)) else listOf(End(share, 0f, 1f - k), End(share, 1f, k))
        }
        val i = s.indexOfLast { it <= share }
        if (i < 0 || i == s.size - 1 || s[i] == share) return listOf(End(share, wide(kind, w, share), 1f))
        val k = (share - s[i]) / (s[i + 1] - s[i])
        return listOf(End(s[i], wide(kind, w, s[i]), 1f - k), End(s[i + 1], wide(kind, w, s[i + 1]), k))
    }

    private fun clamp(share: Float, w: Float): Float {
        val span = w - BAND
        val lo = SIDE_MIN / span
        val hi = 1f - SIDE_MIN / span
        return if (lo > hi) 0.5f else share.coerceIn(lo, hi)
    }
}

/**
 * What a tablet on its side has of the PC's window (user card 2026-12-27 10:32 KST "② 열 + 재생 막대 + 곡 표"): the places
 * and the user's lists in a column at the left instead of the tabs at the foot, and the songs' albums and lengths in their
 * rows. Nowhere else: an upright tablet, a narrower window, the folds, the phone and the PC stay as they are ([on]).
 *
 * The column has its names while the pages' area, the column in it, has room for them ([NAMED_FROM]); else it is a rail of
 * icons. The card takes back "내비게이션도 줄이지 않습니다" of 12-03 for this column alone.
 */
object LibraryColumn {
    /** The column with its names and as a rail, dp, the room round its card counted in. */
    const val NAMED_W = 264f
    const val RAIL_W = 76f
    /** The pages' area from which on it has its names: what a player of a third leaves in the narrowest window that has the column. */
    const val NAMED_FROM = (SplitShare.THIRDS_MIN_W - SplitShare.BAND) * 2f / 3f - 0.5f
    /** A page beside it is never laid out narrower than this: the handle, drawn on, covers it. */
    const val PAGE_MIN = SplitShare.SIDE_MIN
    /** Beside it a rail's cards are at least this wide, dp: two names run into each other in a page as narrow as a phone. */
    const val CARD_MIN = 100

    fun on(kind: WindowKind, w: Float): Boolean = kind == WindowKind.TABLET_SPLIT && w >= SplitShare.THIRDS_MIN_W
    fun named(area: Float): Boolean = area >= NAMED_FROM && !(MergeMock.rail && area < 1000f)   // MOCK
    /**
     * How much of its names there is beside pages with an [area], 0 (a rail) .. 1: all or nothing with the handle on a line
     * ([lines]: the areas there, [SplitShare.pageWidths]), and as far from the one to the other as the handle is between two.
     */
    fun names(area: Float, lines: List<Float>): Float {
        fun at(a: Float) = if (named(a)) 1f else 0f
        val (wide, narrow) = lines.zipWithNext().firstOrNull { (a, b) -> area < a && area > b } ?: return at(area)
        return lerp(at(narrow), at(wide), (area - narrow) / (wide - narrow))
    }
    /** How wide it is with that much of them. */
    fun width(names: Float): Float = lerp(RAIL_W, NAMED_W, names)
    /** How wide a page is in an [area] beside the column [column] wide. */
    fun page(area: Float, column: Float): Float = maxOf(area - column, PAGE_MIN)
}
