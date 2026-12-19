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
import org.junit.Assert.assertSame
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
        assertTrue("the time left", v.findViewById<Chronometer>(R.id.widget_card_left).text.toString() in setOf("-01:16", "-01:15"))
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
        assertEquals(View.GONE, v.findViewById<View>(R.id.widget_card_left).visibility)
        assertEquals(View.GONE, v.findViewById<View>(R.id.widget_card_small_left).visibility)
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

    @Test fun aWidgetsTapNamesWhatToOpen() {
        assertEquals(WidgetOpen.Target.PLAYER, WidgetOpen.target(WidgetOpen.ACTION_PLAYER))
        assertEquals(WidgetOpen.Target.LYRICS, WidgetOpen.target(WidgetOpen.ACTION_LYRICS))
        assertEquals(WidgetOpen.Target.QUEUE, WidgetOpen.target(WidgetOpen.ACTION_QUEUE))
        assertNull(WidgetOpen.target(android.content.Intent.ACTION_MAIN)); assertNull(WidgetOpen.target(null))
    }

    /**
     * Plan C (12-19): every widget button is a broadcast to the app's own receiver only, sent in the foreground's queue
     * (a press while the app's process is not running did not wait behind the background broadcasts).
     */
    @Test fun theWidgetsButtonsAreSentInTheForegroundsQueueToTheAppsOwnReceiver() {
        for (a in listOf(NowPlayingWidget.ACTION_TOGGLE, NowPlayingWidget.ACTION_NEXT, NowPlayingWidget.ACTION_PREVIOUS,
                NowPlayingWidget.ACTION_LYRICS, NowPlayingWidget.ACTION_QUEUE, NowPlayingWidget.ACTION_ROW)) {
            val pi = NowPlayingWidget.action(c, a, 1)
            val i = org.robolectric.Shadows.shadowOf(pi).savedIntent
            assertTrue(a, org.robolectric.Shadows.shadowOf(pi).isBroadcastIntent)
            assertEquals(a, i.action)
            assertEquals(WidgetActions::class.java.name, i.component?.className)
            assertEquals(c.packageName, i.`package`)
            assertTrue("$a in the foreground's queue", i.flags and android.content.Intent.FLAG_RECEIVER_FOREGROUND != 0)
        }
    }

    // ---- the lyrics and queue faces (user 12-13 18:04 KST: the two end buttons turn the card, they do not open the app)

    private val lines = listOf(CardLook.LyricLine("첫 줄", "first"), CardLook.LyricLine("둘째 줄"), CardLook.LyricLine("셋째 줄", "third"))
    /** [rv] as the launcher holds it: under its host view (a list takes its rows, at first and again, only there). */
    private fun under(rv: android.widget.RemoteViews): View = android.appwidget.AppWidgetHostView(c).let { host -> rv.apply(c, host).also { host.addView(it) } }

    private fun sizes(t: CharSequence) = (t as android.text.Spanned).let { sp -> sp.getSpans(0, sp.length, android.text.style.AbsoluteSizeSpan::class.java).map { it.size to it.dip }.distinct() }
    private fun lyricList(v: View) = v.findViewById<android.widget.ListView>(R.id.widget_card_lyric_list)
    /** The text of a row of the lyrics list as the launcher would draw it. */
    private fun lyricRowView(v: View, i: Int): TextView = lyricList(v).let { it.adapter.getView(i, null, it).findViewById(R.id.widget_card_lyric_row) }
    private fun lyricRow(v: View, i: Int): CharSequence = lyricRowView(v, i).text
    private fun vis(v: View, id: Int) = v.findViewById<View>(id).visibility

    @Test fun aLyricLineIsLargeAndWhiteWhenSungAndSmallAndDimOtherwise() {
        val now = CardLook.lyricLine(lines[0], true) as android.text.Spanned
        assertEquals("첫 줄\nfirst", now.toString())
        fun ink(t: android.text.Spanned, at: Int) = t.getSpans(at, at + 1, android.text.style.ForegroundColorSpan::class.java).single().foregroundColor
        assertEquals(CardLook.INK, ink(now, 0)); assertEquals(CardLook.INK_LYRIC_TRANS, ink(now, now.length - 1))
        assertEquals(1, now.getSpans(0, 1, android.text.style.StyleSpan::class.java).size)
        val other = CardLook.lyricLine(lines[0], false) as android.text.Spanned
        assertEquals(CardLook.INK_LYRIC_NEXT, ink(other, 0)); assertEquals(CardLook.INK_LYRIC_NEXT_TRANS, ink(other, other.length - 1))
        assertEquals(0, other.getSpans(0, 1, android.text.style.StyleSpan::class.java).size)
        assertEquals("a line with no Korean line is itself only", "둘째 줄", CardLook.lyricLine(lines[1], true).toString())
    }

    // (user 12-13 "가사크기 조절좀": the lines were a fixed 17, small on the card)
    @Test fun theLyricLinesAreTheSizeSetAndTheOtherLinesKeepTheirPartOfIt() {
        assertEquals("at 17 they are what they were", listOf(17, 13).map { it to true }, sizes(CardLook.lyricLine(lines[0], true, 17)))
        assertEquals(listOf(14, 12).map { it to true }, sizes(CardLook.lyricLine(lines[0], false, 17)))
        assertEquals(7, CardLook.part(17, CardLook.LYRIC_GAP))
        assertEquals(listOf(28, 21), sizes(CardLook.lyricLine(lines[0], true, 28)).map { it.first })
        assertEquals("with no size given: the default", CardLyricSize.DEFAULT, sizes(CardLook.lyricLine(lines[0], true))[0].first)
        // the size is kept with the card's face, within its ends, and the faces are built with it
        val p = NowPlayingWidget.prefs(c)
        assertEquals(CardLyricSize.DEFAULT, CardLyricSize.read(p))
        try {
            CardLyricSize.write(c, 26); assertEquals(26, CardLyricSize.read(p)); assertEquals(26, CardLyricSize.dp(c))
            val found = com.oneuibook.siren.next.lyrics.LyricsFor.Found(lyr(true))
            assertEquals(26, (NowPlayingCard.body(c, CardMode.LYRICS, song, CardLive(found, 12_000, emptyList(), "")) as CardLook.Body.Lyrics).size)
            CardLyricSize.write(c, 99); assertEquals(CardLyricSize.MAX, CardLyricSize.read(p))
            CardLyricSize.write(c, 1); assertEquals(CardLyricSize.MIN, CardLyricSize.read(p))
        } finally { p.edit().clear().commit() }
        // on the card: the rows carry the size, the next line's too, and the gap between lines grows with it
        val v = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Lyrics(lines, 0, true, size = 24)))
        assertEquals(24, sizes(lyricRow(v, 0))[0].first)
        assertEquals(CardLook.part(24, CardLook.LYRIC_NEXT), sizes(lyricRow(v, 1))[0].first)
        CardLook.lyricStep(c, CardLook.Body.Lyrics(lines, 1, true, size = 24), 1).reapply(c, v)
        assertEquals("the next line too", 24, sizes(lyricRow(v, 1))[0].first)
        fun pad(size: Int) = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Lyrics(lines, 0, true, size = size)))
            .let { card -> lyricRowView(card, 0).paddingTop }
        assertTrue(pad(30) > pad(14))
    }

    // (user 12-13 "가사 띄웅때도 스크롤 되게": all of the song's lines in a list, not only the ones from the sung line on)
    @Test fun theLyricsFaceShowsTheSongSmallAllTheLinesInAListAndTheSameButtons() {
        val v = under(CardLook.views(c, song, art(), 47_000, song.durationMs, 0, null, CardLook.Body.Lyrics(lines, 1, true)))
        assertEquals("제목", v.findViewById<TextView>(R.id.widget_card_small_title).text.toString())
        assertEquals("가수", v.findViewById<TextView>(R.id.widget_card_small_artist).text.toString())
        assertNotNull(v.findViewById<ImageView>(R.id.widget_card_small_art).drawable)
        assertEquals(View.VISIBLE, vis(v, R.id.widget_card_panel)); assertEquals(View.INVISIBLE, vis(v, R.id.widget_card_open))
        assertEquals(View.VISIBLE, vis(v, R.id.widget_card_lyric_list))
        assertEquals(View.INVISIBLE, vis(v, R.id.widget_card_queue_part)); assertEquals(View.INVISIBLE, vis(v, R.id.widget_card_empty))
        assertEquals("the lines already sung are there too", 3, lyricList(v).adapter.count)
        assertEquals("첫 줄\nfirst", lyricRow(v, 0).toString())
        assertEquals("the one sung now is the large one", CardLyricSize.DEFAULT, sizes(lyricRow(v, 1))[0].first)
        assertEquals(CardLook.part(CardLyricSize.DEFAULT, CardLook.LYRIC_NEXT), sizes(lyricRow(v, 0))[0].first)
        assertTrue("a line that does not fit fades out at the foot", lyricList(v).isVerticalFadingEdgeEnabled)
        assertEquals("the time left is in the small song row here", View.VISIBLE, vis(v, R.id.widget_card_small_left))
        for (id in intArrayOf(R.id.widget_card_lyrics, R.id.widget_card_prev, R.id.widget_card_toggle, R.id.widget_card_next, R.id.widget_card_queue))
            assertNotNull(v.findViewById<ImageView>(id).drawable)
        // the next line: the same list, the large line another one
        CardLook.lyricStep(c, CardLook.Body.Lyrics(lines, 2, true), 2).reapply(c, v)
        assertEquals(3, lyricList(v).adapter.count)
        assertEquals(CardLyricSize.DEFAULT, sizes(lyricRow(v, 2))[0].first)
        assertEquals(CardLook.part(CardLyricSize.DEFAULT, CardLook.LYRIC_NEXT), sizes(lyricRow(v, 1))[0].first)
        // a very long song: no more rows than a widget should carry
        val long = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Lyrics((1..400).map { CardLook.LyricLine("줄 $it") }, 0, true)))
        assertEquals(CardLook.LYRIC_ROWS, lyricList(long).adapter.count)
    }

    @Test fun lyricsWithNoTimingHaveNoLargeLineAndNoLyricsAreSaid() {
        val plain = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Lyrics(lines, -1, false)))
        assertEquals(View.VISIBLE, vis(plain, R.id.widget_card_lyric_list)); assertEquals(3, lyricList(plain).adapter.count)
        for (i in 0..2) assertEquals(CardLook.part(CardLyricSize.DEFAULT, CardLook.LYRIC_NEXT), sizes(lyricRow(plain, i))[0].first)
        val none = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Lyrics(emptyList(), -1, false, note = "없음")))
        assertEquals(View.VISIBLE, vis(none, R.id.widget_card_empty))
        assertEquals("없음", none.findViewById<TextView>(R.id.widget_card_empty).text.toString())
        assertEquals(View.INVISIBLE, vis(none, R.id.widget_card_lyric_list)); assertEquals(View.INVISIBLE, vis(none, R.id.widget_card_queue_part))
    }

    // (the list can only be told "bring this row into view": the row asked for is some lines after the sung one)
    @Test fun theLyricsListIsBroughtToAFewLinesAfterTheOneSungNow() {
        // a tall card at the default size, lines with Korean lines: room for four or more, one sung line stays over it
        val tall = CardLook.ahead(400, 20, true)
        assertTrue("tall $tall", tall >= 2)
        assertTrue("fewer lines fit when they are larger", CardLook.ahead(400, 32, true) < tall)
        assertTrue("more fit without Korean lines", CardLook.ahead(400, 20, false) > tall)
        assertEquals("a card with room for one line: the sung line itself", 0, CardLook.ahead(200, 32, true))
        assertEquals("height not known: room for four", 2, CardLook.ahead(0, 20, true))
        val many = (1..50).map { CardLook.LyricLine("줄 $it", "line $it") }
        assertEquals(10 + tall, CardLook.scrollTo(CardLook.Body.Lyrics(many, 10, true), 400))
        assertEquals("never past the last line", 49, CardLook.scrollTo(CardLook.Body.Lyrics(many, 49, true), 400))
        assertEquals("before the first line: the top", 0, CardLook.scrollTo(CardLook.Body.Lyrics(many, -1, true), 400))
        assertEquals("no timing: the top", 0, CardLook.scrollTo(CardLook.Body.Lyrics(many, -1, false), 400))
        assertEquals(-1, CardLook.scrollTo(CardLook.Body.Lyrics(emptyList(), -1, false, note = "없음"), 400))
    }

    /** What a card's views tell its views to DO or be, by the name of the view's method (a RemoteViews' reflection actions). */
    private fun told(rv: android.widget.RemoteViews): List<String> {
        val actions = android.widget.RemoteViews::class.java.getDeclaredField("mActions").apply { isAccessible = true }.get(rv) as? List<*>
        // (the method's name is a field of the action, named differently from one Android to the next; an action that
        // is not a method call by name is told by its class, as the flippers' next / previous are)
        return actions.orEmpty().filterNotNull().map { a ->
            generateSequence<Class<*>>(a.javaClass) { it.superclass }.firstNotNullOfOrNull { k ->
                listOf("mMethodName", "methodName").firstNotNullOfOrNull { n -> runCatching { k.getDeclaredField(n).apply { isAccessible = true }.get(a) as? String }.getOrNull() }
            } ?: a.javaClass.simpleName
        }
    }
    /** [kept] as the launcher is handed it after the small update [step]: the system adds the step to the last whole drawing. */
    private fun handedWith(kept: android.widget.RemoteViews, step: android.widget.RemoteViews): android.widget.RemoteViews =
        kept.also { android.widget.RemoteViews::class.java.getMethod("mergeRemoteViews", android.widget.RemoteViews::class.java).invoke(it, step) }
    private val doing = setOf("setDisplayedChild", "showNext", "showPrevious", "ViewContentNavigation", "smoothScrollToPosition", "smoothScrollByOffset")

    // (user 12-13, a recording of the faces cutting over, "전환 애니메이션도"; then on 2.8.6 a recording of the card going
    // and coming back every second, "야 그냥 자꾸 깜빡인다고": the card's flipper was told to turn to the new face, the
    // launcher is handed the card's whole last drawing again with every played-part step, and a flipper told to show
    // the face it shows runs that face's coming in again)
    @Test fun aFaceFadesInByItselfAndACardHandedOverAgainDoesNothingAgain() {
        val cover = CardLook.Body.Cover
        val lyr = CardLook.Body.Lyrics(lines, 0, true)
        val queue = CardLook.Body.Queue("계속 재생", listOf(CardLook.QueueRow("곡", "가수")), "없음")
        assertEquals(CardLook.Shown(CardLook.FACE_COVER, -1), CardLook.shown(cover))
        assertEquals(CardLook.Shown(CardLook.FACE_PANEL, CardLook.PART_LYRICS), CardLook.shown(lyr))
        assertEquals(CardLook.Shown(CardLook.FACE_PANEL, CardLook.PART_QUEUE), CardLook.shown(queue))
        assertEquals(CardLook.Shown(CardLook.FACE_PANEL, CardLook.PART_NOTE), CardLook.shown(CardLook.Body.Lyrics(emptyList(), -1, false, note = "없음")))
        fun card(b: CardLook.Body, scrollTo: Int = -1) = CardLook.views(c, song, art(), 0, song.durationMs, 0, null, b, scrollTo)
        val v = under(card(cover))
        // the frames animate a face's coming and going themselves, from its visibility alone; no flipper to be told
        for (id in FACES_AND_PARTS) {
            val frame = v.findViewById<View>(id).parent as android.view.ViewGroup
            assertNotNull(frame.layoutTransition)
            assertTrue(frame !is android.widget.ViewAnimator)
        }
        assertEquals(View.VISIBLE, vis(v, R.id.widget_card_open)); assertEquals(View.INVISIBLE, vis(v, R.id.widget_card_panel))
        // the lyrics button: the panel in place of the cover, the lyrics already in it
        card(lyr).reapply(c, v)
        assertEquals(View.VISIBLE, vis(v, R.id.widget_card_panel)); assertEquals(View.INVISIBLE, vis(v, R.id.widget_card_open))
        assertEquals(View.VISIBLE, vis(v, R.id.widget_card_lyric_list)); assertEquals(3, lyricList(v).adapter.count)
        // lyrics to the songs that come next: the panel stays, the list in place of the lyrics
        card(queue).reapply(c, v)
        assertEquals(View.VISIBLE, vis(v, R.id.widget_card_panel))
        assertEquals(View.VISIBLE, vis(v, R.id.widget_card_queue_part)); assertEquals(View.INVISIBLE, vis(v, R.id.widget_card_lyric_list))
        // back to the cover
        card(cover).reapply(c, v)
        assertEquals(View.VISIBLE, vis(v, R.id.widget_card_open)); assertEquals(View.INVISIBLE, vis(v, R.id.widget_card_panel))
        // a card the launcher builds anew is simply what it is
        val fresh = under(card(queue))
        assertEquals(View.VISIBLE, vis(fresh, R.id.widget_card_panel)); assertEquals(View.VISIBLE, vis(fresh, R.id.widget_card_queue_part))

        // Nothing a card's drawing says is something DONE: every face, and the bar, with the played part's step added
        // as the launcher gets it, only sets what its views are.
        for (b in listOf(cover, lyr, queue, CardLook.Body.Lyrics(emptyList(), -1, false, note = "없음"))) {
            val handed = handedWith(card(b), CardLook.playedStep(c, true, 500))
            val names = told(handed)
            assertTrue("the names are read: $names", "setVisibility" in names || "setText" in names)
            assertEquals("$b", emptyList<String>(), names.filter { it in doing })
            // handed over twice more, the card stays as it is and nothing is set going on its faces
            val again = under(card(b))
            handed.reapply(c, again); handed.reapply(c, again)
            val to = CardLook.shown(b)
            assertEquals(if (to.face == CardLook.FACE_COVER) View.VISIBLE else View.INVISIBLE, vis(again, R.id.widget_card_open))
            assertEquals(if (to.face == CardLook.FACE_PANEL) View.VISIBLE else View.INVISIBLE, vis(again, R.id.widget_card_panel))
            for (id in FACES_AND_PARTS) assertNull(again.findViewById<View>(id).animation)
            assertEquals(500, again.findViewById<android.widget.ProgressBar>(R.id.widget_card_played).progress)
        }
        assertEquals(emptyList<String>(), told(handedWith(CardLook.bar(c, song, art(), null), CardLook.playedStep(c, false, 500))).filter { it in doing })
        // On a card in a window: another face sets the frame's own transition going; the same card handed over
        // again, as with every played-part step, sets nothing going.
        val act = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val host = android.appwidget.AppWidgetHostView(act)
        act.setContentView(host)
        val live = card(cover).apply(act, host).also { host.addView(it) }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val frame = live.findViewById<View>(R.id.widget_card_panel).parent as android.view.ViewGroup
        val toLyrics = handedWith(card(lyr), CardLook.playedStep(c, true, 100))
        toLyrics.reapply(act, live)
        assertTrue("the lyrics face comes in by the frame's transition", frame.layoutTransition.isRunning)
        org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue("and it ends", !frame.layoutTransition.isRunning)
        assertEquals(1f, live.findViewById<View>(R.id.widget_card_panel).alpha, 0f)
        for (per in intArrayOf(200, 300)) {
            handedWith(toLyrics, CardLook.playedStep(c, true, per)).reapply(act, live)
            assertTrue("handed over again: nothing moves", !frame.layoutTransition.isRunning)
            assertEquals(1f, live.findViewById<View>(R.id.widget_card_panel).alpha, 0f)
        }
        // The one thing done: the lyrics list brought to a line, only when asked for (the list's own step, and a card
        // whose lyrics come up). The widget draws the card again without it soon after (NowPlayingWidget.SETTLE_MS),
        // so it is not done again with every later step: the list stays where the user's finger left it.
        assertEquals(listOf("smoothScrollToPosition"), told(card(lyr, 2)).filter { it in doing })
        assertEquals(listOf("smoothScrollToPosition"), told(CardLook.lyricStep(c, lyr, 2)).filter { it in doing })
        assertEquals(emptyList<String>(), told(CardLook.lyricStep(c, lyr, -1)).filter { it in doing })
        assertTrue(NowPlayingWidget.SETTLE_MS in 300..1500)
    }

    private val FACES_AND_PARTS = intArrayOf(R.id.widget_card_open, R.id.widget_card_panel,
        R.id.widget_card_lyric_list, R.id.widget_card_queue_part, R.id.widget_card_empty)

    /** One of a frame transition's own maps, read by name (LayoutTransition keeps them private). */
    private fun animations(t: android.animation.LayoutTransition, name: String): Map<*, *> =
        android.animation.LayoutTransition::class.java.getDeclaredField(name).apply { isAccessible = true }.get(t) as Map<*, *>
    /** The size-and-place animations a frame's transition has set up, on the frame's children and on every view above it. */
    private fun layoutMoves(t: android.animation.LayoutTransition): Int =
        listOf("pendingAnimations", "currentChangingAnimations", "layoutChangeListenerMap").sumOf { animations(t, it).size }

    // (2.8.7, user 12-14 01:13 KST, a recording of the card on the home screen, "이건 또 새로운 지랄이군" / "버튼 누르면
    // 홈 페이지를 밀어내잖아": each tap of an end button slid the whole home page aside and back for about a second. A face
    // hidden as GONE is a change of layout to its frame's transition, which then animates the place and scroll of every
    // view ABOVE the card too, up to the launcher's own page. Hidden as INVISIBLE, only the face's own fade runs.
    // The same recording: lyrics to cover, the cover popped in at once and the lyrics went on fading out OVER it; cover
    // to the list, the cover went at once and the card stood empty until the list faded in. Both faces were in one
    // animating frame, and its transition cuts the other child's fade short as soon as one comes while another goes.)
    @Test fun aTurnFadesOnlyTheFacesOneAfterTheOtherAndMovesNothingAroundTheCard() {
        val cover = CardLook.Body.Cover
        val lyr = CardLook.Body.Lyrics(lines, 0, true)
        val queue = CardLook.Body.Queue("계속 재생", listOf(CardLook.QueueRow("곡", "가수")), "없음")
        val note = CardLook.Body.Lyrics(emptyList(), -1, false, note = "없음")
        fun card(b: CardLook.Body) = CardLook.views(c, song, art(), 0, song.durationMs, 0, null, b)
        // the face (or, inside the panel, the part) that goes, and the one that comes
        val turns = listOf(
            Triple(cover, lyr, R.id.widget_card_open to R.id.widget_card_panel),
            Triple(lyr, cover, R.id.widget_card_panel to R.id.widget_card_open),
            Triple(cover, queue, R.id.widget_card_open to R.id.widget_card_panel),
            Triple(queue, cover, R.id.widget_card_panel to R.id.widget_card_open),
            Triple(lyr, queue, R.id.widget_card_lyric_list to R.id.widget_card_queue_part),
            Triple(queue, lyr, R.id.widget_card_queue_part to R.id.widget_card_lyric_list),
            Triple(lyr, note, R.id.widget_card_lyric_list to R.id.widget_card_empty))
        // each face and each part is alone in the frame that fades it, and a hidden one keeps its place (never GONE,
        // in the layout as drawn first too)
        for (b in listOf(cover, lyr, queue, note)) under(card(b)).let { v -> for (id in FACES_AND_PARTS) {
            val view = v.findViewById<View>(id)
            assertEquals(1, (view.parent as android.view.ViewGroup).childCount)
            assertTrue("$b: ${c.resources.getResourceEntryName(id)}", view.visibility != View.GONE)
        } }
        val act = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        for ((from, to, ids) in turns) {
            val (goes, comes) = ids
            // the card on a page, as on the launcher's home screen
            val page = FrameLayout(act)
            val host = android.appwidget.AppWidgetHostView(act)
            act.setContentView(page); page.addView(host)
            val live = card(from).apply(act, host).also { host.addView(it) }
            org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
            val old = live.findViewById<View>(goes); val new = live.findViewById<View>(comes)
            val frames = listOf(old.parent, new.parent).map { (it as android.view.ViewGroup).layoutTransition }
            assertEquals(View.VISIBLE, old.visibility); assertEquals(View.INVISIBLE, new.visibility)
            card(to).reapply(act, live)
            val turn = "${from::class.simpleName} → ${to::class.simpleName}"
            assertEquals(View.INVISIBLE, old.visibility); assertEquals(View.VISIBLE, new.visibility)
            assertEquals("$turn: nothing but the fades, nothing moved above the card", 0, frames.sumOf { layoutMoves(it) })
            // the old face fades out (its fade is not cut short: the card is not left empty), and the new one does not
            // pop in over it: its fade is still to come, waiting until the old one has gone
            val (goesBy, comesBy) = frames
            assertTrue("$turn: the old face fades out", old in animations(goesBy, "currentDisappearingAnimations"))
            assertTrue("$turn: the new face fades in", new in animations(comesBy, "currentAppearingAnimations"))
            assertEquals("$turn: the new face does not pop in", 0f, new.alpha, 0f)
            assertTrue("$turn: and only once the old one is out",
                comesBy.getStartDelay(android.animation.LayoutTransition.APPEARING) >= goesBy.getDuration(android.animation.LayoutTransition.DISAPPEARING))
            // (the fades' frames are not stepped through here: Robolectric ends a layout transition's animators on
            // their first frame, so the alphas in between cannot be read)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(2, java.util.concurrent.TimeUnit.SECONDS)
            assertEquals(1f, new.alpha, 0f)
            assertTrue(frames.none { it.isRunning })
            assertEquals(0, page.scrollX); assertEquals(0, host.left)
        }
    }


    @Test fun theQueueFaceListsTheSongsThatComeNextUnderItsLabel() {
        val rows = (1..40).map { CardLook.QueueRow("곡 $it", "가수 $it") }
        val v = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Queue("계속 재생 · 플리", rows, "없음")))
        assertEquals("계속 재생 · 플리", v.findViewById<TextView>(R.id.widget_card_label).text.toString())
        val list = v.findViewById<android.widget.ListView>(R.id.widget_card_list)
        assertEquals(View.VISIBLE, vis(v, R.id.widget_card_queue_part)); assertEquals(View.INVISIBLE, vis(v, R.id.widget_card_lyric_list))
        assertEquals("no more rows than a widget should carry", CardLook.QUEUE_ROWS, list.adapter.count)
        val empty = under(CardLook.views(c, song, art(), 0, song.durationMs, 0, null, CardLook.Body.Queue("계속 재생", emptyList(), "없음")))
        assertEquals("없음", empty.findViewById<TextView>(R.id.widget_card_empty).text.toString())
        assertEquals(View.INVISIBLE, vis(empty, R.id.widget_card_queue_part)); assertEquals(View.VISIBLE, vis(empty, R.id.widget_card_empty))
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

    // (user 12-13 20:41 KST "위젯 가사 싱크 이상해": 金字塔 - Masterpiece, 5:31, with lyrics of a shorter version; the page
    // showed 僕が心を亡くす… while the card showed 世界をちょっと傾けた夜でも, two lines later)
    @Test fun theCardsLineIsThePagesLineWhenTheLyricsAreAnotherVersions() {
        fun line(at: Long, t: String) = com.oneuibook.siren.next.lyrics.Line(at, text = t)
        // lyrics of a recording 20 s shorter than the song playing: the page moves them 10 s later
        val raw = com.oneuibook.siren.next.lyrics.Lyrics(listOf(line(100_000, "하나"), line(104_000, "둘"), line(108_000, "셋"), line(112_000, "넷")), true, srcDurationMs = 311_000)
        val track = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId("spotify:1"), "제목", "가수", durationMs = 331_000)
        val s = com.oneuibook.siren.next.state.PlayerState(track = track)
        val page = com.oneuibook.siren.next.lyrics.LyricsBorrow.forTrack(raw, track.title, track.durationMs, -1, null, 0f)!!
        assertEquals("the page times them 10 s later", 110_000L, page.lines[0].startMs)
        val shownAs = { st: com.oneuibook.siren.next.state.PlayerState, r: com.oneuibook.siren.next.lyrics.Lyrics ->
            com.oneuibook.siren.next.lyrics.LyricsBorrow.forTrack(r, st.track?.title, st.track?.durationMs ?: 0L, -1, null, 0f) ?: r }
        val found = NowPlayingWidget.cardLyrics(s, com.oneuibook.siren.next.lyrics.LyricsFor.Found(raw), shownAs)
        val pos = 111_000L
        val card = NowPlayingCard.body(c, CardMode.LYRICS, song, CardLive(found, pos, emptyList(), "")) as CardLook.Body.Lyrics
        assertEquals("the page's line", page.lineAt(pos), card.at); assertEquals(0, card.at)
        assertEquals("as found they would be two lines ahead", 2, raw.lineAt(pos))
        // lyrics of the same recording stay the very same object, and what is not lyrics passes through
        val same = com.oneuibook.siren.next.lyrics.LyricsFor.Found(raw.copy(srcDurationMs = 331_000))
        assertTrue(NowPlayingWidget.cardLyrics(s, same, shownAs) === same)
        assertEquals(com.oneuibook.siren.next.lyrics.LyricsFor.Looking, NowPlayingWidget.cardLyrics(s, com.oneuibook.siren.next.lyrics.LyricsFor.Looking, shownAs))
        assertEquals(null, NowPlayingWidget.cardLyrics(s, null, shownAs))
    }

    // (user 12-13 "위젯에서도 지금 재생소스 보이게")
    @Test fun theWidgetsShowWhereTheSongPlaysFrom() {
        fun state(id: String, remote: Boolean = false) = com.oneuibook.siren.next.state.PlayerState(
            track = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId(id), "제목", "가수"),
            output = if (remote) com.oneuibook.siren.next.state.OutputDevice("x", "거실", com.oneuibook.siren.next.state.OutputDevice.Kind.CONNECT) else com.oneuibook.siren.next.state.OutputDevice.THIS_PHONE)
        fun from(id: String, remote: Boolean = false, standIn: (String) -> Boolean = { false }) = WidgetSnapshot.of(state(id, remote), WidgetSnapshot(), standIn).from
        assertEquals("spotify", from("spotify:1")); assertEquals("ytm", from("ytm:abc")); assertEquals("local", from("local:7"))
        assertEquals("a fallback's stand-in says so", WidgetSnapshot.FROM_FALLBACK, from("ytm:abc") { it == "abc" })
        assertEquals("a Spotify song is not asked", "spotify", from("spotify:1") { true })
        assertEquals("another device's Spotify song is Spotify's", "spotify", from("spotify:1", remote = true))
        // kept with the song, so the launcher's own draw has it
        val p = NowPlayingWidget.prefs(c)
        try { song.copy(from = "ytm").write(p); assertEquals("ytm", WidgetSnapshot.read(p).from) } finally { p.edit().clear().commit() }
        // the names are the app's own
        assertEquals(c.getString(R.string.nav_source_spotify), CardLook.fromName(c, "spotify"))
        assertEquals(c.getString(R.string.playing_from_fallback), CardLook.fromName(c, WidgetSnapshot.FROM_FALLBACK))
        assertEquals(c.getString(R.string.nav_source_local), CardLook.fromName(c, "local")); assertEquals("", CardLook.fromName(c, ""))
        // the mark is the plateau's: the service's colour, round, its glyph in the middle
        val mark = CardLook.fromMark("spotify", 40)!!
        assertEquals(0xFF1ED760.toInt(), mark.getPixel(20, 3)); assertEquals("round", 0, Color.alpha(mark.getPixel(1, 1)))
        assertEquals(0xFFFF0033.toInt(), CardLook.fromMark(WidgetSnapshot.FROM_FALLBACK, 40)!!.getPixel(20, 3))
        assertEquals(null, CardLook.fromMark("", 40))
        // before the artist: under the cover and in the small song row, and on the bar; nothing when it is not known
        for (body in listOf(CardLook.Body.Cover, CardLook.Body.Lyrics(lines, 0, true))) {
            val v = under(CardLook.views(c, song.copy(from = "ytm"), art(), 0, song.durationMs, 0, null, body))
            for (id in intArrayOf(R.id.widget_card_from, R.id.widget_card_small_from)) {
                assertEquals(View.VISIBLE, vis(v, id)); assertNotNull(v.findViewById<ImageView>(id).drawable)
                assertEquals(c.getString(R.string.nav_source_ytm), v.findViewById<View>(id).contentDescription.toString())
            }
        }
        assertEquals(View.GONE, vis(shown(song, art()), R.id.widget_card_from)); assertEquals(View.GONE, vis(shown(song, art()), R.id.widget_card_small_from))
        assertEquals("no song, no source", View.GONE, vis(shown(WidgetSnapshot(from = "spotify"), null), R.id.widget_card_from))
        val bar = CardLook.bar(c, song.copy(from = "local"), art(), null).apply(c, FrameLayout(c))
        assertEquals(View.VISIBLE, vis(bar, R.id.widget_from)); assertNotNull(bar.findViewById<ImageView>(R.id.widget_from).drawable)
        assertEquals(c.getString(R.string.nav_source_local), bar.findViewById<View>(R.id.widget_from).contentDescription.toString())
        assertEquals(View.GONE, vis(CardLook.bar(c, song, art(), null).apply(c, FrameLayout(c)), R.id.widget_from))
    }

    // (user 12-13 "내가 준 레퍼런스 위젯은 우리 하단바 동작처럼 앨범색 채우기로 재생 시간 보여줌")
    @Test fun thePlayedPartFillsTheWidgetInTheCoversColour() {
        assertEquals(0, CardLook.played(0, 200_000)); assertEquals(500, CardLook.played(100_000, 200_000))
        assertEquals(CardLook.PLAYED_MAX, CardLook.played(300_000, 200_000)); assertEquals("no length, no fill", 0, CardLook.played(5_000, 0))
        // the colour: the cover's hue, seen on the dark card (never darker than this), let through in part
        val dark = CardLook.playedInk(0xFF101820.toInt())
        val hsv = FloatArray(3); Color.colorToHSV(dark, hsv)
        assertTrue("light enough ${hsv[2]}", hsv[2] >= 0.6f); assertEquals((CardLook.PLAYED_SHOW * 255).toInt(), Color.alpha(dark))
        val red = FloatArray(3); Color.colorToHSV(CardLook.playedInk(0xFFE02020.toInt()), red)
        assertTrue("the cover's hue ${red[0]}", red[0] < 10f || red[0] > 350f)
        assertTrue("no colour known: a faint wash", Color.alpha(CardLook.playedInk(0)) in 1..80)
        // on the card and the bar: as far as the song is, in that colour; nothing with no song
        val w = song.copy(tint = 0xFFE02020.toInt())
        val v = shown(w, art(), 61_500)
        val fill = v.findViewById<android.widget.ProgressBar>(R.id.widget_card_played)
        assertEquals(CardLook.PLAYED_MAX, fill.max); assertEquals(500, fill.progress)
        assertEquals(CardLook.playedInk(w.tint), fill.progressTintList!!.defaultColor)
        val bar = CardLook.bar(c, w, art(), null, 30_750).apply(c, FrameLayout(c))
        assertEquals(250, bar.findViewById<android.widget.ProgressBar>(R.id.widget_played).progress)
        assertEquals(0, shown(WidgetSnapshot(), null).findViewById<android.widget.ProgressBar>(R.id.widget_card_played).progress)
        // as the song goes only the fill is sent
        CardLook.playedStep(c, true, 700).reapply(c, v); assertEquals(700, fill.progress)
        CardLook.playedStep(c, false, 300).reapply(c, bar); assertEquals(300, bar.findViewById<android.widget.ProgressBar>(R.id.widget_played).progress)
        // the colour comes with the song and is kept with it
        val s = com.oneuibook.siren.next.state.PlayerState(
            track = com.oneuibook.siren.next.state.Track(com.oneuibook.siren.next.state.TrackId("spotify:1"), "제목", "가수"),
            palette = com.oneuibook.siren.next.state.Palette(0xFF000000.toInt(), listOf(0xFF336699.toInt(), 0xFF112233.toInt())))
        assertEquals(0xFF336699.toInt(), WidgetSnapshot.of(s, WidgetSnapshot()).tint)
        val p = NowPlayingWidget.prefs(c)
        try { w.write(p); assertEquals(w.tint, WidgetSnapshot.read(p).tint) } finally { p.edit().clear().commit() }
    }

    // (user 12-13 "남은 시간 지금 재생시간 위치 좀 어색한데", "그냥 남은 시간만 어디 한쪽에 표기하는게", then "시간 아티스트 줄로")
    /**
     * Plan C (12-19): the played part is moved on as often as the widest widget shows a new pixel of it, 1 to 5 s, and
     * a step that fills no new pixel is not sent (was: every second, whatever the song's length or the widget's width).
     */
    @Test fun thePlayedPartMovesAsOftenAsItsWidgetShowsANewPixelOneToFiveSeconds() {
        // a 4-minute song on a 1000 px widget: a pixel each 240 ms, so each second as before
        assertEquals(1000L, CardLook.playedTickMs(240_000, 1000))
        // a 10-minute song on a 300 px widget: a pixel each 2 s
        assertEquals(2000L, CardLook.playedTickMs(600_000, 300))
        // a 40-minute mix on a small widget: never longer than 5 s
        assertEquals(5000L, CardLook.playedTickMs(2_400_000, 250))
        // nothing known: each second
        assertEquals(1000L, CardLook.playedTickMs(0, 500))
        assertEquals(1000L, CardLook.playedTickMs(200_000, 0))
        // the pixels filled: on 300 px, 1/1000 more is the same pixel; 1/300 more is the next
        assertEquals(CardLook.playedPx(500, 300), CardLook.playedPx(501, 300))
        assertEquals(CardLook.playedPx(500, 300) + 1, CardLook.playedPx(500 + CardLook.PLAYED_MAX / 300 + 1, 300))
        assertEquals(300, CardLook.playedPx(CardLook.PLAYED_MAX, 300))
        // width not known: each step of the fill counts
        assertEquals(501, CardLook.playedPx(501, 0))
    }

    @Test fun onlyTheTimeLeftIsWrittenAtTheEndOfTheArtistsLineCountingDown() {
        val now = android.os.SystemClock.elapsedRealtime()
        fun card(w: WidgetSnapshot, pos: Long, dur: Long = w.durationMs) = CardLook.views(c, w, art(), pos, dur, now, null).apply(c, FrameLayout(c))
        fun left(w: WidgetSnapshot, pos: Long, dur: Long = w.durationMs) = card(w, pos, dur).findViewById<Chronometer>(R.id.widget_card_left)
        val v = card(song, 47_000)
        for (id in intArrayOf(R.id.widget_card_left, R.id.widget_card_small_left)) {
            val t = v.findViewById<Chronometer>(id)
            assertTrue(t.isCountDown); assertEquals("it ends when the song does", now + 76_000, t.base)
            assertEquals(CardLook.LEFT_FORMAT, t.format); assertEquals("-01:16", t.text.toString())
        }
        // on the cover face: the artist's line, at its right end, the artist still in the middle of the card
        val t = v.findViewById<Chronometer>(R.id.widget_card_left)
        val line = t.parent as android.view.ViewGroup
        val artist = v.findViewById<View>(R.id.widget_card_artist).parent as View
        assertSame("the artist's line", line, artist.parent)
        assertEquals(android.view.Gravity.END or android.view.Gravity.CENTER_VERTICAL, (t.layoutParams as FrameLayout.LayoutParams).gravity)
        assertEquals("the same room on both sides of the artist", artist.paddingStart, artist.paddingEnd)
        assertTrue(artist.paddingEnd > 0)
        // in the small song row: after the artist, on its line
        val small = v.findViewById<Chronometer>(R.id.widget_card_small_left)
        val row = small.parent as android.view.ViewGroup
        assertSame(row, v.findViewById<View>(R.id.widget_card_small_artist).parent)
        assertSame("last on the line", small, row.getChildAt(row.childCount - 1))
        assertEquals("a paused card fresh from its layout says it the same way", "-01:16", left(song.copy(playing = false), 47_000).text.toString())
        assertEquals("past the end: none left", now, left(song, 500_000).base)
        assertEquals("no length known: nothing written", View.GONE, left(song, 10_000, 0).visibility)
        // nothing else names a time: the song's place is the surface's fill
        fun texts(x: View): List<String> = if (x is android.view.ViewGroup) (0 until x.childCount).flatMap { texts(x.getChildAt(it)) } else listOfNotNull((x as? TextView)?.text?.toString())
        assertEquals("one on each face", 2, texts(v).count { Regex("-?\\d{1,2}:\\d{2}").matches(it) })
    }

    @Test fun theFacesSayWhatTheAppHas() {
        val found = com.oneuibook.siren.next.lyrics.LyricsFor.Found(lyr(true))
        fun live(l: com.oneuibook.siren.next.lyrics.LyricsFor?, next: List<com.oneuibook.siren.next.state.Track> = emptyList(), from: String = "") = CardLive(l, 12_000, next, from)
        assertEquals(CardLook.Body.Cover, NowPlayingCard.body(c, CardMode.COVER, song, live(found)))
        assertEquals(CardLook.Body.Lyrics(listOf(CardLook.LyricLine("하나", "one"), CardLook.LyricLine("둘")), 0, true), NowPlayingCard.body(c, CardMode.LYRICS, song, live(found)))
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
