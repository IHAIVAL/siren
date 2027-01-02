package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.PillPlace
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.layout.lerp

/**
 * The bottom chrome, the old Dock (app/…/Dock.java) ported: its geometry ([Dock.geometry], layoutGeometry0) and its
 * drawing (drawBar, drawTabs, drawMini, ProgressLine) value for value (user 12-05: "옛 앱 그대로"):
 *  - phone: the tab pill (71dp, 10dp from the sides, ≤ 460dp) with the music bar (71dp) 8dp above it; scrolled down it
 *    folds over 340 ms (emphasized): the pill parts into the first tab's button at the left and search at the right
 *    (48dp each), the music bar comes down between them (48dp tall, as the buttons: pending fix 12-04);
 *  - a phone-bar window at least 700dp wide: one row, the tabs centred in the left half, the music bar in the right;
 *  - a tablet-sized window (wide, ≥ 840dp): the tablet row (66dp) of tabs with search at its end, in the pages' area.
 * The pill: the bar's frost (barTint), a 1dp rim, the chosen tab under a soft accent capsule with its glyph and label in
 * the accent. The music bar (2.5.1 design C): the pill's own frosted glass ([frosted]), the played part filling the bar
 * in a light accent wash, the cover, title 14sp, artist 12sp in the pill's ink, the time left on the artist's line, ⏯;
 * a tap or a drag up opens the player, a swipe sideways skips.
 *  - a low window on its side ([stands], user card 12-24 23:45 KST): the bar stands at the right edge (12-25 17:27 KST, was
 *    the left), the tabs one under the other, the song's cover and ⏯ at its foot; the pages end beside it ([STAND_ROOM]).
 */
object Dock {
    const val ROW_MIN_W = 700f
    const val SIDE = 10f
    const val MAX_W = 460f
    const val TABS_H = 71f
    const val MINI_H = 71f
    const val GAP = 8f
    /** Old "raise bottom floating controls" default: the bar's foot over the navigation area. */
    const val RAISE = 18f
    const val FOLD_BTN = 48f
    /** The folded music bar: as tall as the buttons beside it (pending fix 12-04 "pill height = button height"). */
    const val FOLD_MINI_H = 48f
    const val FOLD_GAP = 6f
    const val ROW_H = 66f
    const val ROW_M = 16f
    /** The tablet row's music bar: at most this wide (old MINI_MAX). */
    const val MINI_MAX = 560f
    const val CARD_R = 20f
    const val COLLAPSE_MS = 340
    /** Old Dock: the search morph's time, the field's start in the pill (after the glyph) and the ✕'s width at its end. */
    const val SEARCH_MS = 280
    const val SEARCH_FIELD_IN = 46f
    const val SEARCH_CLOSE_W = 44f
    /** The ✕'s middle from the pill's right end. */
    const val SEARCH_CLOSE_IN = 26f
    const val TAG_SEARCH_FIELD = "search_field"

    /** The standing bar: this wide, this far from the right safe edge, and at least this far from the window's top and foot. */
    const val STAND_W = 64f
    const val STAND_SIDE = 8f
    const val STAND_TOP = 10f
    /** Where the pages end beside it, from the right safe edge. */
    const val STAND_ROOM = STAND_SIDE + STAND_W + 8f
    /** Its tabs: from this far under its top, each this tall at most and at least, named from [STAND_NAMED] on. */
    const val STAND_PAD = 7f
    const val STAND_CELL = 60f
    const val STAND_CELL_MIN = 40f
    const val STAND_NAMED = 50f
    /** The room the tabs leave over the cover. */
    const val STAND_GAP = 8f
    /** The cover, and ⏯ under it, over the bar's foot. */
    const val STAND_ART = 44f
    const val STAND_ART_R = 11f
    const val STAND_GLYPH_GAP = 10f
    const val STAND_GLYPH = 22f
    const val STAND_FOOT = 12f
    const val STAND_PLAY = STAND_ART + STAND_GLYPH_GAP + STAND_GLYPH + STAND_FOOT
    /** The search field's own pill beside it, ending where the pages do. */
    const val STAND_FIELD_H = 48f

