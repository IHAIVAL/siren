package com.oneuibook.siren.next.layout

/**
 * The 재생 중 strip under the plateau (now-playing bar §1, user's card 12-20 02:27 KST "자동 / 항상 켬 / 항상 끔"). Off, the
 * plateau comes down to the strip's place, the queue button stands left of ＋ and the output at the artist's line's end.
 */
enum class StripShow(val key: String) {
    /**
     * Off only where the player's pane is short (user 02:26 KST "와이드 폴드 커버랑 스플릿뷰만 걱정이라...", 02:31 "둘다지 뭐
     * 짧잖아"): a short upright cover screen ([WindowKind.SHORT_COVER], the 와이드 폴드's), and a pane beside the pages or in
     * a window shared with another app that lays out in one column and is less than [WindowKind.SHORT_COVER_MAX_RATIO] times
     * as tall as wide. 3.6.0 (user 12-20 "폴드 울트라 스플릿뷰에서 자동 켰을때 지금 재생중 안나오는거 수정"): judged by the
     * pane's shape, not by its being beside the pages; the 폴드 울트라's upright split pane (353 × 823dp) is as tall as its
     * cover screen and shows it, its split on its side (411 × 707) does not. A two-column pane (the tablet's wide split pane)
     * lays out as a phone on its side and shows it (user 12-20 "폰가로도 엥간하면 표시해도 됨"). Everywhere else on.
     */
    AUTO("auto"),
    ON("on"),
    OFF("off");

    /**
     * The strip shows for a pane of [kind], beside the pages when [inSplit], in a shared window when [multiWindow]; [pane]
     * its box (null: not known, as short), [twoCol] it lays out in two columns.
     */
    fun shows(kind: WindowKind, inSplit: Boolean, multiWindow: Boolean, pane: Box? = null, twoCol: Boolean = false): Boolean = when (this) {
        ON -> true
        OFF -> false
        AUTO -> when {
            kind == WindowKind.SHORT_COVER -> false
            !inSplit && !multiWindow -> true
            twoCol -> true
            else -> pane != null && pane.w > 0f && pane.h / pane.w >= WindowKind.SHORT_COVER_MAX_RATIO
        }
    }

    companion object {
        val DEFAULT = AUTO
        fun of(key: String?): StripShow = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
