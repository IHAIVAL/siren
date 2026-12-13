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
}
