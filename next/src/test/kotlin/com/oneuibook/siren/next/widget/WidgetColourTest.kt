package com.oneuibook.siren.next.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.widget.FrameLayout
import android.widget.TextView
import com.oneuibook.siren.next.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/**
 * Plan G (12-19, user "색도 고려해", the approved picture widget-plan/2_colors.jpg): the widget's surface dark (as before),
 * the cover's colour, light, the phone's colours or the user's own; how much of it shows; the dimmed cover on or off; the
 * words and glyphs white or dark, whichever reads at 4.5:1 or better.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetColourTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val covers = listOf(0, Color.rgb(250, 240, 200), Color.rgb(20, 20, 24), Color.rgb(230, 40, 60), Color.rgb(40, 120, 220), Color.rgb(250, 220, 40), Color.rgb(120, 200, 120))
    private val systems = listOf(Color.rgb(36, 40, 60), Color.rgb(226, 230, 250))
    private val customs = listOf(WidgetStyle.DEFAULT_CUSTOM, Color.WHITE, Color.BLACK, Color.rgb(255, 210, 0), Color.rgb(128, 128, 128), Color.rgb(0, 160, 160))

    @Test fun theLookBefore1219IsKeptUntilAnythingIsChanged() {
        assertSame(WidgetLook.DEFAULT, WidgetLook.of(WidgetStyle(), Color.RED, Color.BLUE, Color.WHITE))
        assertEquals(CardLook.BASE, WidgetLook.DEFAULT.surface)
        assertEquals(Ink.WHITE, WidgetLook.DEFAULT.ink)
        // (the default ink is the layouts' own colours)
        assertEquals(c.getColor(R.color.widget_card_text), Ink.WHITE.text)
        assertEquals(c.getColor(R.color.widget_card_text_dim), Ink.WHITE.dim)
        assertEquals(c.getColor(R.color.widget_card_text_faint), Ink.WHITE.faint)
        assertEquals(CardLook.INK_SIDE, Ink.WHITE.side)
        assertEquals(CardLook.INK_LYRIC_NEXT, Ink.WHITE.lyricNext)
        assertEquals(CardLook.INK_LYRIC_TRANS, Ink.WHITE.lyricTrans)
        assertEquals(CardLook.INK_LYRIC_NEXT_TRANS, Ink.WHITE.lyricNextTrans)
        assertEquals(CardLook.playedInk(Color.RED), CardLook.playedInk(Color.RED, Ink.WHITE))
    }

    @Test fun everySurfaceOnEveryCoverReadsAtFourAndAHalfToOneOrBetter() {
        for (surface in WidgetStyle.Surface.entries) for (tint in covers) for (system in systems) for (custom in customs) for (dim in listOf(true, false)) {
            val style = WidgetStyle(surface = surface, custom = custom, dimCover = dim)
            val l = WidgetLook.of(style, tint, system, CardLook.BASE)
            val plain = WidgetLook.over(WidgetLook.over(if (tint == 0) l.surface else tint, l.surface, l.coverShow), CardLook.BASE, l.alpha)
            val fill = CardLook.playedInk(tint, l.ink)
            val filled = WidgetLook.over(fill or 0xFF000000.toInt(), plain, Color.alpha(fill) / 255f)
            for (under in listOf(plain, filled)) assertTrue("$surface tint ${Integer.toHexString(tint)} custom ${Integer.toHexString(custom)} dim $dim: " +
                "${WidgetLook.contrast(l.ink.text, under)}", WidgetLook.contrast(l.ink.text, under) >= WidgetLook.CONTRAST)
        }
    }

    @Test fun aLightSurfaceTakesDarkWordsAndTheAlbumsSurfaceIsTheCoversHue() {
        assertEquals(Ink.DARK, WidgetLook.of(WidgetStyle(surface = WidgetStyle.Surface.LIGHT), Color.rgb(40, 120, 220), 0, CardLook.BASE).ink)
        assertEquals(Ink.WHITE, WidgetLook.of(WidgetStyle(surface = WidgetStyle.Surface.DARK, dimCover = false), 0, 0, CardLook.BASE).ink)
        val album = WidgetLook.of(WidgetStyle(surface = WidgetStyle.Surface.ALBUM), Color.rgb(20, 160, 150), 0, CardLook.BASE)
        val hsv = FloatArray(3); Color.colorToHSV(album.surface, hsv)
        assertEquals(176f, hsv[0], 6f)
        // (no cover colour known: the dark surface)
        assertEquals(CardLook.BASE, WidgetLook.surfaceOf(WidgetStyle(surface = WidgetStyle.Surface.ALBUM), 0, 0))
        // (the fill shows on a light surface: deeper than on the dark one)
        val t = Color.rgb(40, 120, 220)
        assertTrue(Color.luminance(CardLook.playedInk(t, Ink.DARK) or 0xFF000000.toInt()) < Color.luminance(CardLook.playedInk(t) or 0xFF000000.toInt()))
    }

    @Test fun opacityIsTheSurfacesAloneAndTheDimmedCoverCanBeOff() {
        val half = WidgetLook.of(WidgetStyle(opacity = 50), 0, 0, Color.WHITE)
        assertEquals(0.5f, half.alpha, 0.001f)
        val none = WidgetLook.of(WidgetStyle(opacity = 0), Color.RED, 0, Color.BLACK)
        assertEquals(0f, none.alpha, 0.001f)
        assertEquals(0f, WidgetLook.of(WidgetStyle(dimCover = false), Color.RED, 0, CardLook.BASE).coverShow, 0f)
        // drawn: the surface's tint with its alpha, the backdrop only the cover's middle (none with the dimmed cover off)
        val art = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val back = CardLook.backdrop(art, half)!!
        assertTrue(Math.abs((CardLook.BACK_SHOW * 0.5f * 255).toInt() - Color.alpha(back.getPixel(32, 32))) <= 2)
        assertEquals(null, CardLook.backdrop(art, WidgetLook.of(WidgetStyle(dimCover = false), Color.RED, 0, CardLook.BASE)))
    }

    @Test fun everyLookIsDrawnInTheSurfacesColourWithTheWordsInk() {
        val song = WidgetSnapshot("spotify:1", "제목", "가수", "앨범", true, "spotify:1", 100_000, from = "spotify", tint = Color.rgb(40, 120, 220))
        val art = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val light = WidgetLook.of(WidgetStyle(surface = WidgetStyle.Surface.LIGHT, opacity = 80), song.tint, 0, CardLook.BASE)
        for (look in listOf(WidgetLook.DEFAULT, light)) {
            val views = listOf(CardLook.bar(c, song, art, null, look = look), CardLook.side(c, song, art, null, CardLook.LineNow("가사", "번역"),
                CardLook.lineFit(0, 20, true), look = look), CardLook.views(c, song, art, 0, 100_000, 0, null, look = look), CardLook.mini(c, song, art, null, look = look))
            for (rv in views) {
                val v = rv.apply(c, FrameLayout(c))
                val tint = v.backgroundTintList!!.defaultColor
                assertEquals(look.surface and 0xFFFFFF, tint and 0xFFFFFF)
                assertEquals(Math.round(look.alpha * 255), Color.alpha(tint))
                val title: TextView? = v.findViewById<TextView?>(R.id.widget_title) ?: v.findViewById<TextView?>(R.id.widget_card_title)
                if (title != null) assertEquals(look.ink.text, title.currentTextColor)
            }
        }
    }
}
