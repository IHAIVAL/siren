package com.oneuibook.prism

/**
 * The one place that decides which layout a window gets (docs/PLAN.md M3 step 3). Sizes are window pixels;
 * dp thresholds use [Ui.density]. Per-screen placement details (artist two-pane, card columns, the device
 * name in the player) stay where they are.
 */
object ScreenClass {
    /** Minimum window size in dp for the tablet (PC-style) UI and the two-pane player. */
    const val WIDE_MIN_W_DP = 600f
    const val WIDE_MIN_H_DP = 480f

    /** Tablet UI: sidebar, top text tabs, wide bottom player bar. Unfolded foldables included. */
    @JvmStatic
    fun tablet(wPx: Int, hPx: Int): Boolean = wide(wPx.toFloat(), hPx.toFloat())

    /** Player with cover and controls on the left and lyrics / queue on the right. */
    @JvmStatic
    fun twoPanePlayer(wPx: Float, hPx: Float): Boolean = wide(wPx, hPx)

    /**
     * A phone-sized window on its side (an ordinary phone or a foldable's cover screen turned, a short split-screen
     * window): too short for the one-column player, which puts the cover on the left and the controls beside it.
     * Tablet-sized windows ([tablet]) keep their own player.
     */
    @JvmStatic
    fun landscapePlayer(wPx: Float, hPx: Float): Boolean = wPx >= hPx && hPx / Ui.density < WIDE_MIN_H_DP

    /**
     * Short-and-wide portrait phone screens (e.g. 16:10 foldable cover screens): phone width class but much
     * less height than a 19.5:9 phone, so cards are made shorter.
     */
    @JvmStatic
    fun shortCover(wPx: Int, hPx: Int): Boolean {
        val ratio = hPx / Math.max(1, wPx).toFloat()
        return wPx / Ui.density < WIDE_MIN_W_DP && ratio > 1f && ratio <= 1.75f
    }

    /**
     * Tablet-sized windows that are tall (height at least 1.3 times the width, e.g. a Tab S10+ upright): the player
     * opens full screen only, without the split beside the pages (U1 7.2). An unfolded Fold (about 1.16) keeps the split.
     */
    @JvmStatic
    fun splitPlayer(wPx: Int, hPx: Int): Boolean = tablet(wPx, hPx) && hPx < 1.3f * wPx && !foldUpright(wPx.toFloat(), hPx.toFloat())

    /**
     * User 2026-12-02 ("메인화면 세로보기(길게)에서는 스플릿뷰, 태블릿전체화면 안쓰고 커버화면처럼 하면 어때?"): an unfolded
     * inner screen held upright and tall ([FOLD_UPRIGHT_MIN_RATIO] to [FOLD_UPRIGHT_MAX_RATIO] times as tall as wide: Fold8 704x933dp)
     * gets the cover screen's player: full screen, no split beside the pages, the cover across the width. A tablet upright
     * (about 1.6) keeps its own.
     */
    @JvmStatic
    fun foldUpright(wPx: Float, hPx: Float): Boolean =
        wide(wPx, hPx) && hPx >= FOLD_UPRIGHT_MIN_RATIO * wPx && hPx < FOLD_UPRIGHT_MAX_RATIO * wPx

    /**
     * User 2026-12-02 ("아예 스플릿뷰가 사라졌는데 / 폴드8처럼 세로로 길때만 없애라고", "일반 폴드는 쪼개 봐야지"): only an
     * inner screen that is tall upright (Fold8 704x933dp, 1.33) goes single column; a near-square one (Fold6 707x823dp,
     * 1.16) keeps the split.
     */
    /**
     * The full-screen player with no split of its own (cover across the width, lyrics full width under a small header):
     * a tall unfolded inner screen ([foldUpright]) and (user 2026-12-02, "그래 탭 세로 그렇게 해") a tablet upright too,
     * anything wide that is at least [FOLD_UPRIGHT_MIN_RATIO] times as tall as wide.
     */
    @JvmStatic
    fun uprightSingle(wPx: Float, hPx: Float): Boolean = wide(wPx, hPx) && hPx >= FOLD_UPRIGHT_MIN_RATIO * wPx

