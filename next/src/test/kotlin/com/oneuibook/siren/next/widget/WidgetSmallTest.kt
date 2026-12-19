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

    @Test fun eachLookHasItsOwnLayout() {
        assertEquals(WidgetShape.entries.size, WidgetShape.entries.map { CardLook.layout(it) }.toSet().size)
        assertEquals(R.layout.widget_now_playing_square, CardLook.square(c, song, art(), null).layoutId)
        assertEquals(R.layout.widget_now_playing_mini, CardLook.mini(c, song, art(), null).layoutId)
    }
}
