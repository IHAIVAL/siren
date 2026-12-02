package com.oneuibook.prism

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Pins how each window size is classified (docs/PLAN.md M3 step 2). Expected values were taken from the code
 * before the classification was moved into one place, so the move must not change any of them.
 * Sizes are in dp; Galaxy Tab S10+ is listed at two plausible densities until measured on the device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenClassTest {
    private val savedDensity = Ui.density
    private val savedW = Ui.screenW
    private val savedH = Ui.screenH

    @After fun restore() {
        Ui.density = savedDensity; Ui.screenW = savedW; Ui.screenH = savedH
    }

    /** name, width dp, height dp, tablet-sized, pages in the tablet UI (user 2026-12-01: Android's Expanded width class, 840dp), two-pane player, short cover screen */
    private val cases = listOf(
        Case("Fold6 cover", 369, 905, tablet = false, tabletUi = false, twoPane = false, cover = false),
        Case("Fold6 inner", 707, 823, tablet = true, tabletUi = false, twoPane = true, cover = false),
        Case("Fold6 inner, landscape", 823, 707, tablet = true, tabletUi = false, twoPane = true, cover = false),
        Case("Tab S10+ landscape (2.125)", 1318, 824, tablet = true, tabletUi = true, twoPane = true, cover = false),
        Case("Tab S10+ portrait (2.125)", 824, 1318, tablet = true, tabletUi = false, twoPane = true, cover = false),
        Case("Tab S10+ landscape (2.0)", 1400, 876, tablet = true, tabletUi = true, twoPane = true, cover = false),
        Case("Tab S10+ portrait (2.0)", 876, 1400, tablet = true, tabletUi = true, twoPane = true, cover = false),
        Case("phone 393", 393, 852, tablet = false, tabletUi = false, twoPane = false, cover = false),
        Case("16:10 cover phone", 412, 660, tablet = false, tabletUi = false, twoPane = false, cover = true),
        Case("split: half of Fold6 inner", 353, 823, tablet = false, tabletUi = false, twoPane = false, cover = false),
        Case("split: 700x880 window", 700, 880, tablet = true, tabletUi = false, twoPane = true, cover = false),
        Case("split: half of Tab S10+ landscape", 659, 824, tablet = true, tabletUi = false, twoPane = true, cover = false),
        Case("split: third of Tab S10+ landscape", 439, 824, tablet = false, tabletUi = false, twoPane = false, cover = false),
        Case("split: Tab S10+ portrait top half", 824, 659, tablet = true, tabletUi = false, twoPane = true, cover = false),
        Case("split: short wide window", 823, 470, tablet = false, tabletUi = false, twoPane = false, cover = false),
        Case("edge: exactly 600x480", 600, 480, tablet = true, tabletUi = false, twoPane = true, cover = false),
    )

    data class Case(val name: String, val wDp: Int, val hDp: Int, val tablet: Boolean, val tabletUi: Boolean, val twoPane: Boolean, val cover: Boolean)

    @Test fun classificationMatchesPinnedValues() {
        Ui.density = 2.625f // 420 dpi
        for (c in cases) {
            val w = Math.round(c.wDp * Ui.density)
            val h = Math.round(c.hDp * Ui.density)
            Ui.screenW = w; Ui.screenH = h
            assertEquals("${c.name}: tablet UI", c.tabletUi, Dock.tabletFor(w, h))
            assertEquals("${c.name}: two-pane player", c.twoPane, w / Ui.density >= 600 && h / Ui.density >= 480)
            assertEquals("${c.name}: short cover screen", c.cover, Ui.cover())
            assertEquals("${c.name}: ScreenClass.tablet", c.tablet, ScreenClass.tablet(w, h))
            assertEquals("${c.name}: ScreenClass.twoPanePlayer", c.twoPane, ScreenClass.twoPanePlayer(w.toFloat(), h.toFloat()))
            assertEquals("${c.name}: ScreenClass.shortCover", c.cover, ScreenClass.shortCover(w, h))
        }
    }

    /**
     * U1 6.1 / 7.2: the split player (and the music bar's full-screen button) only in tablet-sized windows that are not
     * tall: a window 1.3 times as tall as wide (Tab S10+ upright) opens the player full screen only.
     */
    @Test fun splitPlayerOnlyInWindowsThatAreNotTall() {
        Ui.density = 2f // (whole pixels at the 1.3 boundary)
        val split = mapOf(
            // (user 2026-12-02, decision card "폴드 안쪽 세로만 커버 방식", narrowed the same day "일반 폴드는 쪼개 봐야지":
            // the near-square Fold6 inner screen keeps the split; a tall one like the Fold8's has none)
            "Fold6 inner" to Pair(707 to 823, true),
            "Fold8 inner" to Pair(704 to 933, false),
            "a squarish window, wider than tall" to Pair(707 to 700, true),
            "Fold6 inner, landscape" to Pair(823 to 707, true),
            "Tab S10+ landscape" to Pair(1400 to 876, true),
            "Tab S10+ portrait" to Pair(876 to 1400, false),
            "Tab S10+ portrait (2.125)" to Pair(824 to 1318, false),
            "exactly 1.3 times as tall" to Pair(700 to 910, false),
            "just under 1.3 (upright: the cover screen's player)" to Pair(700 to 909, false),
            "phone" to Pair(393 to 852, false),
            "Fold6 cover" to Pair(369 to 905, false),
        )
        for ((name, v) in split) {
            val w = Math.round(v.first.first * Ui.density)
            val h = Math.round(v.first.second * Ui.density)
            assertEquals("$name: split player", v.second, ScreenClass.splitPlayer(w, h))
        }
    }

    /**
     * User 2026-12-02 ("메인화면 세로보기(길게)에서는 스플릿뷰, 태블릿전체화면 안쓰고 커버화면처럼 하면 어때?", decision card: fold
     * inner upright only): taller than wide and under 1.45 times: the unfolded inner screens upright; not a tablet upright.
     */
    @Test fun foldInnerUprightGetsTheCoverScreensPlayer() {
        Ui.density = 2.625f
        val cases = mapOf(
            // (user 2026-12-02 "폴드8처럼 세로로 길때만 없애라고", "일반 폴드는 쪼개 봐야지": only the tall ones)
            "Fold6 inner" to Pair(707 to 823, false),
            "Fold6 inner (device)" to Pair(750 to 873, false),
            "Fold8 inner" to Pair(704 to 933, true),
            "Fold8 Ultra inner (750 wide)" to Pair(750 to 1000, true),
            "just under 1.25" to Pair(700 to 870, false),
            "a squarish window" to Pair(707 to 700, false),
            "Fold6 inner, landscape" to Pair(823 to 707, false),
            "Tab S10+ portrait" to Pair(824 to 1318, false),
            "phone" to Pair(393 to 852, false),
            "Fold6 cover" to Pair(369 to 905, false),
        )
        for ((name, v) in cases) {
            val w = v.first.first * Ui.density
            val h = v.first.second * Ui.density
            assertEquals("$name: fold upright", v.second, ScreenClass.foldUpright(w, h))
        }
        // (user 2026-12-02, "그래 탭 세로 그렇게 해": the tablet upright gets the single-column player too)
        val d = Ui.density
        assertTrue("Tab S10+ portrait: single column", ScreenClass.uprightSingle(824 * d, 1318 * d))
        assertTrue("Fold8 inner: single column", ScreenClass.uprightSingle(704 * d, 933 * d))
        assertTrue("Fold6 inner: split", !ScreenClass.uprightSingle(707 * d, 823 * d))
        assertTrue("Tab on its side: split", !ScreenClass.uprightSingle(1318 * d, 824 * d))
    }

    /** User 2026-12-01 ("커버 회전도 태블릿 처럼 만들기"): a phone or the cover screen on its side gets the split player. */
    @Test fun phoneOnItsSideGetsTheSplitPlayer() {
        Ui.density = 2.625f
        val cases = mapOf(
            "Fold6 cover on its side" to Pair(905 to 369, true),
            "phone on its side" to Pair(852 to 393, true),
            "Fold6 cover upright" to Pair(369 to 905, false),
            "phone upright" to Pair(393 to 852, false),
            "narrow short window" to Pair(560 to 360, false),
            "Tab S10+ landscape (already split)" to Pair(1400 to 876, false),
            "1280x800 landscape tablet (keeps its side panel)" to Pair(1280 to 800, false),
        )
        for ((name, v) in cases) {
            val w = Math.round(v.first.first * Ui.density).toFloat()
            val h = Math.round(v.first.second * Ui.density).toFloat()
            assertEquals("$name: phone on its side", v.second, ScreenClass.phoneOnItsSide(w, h))
            assertEquals("$name: split player window", v.second || ScreenClass.twoPanePlayer(w, h), ScreenClass.splitPlayerWindow(w, h))
            if (v.second) assertTrue("$name: two columns", ScreenClass.twoColumnPlayer(w, h))
        }
    }
}