    const val FOLD_UPRIGHT_MIN_RATIO = 1.25f
    const val FOLD_UPRIGHT_MAX_RATIO = 1.45f

    /**
     * The pages' own screen kind (U1 6.2): decided by the area they have, the window less the player's side panel (and
     * its band, [playerInsetPx]). Under 600dp they get the phone UI (bottom tab bar, phone header and pages), the same
     * as the folded cover screen; with the panel closed, the window's kind again.
     */
    @JvmStatic
    fun browseTablet(wPx: Int, hPx: Int, playerInsetPx: Int): Boolean =
        tabletBrowseWindow(wPx, hPx) && tablet(wPx - Math.max(0, playerInsetPx), hPx)

    /**
     * The pages' tablet UI (sidebar, text tabs, the wide bottom bar) only in Android's Expanded width class, a window at
     * least [EXPANDED_MIN_W_DP] wide (developer.android.com, window size classes; user 2026-12-01: "as Google
     * recommends"). The Fold6 inner screen upright (about 750dp) and a Tab S10+ upright (746dp) are Medium and keep the
     * phone's pages and tab bar; either of them on its side is Expanded.
     */
    @JvmStatic
    fun tabletBrowseWindow(wPx: Int, hPx: Int): Boolean =
        tablet(wPx, hPx) && wPx / Ui.density >= EXPANDED_MIN_W_DP

    /** Android's window size classes by width: Compact under 600dp, Medium 600 to 840dp, Expanded from 840dp. */
    const val EXPANDED_MIN_W_DP = 840f

    /** U1 7.1: the full-window player in two columns (cover left, everything else right): wide landscape windows. */
    const val TWO_COLUMN_MIN_W_DP = 780f

    /**
     * U1 7.1: a window at least [TWO_COLUMN_MIN_W_DP] wide and 1.2 times as wide as tall (Tab S10+ on its side) puts the
     * full-window player in two columns. User 2026-12-01 ("폴더블 회전하면 좌우분할"): the Fold6 inner screen on its side
     * (about 823x707dp, 1.16) splits too, and the tablet's 70% side panel (about 980x876dp); 780dp and 1.1 times. The
     * Fold6 upright keeps the centred one.
     */
    @JvmStatic
    fun twoColumnPlayer(wPx: Float, hPx: Float): Boolean =
        (wide(wPx, hPx) && wPx / Ui.density >= TWO_COLUMN_MIN_W_DP && wPx >= 1.1f * hPx) || phoneOnItsSide(wPx, hPx)

    /** A phone (or the Fold's cover screen) on its side at least this wide gets the tablet's split player. */
    const val SIDE_SPLIT_MIN_W_DP = 640f
    /** ... and at most this tall: a phone's height on its side, not a tablet in landscape (1280x800dp keeps its side panel). */
    const val SIDE_SPLIT_MAX_H_DP = 480f

    /**
     * User 2026-12-01 ("커버 회전도 태블릿 처럼 만들기"): a phone or the Fold's cover screen on its side gets the tablet's
     * split player (the cover on the left with the card over it, lyrics / queue on the right) instead of the one-column
     * landscape layout; narrower short windows (split-screen) keep [landscapePlayer].
     */
    @JvmStatic
    fun phoneOnItsSide(wPx: Float, hPx: Float): Boolean =
        landscapePlayer(wPx, hPx) && wPx / Ui.density >= SIDE_SPLIT_MIN_W_DP && hPx / Ui.density <= SIDE_SPLIT_MAX_H_DP && wPx >= 1.5f * hPx

    /** The full-window split player: tablet-sized windows, or a phone on its side ([phoneOnItsSide]). */
    @JvmStatic
    fun splitPlayerWindow(wPx: Float, hPx: Float): Boolean = twoPanePlayer(wPx, hPx) || phoneOnItsSide(wPx, hPx)

    private fun wide(wPx: Float, hPx: Float): Boolean =
        wPx / Ui.density >= WIDE_MIN_W_DP && hPx / Ui.density >= WIDE_MIN_H_DP
}
