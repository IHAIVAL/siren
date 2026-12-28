package com.oneuibook.siren.next.layout

/**
 * MOCK ONLY, NEVER MERGE (12-28, user "와이드 폴드, 폴드 울트라 가로에서 태블릿 배치 켜졌을떄 그림 좀"): the tablet's arrangement in an unfolded
 * foldable's window on its side. [on]: a near-square display counts as a tablet; [from]: the width its lines and the library's
 * column start at, 1200 in the app.
 */
object FoldMock {
    @Volatile var on = false
    /** The second round (12-28 "섞은 모양 그려 줘"): the fold's own 5:5 with the player up; with it down the tablet's column and row. */
    @Volatile var mix = false
    val from: Float get() = if (on) 800f else SplitShare.THIRDS_MIN_W
}
