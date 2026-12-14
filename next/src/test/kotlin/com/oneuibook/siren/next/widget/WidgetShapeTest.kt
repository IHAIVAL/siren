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

    @Test fun belowTheCardsSmallestHeightItIsTheBarAndFromItTheCard() {
        assertEquals(WidgetShape.BAR, WidgetShape.of(70, WidgetShape.CARD))
        assertEquals(WidgetShape.BAR, WidgetShape.of(WidgetShape.CARD_MIN_DP - 1, WidgetShape.CARD))
        assertEquals(WidgetShape.CARD, WidgetShape.of(WidgetShape.CARD_MIN_DP, WidgetShape.BAR))
        assertEquals(WidgetShape.CARD, WidgetShape.of(420, WidgetShape.BAR))
        // (no size from the launcher: as its provider was before 12-14)
        assertEquals(WidgetShape.CARD, WidgetShape.of(0, WidgetShape.CARD))
        assertEquals(WidgetShape.BAR, WidgetShape.of(0, WidgetShape.BAR))
    }

    private fun sized(id: Int, heightDp: Int) = m.updateAppWidgetOptions(id, Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
    })

    private fun shown(id: Int): View = shadowOf(m).getViewFor(id)
    private fun isBar(v: View) = v.findViewById<View>(R.id.widget_title) != null && v.findViewById<View>(R.id.widget_card_title) == null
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
        val (bars, cards) = WidgetShape.split(c)
        assertArrayEquals(intArrayOf(bar, smallCard).sortedArray(), bars.sortedArray())
        assertArrayEquals(intArrayOf(tallBar, card).sortedArray(), cards.sortedArray())
    }

    /** [attr] of the android namespace in the widget info [xml]. */
    private fun info(xml: Int, attr: String): String? = c.resources.getXml(xml).use { p ->
        while (p.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT)
            if (p.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && p.name == "appwidget-provider")
                return@use (0 until p.attributeCount).firstOrNull { p.getAttributeName(it) == attr }?.let { p.getAttributeValue(it) }
        null
    }

    @Test fun onlyTheCardIsInTheWidgetListAndBothResizeBothWaysDownToOneRow() {
        val hide = android.appwidget.AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER
        assertEquals("the card is listed", 0, (info(R.xml.now_playing_card_widget_info, "widgetFeatures")?.let { Integer.decode(it) } ?: 0) and hide)
        assertEquals("the old bar is not", hide, Integer.decode(info(R.xml.now_playing_widget_info, "widgetFeatures")!!) and hide)
        val both = android.appwidget.AppWidgetProviderInfo.RESIZE_BOTH
        for (x in intArrayOf(R.xml.now_playing_card_widget_info, R.xml.now_playing_widget_info)) {
            assertEquals("resized both ways", both, Integer.decode(info(x, "resizeMode")!!) and both)
            assertEquals("down to one row", "40.0dip", info(x, "minResizeHeight"))
        }
    }
}
