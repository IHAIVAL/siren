package com.oneuibook.siren.next.layout

/**
 * The pages and the player of a tablet on its side as two cards on one ground (user 12-28): the library's column stands on it at the
 * left, the row that plays along the window's foot ("아래 재생바도 플로팅이 아니라 분리하고"), and the system's status bar at its top
 * ("상단바 영역 비우면 더 좋을지도"). Only where the column is ([LibraryColumn]); the whole-window player is edge to edge.
 */
object Cards {
    /** MOCK 12-28: the pictures' two questions, until the user has chosen. */
    @JvmField var emptyBar = System.getenv("CARDS")?.let { it != "now" } ?: true
    @JvmField var edge = System.getenv("CARDS")?.let { if (it == "edge") 4f else 0f } ?: 0f

    fun on(win: WindowSpec): Boolean = win.sideForms && LibraryColumn.on(WindowKind.of(win), win.w)
    /** How far under the window's top the cards begin, dp. */
    fun top(win: WindowSpec): Float = if (!on(win)) 0f else if (emptyBar) maxOf(win.insets.top, edge) else 0f
    /** What of the ground is left at their right and under them, dp. */
    fun side(win: WindowSpec): Float = if (on(win)) edge else 0f
    /** All round: with their tops under the status bar they have four corners each. */
    fun round(win: WindowSpec): Boolean = top(win) > 0.5f || side(win) > 0.5f
    /** What a card beside the pages has to keep clear of within itself: the system's bars, but for what is outside it. */
    fun within(win: WindowSpec): WindowSpec = if (!round(win)) win else win.copy(insets = win.insets.copy(
        top = maxOf(0f, win.insets.top - top(win)), bottom = maxOf(0f, win.insets.bottom - side(win)), gesture = maxOf(0f, win.insets.gesture - side(win))))
}
