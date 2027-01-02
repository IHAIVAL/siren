package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.WindowKind

/** What the user sees of the player. */
enum class Seen { PAGES, BESIDE, WHOLE }

/**
 * The player's place at rest: [seen], and what is open with it ([tab]; NOW: nothing but the player; [info]: the song's info over that).
 * With the pages alone [tab] and [info] are the side panel's, and [panel] whether the user has it open: shown where there is one, else remembered.
 */
data class Standing(val seen: Seen, val tab: SideTab = SideTab.NOW, val panel: Boolean = false, val info: Boolean = false)

/**
 * What is carried over as the window becomes another: folded, unfolded, turned, or made another size (docs/DESIGN.md §9, "창이 바뀔 때";
 * user 2027-01-02 12:14 KST "화면간에 전환 안끊길수 있나", "걍 모든 전환, 가로 세로 등등"). One rule for all of them: what the user sees of the player is
 * kept in the new window's own terms, and a way there and back shows what was there before.
 */
object Passage {
    /**
     * The windows as far as that goes. FOOT: the tabs at the foot or the side, the player only over the whole window. SPLIT: the
     * player beside the pages. SIDE: the library's column, the row that plays and the panel, the player over the whole window.
     */
    enum class Shape { FOOT, SPLIT, SIDE }

    fun shape(kind: WindowKind): Shape = if (kind.split) Shape.SPLIT else if (LibraryColumn.on(kind)) Shape.SIDE else Shape.FOOT

    /**
     * [from] as it stood in a window [a], now in one [b]. [origin]: what stood in [b] before it last became [a], if the user has moved
     * nothing of it since. [song]: there is one to show. [fold]: the display changed, not the window alone. [unfoldWhole]: Settings >
     * 화면 > 펼쳤을 때 플레이어, the whole window.
     */
    fun carry(a: Shape, b: Shape, from: Standing, origin: Standing?, song: Boolean, fold: Boolean, unfoldWhole: Boolean): Standing {
        if (a == b) return from
        // (user 12-06 05:52 KST "스플릿뷰에서 접으면 => 탐색메뉴": whatever stood on the cover screen before it was unfolded)
        val folded = fold && a == Shape.SPLIT && b == Shape.FOOT && from.seen == Seen.BESIDE
        if (origin != null && !folded && (song || origin.seen == Seen.PAGES))
            // (the lyrics or the queue opened meanwhile in a player that stays stay open in it)
            return if (origin.seen == Seen.PAGES || from.seen == Seen.PAGES) origin else origin.copy(tab = from.tab, info = from.info)
        return when (from.seen) {
            // (by a fold as the user's setting says, b32 "여기서 열면 스플릿뷰일지 전체화면일지 옵션 토글로 주자"; turned, beside the pages)
            Seen.WHOLE -> if (a == Shape.FOOT && b == Shape.SPLIT && !(fold && unfoldWhole)) from.copy(seen = Seen.BESIDE) else from
            // (what stood beside the pages is the panel's there)
            Seen.BESIDE -> if (b == Shape.SIDE) Standing(Seen.PAGES, from.tab, panel = true, info = from.info) else Standing(Seen.PAGES)
            // (b19 item 6: a split shows the player beside the pages once something plays)
            Seen.PAGES -> if (b != Shape.SPLIT || !song) from else if (a == Shape.SIDE && from.panel) from.copy(seen = Seen.BESIDE, panel = false) else Standing(Seen.BESIDE)
        }
    }
}