    /** The bar standing at the right: [cell] a tab's height, [field] where the search field stands at the pages' foot. */
    data class Stand(val cell: Float, val field: LBox) {
        val named: Boolean get() = cell >= STAND_NAMED
    }

    /** Where the bar's parts are. Standing ([stand]), [pill] is the whole bar and [mini] the cover and ⏯ in it. */
    data class Geo(val pill: LBox, val foldTab: LBox?, val mini: LBox?, val tablet: Boolean, val stand: Stand? = null) {
        /** The middle of the standing bar's tab [i] (a share of one on the capsule's way), dp from the window's top. */
        fun cellY(i: Float): Float = pill.t + STAND_PAD + (stand?.cell ?: 0f) * (i + 0.5f)
        /** Whether ([x], [y]) on the music bar is on its ⏯ (the rest of it opens the player). */
        fun onGlyph(x: Float, y: Float): Boolean = mini?.let { if (stand != null) y >= standArt(it).b + STAND_GLYPH_GAP / 2f else x >= it.r - 14f - 40f } == true
    }

    /** Where the bar was drawn last (for the behaviour checks, which follow the tabs frame by frame). */
    @Volatile internal var drawn: Geo? = null
    /** The chosen tab's capsule's middle as drawn last (dp from the left; on the standing bar from the top), or NaN. */
    @Volatile internal var drawnLens: Float = Float.NaN

    /** The chosen tab's capsule moves to a new tab on the old lens spring (Dock.lensX: stiffness 420, damping 0.72). */
    const val LENS_STIFFNESS = 420f
    const val LENS_DAMPING = 0.72f

