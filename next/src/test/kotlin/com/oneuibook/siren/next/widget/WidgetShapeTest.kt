package com.oneuibook.siren.next.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.view.View
import com.oneuibook.siren.next.R
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/**
 * One Siren widget, its look by its size (user 12-14 "4×1 4×4가 따로가 아니라 걍 사이즈 변경으로"): one row high the bar,
 * taller the card, for the new widget and for the bars already on home screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetShapeTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val m: AppWidgetManager get() = AppWidgetManager.getInstance(c)

    // (12-19, plan A: from two rows below the card's height it is the two-row look; was the bar up to the card's height)
    @Test fun belowTheCardsSmallestHeightItIsTheBarAndFromItTheCard() {
        assertEquals(WidgetShape.BAR, WidgetShape.of(70, WidgetShape.CARD))
        assertEquals(WidgetShape.BAR, WidgetShape.of(WidgetShape.LINE_MIN_DP - 1, WidgetShape.CARD))
        assertEquals(WidgetShape.SIDE, WidgetShape.of(WidgetShape.CARD_MIN_DP - 1, WidgetShape.CARD))
        assertEquals(WidgetShape.CARD, WidgetShape.of(WidgetShape.CARD_MIN_DP, WidgetShape.BAR))
        assertEquals(WidgetShape.CARD, WidgetShape.of(420, WidgetShape.BAR))
        // (no size from the launcher: as its provider was before 12-14)
        assertEquals(WidgetShape.CARD, WidgetShape.of(0, WidgetShape.CARD))
        assertEquals(WidgetShape.BAR, WidgetShape.of(0, WidgetShape.BAR))
    }

    /**
     * Plan A, B (12-19): two rows high a wide widget is the bar with a lyric line, two cells wide the small looks (the
     * cover filling it, or one row of the cover and two buttons). Upright sizes: the launcher's smallest width and
     * largest height.
     */
    @Test fun twoRowsHighItIsTheLineAndTwoCellsWideTheSmallLooks() {
        val wide = 300; val narrow = WidgetShape.NARROW_DP - 1
        assertEquals(WidgetShape.BAR, WidgetShape.of(wide, WidgetShape.LINE_MIN_DP - 1, WidgetShape.CARD))
        assertEquals(WidgetShape.SIDE, WidgetShape.of(wide, WidgetShape.LINE_MIN_DP, WidgetShape.CARD))
        assertEquals(WidgetShape.SIDE, WidgetShape.of(wide, WidgetShape.CARD_MIN_DP - 1, WidgetShape.BAR))
        assertEquals(WidgetShape.CARD, WidgetShape.of(wide, WidgetShape.CARD_MIN_DP, WidgetShape.BAR))
        assertEquals(WidgetShape.CARD, WidgetShape.of(WidgetShape.NARROW_DP, 300, WidgetShape.BAR))
        assertEquals(WidgetShape.SQUARE, WidgetShape.of(narrow, WidgetShape.LINE_MIN_DP, WidgetShape.BAR))
        assertEquals(WidgetShape.SQUARE, WidgetShape.of(130, 400, WidgetShape.BAR))
        assertEquals(WidgetShape.MINI, WidgetShape.of(130, WidgetShape.LINE_MIN_DP - 1, WidgetShape.CARD))
        // (no width given: as wide as the bar; no height given: the entry's own look)
        assertEquals(WidgetShape.SIDE, WidgetShape.of(0, 130, WidgetShape.CARD))
        assertEquals(WidgetShape.SQUARE, WidgetShape.of(130, 0, WidgetShape.SQUARE))
        // (Android's own cells: 2 x 1, 2 x 2, 4 x 1, 4 x 2, 4 x 3)
        fun cells(n: Int) = 73 * n - 16
        assertEquals(WidgetShape.MINI, WidgetShape.of(cells(2), cells(1), WidgetShape.CARD))
        assertEquals(WidgetShape.SQUARE, WidgetShape.of(cells(2), cells(2), WidgetShape.CARD))
        assertEquals(WidgetShape.BAR, WidgetShape.of(cells(4), cells(1), WidgetShape.CARD))
        assertEquals(WidgetShape.SIDE, WidgetShape.of(cells(4), cells(2), WidgetShape.CARD))
        assertEquals(WidgetShape.CARD, WidgetShape.of(cells(4), cells(3), WidgetShape.BAR))
        assertEquals(WidgetShape.CARD, WidgetShape.of(cells(3), cells(3), WidgetShape.BAR))
    }

    @Test fun aWidgetsLookIsReadFromItsUprightWidthAndHeight() {
        val id = shadowOf(m).createWidget(NowPlayingCard::class.java, R.layout.widget_now_playing_card)
        m.updateAppWidgetOptions(id, Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 150); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 260)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 100); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 150)
        })
        assertEquals(WidgetShape.SQUARE, WidgetShape.of(c, id, WidgetShape.CARD))
        assertTrue(id in WidgetShape.placed(c)[WidgetShape.SQUARE])
        assertEquals((260 * c.resources.displayMetrics.density).toInt(), WidgetShape.widestPx(c, intArrayOf(id)))
    }

    private fun sized(id: Int, heightDp: Int) = m.updateAppWidgetOptions(id, Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
    })

    private fun shown(id: Int): View = shadowOf(m).getViewFor(id)
    private fun isBar(v: View) = v.findViewById<View>(R.id.widget_title) != null && v.findViewById<View>(R.id.widget_card_title) == null &&
        v.findViewById<View>(R.id.widget_line_area) == null
    private fun isCard(v: View) = v.findViewById<View>(R.id.widget_card_title) != null && v.findViewById<View>(R.id.widget_title) == null

    /**
     * Lets the app draw: the test's application is the real one, which follows the player ([NowPlayingWidget.follow])
     * and draws every widget itself on the main thread (its cover on another), so the main thread is run until [done].
     */
    private fun drawn(done: () -> Boolean): Boolean {
        repeat(150) {
            shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
            if (done()) return true
            Thread.sleep(20)
        }
        return done()
    }

    @Test fun theWidgetIsTheCardPutDownAndTheBarResizedToOneRowAndBack() {
        val id = shadowOf(m).createWidget(NowPlayingCard::class.java, R.layout.widget_now_playing_card)
        assertTrue("put down with no size given: the card", drawn { isCard(shown(id)) })
        sized(id, 80)
        assertTrue("one row high: the bar", drawn { isBar(shown(id)) })
        sized(id, 320)
        assertTrue("taller again: the card", drawn { isCard(shown(id)) })
    }

    /** 2.10.1: the 4 x 3 entry is the same widget: the card put down, the bar at one row, counted with the cards. */
    @Test fun theFourByThreeEntryIsTheSameWidget() {
        val id = shadowOf(m).createWidget(NowPlayingCard43::class.java, R.layout.widget_now_playing_card)
        assertTrue("put down: the card", drawn { isCard(shown(id)) })
        assertTrue("one of the cards' ids", id in NowPlayingCard.ids(c))
        sized(id, 80)
        assertTrue("one row high: the bar", drawn { isBar(shown(id)) })
        assertTrue("placed with the bars now", id in WidgetShape.placed(c)[WidgetShape.BAR])
        sized(id, 260)
        assertTrue("taller again: the card", drawn { isCard(shown(id)) })
    }

    @Test fun anOldBarStaysTheBarAndMadeTallerIsTheCard() {
        val id = shadowOf(m).createWidget(NowPlayingWidget::class.java, R.layout.widget_now_playing)
        assertTrue("no size given: the bar it was", drawn { isBar(shown(id)) })
        sized(id, 260)
        assertTrue("made taller: the card", drawn { isCard(shown(id)) })
        sized(id, 100)
        assertTrue("one row again: the bar", drawn { isBar(shown(id)) })
    }

    @Test fun theSnapshotIsDrawnInTheLookForTheWidgetsSize() {
        val id = shadowOf(m).createWidget(NowPlayingCard::class.java, R.layout.widget_now_playing_card)
        m.updateAppWidgetOptions(id, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 90) })
        NowPlayingWidget.stored(c, m, intArrayOf(id), WidgetShape.CARD)
        assertTrue("one row: the bar at once", isBar(shown(id)))
        m.updateAppWidgetOptions(id, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 400) })
        NowPlayingWidget.stored(c, m, intArrayOf(id), WidgetShape.BAR)
        assertTrue("tall: the card at once", isCard(shown(id)))
    }

    @Test fun theWidgetsAreSplitByTheirLookWhicheverProviderTheyCameFrom() {
        val card = shadowOf(m).createWidget(NowPlayingCard::class.java, R.layout.widget_now_playing_card)
        val smallCard = shadowOf(m).createWidget(NowPlayingCard::class.java, R.layout.widget_now_playing_card)
        val bar = shadowOf(m).createWidget(NowPlayingWidget::class.java, R.layout.widget_now_playing)
        val tallBar = shadowOf(m).createWidget(NowPlayingWidget::class.java, R.layout.widget_now_playing)
        sized(card, 300); sized(smallCard, 90); sized(bar, 70); sized(tallBar, 240)
        val placed = WidgetShape.placed(c)
        assertArrayEquals(intArrayOf(bar, smallCard).sortedArray(), placed[WidgetShape.BAR].sortedArray())
        assertArrayEquals(intArrayOf(tallBar, card).sortedArray(), placed[WidgetShape.CARD].sortedArray())
        assertArrayEquals(intArrayOf(card, smallCard, bar, tallBar).sortedArray(), placed.all.sortedArray())
    }

    /**
     * Plan C (12-19): the screen coming on and power saving turned on or off draw every widget again from the player
     * (nothing is moved on while the screen is off; the system may hold the app's steps back while power is saved).
     */
    @Test fun theScreenComingOnAndPowerSavingDrawTheWidgetsAgain() {
        shadowOf(m).createWidget(NowPlayingCard::class.java, R.layout.widget_now_playing_card)
        assertTrue("the app follows the player", drawn { NowPlayingWidget.nudges > 0 })
        for (a in listOf(android.content.Intent.ACTION_SCREEN_ON, android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)) {
            val before = NowPlayingWidget.nudges
            c.sendBroadcast(android.content.Intent(a))
            assertTrue(a, drawn { NowPlayingWidget.nudges > before })
        }
        // (and nothing else does)
        val before = NowPlayingWidget.nudges
        c.sendBroadcast(android.content.Intent(android.content.Intent.ACTION_SCREEN_OFF))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(before, NowPlayingWidget.nudges)
    }

    /** [attr] of the android namespace in the widget info [xml]. */
    private fun info(xml: Int, attr: String): String? = c.resources.getXml(xml).use { p ->
        while (p.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT)
            if (p.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && p.name == "appwidget-provider")
                return@use (0 until p.attributeCount).firstOrNull { p.getAttributeName(it) == attr }?.let { p.getAttributeValue(it) }
        null
    }

    /**
     * 2.10.1 (user 12-14 "같은 위젯인데 걍 사이즈별로 호출할 수 있게 하자"): the one widget is listed at 4 x 1, 4 x 3 and 4 x 4,
     * every entry resizable both ways down to one row. Was 12-14 to 2.10.0: only the 4 x 4 card listed.
     */
    @Test fun theWidgetIsListedAtThreeSizesAllResizeBothWaysDownToOneRow() {
        val hide = android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER
        val sizes = mapOf(R.xml.now_playing_widget_info to "1", R.xml.now_playing_card42_widget_info to "2",
            R.xml.now_playing_card43_widget_info to "3", R.xml.now_playing_card_widget_info to "4")
        for ((x, rows) in sizes) {
            assertEquals("listed", 0, (info(x, "widgetFeatures")?.let { Integer.decode(it) } ?: 0) and hide)
            assertEquals("4 wide", "4", info(x, "targetCellWidth"))
            assertEquals("$rows high", rows, info(x, "targetCellHeight"))
        }
        assertTrue("4 x 3 is a card", info(R.xml.now_playing_card43_widget_info, "minHeight")!!.removeSuffix("dip").toFloat() >= WidgetShape.CARD_MIN_DP)
        val both = android.appwidget.AppWidgetProviderInfo.RESIZE_BOTH
        // (12-19, plan B: the 2 x 2 entry, and every entry resizable down to two cells wide)
        val square = R.xml.now_playing_card22_widget_info
        assertEquals("2", info(square, "targetCellWidth")); assertEquals("2", info(square, "targetCellHeight"))
        assertEquals(0, (info(square, "widgetFeatures")?.let { Integer.decode(it) } ?: 0) and hide)
        for (x in sizes.keys + square) {
            assertEquals("resized both ways", both, Integer.decode(info(x, "resizeMode")!!) and both)
            assertEquals("down to one row", "40.0dip", info(x, "minResizeHeight"))
            assertTrue("down to two cells wide", info(x, "minResizeWidth")!!.removeSuffix("dip").toFloat() < WidgetShape.NARROW_DP)
        }
        assertEquals(sizes.size + 1, WidgetShape.PROVIDERS.size)
    }

    /** Plan 10.4 마 (12-20): the self test writes every size the home screen gives each widget. */
    @Test fun theSelfTestsWidgetLineHasEverySizeTheHomeScreenGives() {
        val o = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 194); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 173)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 211); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200)
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(android.util.SizeF(194f, 200f), android.util.SizeF(211f, 173f)))
            putInt("appWidgetCategory", 1)
        }
        assertEquals("NowPlayingCard42 #7: min 194x173, max 211x200 dp, sizes 194x200 211x173, appWidgetCategory=1",
            WidgetShape.optionsLine("NowPlayingCard42", 7, o))
        val m = AppWidgetManager.getInstance(c)
        shadowOf(m).createWidget(NowPlayingCard42::class.java, R.layout.widget_now_playing_side)
        val r = WidgetShape.report(c)
        assertTrue(r, r.startsWith("density "))
        assertTrue(r, r.contains("NowPlayingCard42 #"))
    }
}
