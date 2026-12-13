package com.oneuibook.siren.next.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ui.Glyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** The card widget's look (user 12-13): what its views say for a song, a paused one and none, and its bitmaps. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CardLookTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val song = WidgetSnapshot("spotify:1", "제목", "가수", "앨범", true, "spotify:1", 123_000)
    private fun art(side: Int = 640) = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
    private fun shown(w: WidgetSnapshot, art: Bitmap?, pos: Long = 0): View =
        CardLook.views(c, w, art, pos, w.durationMs, android.os.SystemClock.elapsedRealtime(), null).apply(c, FrameLayout(c))

    @Test fun aSongShowsItsWordsItsLengthAndThePlayersFiveButtons() {
        val v = shown(song, art(), 47_000)
        assertEquals("제목", v.findViewById<TextView>(R.id.widget_card_title).text.toString())
        assertEquals("가수", v.findViewById<TextView>(R.id.widget_card_artist).text.toString())
        assertEquals("02:03", v.findViewById<TextView>(R.id.widget_card_total).text.toString())
        assertEquals("00:47", v.findViewById<Chronometer>(R.id.widget_card_elapsed).text.toString())
        for (id in intArrayOf(R.id.widget_card_lyrics, R.id.widget_card_prev, R.id.widget_card_toggle, R.id.widget_card_next, R.id.widget_card_queue))
            assertNotNull("a glyph on every button", v.findViewById<ImageView>(id).drawable)
        assertEquals(c.getString(R.string.widget_pause), v.findViewById<View>(R.id.widget_card_toggle).contentDescription.toString())
        assertEquals(c.getString(R.string.widget_play), shown(song.copy(playing = false), art()).findViewById<View>(R.id.widget_card_toggle).contentDescription.toString())
        assertNotNull(v.findViewById<ImageView>(R.id.widget_card_art).drawable)
        assertNotNull(v.findViewById<ImageView>(R.id.widget_card_back).drawable)
    }

    @Test fun withNoSongItAsksToOpenTheAppAndShowsNoTimes() {
        val v = shown(WidgetSnapshot(), null)
        assertEquals(c.getString(R.string.widget_nothing_playing), v.findViewById<TextView>(R.id.widget_card_title).text.toString())
        assertEquals(c.getString(R.string.widget_open_app), v.findViewById<TextView>(R.id.widget_card_artist).text.toString())
        assertEquals("", v.findViewById<TextView>(R.id.widget_card_total).text.toString())
        assertEquals(View.INVISIBLE, v.findViewById<View>(R.id.widget_card_elapsed).visibility)
    }

    @Test fun theCoverIsSmallWithRoundCornersAndTheBackdropIsTheDimmedCover() {
        val cover = CardLook.cover(art(1200))
        assertEquals(CardLook.COVER_PX, cover.width); assertEquals(CardLook.COVER_PX, cover.height)
        assertEquals("the corner is cut", 0, Color.alpha(cover.getPixel(0, 0)))
        assertEquals(Color.RED, cover.getPixel(cover.width / 2, cover.height / 2))
        // a small cover is not enlarged
        assertEquals(100, CardLook.cover(art(100)).width)
        val back = CardLook.backdrop(art())
        val px = back.getPixel(back.width / 2, back.height / 2)
        assertEquals("nothing of the home screen shows through", 255, Color.alpha(px))
        assertTrue("the cover's colour shows a little", Color.red(px) > Color.red(CardLook.BASE) && Color.red(px) < 110)
        assertTrue("under the card's dark surface", Color.green(px) <= Color.green(CardLook.BASE))
    }

    @Test fun aGlyphIsDrawnInItsInkAtItsSize() {
        val g = CardLook.glyph(Glyph.PAUSE, 96, CardLook.INK)
        assertEquals(96, g.width)
        assertEquals("the left bar", CardLook.INK, g.getPixel(31, 48))
        assertEquals("the gap between the bars", 0, Color.alpha(g.getPixel(48, 48)))
    }

    @Test fun theTimesAreWrittenAsTheRunningOneIs() {
        assertEquals("02:03", CardLook.time(123_000))
        assertEquals("1:02:03", CardLook.time(3_723_000))
        assertEquals("00:00", CardLook.time(-5))
    }

    @Test fun aWidgetsTapNamesWhatToOpen() {
        assertEquals(WidgetOpen.Target.PLAYER, WidgetOpen.target(WidgetOpen.ACTION_PLAYER))
        assertEquals(WidgetOpen.Target.LYRICS, WidgetOpen.target(WidgetOpen.ACTION_LYRICS))
        assertEquals(WidgetOpen.Target.QUEUE, WidgetOpen.target(WidgetOpen.ACTION_QUEUE))
        assertNull(WidgetOpen.target(android.content.Intent.ACTION_MAIN)); assertNull(WidgetOpen.target(null))
    }

    // ---- the lyrics and queue faces (user 12-13 18:04 KST: the two end buttons turn the card, they do not open the app)

    private val lines = listOf(CardLook.LyricLine("첫 줄", "first"), CardLook.LyricLine("둘째 줄"), CardLook.LyricLine("셋째 줄", "third"))
    private fun under(rv: android.widget.RemoteViews): View = android.appwidget.AppWidgetHostView(c).let { rv.apply(c, it) }

    @Test fun theLyricsFaceStartsAtTheLineSungNowLargeAndWhiteWithTheNextOnesDim() {
        val t = CardLook.lyricText(lines, 1) as android.text.Spanned
        assertTrue("from the line sung now on", t.toString().startsWith("둘째 줄") && t.toString().contains("셋째 줄") && t.toString().contains("third"))
        assertTrue("the lines already sung are gone", !t.toString().contains("첫 줄"))
        fun ink(at: Int) = t.getSpans(at, at + 1, android.text.style.ForegroundColorSpan::class.java).single().foregroundColor
        fun dp(at: Int) = t.getSpans(at, at + 1, android.text.style.AbsoluteSizeSpan::class.java).single().size
        assertEquals(CardLook.INK, ink(0)); assertEquals(CardLyricSize.DEFAULT, dp(0))
        val next = t.toString().indexOf("셋째 줄")
        assertEquals(CardLook.INK_LYRIC_NEXT, ink(next)); assertEquals(CardLook.part(CardLyricSize.DEFAULT, CardLook.LYRIC_NEXT), dp(next))
        // before the first line nothing is the sung one
        val before = CardLook.lyricText(lines, -1) as android.text.Spanned
        assertTrue(before.toString().startsWith("첫 줄"))
        assertEquals(CardLook.INK_LYRIC_NEXT, before.getSpans(0, 1, android.text.style.ForegroundColorSpan::class.java).single().foregroundColor)
    }

    // (user 12-13 "가사크기 조절좀": the lines were a fixed 17, small on the card)
    @Test fun theLyricLinesAreTheSizeSetAndTheOtherLinesKeepTheirPartOfIt() {
        fun sizes(t: CharSequence) = (t as android.text.Spanned).let { sp -> sp.getSpans(0, sp.length, android.text.style.AbsoluteSizeSpan::class.java).map { it.size to it.dip }.distinct() }
        assertEquals("at 17 they are what they were", listOf(17, 13, 7, 14, 12).map { it to true }, sizes(CardLook.lyricText(lines, 0, 17)))
        val big = sizes(CardLook.lyricText(lines, 0, 28)).map { it.first }
        assertEquals(28, big[0]); assertTrue("every part grows with it", big.zip(listOf(17, 13, 7, 14, 12)).all { (n, o) -> n > o })
        assertEquals("with no size given: the default", CardLyricSize.DEFAULT, sizes(CardLook.lyricText(lines, 0))[0].first)
        // the size is kept with the card's face, within its ends, and the faces are built with it
        val p = NowPlayingWidget.prefs(c)
        assertEquals(CardLyricSize.DEFAULT, CardLyricSize.read(p))
        try {
            CardLyricSize.write(c, 26); assertEquals(26, CardLyricSize.read(p)); assertEquals(26, CardLyricSize.dp(c))
            val found = com.oneuibook.siren.next.lyrics.LyricsFor.Found(lyr(true))
            assertEquals(26, (NowPlayingCard.body(c, CardMode.LYRICS, song, CardLive(found, 12_000, emptyList(), "", 0)) as CardLook.Body.Lyrics).size)
            CardLyricSize.write(c, 99); assertEquals(CardLyricSize.MAX, CardLyricSize.read(p))
            CardLyricSize.write(c, 1); assertEquals(CardLyricSize.MIN, CardLyricSize.read(p))
        } finally { p.edit().clear().commit() }
        // on the card: the text shown carries the size, and lyrics with no timing have it in their rows
        val v = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Lyrics(lines, 0, true, size = 24)))
        assertEquals(24, sizes(v.findViewById<TextView>(R.id.widget_card_lyric_a).text)[0].first)
        val step = CardLook.lyricStep(c, CardLook.Body.Lyrics(lines, 1, true, flip = 1, size = 24))
        step.reapply(c, v)
        assertEquals("the next line too", 24, sizes(v.findViewById<TextView>(R.id.widget_card_lyric_b).text)[0].first)
    }

    @Test fun theLyricsFaceShowsTheSongSmallTheLinesAndTheSameButtons() {
        val v = under(CardLook.views(c, song, art(), 47_000, song.durationMs, 0, null, CardLook.Body.Lyrics(lines, 0, true, flip = 1)))
        assertEquals("제목", v.findViewById<TextView>(R.id.widget_card_title).text.toString())
        val flip = v.findViewById<android.widget.ViewFlipper>(R.id.widget_card_lyric_flip)
        assertEquals(View.VISIBLE, flip.visibility); assertEquals(1, flip.displayedChild)
        assertTrue(v.findViewById<TextView>(R.id.widget_card_lyric_b).text.toString().startsWith("첫 줄"))
        assertEquals(View.GONE, v.findViewById<View>(R.id.widget_card_list).visibility)
        assertEquals(View.GONE, v.findViewById<View>(R.id.widget_card_empty).visibility)
        assertEquals("02:03", v.findViewById<TextView>(R.id.widget_card_total).text.toString())
        for (id in intArrayOf(R.id.widget_card_lyrics, R.id.widget_card_prev, R.id.widget_card_toggle, R.id.widget_card_next, R.id.widget_card_queue))
            assertNotNull(v.findViewById<ImageView>(id).drawable)
        // the next line: only the other text view is filled and shown
        val step = CardLook.lyricStep(c, CardLook.Body.Lyrics(lines, 1, true, flip = 0))
        step.reapply(c, v)
        assertEquals(0, flip.displayedChild)
        assertTrue(v.findViewById<TextView>(R.id.widget_card_lyric_a).text.toString().startsWith("둘째 줄"))
        // a line that does not fit fades out at the foot instead of being cut through the middle
        for (id in intArrayOf(R.id.widget_card_lyric_a, R.id.widget_card_lyric_b)) {
            val t = v.findViewById<TextView>(id)
            assertTrue(t.isVerticalFadingEdgeEnabled); assertTrue(t.verticalFadingEdgeLength > 0)
        }
    }

    @Test fun lyricsWithNoTimingAreAListAndNoLyricsAreSaid() {
        val plain = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Lyrics(lines, -1, false)))
        val list = plain.findViewById<android.widget.ListView>(R.id.widget_card_list)
        assertEquals(View.VISIBLE, list.visibility); assertEquals(3, list.adapter.count)
        assertEquals(View.GONE, plain.findViewById<View>(R.id.widget_card_lyric_flip).visibility)
        val none = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Lyrics(emptyList(), -1, false, note = "없음")))
        assertEquals(View.VISIBLE, none.findViewById<View>(R.id.widget_card_empty).visibility)
        assertEquals("없음", none.findViewById<TextView>(R.id.widget_card_empty).text.toString())
        assertEquals(View.GONE, none.findViewById<View>(R.id.widget_card_list).visibility)
    }

    @Test fun theQueueFaceListsTheSongsThatComeNextUnderItsLabel() {
        val rows = (1..40).map { CardLook.QueueRow("곡 $it", "가수 $it") }
        val v = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Queue("계속 재생 · 플리", rows, "없음")))
        assertEquals("계속 재생 · 플리", v.findViewById<TextView>(R.id.widget_card_label).text.toString())
        val list = v.findViewById<android.widget.ListView>(R.id.widget_card_list)
        assertEquals(View.VISIBLE, list.visibility)
        assertEquals("no more rows than a widget should carry", CardLook.QUEUE_ROWS, list.adapter.count)
        val empty = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Queue("계속 재생", emptyList(), "없음")))
        assertEquals("없음", empty.findViewById<TextView>(R.id.widget_card_empty).text.toString())
        assertEquals(View.GONE, empty.findViewById<View>(R.id.widget_card_list).visibility)
    }

    @Test fun theBarHasTheCardsLookAndThePlayersGlyphs() {
        val v = CardLook.bar(c, song, art(), null).apply(c, FrameLayout(c))
        assertEquals("제목", v.findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("가수", v.findViewById<TextView>(R.id.widget_artist).text.toString())
        for (id in intArrayOf(R.id.widget_prev, R.id.widget_toggle, R.id.widget_next, R.id.widget_art, R.id.widget_back))
            assertNotNull(v.findViewById<ImageView>(id).drawable)
        assertNull("no circle behind ▶", v.findViewById<View>(R.id.widget_toggle).background.let { if (it is android.graphics.drawable.ColorDrawable && it.color == 0) null else it })
        assertEquals(c.getString(R.string.widget_pause), v.findViewById<View>(R.id.widget_toggle).contentDescription.toString())
        val none = CardLook.bar(c, WidgetSnapshot(), null, null).apply(c, FrameLayout(c))
        assertEquals(c.getString(R.string.widget_nothing_playing), none.findViewById<TextView>(R.id.widget_title).text.toString())
    }

    // ---- which face, and what it shows from the app's own lyrics and queue

    @Test fun anEndButtonTurnsTheCardToItsFaceAndBackAndTheFaceIsKept() {
        assertEquals(CardMode.LYRICS, CardMode.pressed(CardMode.COVER, CardMode.LYRICS))
        assertEquals(CardMode.COVER, CardMode.pressed(CardMode.LYRICS, CardMode.LYRICS))
        assertEquals(CardMode.QUEUE, CardMode.pressed(CardMode.LYRICS, CardMode.QUEUE))
        assertEquals(CardMode.COVER, CardMode.pressed(CardMode.QUEUE, CardMode.QUEUE))
        val p = c.getSharedPreferences(WidgetSnapshot.PREFS, Context.MODE_PRIVATE)
        p.edit().clear().commit()
        assertEquals(CardMode.COVER, CardMode.read(p))
        CardMode.write(p, CardMode.QUEUE)
        assertEquals(CardMode.QUEUE, CardMode.read(p))
    }

    private fun lyr(synced: Boolean) = com.oneuibook.siren.next.lyrics.Lyrics(listOf(
        com.oneuibook.siren.next.lyrics.Line(if (synced) 0 else -1, text = "作詞: 누군가"),
        com.oneuibook.siren.next.lyrics.Line(if (synced) 10_000 else -1, text = "하나", trans = "one"),
        com.oneuibook.siren.next.lyrics.Line(if (synced) 15_000 else -1, text = " "),
        com.oneuibook.siren.next.lyrics.Line(if (synced) 20_000 else -1, text = "둘")), synced)

    @Test fun theCardsLinesDropCreditAndBlankLinesAndFollowTheSong() {
        val a = CardLines.of(lyr(true), 5_000)
        assertEquals(listOf(CardLook.LyricLine("하나", "one"), CardLook.LyricLine("둘")), a.lines)
        assertEquals("before the first sung line", -1, a.at)
        assertEquals(0, CardLines.of(lyr(true), 12_000).at)
        assertEquals("a blank line between two keeps the one before it", 0, CardLines.of(lyr(true), 16_000).at)
        assertEquals(1, CardLines.of(lyr(true), 25_000).at)
        val plain = CardLines.of(lyr(false), 25_000)
        assertEquals(-1, plain.at); assertTrue(!plain.synced); assertEquals(2, plain.lines.size)
    }

    @Test fun theFacesSayWhatTheAppHas() {
        val found = com.oneuibook.siren.next.lyrics.LyricsFor.Found(lyr(true))
        fun live(l: com.oneuibook.siren.next.lyrics.LyricsFor?, next: List<com.oneuibook.siren.next.state.Track> = emptyList(), from: String = "") = CardLive(l, 12_000, next, from, 1)
        assertEquals(CardLook.Body.Cover, NowPlayingCard.body(c, CardMode.COVER, song, live(found)))
        assertEquals(CardLook.Body.Lyrics(listOf(CardLook.LyricLine("하나", "one"), CardLook.LyricLine("둘")), 0, true, 1), NowPlayingCard.body(c, CardMode.LYRICS, song, live(found)))
        fun note(l: com.oneuibook.siren.next.lyrics.LyricsFor?, w: WidgetSnapshot = song) = (NowPlayingCard.body(c, CardMode.LYRICS, w, l?.let { live(it) }) as CardLook.Body.Lyrics).note
        assertEquals(c.getString(R.string.lyrics_looking), note(com.oneuibook.siren.next.lyrics.LyricsFor.Looking))
        assertEquals("the launcher's own draw as the app starts", c.getString(R.string.lyrics_looking), note(null))
        assertEquals(c.getString(R.string.lyrics_not_found), note(com.oneuibook.siren.next.lyrics.LyricsFor.None))
        assertEquals(c.getString(R.string.widget_nothing_playing), note(found, WidgetSnapshot()))
        val t = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId("local:2"), "다음 곡", "다음 가수")
        val q = NowPlayingCard.body(c, CardMode.QUEUE, song, live(null, listOf(t), "플리")) as CardLook.Body.Queue
        assertEquals(c.getString(R.string.continue_playing) + " · 플리", q.label)
        assertEquals(listOf(CardLook.QueueRow("다음 곡", "다음 가수")), q.rows)
        assertEquals(c.getString(R.string.continue_playing), (NowPlayingCard.body(c, CardMode.QUEUE, song, null) as CardLook.Body.Queue).label)
    }
}
