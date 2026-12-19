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
 * Plan A (12-19, the user's pick "크기 + 색 + 모양 전부"): the widget two rows high is the bar with the time left at the
 * end of the artist's line and the lyric line sung now under it (its Korean line when there is room, the interlude's
 * dots in a break); with no timed lyrics, the bar alone in the middle.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetLineTest {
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

    @Test fun theLineIsTheSizeSetSmallerWhereTheRowIsLowAndTheKoreanLineOnlyWithRoom() {
        // Android's two rows (130 dp): the size set and the Korean line
        assertEquals(CardLook.LineFit(20, true, true), CardLook.lineFit(130, 20, true))
        assertEquals(CardLook.LineFit(20, false, true), CardLook.lineFit(130, 20, false))
        // a lower widget: smaller, and below the smallest Korean line it goes first
        val low = CardLook.lineFit(110, 20, true)
        assertTrue(low.room); assertTrue(low.trans); assertTrue(low.size in CardLook.LINE_TRANS_MIN until 20)
        val lower = CardLook.lineFit(100, 20, true)
        assertTrue(lower.room); assertFalse(lower.trans); assertTrue(lower.size > low.size)
        // taller: never above the size set
        assertEquals(26, CardLook.lineFit(199, 26, true).size)
        // one row: no room, the bar alone
        assertFalse(CardLook.lineFit(80, 20, true).room)
        // not known: two rows taken
        assertEquals(CardLook.lineFit(130, 20, true), CardLook.lineFit(0, 20, true))
    }

    @Test fun theTwoRowLookIsTheBarWithTheTimeLeftAndTheLineUnderIt() {
        val v = shown(CardLook.line(c, song, art(), null, CardLook.LineNow("嘘みたいな空の色", "거짓말 같은 하늘의 색"), fit, 23_000))
        assertEquals("제목", text(v, R.id.widget_title)); assertEquals("가수", text(v, R.id.widget_artist))
        assertNotNull(v.findViewById<View>(R.id.widget_prev)); assertNotNull(v.findViewById<View>(R.id.widget_next))
        // the time left at the end of the artist's line (the bar has none)
        assertEquals(View.VISIBLE, vis(v, R.id.widget_left))
        assertTrue(text(v, R.id.widget_left).startsWith("-"))
        assertNull(shown(CardLook.bar(c, song, art(), null)).findViewById<Chronometer>(R.id.widget_left))
        // the line and its Korean line, at the size set
        assertEquals(View.VISIBLE, vis(v, R.id.widget_line_area))
        assertEquals("嘘みたいな空の色", text(v, R.id.widget_line_text))
        assertEquals("거짓말 같은 하늘의 색", text(v, R.id.widget_line_trans))
        assertEquals(20f * c.resources.displayMetrics.density, v.findViewById<TextView>(R.id.widget_line_text).textSize, 0.5f)
        // no room for the Korean line: the line alone
        val one = shown(CardLook.line(c, song, art(), null, CardLook.LineNow("嘘", "거짓"), CardLook.LineFit(16, false, true)))
        assertEquals(View.GONE, vis(one, R.id.widget_line_trans))
        // the interlude: three dots, as many white as lit
        val dots = shown(CardLook.line(c, song, art(), null, CardLook.LineNow("", null, 2), fit))
        val t = dots.findViewById<TextView>(R.id.widget_line_text).text as android.text.Spanned
        val inks = t.getSpans(0, t.length, android.text.style.ForegroundColorSpan::class.java).map { it.foregroundColor }
        assertEquals(listOf(CardLook.INK, CardLook.INK, CardLook.INK_LYRIC_NEXT), inks)
        assertEquals(View.GONE, vis(dots, R.id.widget_line_trans))
        // no timed lyrics: the bar alone in the middle
        val none = shown(CardLook.line(c, song, art(), null, null, fit))
        assertEquals(View.GONE, vis(none, R.id.widget_line_area))
        // no room: the same
        assertEquals(View.GONE, vis(shown(CardLook.line(c, song, art(), null, CardLook.LineNow("嘘", null), CardLook.LineFit(11, false, false))), R.id.widget_line_area))
    }

    /** The rule of every widget: a line step added to the last drawing, as the launcher is handed it, only sets what views are. */
    @Test fun aLineStepHandedOverWithTheLastDrawingOnlySaysWhatTheViewsAre() {
        val kept = CardLook.line(c, song, art(), null, CardLook.LineNow("一", "하나"), fit)
        val merge = android.widget.RemoteViews::class.java.getMethod("mergeRemoteViews", android.widget.RemoteViews::class.java)
        merge.invoke(kept, CardLook.lineStep(c, CardLook.LineNow("二", null), fit))
        merge.invoke(kept, CardLook.playedStep(c, WidgetShape.LINE, 400))
        val actions = android.widget.RemoteViews::class.java.getDeclaredField("mActions").apply { isAccessible = true }.get(kept) as List<*>
        val names = actions.filterNotNull().map { a ->
            generateSequence<Class<*>>(a.javaClass) { it.superclass }.firstNotNullOfOrNull { k ->
                listOf("mMethodName", "methodName").firstNotNullOfOrNull { n -> runCatching { k.getDeclaredField(n).apply { isAccessible = true }.get(a) as? String }.getOrNull() }
            } ?: a.javaClass.simpleName
        }
        assertTrue("the names are read: $names", "setText" in names)
        val doing = setOf("setDisplayedChild", "showNext", "showPrevious", "ViewContentNavigation", "smoothScrollToPosition", "smoothScrollByOffset")
        assertEquals(emptyList<String>(), names.filter { it in doing })
        val host = android.appwidget.AppWidgetHostView(c)
        val v = kept.apply(c, host)
        kept.reapply(c, v); kept.reapply(c, v)
        assertEquals("二", text(v, R.id.widget_line_text))
        assertEquals(View.GONE, vis(v, R.id.widget_line_trans))
        assertEquals(400, v.findViewById<android.widget.ProgressBar>(R.id.widget_played).progress)
    }

    @Test fun theFourByTwoEntryIsTheTwoRowLookAndResizedTheOthers() {
        val m = AppWidgetManager.getInstance(c)
        val id = shadowOf(m).createWidget(NowPlayingCard42::class.java, R.layout.widget_now_playing_line)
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
        assertTrue("put down with no size given: the two-row look", drawn(isLine))
        assertTrue(id in WidgetShape.placed(c)[WidgetShape.LINE])
        sized(300, 80)
        assertTrue("one row: the bar", drawn(isBar))
        sized(300, 300)
        assertTrue("taller: the card", drawn(isCard))
        sized(300, 140)
        assertTrue("two rows again: the two-row look", drawn(isLine))
    }
}
