package com.oneuibook.prism

import android.content.Context
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * U1 6.3 / 6.5: where a boundary between two areas may rest (40, 50 or 60 percent) and the one the user picked last,
 * remembered for each kind of window (its width in dp).
 */
object SplitRatio {
    /** The three resting points, as the share of the right-hand area (the player panel) or the cover side. */
    @JvmField val STOPS = floatArrayOf(0.4f, 0.5f, 0.6f)

    /** Width of the black band between the pages and the player panel (U1 6.3). */
    const val BAND_DP = 4f

    /** Each side of the split stays a phone-sized screen at least this wide, and the panel at most [PANEL_MAX_DP]. */
    const val SIDE_MIN_DP = 320f
    const val PANEL_MAX_DP = 560f

    /** Set once from the player: where the picks are kept. */
    @JvmField var app: Context? = null

    /**
     * The player panel shares allowed in a window [windowWdp] wide (the band taken off first): both sides at least
     * [SIDE_MIN_DP], the panel at most [PANEL_MAX_DP]. None of the three fits (a very wide window): the widest panel
     * that does, alone.
     */
    /**
     * User 2026-12-01 (tablet): menu 3 : pages 7 with the player closed; opened, everything moves one column to the left,
     * pages 3 : player 7 (the menu leaves, the pages get the phone's bar). In a window of Android's Expanded width.
     */
    // (user 2026-12-02, "태블릿 UI 좀 만져봤는데 4:6이 적당한듯 37은 너무 가혹함": pages 4 : player 6)
    // (user 2026-12-02, "3.3 6.6 해놓고 3.3 3.3 3.3": pages 1/3 : player 2/3; lyrics / info open, a third each)
    const val TABLET_PANEL = 2f / 3f
    /** Below this window width a third is too narrow for a phone-wide card (the 와이드 폴드 on its side, 933dp): pages 4 : player 6. */
    const val THIRDS_MIN_W_DP = 1200f
    const val TABLET_PANEL_NARROW = 0.6f

    /** Pages 1/3 : player 2/3, and a third each with lyrics / info open: only where a third is about 400dp. */
    @JvmStatic
    fun thirds(windowWdp: Float): Boolean = THIRDS && tabletSplit(windowWdp) && windowWdp >= THIRDS_MIN_W_DP

    /**
     * User 12-03 16:23 (탭 S10+ on its side, "탭 가로 분할 양쪽 화면을 폴드 울트라 가로 화면처럼 고쳐"): no thirds any more;
     * the tablet on its side splits half and half like the 폴드 울트라 on its side, the player beside the pages in the
     * same one-column layout (lyrics under a small cover and title, the queue as a sheet).
     */
    const val THIRDS = false

    /** The screen is wider than tall (the tablet on its side). */
    @JvmStatic
    fun landscapeScreen(): Boolean {
        val dm = app?.resources?.displayMetrics ?: return false
        return dm.widthPixels > dm.heightPixels
    }

    @JvmStatic
    fun tabletSplit(windowWdp: Float): Boolean = windowWdp >= ScreenClass.EXPANDED_MIN_W_DP && !nearSquareScreen()

    /**
     * User 2026-12-01 ("폴더블 돌렸을때 5:5로"): a foldable's inner screen turned on its side can be as wide as a small
     * tablet (with a smaller display size), but it is nearly square; it keeps the phone-sized 50 : 50 split instead of
     * the tablet's pages 3 : player 7. Tablets are at least 16:10.
     */
    const val NEAR_SQUARE_MAX = 1.22f

    @JvmStatic
    fun nearSquareScreen(): Boolean {
        val dm = app?.resources?.displayMetrics ?: return false
        val lo = minOf(dm.widthPixels, dm.heightPixels)
        if (lo <= 0) return false
        return maxOf(dm.widthPixels, dm.heightPixels).toFloat() / lo < NEAR_SQUARE_MAX
    }

    @JvmStatic
    fun panelStops(windowWdp: Float): FloatArray {
        val span = windowWdp - BAND_DP
        // (the tablet: one place, the pages at least a phone's width)
        // (user 2026-12-02, "태블릿은 탐색 6.6 플레이어 3.3으로 넘어갈수도 있게": on a thirds window the band also rests at
        // pages 2/3 : player 1/3; pages 1/3 : player 2/3 stays the default, see [panelShare])
        if (thirds(windowWdp)) return floatArrayOf(1f - TABLET_PANEL, minOf(TABLET_PANEL, (span - SIDE_MIN_DP) / span))
        // (user 12-03 16:23, the tablet on its side like the 폴드 울트라 on its side: half and half)
        if (tabletSplit(windowWdp) && landscapeScreen() && span * 0.5f >= SIDE_MIN_DP) return floatArrayOf(0.5f)
        if (tabletSplit(windowWdp)) return floatArrayOf(minOf(TABLET_PANEL_NARROW, (span - SIDE_MIN_DP) / span))
        // (user 2026-12-03 01:08 KST, the 폴드 울트라: "4:6 분할일때만 잘 되고 5:5, 6:4일땐 고장남. 근데 이기능 없애고 폴울 가로
        // 5대5 고정": a nearly square screen rests at half and half only; the band still drags to the whole window)
        if (nearSquareScreen() && span * 0.5f >= SIDE_MIN_DP) return floatArrayOf(0.5f)
        val ok = STOPS.filter { f ->
            val panel = span * f
            panel >= SIDE_MIN_DP && span - panel >= SIDE_MIN_DP && panel <= PANEL_MAX_DP
        }
        if (ok.isNotEmpty()) return ok.toFloatArray()
        return floatArrayOf((PANEL_MAX_DP / span).coerceIn(0.05f, 0.95f))
    }

    /** The default of [stops]: 50% where it is allowed, else the stop nearest to it. */
    @JvmStatic
    fun preferred(stops: FloatArray): Float = nearest(stops, 0.5f)

    @JvmStatic
    fun nearest(stops: FloatArray, f: Float): Float {
        var best = stops[0]
        for (s in stops) if (abs(s - f) < abs(best - f)) best = s
        return best
    }

    /** The share picked last for [kind] in a window [windowWdp] wide, kept to [stops]. */
    @JvmStatic
    fun get(kind: String, windowWdp: Float, stops: FloatArray): Float {
        val c = app ?: return preferred(stops)
        val v = MainActivity.prefs(c).getFloat(key(kind, windowWdp), -1f)
        return if (v < 0f) preferred(stops) else nearest(stops, v)
    }

    /** As [get], with [def] where nothing was picked yet. */
    @JvmStatic
    fun get(kind: String, windowWdp: Float, stops: FloatArray, def: Float): Float {
        val c = app ?: return nearest(stops, def)
        val v = MainActivity.prefs(c).getFloat(key(kind, windowWdp), -1f)
        return nearest(stops, if (v < 0f) def else v)
    }

    @JvmStatic
    fun put(kind: String, windowWdp: Float, share: Float) {
        val c = app ?: return
        MainActivity.prefs(c).edit().putFloat(key(kind, windowWdp), share).apply()
    }

    /** Player panel share for a window [wPx] wide (the split beside the pages). */
    @JvmStatic
    fun panelShare(wPx: Int): Float {
        val wdp = wPx / Ui.density
        val st = panelStops(wdp)
        return if (thirds(wdp)) get("panel", wdp, st, TABLET_PANEL) else get("panel", wdp, st)
    }

    private fun key(kind: String, windowWdp: Float) = "split_" + kind + "_" + windowWdp.roundToInt()
}
