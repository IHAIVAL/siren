package com.oneuibook.siren.next.layout

/**
 * The 재생 중 strip under the plateau (now-playing bar §1, user's card 12-20 02:27 KST "자동 / 항상 켬 / 항상 끔"). Off, the
 * plateau comes down to the strip's place, the queue button stands left of ＋ and the output at the artist's line's end.
 */
enum class StripShow(val key: String) {
    /**
     * Off only where the pane is short (user 02:26 KST "와이드 폴드 커버랑 스플릿뷰만 걱정이라...", 02:31 "둘다지 뭐 짧잖아"): the
     * player beside the pages, a window shared with another app (multi-window), and a short upright cover screen
     * ([WindowKind.SHORT_COVER], the 와이드 폴드's); everywhere else on, phones on their side included.
     */
    AUTO("auto"),
    ON("on"),
    OFF("off");

    /** The strip shows for a pane of [kind], beside the pages when [inSplit], in a shared window when [multiWindow]. */
    fun shows(kind: WindowKind, inSplit: Boolean, multiWindow: Boolean): Boolean = when (this) {
        ON -> true
        OFF -> false
        AUTO -> !inSplit && !multiWindow && kind != WindowKind.SHORT_COVER
    }

    companion object {
        val DEFAULT = AUTO
        fun of(key: String?): StripShow = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
