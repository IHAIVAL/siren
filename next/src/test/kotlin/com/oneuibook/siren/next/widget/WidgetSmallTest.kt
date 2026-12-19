package com.oneuibook.siren.next.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import com.oneuibook.siren.next.R
import org.junit.Assert.assertEquals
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
 * Plan B (12-19, the user's pick "크기 + 색 + 모양 전부"): the widget two cells wide. Two rows high and more the cover
 * fills it with the title, ▶/⏸ and ⏭ on it and the played part a band along its foot; one row high the cover and the
 * two buttons on the card's surface.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetSmallTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val song = WidgetSnapshot("spotify:1", "제목", "가수", "앨범", true, "spotify:1", 100_000, from = "spotify", tint = Color.rgb(40, 120, 220))
    private fun art() = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
    private fun shown(rv: android.widget.RemoteViews): View = rv.apply(c, FrameLayout(c))

    @Test fun twoByTwoIsTheCoverFillingItWithTheSongAndTwoButtons() {
        val v = shown(CardLook.square(c, song, art(), null, 50_000))
        assertEquals("제목", v.findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("가수", v.findViewById<TextView>(R.id.widget_artist).text.toString())
        assertEquals(View.VISIBLE, v.findViewById<View>(R.id.widget_from).visibility)
        // the cover fills the widget, darkened at its foot
        val cover = v.findViewById<ImageView>(R.id.widget_art)
        assertEquals(ImageView.ScaleType.CENTER_CROP, cover.scaleType)
        assertEquals(Color.RED, (cover.drawable as android.graphics.drawable.BitmapDrawable).bitmap.getPixel(128, 128))
        assertNotNull(v.findViewById<View>(R.id.widget_square_shade))
        // ▶/⏸ and ⏭; no ⏮, no time
        assertNotNull((v.findViewById<ImageView>(R.id.widget_toggle)).drawable)
        assertNotNull((v.findViewById<ImageView>(R.id.widget_next)).drawable)
        assertNull(v.findViewById<View>(R.id.widget_prev))
        assertNull(v.findViewById<View>(R.id.widget_left))
        // the played part: a band along the foot, in the cover's colour
        val band = v.findViewById<ProgressBar>(R.id.widget_played)
        assertEquals(500, band.progress)
        assertTrue(band.layoutParams.height < 8 * c.resources.displayMetrics.density)
        assertEquals(CardLook.bandInk(song.tint), band.progressTintList!!.defaultColor)
        assertTrue("the band shows on the cover", Color.alpha(CardLook.bandInk(song.tint)) > Color.alpha(CardLook.playedInk(song.tint)))
        // no song: asks to open the app
        val none = shown(CardLook.square(c, WidgetSnapshot(), null, null))
        assertEquals(c.getString(R.string.widget_nothing_playing), none.findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals(0, none.findViewById<ProgressBar>(R.id.widget_played).progress)
    }

    @Test fun twoByOneIsTheCoverAndTwoButtonsOnTheCardsSurface() {
        val v = shown(CardLook.mini(c, song, art(), null, 25_000))
        assertNotNull(v.findViewById<ImageView>(R.id.widget_art).drawable)
        assertNotNull(v.findViewById<ImageView>(R.id.widget_back).drawable)
        assertNotNull(v.findViewById<ImageView>(R.id.widget_toggle).drawable)
        assertNotNull(v.findViewById<ImageView>(R.id.widget_next).drawable)
        assertNull(v.findViewById<View>(R.id.widget_title))
        assertNull(v.findViewById<View>(R.id.widget_prev))
        assertEquals(250, v.findViewById<ProgressBar>(R.id.widget_played).progress)
        assertEquals("제목, 가수", v.findViewById<View>(R.id.widget_art).contentDescription)
    }

    @Test fun eachLooksPlayedStepIsForItsOwnLayout() {
        for (shape in WidgetShape.entries) {
            val step = CardLook.playedStep(c, shape, 321)
            assertEquals(shape.name, CardLook.layout(shape), step.layoutId)
        }
        val kept = CardLook.square(c, song, art(), null)
        android.widget.RemoteViews::class.java.getMethod("mergeRemoteViews", android.widget.RemoteViews::class.java).invoke(kept, CardLook.playedStep(c, WidgetShape.SQUARE, 321))
        val v = kept.apply(c, FrameLayout(c))
        kept.reapply(c, v)
        assertEquals(321, v.findViewById<ProgressBar>(R.id.widget_played).progress)
    }

    @Test fun theTwoByTwoEntryIsTheSquareAndResizedTheOtherLooks() {
        val m = AppWidgetManager.getInstance(c)
        val id = shadowOf(m).createWidget(NowPlayingCard22::class.java, R.layout.widget_now_playing_square)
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
        val isSquare = { v: View -> v.findViewById<View>(R.id.widget_square_shade) != null }
        val isMini = { v: View -> v.findViewById<View>(R.id.widget_back) != null && v.findViewById<View>(R.id.widget_title) == null }
        val isBar = { v: View -> v.findViewById<View>(R.id.widget_prev) != null && v.findViewById<View>(R.id.widget_line_area) == null }
        assertTrue("put down with no size given: the square", drawn(isSquare))
        assertTrue(id in WidgetShape.placed(c)[WidgetShape.SQUARE])
        sized(130, 57)
        assertTrue("two cells, one row: the mini", drawn(isMini))
        sized(130, 130)
        assertTrue("two cells, two rows: the square", drawn(isSquare))
        sized(300, 57)
        assertTrue("wider: the bar", drawn(isBar))
    }
}
