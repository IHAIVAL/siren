package com.oneuibook.siren.next.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.TextView
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/**
 * The cover-left look (user 12-20 "4×2에선 앨범이 왼쪽으로 빠져서 공간 확보", plan 10.4 나; it took the place of plan A's
 * two-row bar, WidgetLineTest, 12-19): the cover on the left, the title, the artist with the time left, the lyric line
 * sung now (its Korean line when there is room, the interlude's dots in a break) and the buttons on its right; with no
 * timed lyrics the line goes and the rest sits in the middle (user 12-20 "4×2 가사 없으면 제목 내려야지").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetSideTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val song = WidgetSnapshot("spotify:1", "제목", "가수", "앨범", true, "spotify:1", 123_000)
    private fun art() = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
    private val fit = CardLook.LineFit(20, true, true)
    private fun shown(rv: android.widget.RemoteViews): View = rv.apply(c, FrameLayout(c))
    private fun text(v: View, id: Int) = v.findViewById<TextView>(id).text.toString()
    private fun vis(v: View, id: Int) = v.findViewById<View>(id).visibility

    private val lyrics = Lyrics(listOf(
        Line(0, 0, "作詞 : 誰か"),
        Line(2000, 5000, "嘘みたいな空の色", trans = "거짓말 같은 하늘의 색"),
        Line(5000, 8000, "二行目"),
        Line(20000, 23000, "間奏のあと"),
    ), synced = true)
    private val lines = LyricsTimeline.shown(lyrics, sing = false, preview = true)

    @Test fun theLineIsTheOneSungTheDotsInABreakAndTheLastOneBetween() {
        assertEquals(CardLook.LineNow("嘘みたいな空の色", "거짓말 같은 하늘의 색"), CardLook.lineAt(lines, 3000))
        assertEquals(CardLook.LineNow("二行目", null), CardLook.lineAt(lines, 6000))
        // the break from 8 s to 20 s: a dot lit for each third gone
        assertEquals(1, CardLook.lineAt(lines, 9000)!!.dots)
        assertEquals(2, CardLook.lineAt(lines, 13_000)!!.dots)
        assertEquals(3, CardLook.lineAt(lines, 19_000)!!.dots)
        assertEquals("", CardLook.lineAt(lines, 9000)!!.text)
        assertEquals(CardLook.LineNow("間奏のあと", null), CardLook.lineAt(lines, 21_000))
        // after the last line ends: it stays (no blank between lines)
        assertEquals(CardLook.LineNow("間奏のあと", null), CardLook.lineAt(lines, 60_000))
        // before the first, sung within the break's length: the first line
        assertEquals(CardLook.LineNow("嘘みたいな空の色", "거짓말 같은 하늘의 색"), CardLook.lineAt(lines, 500))
        // the credit line is never the line
        assertTrue((0L..60_000L step 500).none { CardLook.lineAt(lines, it)!!.text.startsWith("作詞") })
        // no timing: no line
        assertNull(CardLook.lineAt(LyricsTimeline.shown(lyrics.copy(synced = false, lines = lyrics.lines.map { it.copy(startMs = -1) }), false, true), 3000))
        assertNull(CardLook.lineAt(emptyList(), 3000))
    }

    @Test fun theLineIsTheSizeSetSmallerWhereTheColumnIsLowAndTheKoreanLineOnlyWithRoom() {
        // the 폴드 울트라's two rows (173 dp, 12-20): the size set and the Korean line
        assertEquals(CardLook.LineFit(20, true, true), CardLook.lineFit(173, 20, true))
        assertEquals(CardLook.LineFit(20, false, true), CardLook.lineFit(173, 20, false))
        // a lower widget: smaller, and below the smallest Korean line it goes first
        val low = CardLook.lineFit(130, 20, true)
        assertTrue(low.room); assertTrue(low.trans); assertTrue(low.size in CardLook.LINE_TRANS_MIN until 20)
        val lower = CardLook.lineFit(120, 20, true)
        assertTrue(lower.room); assertFalse(lower.trans); assertTrue(lower.size > low.size)
        // taller: never above the size set
        assertEquals(26, CardLook.lineFit(260, 26, true).size)
        // too low for a line: no room, the song and the buttons alone
        assertFalse(CardLook.lineFit(105, 20, true).room)
        // not known: the fold's two rows taken
        assertEquals(CardLook.lineFit(CardLook.SIDE_HEIGHT_DP, 20, true), CardLook.lineFit(0, 20, true))
    }

    /** [rv] applied in a launcher's host view [wDp] x [hDp] large, laid out. */
    private fun laid(rv: android.widget.RemoteViews, wDp: Int, hDp: Int): View {
        val host = android.appwidget.AppWidgetHostView(c)
        val v = rv.apply(c, host)
        host.addView(v)
        val d = c.resources.displayMetrics.density
        val w = Math.round(wDp * d); val h = Math.round(hDp * d)
        host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, w, h)
        return v
    }

    private fun box(v: View, id: Int): android.graphics.Rect {
        // (by hand: a view not in a window has no place in one)
        val t = v.findViewById<View>(id)
        var x = 0; var y = 0; var p: View = t
        while (p !== v) { x += p.left; y += p.top; p = p.parent as View }
        return android.graphics.Rect(x, y, x + t.width, y + t.height)
    }

    @Test fun theCoverIsOnTheLeftAsHighAsTheWidgetAndTheSongTheLineAndTheButtonsOnItsRight() {
        val d = c.resources.displayMetrics.density
        // the user's "4×2" on the 폴드 울트라 (five cells by two rows, 335 x 173 dp, 12-20)
        val v = laid(CardLook.side(c, song, art(), null, CardLook.LineNow("嘘みたいな空の色", "거짓말 같은 하늘의 색"), CardLook.lineFit(173, 20, true), 335, 23_000), 335, 173)
        assertEquals("제목", text(v, R.id.widget_title)); assertEquals("가수", text(v, R.id.widget_artist))
        val cover = box(v, R.id.widget_art)
        // the cover: the widget's height less its margins, at most 42 % of its width (here the height: 149 dp)
        assertEquals(149f, cover.height() / d, 1.5f)
        assertEquals(minOf(149, CardLook.sideCoverDp(335)).toFloat(), cover.width() / d, 1.5f)
        assertEquals(12f, cover.left / d, 1f)
        // the song, the line and the buttons right of it
        for (id in intArrayOf(R.id.widget_title, R.id.widget_line_text, R.id.widget_toggle)) assertTrue(box(v, id).left >= cover.right)
        assertTrue(box(v, R.id.widget_title).bottom <= box(v, R.id.widget_line_text).top)
        assertTrue(box(v, R.id.widget_line_text).bottom <= box(v, R.id.widget_toggle).top)
        // the time left at the end of the artist's line
        assertEquals(View.VISIBLE, vis(v, R.id.widget_left))
        assertTrue(text(v, R.id.widget_left).startsWith("-"))
        // the line and its Korean line, at the size set, all inside the widget
        assertEquals(View.VISIBLE, vis(v, R.id.widget_line_area))
        assertEquals("嘘みたいな空の色", text(v, R.id.widget_line_text))
        assertEquals("거짓말 같은 하늘의 색", text(v, R.id.widget_line_trans))
        assertEquals(20f * d, v.findViewById<TextView>(R.id.widget_line_text).textSize, 0.5f)
        assertTrue(box(v, R.id.widget_line_trans).bottom <= box(v, R.id.widget_toggle).top)
        assertTrue(box(v, R.id.widget_toggle).bottom <= Math.round(173 * d))
        // the played part fills the column only, not behind the cover
        assertTrue(box(v, R.id.widget_played).left >= cover.right)
        // a narrower widget (four cells, 264 dp): the cover at most 42 % of it
        val four = laid(CardLook.side(c, song, art(), null, null, CardLook.lineFit(173, 20, true), 264), 264, 173)
        assertEquals(CardLook.sideCoverDp(264).toFloat(), box(four, R.id.widget_art).width() / d, 1.5f)
    }

    @Test fun withNoLyricLineTheTitleComesDownAndTheButtonsAreLarger() {
        val d = c.resources.displayMetrics.density
        val with = laid(CardLook.side(c, song, art(), null, CardLook.LineNow("嘘", null), CardLook.lineFit(173, 20, false), 335), 335, 173)
        val none = laid(CardLook.side(c, song, art(), null, null, CardLook.lineFit(173, 20, false), 335), 335, 173)
        assertEquals(View.GONE, vis(none, R.id.widget_line_area))
        // (user 12-20 "4×2 가사 없으면 제목 내려야지"): the title, the artist and the buttons in the middle of the height
        val top = box(none, R.id.widget_title).top
        val bottom = box(none, R.id.widget_side_buttons).bottom
        assertTrue("the title comes down", top > box(with, R.id.widget_title).top + 10 * d)
        assertEquals(173 * d / 2f, (top + bottom) / 2f, 4 * d)
        // the glyphs larger
        fun glyph(v: View) = (v.findViewById<android.widget.ImageView>(R.id.widget_toggle).drawable as android.graphics.drawable.BitmapDrawable).bitmap.width
        assertTrue(glyph(none) > glyph(with))
        // no room for a line: the same
        assertEquals(View.GONE, vis(shown(CardLook.side(c, song, art(), null, CardLook.LineNow("嘘", null), CardLook.LineFit(11, false, false))), R.id.widget_line_area))
    }

    @Test fun theLineAloneTheDotsInABreakAndTheTaps() {
        // no room for the Korean line: the line alone
        val one = shown(CardLook.side(c, song, art(), null, CardLook.LineNow("嘘", "거짓"), CardLook.LineFit(16, false, true)))
        assertEquals(View.GONE, vis(one, R.id.widget_line_trans))
        // the interlude: three dots, as many white as lit
        val dots = shown(CardLook.side(c, song, art(), null, CardLook.LineNow("", null, 2), fit))
        val t = dots.findViewById<TextView>(R.id.widget_line_text).text as android.text.Spanned
        val inks = t.getSpans(0, t.length, android.text.style.ForegroundColorSpan::class.java).map { it.foregroundColor }
        assertEquals(listOf(CardLook.INK, CardLook.INK, CardLook.INK_LYRIC_NEXT), inks)
        assertEquals(View.GONE, vis(dots, R.id.widget_line_trans))
        // the cover and the song open the app, the line its lyrics page
        val pi = { code: Int -> android.app.PendingIntent.getBroadcast(c, code, android.content.Intent("t$code").setPackage(c.packageName), android.app.PendingIntent.FLAG_IMMUTABLE) }
        val taps = CardLook.Taps(pi(1), null, pi(2), pi(3), pi(4), null, lyricsOpen = pi(5))
        val v = shown(CardLook.side(c, song, art(), taps, CardLook.LineNow("嘘", null), fit))
        for (id in intArrayOf(R.id.widget_art, R.id.widget_open, R.id.widget_line_area, R.id.widget_prev, R.id.widget_toggle, R.id.widget_next))
            assertTrue("$id takes a tap", v.findViewById<View>(id).hasOnClickListeners())
    }

    /** The rule of every widget: a drawing applied again and again, as the launcher does, only says what the views are. */
    @Test fun aDrawingAppliedAgainOnlySaysWhatTheViewsAre() {
        val kept = CardLook.side(c, song, art(), null, CardLook.LineNow("一", "하나"), fit)
        val actions = android.widget.RemoteViews::class.java.getDeclaredField("mActions").apply { isAccessible = true }.get(kept) as List<*>
        val names = actions.filterNotNull().map { a ->
            generateSequence<Class<*>>(a.javaClass) { it.superclass }.firstNotNullOfOrNull { k ->
                listOf("mMethodName", "methodName").firstNotNullOfOrNull { n -> runCatching { k.getDeclaredField(n).apply { isAccessible = true }.get(a) as? String }.getOrNull() }
            } ?: a.javaClass.simpleName
        }
        assertTrue("the names are read: $names", "setText" in names)
        val doing = setOf("setDisplayedChild", "showNext", "showPrevious", "ViewContentNavigation", "smoothScrollToPosition", "smoothScrollByOffset", "setScrollPosition")
        assertEquals(emptyList<String>(), names.filter { it in doing })
        val host = android.appwidget.AppWidgetHostView(c)
        val v = kept.apply(c, host)
        // a later drawing with no lyric line over the same views, and back: what the views are follows each
        CardLook.side(c, song, art(), null, null, fit).reapply(c, v)
        assertEquals(View.GONE, vis(v, R.id.widget_line_area))
        CardLook.side(c, song, art(), null, CardLook.LineNow("二", null), fit).reapply(c, v)
        kept.reapply(c, v); kept.reapply(c, v)
        assertEquals(View.VISIBLE, vis(v, R.id.widget_line_area))
        assertEquals("一", text(v, R.id.widget_line_text))
        assertEquals(View.VISIBLE, vis(v, R.id.widget_line_trans))
    }

    @Test fun theFourByTwoEntryIsTheCoverLeftLookAndResizedTheOthers() {
        val m = AppWidgetManager.getInstance(c)
        val id = shadowOf(m).createWidget(NowPlayingCard42::class.java, R.layout.widget_now_playing_side)
        fun sized(w: Int, h: Int) = m.updateAppWidgetOptions(id, Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
        })
        fun drawn(ok: (View) -> Boolean): Boolean {
            repeat(150) {
                shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
                if (ok(shadowOf(m).getViewFor(id))) return true
                Thread.sleep(20)
            }
            return ok(shadowOf(m).getViewFor(id))
        }
        val isLine = { v: View -> v.findViewById<View>(R.id.widget_line_area) != null }
        val isCard = { v: View -> v.findViewById<View>(R.id.widget_card_title) != null }
        val isBar = { v: View -> v.findViewById<View>(R.id.widget_title) != null && v.findViewById<View>(R.id.widget_line_area) == null && v.findViewById<View>(R.id.widget_card_title) == null }
        assertTrue("put down with no size given: the cover-left look", drawn(isLine))
        assertTrue(id in WidgetShape.placed(c)[WidgetShape.SIDE])
        sized(300, 80)
        assertTrue("one row: the bar", drawn(isBar))
        sized(300, 300)
        assertTrue("taller: the card", drawn(isCard))
        sized(300, 140)
        assertTrue("two rows again: the cover-left look", drawn(isLine))
    }
}
