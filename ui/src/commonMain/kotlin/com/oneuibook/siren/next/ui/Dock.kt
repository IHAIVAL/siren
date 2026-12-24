package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.PillPlace
import com.oneuibook.siren.next.layout.Box as LBox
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

    data class Geo(val pill: LBox, val foldTab: LBox?, val mini: LBox?, val tablet: Boolean)

    /** Where the bar was drawn last (for the behaviour checks, which follow the tabs frame by frame). */
    @Volatile internal var drawn: Geo? = null
    /** The chosen tab's capsule's middle as drawn last (dp), or NaN. */
    @Volatile internal var drawnLens: Float = Float.NaN

    /** The chosen tab's capsule moves to a new tab on the old lens spring (Dock.lensX: stiffness 420, damping 0.72). */
    const val LENS_STIFFNESS = 420f
    const val LENS_DAMPING = 0.72f

    /**
     * Where the bar's parts are in a [w] × [h] area (dp) over a [nav] navigation inset: [tablet] for a tablet-sized
     * window; [slots] the pill's slots (tabs + search); [mini] 0..1 the music bar shown; [collapse] 0..1 folded; [place]
     * 0..1 where a row's tabs stand, from the middle to the left half's middle (0.0.7 feedback 5, "하단바로 축소할때 메뉴
     * 위치 튐": with a song they keep the left place while the music bar fades in after the player went beside the pages).
     */
    fun geometry(w: Float, h: Float, nav: Float, tablet: Boolean, slots: Int, mini: Float, collapse: Float, winW: Float = w, place: Float = mini): Geo {
        val bottom = h - maxOf(nav + RAISE, 10f)
        if (tablet) {
            // (old keptTabW: the tabs as wide as in the whole window, narrower only where the pages' area is too small;
            // centred in the window's left half beside the player, as the old row split 5:5)
            val tw0 = ((winW - 2f * ROW_M) * 0.09f).coerceIn(76f, 112f)
            val tw = minOf(tw0, maxOf(52f, (w - 2f * ROW_M) / slots))
            val group = slots * tw
            // (old: the row split as the window is: tabs centred in the left half, the music bar (with a song, not while
            // the player is beside the pages) centred in the right half, at most 560dp)
            val half = winW / 2f
            val beside = winW > w + 1f
            val lc = if (beside) winW / 4f else lerp(w / 2f, half / 2f, place)
            val left = maxOf(ROW_M, minOf(lc - group / 2f, w - ROW_M - group))
            val mw = maxOf(0f, minOf(half - 2f * ROW_M, MINI_MAX)) * mini
            val mc = half + half / 2f
            val m = if (!beside && mw > 0.5f) LBox(mc - mw / 2f, bottom - ROW_H, mc + mw / 2f, bottom) else null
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

    /** The cover's picture on the music bar [mini] (old Dock.miniRects). */
    fun art(mini: LBox, tablet: Boolean): LBox {
        val s = mini.h - (if (tablet) 16f else 20f)
        val x = mini.l + (if (tablet) 8f else 15f)
        return LBox(x, mini.cy - s / 2f, x + s, mini.cy + s / 2f)
    }

    /**
     * Where the player grows out of in the window [win] (old NowPlaying miniR / miniArt): the music bar over the pages'
     * whole width, [folded] between the two buttons; [start] dp of the window at its left are not the pages' (the PC's library).
     */
    fun spot(win: com.oneuibook.siren.next.layout.WindowSpec, folded: Boolean = false, start: Float = 0f): com.oneuibook.siren.next.layout.BarSpot {
        val tablet = com.oneuibook.siren.next.layout.Classic.tabletDock(win.w, win.h)
        val w = win.w - start
        val g = geometry(w, win.h, win.insets.bottom, tablet, 4, 1f, if (folded && !tablet && win.w < ROW_MIN_W) 1f else 0f, w)
        val mini = (g.mini ?: LBox(SIDE, g.pill.t - GAP - MINI_H, w - SIDE, g.pill.t - GAP)).let { if (start == 0f) it else LBox(it.l + start, it.t, it.r + start, it.b) }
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

    /** The height the bar covers above the area's foot (the pages pad by this). */
    fun chrome(g: Geo, h: Float): Float = h - minOf(g.pill.t, g.mini?.t ?: g.pill.t)
}
