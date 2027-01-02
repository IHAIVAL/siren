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
    /** A foldable's inner screen as a split (pages | player 5:5, user 12-03 / 12-05), handle to the full window; any window as wide without the library's column ([fresh]). */
    FOLD_SPLIT,
    /** Wide window: pages | player, ratio by the handle, remembered. The phone app has it nowhere since 2027-01-02 ([fresh]: [TABLET_WIDE] or [FOLD_SPLIT]). */
    TABLET_SPLIT,
    /**
     * On its side with the library's column ([LibraryColumn]), a tablet's as it is wide or narrower ([LibraryColumn.leaves]): the column, the page, and what plays beside it in a
     * panel ([com.oneuibook.siren.next.ui.SidePane]); the player itself comes over the whole window (user 2026-12-28 15:59 KST "아니지
     * 이제 플레이어를 펼 필요가 없지..?", 16:00 "거기에 캔버스랑 앨범, 곡정보 볼수 있는 패널을 pc처럼").
     */
    TABLET_WIDE;

    val split: Boolean get() = this == FOLD_SPLIT || this == TABLET_SPLIT
    val tablet: Boolean get() = this == TABLET_SPLIT || this == TABLET_WIDE

    companion object {
        const val WIDE_MIN_W = 600f
        const val WIDE_MIN_H = 480f
        const val SHORT_COVER_MAX_RATIO = 1.75f
        /**
         * A display whose long side is under this many times its short side is a foldable's inner screen, not a tablet
         * (폴드 울트라 1.16, 와이드 폴드 1.32; Tab S10+ 1.6). Only for what the user has settled for the one and not for the other ([PcView.before],
         * [whole]), never for what a window is ([fresh]).
         */
        const val NEAR_SQUARE_MAX = 1.45f

        /**
         * The kind whose whole window the player over the window [win] is laid out as: its own, and on a foldable that has the library's
         * column the split's, half and half with the whole card under the cover beside the lyrics, as without the column (user 12-29
         * 07:47 KST "그냥 기존대로 큰거 보여주면 되잖아", "이 작은플레이어도 없어야 하는데"); it was the tablet's 4 : 6 with the small card. A tablet's
         * stays that in its narrower windows too, as it was there over the split: with room for two panels, the lyrics and the queue. Not where
         * the player has one column (933 × 876, two thirds of its screen): there a second panel was open and nowhere to be seen. In a window that has the column
         * held upright ([PcView.ALWAYS]) it is the player that window has without it.
         */
        fun whole(win: WindowSpec): WindowKind = of(win).let {
            if (it != TABLET_WIDE) it
            else if (!Classic.splitWindow(win.w, win.h)) fresh(win.copy(pcView = PcView.OFF))
            else if (!Classic.twoColumnPlayer(win.w, win.h) || win.nearSquare && LibraryColumn.leaves(win)) FOLD_SPLIT else it
        }

        /** The player over the window [win] has one column, under which the queue comes up by a swipe wherever it begins. */
        fun oneColumn(win: WindowSpec): Boolean = whole(win).let { !it.split && it != PHONE_SIDE && it != SHORT_SIDE && it != TABLET_WIDE }

        /** What [win] is, for all that is laid out in it: as the shell has decided ([WindowSpec.decided]), else as its size says. */
        fun of(win: WindowSpec): WindowKind = win.decided ?: fresh(win)

        /** What the window [win] is by its size and its display alone, whatever it was before. */
        fun fresh(win: WindowSpec): WindowKind {
            val w = win.w
            val h = win.h
            val wide = w >= WIDE_MIN_W && h >= WIDE_MIN_H
            // (by the window, not by the device it is on: where there is the column the tablet's, else the split of a foldable. Without the phone app's forms as it was)
            if (LibraryColumn.has(win)) return TABLET_WIDE
            if (Classic.splitWindow(w, h)) return if (win.sideForms || win.nearSquare) FOLD_SPLIT else TABLET_SPLIT
            if (!wide) {
                if (w > h) return if (w / h < SHORT_COVER_MAX_RATIO) SHORT_SIDE else PHONE_SIDE
                return if (Classic.shortCover(w, h)) SHORT_COVER else PHONE
            }
            if (Classic.uprightSingle(w, h)) return UPRIGHT_SINGLE
            return if (Classic.twoColumnPlayer(w, h) && w > h) WIDE_SIDE else WIDE_SINGLE
        }

        /**
         * The long and short sides of the display a window [w] by [h] is on, which has been [told] to be these, dp. At a fold the two can come a frame apart, and
         * the window of an unfolded foldable on its cover screen is none: a display is as large as its window. Gone by, such a window had the proportions of
         * a tablet's for that frame, and the tablet's column with it ([PcView.before]).
         */
        fun display(w: Float, h: Float, told: Pair<Float, Float>): Pair<Float, Float> {
            val long = maxOf(w, h); val short = minOf(w, h)
            return (if (long > told.first + 1f) long else told.first) to (if (short > told.second + 1f) short else told.second)
        }

        /**
         * Whether the display of [win] is held on its side: as the window fits on it, and where it fits either way as it has been [told]. (A turn's two come a
         * frame apart as a fold's do, and a window made narrower than it is high is no turn.)
         */
        fun lies(win: WindowSpec, told: Boolean): Boolean {
            fun fits(w: Float, h: Float) = win.w <= w + 1f && win.h <= h + 1f
            val side = fits(win.displayLong, win.displayShort); val up = fits(win.displayShort, win.displayLong)
            return if (side == up) told else side
        }

        /** How far past its border a window that is being resized stays what it was, dp: drawn along the border it is not one thing and the other by turns. */
        const val MARGIN = 24f

        /**
         * What [win] is, [held] being what the same window was a moment ago (docs/DESIGN.md §9, "창이 바뀔 때"): the one place that
         * decides it. It stays what it was within [MARGIN] of where it still would be that by itself. A fold, a turn and the user's own
         * choice ([WindowSpec.pcView]) are taken at once: nothing that is shown as a change is held back.
         */
        fun settled(win: WindowSpec, held: Held?): WindowSpec {
            fun at(dw: Float, dh: Float) = win.copy(w = win.w + dw, h = win.h + dh, decided = null, rail = null, line = null).let { v -> fresh(v).let { k -> Held(k, LibraryColumn.leaves(v), if (LibraryColumn.on(k)) PlateauRows.lineOf(v.w) else null, v) } }
            val now = at(0f, 0f)
            val stays = held != null && !held.looks(now) && held.same(win) && STEPS.any { dw -> STEPS.any { dh -> held.looks(at(dw, dh)) } }
            return (if (stays) held else now)!!.let { win.copy(decided = it.kind, rail = it.rail, line = it.line) }
        }
        private val STEPS = floatArrayOf(-MARGIN, 0f, MARGIN)
    }

    /**
     * A window as it was last decided to be [kind], its column a [rail] beside the panel or not ([LibraryColumn.leaves]) and its play bar, where it has one, of that
     * form ([line], [PlateauRows.lineOf]), at the size and on the display of [win].
     */
    class Held(val kind: WindowKind, val rail: Boolean, val line: PlateauRows.Line?, private val win: WindowSpec) {
        /** As [settled] has decided [win]. */
        constructor(win: WindowSpec) : this(of(win), LibraryColumn.leaves(win), if (LibraryColumn.on(of(win))) win.line ?: PlateauRows.lineOf(win.w) else null, win)
        internal fun looks(o: Held) = kind == o.kind && rail == o.rail && line == o.line
        /** [win] is this one, of whatever size now: neither folded nor turned since. */
        internal fun same(now: WindowSpec): Boolean = kotlin.math.abs(win.displayLong - now.displayLong) <= 1f && kotlin.math.abs(win.displayShort - now.displayShort) <= 1f &&
            (win.w > win.h) == (now.w > now.h) && win.pcView == now.pcView
    }
}

