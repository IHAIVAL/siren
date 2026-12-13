package com.oneuibook.prism

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Accent colours "Custom" (RGB sliders) and "Album" (the playing cover), user 2026-12-01. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccentTest {
    private val savedDark = Ui.dark

    @After fun restore() {
        Ui.dark = savedDark
        MainActivity.prefs(RuntimeEnvironment.getApplication()).edit().remove(Ui.PREF_ACCENT_RGB).remove("accent_color").commit()
    }

    @Test fun customIsTheStoredRgb() {
        val app = RuntimeEnvironment.getApplication()
        assertTrue("custom and album are choices", Ui.ACCENT_KEYS.contains("custom") && Ui.ACCENT_KEYS.contains("album"))
        assertEquals("one label per choice", Ui.ACCENT_KEYS.size, Ui.ACCENT_LABELS.size)
        assertEquals("the default custom colour", Ui.ACCENT_RGB_DEFAULT, Ui.resolveAccent(app, "custom"))
        MainActivity.prefs(app).edit().putInt(Ui.PREF_ACCENT_RGB, 0x123456).commit()
        assertEquals("stored RGB, opaque", 0xFF123456.toInt(), Ui.resolveAccent(app, "custom"))
    }

    @Test fun albumAccentIsReadableAndSkipsGrey() {
        Ui.dark = false
        assertEquals("a grey cover has no accent", 0, AlbumAccent.readable(0xFF808080.toInt()))
        val light = AlbumAccent.readable(0xFFF0C8C8.toInt())   // a pale pink
        val hsv = FloatArray(3)
        Color.colorToHSV(light, hsv)
        assertTrue("coloured enough (${hsv[1]})", hsv[1] >= 0.5f)
        assertTrue("dark enough on a light theme (${hsv[2]})", hsv[2] <= 0.78f)
        Ui.dark = true
        Color.colorToHSV(AlbumAccent.readable(0xFF401010.toInt()), hsv)
        assertTrue("bright enough on a dark theme (${hsv[2]})", hsv[2] >= 0.75f)
        // a mostly red cover gives a red accent
        val b = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        b.eraseColor(0xFFC02020.toInt())
        val c = AlbumAccent.pick(b)
        assertTrue("red cover, red accent (${Integer.toHexString(c)})", Color.red(c) > Color.green(c) + 60 && Color.red(c) > Color.blue(c) + 60)
        val app = RuntimeEnvironment.getApplication()
        assertTrue("album without a cover read yet: the default accent",
            AlbumAccent.color != 0 || Ui.resolveAccent(app, "album") == Ui.ACCENT_DEFAULT)
    }
}
