package com.oneuibook.siren.next.layout

/**
 * The pages and the player of a tablet on its side as two cards on one ground (user 12-28): the library's column stands on it at the
 * left, the row that plays along the window's foot ("아래 재생바도 플로팅이 아니라 분리하고"), the system's status bar at its top ("상단바
 * 영역 비우면 더 좋을지도"), and a little of it is left at the cards' right and under them, a faint line round the page's ("비움 + 옅은
 * 테두리"). Only where the column is ([LibraryColumn]); the whole-window player goes from edge to edge.
 */
object Cards {
    /** What of the ground is left at the cards' right and under them, dp: as wide as the gap between the two ([SplitShare.BAND]). */
    const val SIDE = SplitShare.BAND

    fun on(win: WindowSpec): Boolean = win.sideForms && LibraryColumn.on(WindowKind.of(win), win.w)
    /** How far under the window's top they begin, dp: under the status bar. */
    fun top(win: WindowSpec): Float = if (on(win)) maxOf(win.insets.top, SIDE) else 0f
    fun side(win: WindowSpec): Float = if (on(win)) SIDE else 0f
    /** What a card beside the pages has to keep clear of within itself: the system's bars, but for what is outside it. */
    fun within(win: WindowSpec): WindowSpec = if (!on(win)) win else win.copy(insets = win.insets.copy(
        top = 0f, bottom = maxOf(0f, win.insets.bottom - SIDE), gesture = maxOf(0f, win.insets.gesture - SIDE)))
}