/** Where the boundary between the pages and the player pane rests (share of the window given to the player). */
object SplitShare {
    /** Each side of a split stays at least this wide. */
    const val SIDE_MIN = 320f
    /** The black band between the pages and the player pane. */
    const val BAND = 4f
    /** At least this wide, a tablet split has places its handle rests in ([lines]), and the library's column ([LibraryColumn]). */
    const val THIRDS_MIN_W = 1200f

    /** Default player share for [kind] in the window [win]: where there are [lines] the player's own place. */
    fun default(kind: WindowKind, win: WindowSpec): Float = when (kind) {
        WindowKind.FOLD_SPLIT -> 0.5f
        WindowKind.TABLET_SPLIT -> lines(kind, win).firstOrNull() ?: 0.6f
        else -> 1f
    }

    /**
     * A share the user dragged to ([picked], remembered per window width), kept so both sides stay [SIDE_MIN] wide. The
     * 폴드 울트라 stays 5:5 (user 12-03); dragging to the end is the full window, which is [Progress.expand], not a share.
     */
    fun resolve(kind: WindowKind, win: WindowSpec, picked: Float?): Float {
        if (!kind.split) return 1f
        return clamp(if (kind == WindowKind.FOLD_SPLIT || picked == null) default(kind, win) else picked, win.w)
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
     * The places the tablet's handle rests in, the player's narrower first: its own ([alone]) and the one where a panel stands
     * beside it ([withPanel]: the page, the player and the panel as wide as each other). Which of them it may rest in now: [snaps].
     * None elsewhere (the 폴드 울트라 keeps 5:5, a narrower tablet window stays free).
     *
     * 2.0.0 b68 item 27 (user "딱 붙는게 애니메이션 유리할듯" / "삼분할선 두개") had 1/3 and 2/3, 12-26 1/2 between them ("전체 플레이어
     * 좌우 버리는게 많아서 별로"). User 12-27 21:18 KST "529dp, 가사 폈을때 1대1": 1/3 and 1/2 are one place.
     */
    fun lines(kind: WindowKind, win: WindowSpec): List<Float> =
        // (with the phone app's forms a window that wide has the column and no split; one still a split there is held so, [WindowKind.settled])
        if (kind == WindowKind.TABLET_SPLIT && win.w >= THIRDS_MIN_W && !(win.sideForms && win.decided != null)) listOf(clamp(alone(win), win.w), clamp(withPanel(win), win.w)) else emptyList()

    /**
     * The player's own place: as wide as its cover can be there ([Classic.wideCover]), so nothing is left empty at its sides
     * whatever the window's height. 529dp of the user's word in a window of 1400 × 876, 421 in the one the Tab S10+ has at the
     * user's display size (1244 × 779). In a window so low that the cover would be under a third, a third; never over a half.
     */
    private fun alone(win: WindowSpec): Float =
        Cards.within(win).insets.let { i -> Cards.side(win).let { side -> (Classic.wideCover(win.h - Cards.top(win) - side, i.top, i.bottom) + side) / (win.w - BAND) } }.coerceIn(1f / 3f, 1f / 2f)

    /**
     * The player with a panel beside it: the library's column and the gaps go off the window first, and what is left is the
     * page's, the player's and the panel's in equal parts (user 12-28 "이 상태 삼분할이상하네", "칸 크기": the pages' area was a
     * third with the column in it, and the page in it 339dp beside 413 and 413 on the user's 1244). Of the window's width and
     * the column's there, nothing of one device's.
     */
    private fun withPanel(win: WindowSpec): Float = (2f * third(win) + Cards.side(win)) / (win.w - BAND)

    /** How wide a panel beside the player is where the handle rests on the wider of the [lines]; null: there are none. */
    fun panel(kind: WindowKind, win: WindowSpec): Float? = lines(kind, win).lastOrNull()?.let { (it * (win.w - BAND) - Cards.side(win)) / 2f }

    /** How wide each of the three is in the window [win], dp. */
    fun third(win: WindowSpec): Float {
        fun beside(column: Float) = (win.w - BAND - Cards.side(win) - column) / 3f
        val rail = beside(LibraryColumn.RAIL_W)
        // (the column has its names there where the pages' area is wide enough for them)
        return if (LibraryColumn.named(LibraryColumn.RAIL_W + rail)) beside(LibraryColumn.NAMED_W) else rail
    }

    /**
     * Where the handle rests: the player alone in its own place; with a [panel], the lyrics, the queue or the song info, there
     * (over the player) or in the wider one (beside it). Empty where there are no [lines].
     */
    fun snaps(kind: WindowKind, win: WindowSpec, panel: Boolean): List<Float> = lines(kind, win).let { if (panel) it else it.take(1) }

    /** The pages' widths beside the player on each of the [lines] in the window [win], dp. */
    fun pageWidths(kind: WindowKind, win: WindowSpec): List<Float> = lines(kind, win).map { pages(win.w, it) }

    /** The pages' width beside a player of [share]. */
    fun pages(w: Float, share: Float): Float = (w - BAND) * (1f - share)

    /** A flick faster than this (dp/s) picks the line it goes towards, else the nearer one. */
    const val SNAP_FLING = 600f

    /** Where a share let go at [share], the handle moving at [vx] dp/s (left negative: the player widens), settles; null: where it is. */
    fun snap(kind: WindowKind, win: WindowSpec, share: Float, vx: Float, panel: Boolean): Float? {
        val s = snaps(kind, win, panel)
        if (s.isEmpty()) return null
        if (vx <= -SNAP_FLING) return s.firstOrNull { it > share + 1e-4f } ?: s.last()
        if (vx >= SNAP_FLING) return s.lastOrNull { it < share - 1e-4f } ?: s.first()
        return rest(kind, win, share, panel)
    }

    /**
     * The handle flicked on to the left by a finger that took it where the player stands alone ([from], [share] and [vx] as
     * [snap]'s): the next place that way is the whole window. The way there by a drag is as long as the pages are wide (12-27; my
     * addition, the user has not judged it).
     */
    fun flicksWhole(kind: WindowKind, win: WindowSpec, from: Float, share: Float, vx: Float, panel: Boolean): Boolean {
        val own = lines(kind, win).firstOrNull() ?: return false
        return !panel && vx <= -SNAP_FLING && kotlin.math.abs(from - own) < 0.02f && share >= own - 1e-4f
    }

    /**
     * Where a share stands at rest (user 12-23, the Tab S10+ with the pages at 26 %: "1대2아닌데"): on the nearest of the [snaps]
     * where there are any, whatever was remembered (1/3 and 1/2 of the versions before, too) or a drag on its way to the full
     * window left; else as it is.
     */
    fun rest(kind: WindowKind, win: WindowSpec, share: Float, panel: Boolean): Float =
        snaps(kind, win, panel).minByOrNull { kotlin.math.abs(it - share) } ?: share

    /**
     * A tablet's player pane at least this wide beside the pages is in its wide form where there are no [lines] (12-25;
     * from b68 item 21 Y1 the width for two columns, user "태블릿 이상태, 가사 좌우분할이 아님": the lyrics, the queue and the
     * song info in its right half, the cover, the plateau and the strip in its left).
     */
    const val PANE_WIDE_MIN = 800f

    /**
     * How far a tablet's pane beside the pages with a panel open is from its one column (0) to its wide form (1) with the
     * handle at [share]: between the player's own place, where the panel is over it, and the wider one, where it is beside it, as far as
     * the handle is; with no [lines], the form of a pane that wide. The player alone is in its wide form wherever it stands on
     * lines ([Layout.compute]).
     */
    fun wide(kind: WindowKind, win: WindowSpec, share: Float): Float {
        if (kind != WindowKind.TABLET_SPLIT) return 0f
        val s = lines(kind, win)
        if (s.isEmpty()) return if ((win.w - BAND) * share >= PANE_WIDE_MIN) 1f else 0f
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

    /** A place the pane rests in: the [share], how far in its [wide] form where there are no lines (null: as far as it is there), and how much of it a pane between two is. */
    class End(val share: Float, val wide: Float?, val weight: Float)

    /** The resting places round the pane at [share], [wide] as [Layout.compute]'s: itself at rest or past them all, else the two it is between. */
    fun ends(kind: WindowKind, win: WindowSpec, share: Float, wide: Float? = null): List<End> {
        val s = lines(kind, win)
        if (s.isEmpty()) {
            val k = wide ?: wide(kind, win, share)
            return if (k <= 0f || k >= 1f) listOf(End(share, k, 1f)) else listOf(End(share, 0f, 1f - k), End(share, 1f, k))
        }
        if (share <= s[0] || share >= s[1]) return listOf(End(share, null, 1f))
        val k = (share - s[0]) / (s[1] - s[0])
        return listOf(End(s[0], null, 1f - k), End(s[1], null, k))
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
 * rows. By itself nowhere else: an upright tablet, a narrower window, the phone and the PC stay as they are ([on]).
 *
 * From 840 to 1200dp wide ([MEDIUM_MIN_W]), an unfolded foldable on its side and a tablet's window of that size, it is there too (user 12-28 "섞은 모양", 12:58 KST "사이드 메뉴바 접기를 추가해서 … 플레이어 올라오면 바로
 * 접히고 치워지고"): it is its rail while what plays stands beside the page ([leaves], [com.oneuibook.siren.next.ui.ColumnFold]). Which windows have it is the user's ([PcView], 2027-01-02: never, by the window, or wherever it fits); until then a
 * foldable had a switch for it. (A tablet's had the player beside its pages there until 2027-01-02.)
 *
 * The column has its names while the pages' area, the column in it, has room for them ([NAMED_FROM]); else it is a rail of
 * icons. The card takes back "내비게이션도 줄이지 않습니다" of 12-03 for this column alone.
 */
object LibraryColumn {
    /** The column with its names and as a rail, dp. */
    const val NAMED_W = 264f
    const val RAIL_W = 76f
    /** The pages' area from which on it has its names: two thirds of the narrowest window that has the column. */
    const val NAMED_FROM = (SplitShare.THIRDS_MIN_W - SplitShare.BAND) * 2f / 3f - 0.5f
    /** A page beside it is never laid out narrower than this: the handle, drawn on, covers it. */
    const val PAGE_MIN = SplitShare.SIDE_MIN
    /** Beside it a rail's cards are at least this wide, dp: two names run into each other in a page as narrow as a phone. */
    const val CARD_MIN = 100

    /** From this width on a window on its side can have it, dp; from [SplitShare.THIRDS_MIN_W] on with its names, under that it [leaves]. */
    const val MEDIUM_MIN_W = Classic.EXPANDED_MIN_W
    /** The windows that have it: a tablet's wide one, and a narrower one where it [leaves]. */
    fun on(kind: WindowKind): Boolean = kind == WindowKind.TABLET_WIDE
    /** The narrowest window that has it however it is held, where the user wants it always ([PcView.ALWAYS]), dp: a rail, and a phone's page beside a panel. As high as a wide one ([WindowKind.WIDE_MIN_H]). */
    const val LEAST_W = 670f
    /** Whether the window [win] has it, by its size and the user's choice ([PcView]). The one place that says so; what is laid out asks what was decided ([on]). */
    fun has(win: WindowSpec): Boolean = win.sideForms && when (win.pcView) {
        PcView.OFF -> false
        PcView.AUTO -> Classic.splitWindow(win.w, win.h) && (win.w >= SplitShare.THIRDS_MIN_W || win.w > win.h && win.w >= MEDIUM_MIN_W)
        PcView.ALWAYS -> win.w >= LEAST_W && win.h >= WindowKind.WIDE_MIN_H
    }
    /** One under 1200dp that has it: as the tablet's wide one, but the column gives all of its place but the rail's to the panel beside the page. */
    fun leaves(win: WindowSpec): Boolean = win.rail ?: (win.sideForms && win.w < SplitShare.THIRDS_MIN_W && (win.decided?.let(::on) ?: has(win)))
    /** The screens whose user is asked for it: where a window can have it at all, however the device is held now. */
    fun offered(win: WindowSpec): Boolean = win.displayLong >= LEAST_W && win.displayShort >= WindowKind.WIDE_MIN_H
    fun named(area: Float): Boolean = area >= NAMED_FROM
    /**
     * How much of its names there is beside pages with an [area], 0 (a rail) .. 1: all or nothing with the handle on a line
     * ([lines]: the areas there, [SplitShare.pageWidths]), and as far from the one to the other as the handle is between two.
     * Drawn on past the outermost ones, where it does not rest, it has what it has there.
     */
    fun names(area: Float, lines: List<Float>): Float {
        fun at(a: Float) = if (named(a)) 1f else 0f
        val (wide, narrow) = lines.zipWithNext().firstOrNull { (a, b) -> area < a && area > b } ?: return at(if (lines.isEmpty()) area else area.coerceIn(lines.last(), lines.first()))
        return lerp(at(narrow), at(wide), (area - narrow) / (wide - narrow))
    }
    /** How wide it is with that much of them. */
    fun width(names: Float): Float = lerp(RAIL_W, NAMED_W, names)
    /** How wide a page is in an [area] beside the column [column] wide. */
    fun page(area: Float, column: Float): Float = maxOf(area - column, PAGE_MIN)
}
