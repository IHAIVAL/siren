package com.oneuibook.siren.next.layout

/**
 * How the lyrics page comes in over [k], the lyrics' progress (old NowPlaying.lyricsFade, user 12-01 "가사 애니메이션
 * CIDER 처럼" / "꼬였다"; b27 "가사 누를때 뒤에 이상한거"): the preview line lifts a little and fades in the first third,
 * the page waits until the cover has mostly gone to its place and then rises into its lines as it fades in. Closing
 * runs it backwards. Pure, so the layout's tests and the behaviour check read the same numbers.
 */
object LyricsIn {
    /** How far the preview line lifts as it fades (old 14dp). */
    const val PREVIEW_LIFT = 14f
    /** How far below their places the lines start (old LYRICS_RISE_DP). */
    const val PAGE_RISE = 36f
    /** The lyrics' run on the wide full window (old sideAnim 520 ms) and elsewhere (old slideAnim 380 ms). */
    const val WIDE_MS = 520
    const val MS = 380

    /** The preview's fade: 0 at rest, 1 gone (by k = 0.3). */
    fun previewOut(k: Float) = (k / 0.3f).coerceIn(0f, 1f)

    /** The page's presence: none until k = 0.5, then quick in and settling (cubic). */
    fun page(k: Float): Float {
        val e = ((k - 0.5f) / 0.5f).coerceIn(0f, 1f)
        return 1f - (1f - e) * (1f - e) * (1f - e)
    }

    /** The wide full window, where the cover goes from the centre to the top left (old `wide`): a split only expanded. */
    fun wide(kind: WindowKind, expanded: Boolean) = kind == WindowKind.WIDE_SINGLE || kind == WindowKind.WIDE_SIDE || (kind.split && expanded)
}