    /**
     * Where the bar's parts are in a [w] × [h] area (dp) over a [nav] navigation inset: [tablet] for a tablet-sized
     * window; [slots] the pill's slots (tabs + search); [mini] 0..1 the music bar shown; [collapse] 0..1 folded; [place]
     * 0..1 where a row's tabs stand, from the middle to the left half's middle (0.0.7 feedback 5, "하단바로 축소할때 메뉴
     * 위치 튐": with a song they keep the left place while the music bar fades in after the player went beside the pages).
     * [stand]: the bar stands at the right of the area, which is the window's, clear of these insets. [beside]: how wide the
     * area is with the player beside the pages, where it opens there.
     */
    fun geometry(w: Float, h: Float, nav: Float, tablet: Boolean, slots: Int, mini: Float, collapse: Float, winW: Float = w, place: Float = mini, stand: Insets? = null, beside: Float? = null): Geo {
        val bottom = h - maxOf(nav + RAISE, 10f)
        if (stand != null) {
            val r = w - stand.right - STAND_SIDE
            val bar = LBox(r - STAND_W, stand.top + STAND_TOP, r, h - maxOf(nav, STAND_TOP))
            val cell = ((bar.h - STAND_PAD - STAND_PLAY - STAND_GAP) / slots).coerceIn(STAND_CELL_MIN, STAND_CELL)
            val end = w - stand.right - STAND_ROOM
            // (as tall without a song: the tabs stay where they are when one starts)
            return Geo(bar, null, if (mini > 0f) LBox(bar.l, bar.b - STAND_PLAY, bar.r, bar.b) else null, false,
                Stand(cell, LBox(maxOf(end - MAX_W, stand.left + SIDE), bottom - STAND_FIELD_H, end, bottom)))
        }
        if (tablet) {
            // (old keptTabW: the tabs as wide as in the whole window, narrower only where the pages' area is too small;
            // centred in the window's left half beside the player, as the old row split 5:5)
            val tw0 = ((winW - 2f * ROW_M) * 0.09f).coerceIn(76f, 112f)
            val there = winW > w + 1f
            // (with a song they stand as they will beside the player, whose pages may be too narrow for them in the half's
            // middle: in an 1100dp window they jumped 45dp as it opened and shut)
            val room = if (there || beside == null) w else lerp(w, minOf(w, beside), place)
            val tw = minOf(tw0, maxOf(52f, (room - 2f * ROW_M) / slots))
            val group = slots * tw
            // (old: the row split as the window is: tabs centred in the left half, the music bar (with a song, not while
            // the player is beside the pages) centred in the right half, at most 560dp)
            val half = winW / 2f
            val lc = if (there) winW / 4f else lerp(w / 2f, half / 2f, place)
            val left = maxOf(ROW_M, minOf(lc - group / 2f, room - ROW_M - group))
            val mw = maxOf(0f, minOf(half - 2f * ROW_M, MINI_MAX)) * mini
            val mc = half + half / 2f
            val m = if (!there && mw > 0.5f) LBox(mc - mw / 2f, bottom - ROW_H, mc + mw / 2f, bottom) else null
            return Geo(LBox(left, bottom - ROW_H, left + group, bottom), null, m, true)
        }
        val top = bottom - TABS_H
        if (winW >= ROW_MIN_W) {
            // (old phoneRow: laid out as the 50:50 split already, the halves the whole window's, so the player opening
            // beside the pages moves nothing: the tabs centred in the left half, the music bar in the right half, where
            // the player opens; without a song the tabs stay in the middle)
            val half = (winW - 4f) / 2f
            val bw = minOf(half - 2f * SIDE, MAX_W)
            val beside = winW > w + 1f
            val lc = if (beside) half / 2f else lerp(winW / 2f, half / 2f, place)
            val mc = winW - half / 2f
            return Geo(LBox(lc - bw / 2f, top, lc + bw / 2f, bottom), null,
                if (mini > 0f) LBox(mc - bw / 2f, top, mc + bw / 2f, bottom) else null, false)
        }
        val barW = minOf(w - 2f * SIDE, MAX_W)
        val left = (w - barW) / 2f
        val right = left + barW
        val expBottom = top - GAP
        if (collapse <= 0f) return Geo(LBox(left, top, right, bottom), null, if (mini > 0f) LBox(left, expBottom - MINI_H, right, expBottom) else null, false)
        val k = collapse
        val fmh = lerp(MINI_H, FOLD_MINI_H, k)
        val sq = FOLD_BTN
        val sb = bottom - (fmh - sq) / 2f
        val st = lerp(top, sb - sq, k)
        val sbk = lerp(bottom, sb, k)
        val pill = LBox(lerp(left, right - sq, k), st, right, sbk)
        val foldTab = LBox(left, st, lerp(right, left + sq, k), sbk)
        val mb = lerp(expBottom, bottom, k)
        val m = LBox(lerp(left, left + sq + FOLD_GAP, k), mb - fmh, lerp(right, right - sq - FOLD_GAP, k), mb)
        return Geo(pill, foldTab, m, false)
    }

    /** Whether the bar folds at all in a window [winW] × [winH] dp: the phone's bar only (the rows keep their tabs). */
    fun folds(winW: Float, winH: Float): Boolean =
        winW < ROW_MIN_W && !com.oneuibook.siren.next.layout.Classic.tabletDock(winW, winH)

    /**
     * Whether the bar stands at the right of the window [win] (user card 12-24 23:45 KST, "가로 ①+② 먼저"): the phone app's,
     * on its side and low, where a bar at the foot covers a quarter of the pages. A window too low even for the smallest
     * tabs over the cover keeps the bar at its foot.
     */
    fun stands(win: WindowSpec): Boolean {
        if (!win.sideForms) return false
        val kind = WindowKind.of(win)
        if (kind != WindowKind.PHONE_SIDE && kind != WindowKind.SHORT_SIDE) return false
        val room = win.h - win.insets.top - STAND_TOP - maxOf(win.insets.bottom, STAND_TOP)
        return room >= STAND_PAD + (NavTabs.MAX + 1) * STAND_CELL_MIN + STAND_PLAY
    }

