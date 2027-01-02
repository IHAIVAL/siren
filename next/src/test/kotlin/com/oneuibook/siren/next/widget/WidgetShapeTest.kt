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
 * One Siren widget, its look by its size (user 12-14 "4×1 4×4가 따로가 아니라 걍 사이즈 변경으로"). Since 12-20 (plan
 * 10.4 가) every widget is given one drawing with a look for each of [WidgetShape.KEYS], and the launcher shows the one
 * for the size it really draws the widget at (One UI reports larger sizes than it draws: the fold's two rows came out as
 * the card, user 12-20 "4×2에선 앨범이 왼쪽으로 빠져서 공간 확보", "3×2까진 2×2처럼").
 *
 * Expectations dropped with the app's own pick from the reported sizes (WidgetShape.of, CARD_MIN_DP 200, LINE_MIN_DP
 * 110, NARROW_DP 200, placed): a look by height alone, the entry's look when no size is given, the widgets split by look,
 * a widget drawn again in its new look when the options change. They are now the launcher's ([pick] as AOSP picks).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetShapeTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val m: AppWidgetManager get() = AppWidgetManager.getInstance(c)

    private fun shape(w: Int, h: Int) = WidgetShape.pick(w.toFloat(), h.toFloat()).shape

    /** The table filled in (plan 10.4 가): the nearest key that fits is always its own band's, both ways. */
    @Test fun everyBandOfWidthAndHeightHasItsLook() {
        val narrow = listOf(60, 124, 194, 229); val mid = listOf(230, 240, 249); val wide = listOf(250, 264, 299, 300, 335, 380)
        for (h in listOf(40, 73, 109)) {
            for (w in narrow) assertEquals("$w x $h", WidgetShape.MINI, shape(w, h))
            for (w in mid + wide) assertEquals("$w x $h", WidgetShape.BAR, shape(w, h))
        }
        for (h in listOf(110, 130, 149, 150, 173, 199)) {
            for (w in narrow) assertEquals("$w x $h", WidgetShape.SQUARE, shape(w, h))
            for (w in mid + wide) assertEquals("$w x $h", WidgetShape.SIDE, shape(w, h))
        }
        for (h in listOf(200, 225, 259)) {
            for (w in narrow + mid) assertEquals("$w x $h", WidgetShape.SQUARE, shape(w, h))
            for (w in wide) assertEquals("$w x $h", WidgetShape.SIDE, shape(w, h))
        }
        for (h in listOf(260, 273, 345, 500)) {
            for (w in narrow + mid) assertEquals("$w x $h", WidgetShape.SQUARE, shape(w, h))
            for (w in wide) assertEquals("$w x $h", WidgetShape.CARD, shape(w, h))
        }
        // smaller than every key: the smallest (as AOSP), and one dp under a key still takes it (the launcher rounds up)
        assertEquals(WidgetShape.MINI, shape(30, 30))
        assertEquals(WidgetShape.SIDE, WidgetShape.pick(229.2f, 109.2f).shape)
        assertEquals(WidgetShape.MINI, WidgetShape.pick(228.9f, 108.9f).shape)
        assertTrue("at most 16 keys (RemoteViews' own limit)", WidgetShape.KEYS.size <= 16)
        assertEquals("one card key: its lyrics list is carried once", 1, WidgetShape.KEYS.count { it.shape == WidgetShape.CARD })
    }

    /**
     * The sizes measured on the 폴드 울트라's unfolded home screen (12-20 screenshots, plan 10.2), and estimates for dense
     * grids (the user's phone, 5 x 6, user 12-20 "내 폰 그리드 5×6라 그랬나?") and for 4 x 5: a phone 412 dp wide, cells
     * of the width / columns less 16 dp of gap, rows of about 115 (5 x 6) and 140 dp (4 x 5). The self test's widget
     * line gives the real sizes ([WidgetShape.report]).
     */
    @Test fun theFoldsSizesAndDenseGridsGetTheLookTheUserAskedFor() {
        // the fold, unfolded (10 columns, pitch 70.5 x 100 dp)
        assertEquals("2 x 2", WidgetShape.SQUARE, shape(124, 173))
        assertEquals("3 x 2 (user 12-20 \"3×2까진 2×2처럼\")", WidgetShape.SQUARE, shape(194, 173))
        assertEquals("4 x 2", WidgetShape.SIDE, shape(264, 173))
        assertEquals("5 x 2 (the user's \"4×2\")", WidgetShape.SIDE, shape(335, 173))
        assertEquals("4 x 3", WidgetShape.CARD, shape(264, 273))
        assertEquals("5 x 3", WidgetShape.CARD, shape(335, 273))
        assertEquals("6 x 3", WidgetShape.CARD, shape(405, 273))
        assertEquals("2 x 3", WidgetShape.SQUARE, shape(124, 273))
        assertEquals("3 x 1", WidgetShape.MINI, shape(194, 73))
        assertEquals("4 x 1", WidgetShape.BAR, shape(264, 73))
        // a 5 x 6 phone (estimated: n x 82 - 16 wide, n x 115 - 16 high)
        fun dense(cols: Int, rows: Int) = shape(cols * 82 - 16, rows * 115 - 16)
        assertEquals(WidgetShape.MINI, dense(2, 1)); assertEquals(WidgetShape.BAR, dense(4, 1))
        assertEquals(WidgetShape.SQUARE, dense(2, 2)); assertEquals(WidgetShape.SQUARE, dense(3, 2))
        assertEquals(WidgetShape.SIDE, dense(4, 2)); assertEquals(WidgetShape.SIDE, dense(5, 2))
        assertEquals(WidgetShape.CARD, dense(4, 3)); assertEquals(WidgetShape.CARD, dense(5, 3)); assertEquals(WidgetShape.CARD, dense(5, 4))
        assertEquals(WidgetShape.SQUARE, dense(3, 3))
        // a 4 x 5 phone (estimated: n x 103 - 16 wide, n x 140 - 16 high): its cells are large, three are as wide as
        // the fold's four, one row (124) is as high as two of the 110 band, and two rows almost as high as the fold's three
        fun roomy(cols: Int, rows: Int) = shape(cols * 103 - 16, rows * 140 - 16)
        assertEquals(WidgetShape.SQUARE, roomy(2, 1)); assertEquals(WidgetShape.SIDE, roomy(4, 1))
        assertEquals(WidgetShape.SQUARE, roomy(2, 2)); assertEquals(WidgetShape.SQUARE, roomy(2, 3))
        assertEquals(WidgetShape.CARD, roomy(3, 2)); assertEquals(WidgetShape.CARD, roomy(4, 2))
        assertEquals(WidgetShape.CARD, roomy(4, 3)); assertEquals(WidgetShape.CARD, roomy(4, 4))
    }

    /** The drawing's children (the looks by size), read from the RemoteViews (it keeps them private). */
    @Suppress("UNCHECKED_CAST")
    private fun looks(rv: android.widget.RemoteViews): List<android.widget.RemoteViews> =
        android.widget.RemoteViews::class.java.getDeclaredField("mSizedRemoteViews").apply { isAccessible = true }.get(rv) as List<android.widget.RemoteViews>
    /** The look for each key, by its ideal size (the drawing keeps them in an order of its own). */
    private fun byKey(rv: android.widget.RemoteViews): List<Pair<WidgetShape.Key, android.widget.RemoteViews>> {
        val all = looks(rv)
        return WidgetShape.KEYS.map { k -> k to all.single { ideal(it) == android.util.SizeF(k.widthDp.toFloat(), k.heightDp.toFloat()) } }
    }
    private fun ideal(rv: android.widget.RemoteViews): android.util.SizeF =
        android.widget.RemoteViews::class.java.getDeclaredField("mIdealSize").apply { isAccessible = true }.get(rv) as android.util.SizeF

    private val song = WidgetSnapshot("spotify:1", "제목", "가수", "앨범", true, "spotify:1", 200_000)
    private fun art() = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }

    @Test fun aDrawingHasALookForEveryKeyAndItsPicturesOnce() {
        val rv = NowPlayingWidget.sized(c, WidgetDrawing(song, art(), CardLook.LineNow("가사", "번역"), true))
        val looks = looks(rv)
        assertEquals(WidgetShape.KEYS.size, looks.size)
        assertEquals(looks.size, looks.toSet().size)
        for ((k, v) in byKey(rv)) assertEquals("$k", CardLook.layout(k.shape), v.layoutId)
        // (one cover, one dimmed cover, one of each glyph for all the looks: a bitmap object is carried once)
        val shared = android.widget.RemoteViews::class.java.getDeclaredField("mBitmapCache").apply { isAccessible = true }.get(rv)
        val bitmaps = shared.javaClass.getDeclaredField("mBitmaps").apply { isAccessible = true }.get(shared) as List<*>
        assertTrue("${bitmaps.size} pictures", bitmaps.size <= 24)
        // the cover-left look's line: alone at the key 110 high, with its Korean line from 150
        for ((k, v) in byKey(rv)) if (k.shape == WidgetShape.SIDE) {
            val shown = v.apply(c, android.widget.FrameLayout(c))
            assertEquals("$k", "가사", shown.findViewById<android.widget.TextView>(R.id.widget_line_text).text.toString())
            assertEquals("$k", if (k.heightDp >= NowPlayingWidget.TRANS_FROM_DP) View.VISIBLE else View.GONE, shown.findViewById<View>(R.id.widget_line_trans).visibility)
        }
    }

    /** What [rv]'s actions tell its views, by the name of the view's method (as CardLookTest.told). */
    private fun told(rv: android.widget.RemoteViews): List<String> {
        val actions = android.widget.RemoteViews::class.java.getDeclaredField("mActions").apply { isAccessible = true }.get(rv) as? List<*>
        return actions.orEmpty().filterNotNull().map { a ->
            generateSequence<Class<*>>(a.javaClass) { it.superclass }.firstNotNullOfOrNull { k ->
                listOf("mMethodName", "methodName").firstNotNullOfOrNull { n -> runCatching { k.getDeclaredField(n).apply { isAccessible = true }.get(a) as? String }.getOrNull() }
            } ?: a.javaClass.simpleName
        }
    }
    private val doing = setOf("setDisplayedChild", "showNext", "showPrevious", "ViewContentNavigation", "smoothScrollToPosition", "smoothScrollByOffset", "setScrollPosition")

    /**
     * Every update is the whole drawing (plan 10.4 가: a size-keyed RemoteViews takes no small updates), so no look of it
     * may tell its views to DO anything (2.8.6's blink, CardLook.show); the one thing done, the card's lyrics brought to
     * a line, is in the card's look alone and only when asked for. And it is small enough to be sent every second or so,
     * the card's longest lyrics in it: under 500 KB besides its pictures (plan 10.4 가), the pictures once each.
     */
    @Test fun aDrawingDoesNothingAgainAndIsSmallEnoughToSendWithTheLongestLyrics() {
        val many = (1..CardLook.LYRIC_ROWS).map { CardLook.LyricLine("夜に駆ける 二人だけの空へ 行こう $it", "밤을 달려 둘만의 하늘로 가자 $it") }
        val body = CardLook.Body.Lyrics(many, 10, true)
        for (scroll in intArrayOf(-1, 13)) {
            val rv = NowPlayingWidget.sized(c, WidgetDrawing(song, art(), CardLook.LineNow("가사", "번역"), true, body, scroll))
            for ((k, v) in byKey(rv)) {
                val did = told(v).filter { it in doing }
                assertEquals("$k", if (scroll >= 0 && k.shape == WidgetShape.CARD) listOf("smoothScrollToPosition") else emptyList(), did)
                // applied and applied again over itself, as the launcher does with each update: it stays what it is
                val host = android.appwidget.AppWidgetHostView(c)
                val shown = v.apply(c, host)
                v.reapply(c, shown); v.reapply(c, shown)
                assertEquals(View.VISIBLE, shown.visibility)
            }
        }
        // (the cover as the app keeps it for the widgets, NowPlayingWidget.COVER_PX a side)
        val cover = android.graphics.Bitmap.createBitmap(NowPlayingWidget.COVER_PX, NowPlayingWidget.COVER_PX, android.graphics.Bitmap.Config.ARGB_8888)
        val rv = NowPlayingWidget.sized(c, WidgetDrawing(song, cover, CardLook.LineNow("가사", "번역"), true, body))
        val cache = android.widget.RemoteViews::class.java.getDeclaredField("mBitmapCache").apply { isAccessible = true }.get(rv)
        val pictures = (cache.javaClass.getDeclaredField("mBitmaps").apply { isAccessible = true }.get(cache) as List<*>)
            .sumOf { (it as android.graphics.Bitmap).allocationByteCount }
        val p = android.os.Parcel.obtain()
        val all = try { rv.writeToParcel(p, 0); p.dataSize() } finally { p.recycle() }
        println("widget drawing: ${all / 1024} KB in all, pictures ${pictures / 1024} KB, the rest ${(all - pictures) / 1024} KB")
        assertTrue("${(all - pictures) / 1024} KB besides the pictures", all - pictures < 500_000)
        assertTrue("${pictures / 1024} KB of pictures", pictures < 1_000_000)
    }

    /**
     * Android's own pick (RemoteViews.getRemoteViewsToApply with the widget's size, as AppWidgetHostView calls it when
     * it lays a widget out, again on every resize) is [WidgetShape.pick]: the look for every size on the way from one row
     * to five, two cells to six.
     */
    @Test fun androidPicksTheLookAsTheTableSays() {
        val rv = NowPlayingWidget.sized(c, WidgetDrawing(song, art(), CardLook.LineNow("가사", null)))
        val toApply = android.widget.RemoteViews::class.java.getDeclaredMethod("getRemoteViewsToApply", Context::class.java, android.util.SizeF::class.java)
            .apply { isAccessible = true }
        for (w in 40..460 step 9) for (h in 30..520 step 7) {
            val picked = toApply.invoke(rv, c, android.util.SizeF(w.toFloat(), h.toFloat())) as android.widget.RemoteViews
            val k = WidgetShape.pick(w.toFloat(), h.toFloat())
            assertEquals("$w x $h", android.util.SizeF(k.widthDp.toFloat(), k.heightDp.toFloat()), ideal(picked))
            assertEquals("$w x $h", CardLook.layout(k.shape), picked.layoutId)
        }
    }

    private fun shown(id: Int): View = shadowOf(m).getViewFor(id)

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

    /** What the app last gave the widget [id] (the shadow keeps it). */
    private fun given(id: Int): android.widget.RemoteViews? {
        val infos = org.robolectric.shadows.ShadowAppWidgetManager::class.java.getDeclaredField("widgetInfos").apply { isAccessible = true }.get(shadowOf(m)) as Map<*, *>
        val info = infos[id] ?: return null
        return info.javaClass.getDeclaredField("lastRemoteViews").apply { isAccessible = true }.get(info) as? android.widget.RemoteViews
    }

    /** Every entry of the widget list (and the bars already on home screens) is given the one drawing with every look. */
    @Test fun everyEntryIsGivenTheDrawingWithEveryLook() {
        val ids = WidgetShape.PROVIDERS.map { (p, _) -> @Suppress("UNCHECKED_CAST") shadowOf(m).createWidget(p as Class<out android.appwidget.AppWidgetProvider>, R.layout.widget_now_playing_card) }
        assertArrayEquals(ids.sorted().toIntArray(), WidgetShape.ids(c).sortedArray())
        for (id in ids) assertTrue("$id", drawn { given(id)?.let { looks(it).size } == WidgetShape.KEYS.size })
        // the launcher's own draw from the snapshot: the same
        NowPlayingWidget.stored(c, m, ids.toIntArray())
        for (id in ids) assertEquals(WidgetShape.KEYS.size, looks(given(id)!!).size)
        // (Robolectric's widget host has no size: it shows the smallest)
        assertTrue(shown(ids[0]).findViewById<View>(R.id.widget_back) != null)
        // (how often the played part moves on is still from the widest size the launcher gives)
        m.updateAppWidgetOptions(ids[0], Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 260) })
        assertEquals((260 * c.resources.displayMetrics.density).toInt(), WidgetShape.widestPx(c, intArrayOf(ids[0])))
    }

    /**
     * 2027-01-02: the launcher asking for the widgets had them drawn on the screen's thread, all their looks, though the running app draws them
     * itself right after. It is only asked to now.
     */
    @Test fun askedByTheLauncherTheRunningAppDrawsThemOffTheScreensThread() {
        @Suppress("UNCHECKED_CAST") val id = shadowOf(m).createWidget(WidgetShape.PROVIDERS[0].first as Class<out android.appwidget.AppWidgetProvider>, R.layout.widget_now_playing_card)
        // (put down it is drawn from what was kept, which does for an app only just started)
        val first = given(id); assertTrue(first != null); NowPlayingWidget.nudge(); assertTrue("the app draws it", drawn { given(id) !== first })
        val off = com.oneuibook.siren.next.ci.OffScreen
        val before = off.screen.get(); val asked = off.asked.get(); val was = given(id); val nudges = NowPlayingWidget.nudges
        NowPlayingWidget.stored(c, m, intArrayOf(id))
        assertEquals("nothing on the screen's thread", before, off.screen.get()); assertEquals(asked + 1, off.asked.get())
        assertTrue("asked for", drawn { NowPlayingWidget.nudges > nudges && given(id) !== was })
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
        val both = android.appwidget.AppWidgetProviderInfo.RESIZE_BOTH
        // (12-19, plan B: the 2 x 2 entry, and every entry resizable down to two cells wide)
        val square = R.xml.now_playing_card22_widget_info
        assertEquals("2", info(square, "targetCellWidth")); assertEquals("2", info(square, "targetCellHeight"))
        assertEquals(0, (info(square, "widgetFeatures")?.let { Integer.decode(it) } ?: 0) and hide)
        for (x in sizes.keys + square) {
            assertEquals("resized both ways", both, Integer.decode(info(x, "resizeMode")!!) and both)
            assertEquals("down to one row", "40.0dip", info(x, "minResizeHeight"))
            assertTrue("down to two cells wide", WidgetShape.pick(info(x, "minResizeWidth")!!.removeSuffix("dip").toFloat(), 40f).shape == WidgetShape.MINI)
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