    /** The cover's picture on the standing bar's [mini]. */
    fun standArt(mini: LBox): LBox = LBox.square(mini.cx - STAND_ART / 2f, mini.t, STAND_ART)

    /** The middle of its ⏯, dp from the window's top. */
    fun standGlyphY(mini: LBox): Float = mini.b - STAND_FOOT - STAND_GLYPH / 2f

    /** The cover's picture on the music bar [mini] (old Dock.miniRects). */
    fun art(mini: LBox, tablet: Boolean): LBox {
        val s = mini.h - (if (tablet) 16f else 20f)
        val x = mini.l + (if (tablet) 8f else 15f)
        return LBox(x, mini.cy - s / 2f, x + s, mini.cy + s / 2f)
    }

    /**
     * Where the player grows out of in the window [win] (old NowPlaying miniR / miniArt): the music bar over the pages'
     * whole width, [folded] between the two buttons; on the standing bar its foot, as wide around the cover as at its sides;
     * on a tablet with the library's column the row along its foot.
     */
    fun spot(win: WindowSpec, folded: Boolean = false): com.oneuibook.siren.next.layout.BarSpot {
        if (PlayBar.on(win)) return PlayBar.spot(win)
        if (stands(win)) {
            val mini = geometry(win.w, win.h, win.insets.bottom, false, 1, 1f, 0f, stand = win.insets).mini!!
            return com.oneuibook.siren.next.layout.BarSpot(mini.copy(t = mini.t - (STAND_W - STAND_ART) / 2f), standArt(mini), words = false, round = CARD_R)
        }
        val tablet = com.oneuibook.siren.next.layout.Classic.tabletDock(win.w, win.h)
        val g = geometry(win.w, win.h, win.insets.bottom, tablet, 4, 1f, if (folded && !tablet && win.w < ROW_MIN_W) 1f else 0f, win.w)
        val mini = g.mini ?: LBox(SIDE, g.pill.t - GAP - MINI_H, win.w - SIDE, g.pill.t - GAP)
        return com.oneuibook.siren.next.layout.BarSpot(mini, art(mini, tablet))
    }

    /**
     * Where the pill stands over the pages' foot in a pages' area [h] dp tall (the pages end their list behind it,
     * [com.oneuibook.siren.next.browse.PageFoot]): the bar's own [geometry] at its [fold] now, [raise] dp up over the
     * keyboard. Only the pill's height over the foot is asked, which neither the area's width nor its tabs change.
     */
    internal fun pillPlace(h: Float, nav: Float, tablet: Boolean, winW: Float, fold: () -> Float, raise: () -> Float): PillPlace {
        fun pill() = geometry(winW, h, nav, tablet, 1, 0f, fold()).pill
        return PillPlace(top = { h - pill().t + raise() }, foot = { h - pill().b + raise() })
    }

    /** Where the search field beside the standing bar stands over the foot of an area [h] dp tall, as [pillPlace]. */
    internal fun fieldPlace(s: Stand, h: Float, raise: () -> Float): PillPlace = fieldPlace(s.field, h, raise)
    internal fun fieldPlace(field: LBox, h: Float, raise: () -> Float): PillPlace =
        PillPlace(top = { h - field.t + raise() }, foot = { h - field.b + raise() })

    /** The search field's pill at the foot of a page [w] dp wide from [l] on, by the tablet's rail of icons ([LibrarySide]): as high as beside the standing bar. */
    internal fun footField(l: Float, w: Float, h: Float, nav: Float): LBox {
        val bottom = h - maxOf(nav + RAISE, 10f)
        val fw = minOf(w - 2f * SIDE, MAX_W)
        return LBox(l + (w - fw) / 2f, bottom - STAND_FIELD_H, l + (w + fw) / 2f, bottom)
    }

    /** The height the bar covers above the area's foot (the pages pad by this); none where it stands beside the pages. */
    fun chrome(g: Geo, h: Float): Float = if (g.stand != null) 0f else h - minOf(g.pill.t, g.mini?.t ?: g.pill.t)
}
