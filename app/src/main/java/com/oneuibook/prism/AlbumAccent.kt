package com.oneuibook.prism

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import java.lang.ref.WeakReference

/**
 * Accent colour "Album" (user 2026-12-01, "앨범의 강조색상 사용 추가"): the app's accent follows the cover of the song
 * playing. The colour is the cover's most colourful corner colour (the same pick as the Explore wash, [AlbumTint.pick]),
 * made readable on the theme; a grey cover keeps the default accent. Without a song the last colour stays.
 */
object AlbumAccent {
    /** The colour taken from the last cover (0: none yet). */
    @JvmStatic var color = 0
        private set
    private var url: String? = null
    private var activity: WeakReference<MainActivity>? = null
    private var hooked = false
    private val follow = Runnable { follow() }

    /** The accent setting is "Album". */
    @JvmStatic fun active(c: Context): Boolean = "album" == Ui.accentKey(MainActivity.prefs(c))

    /** Follows the playing song for [m] (call when the window is made and when "Album" is picked). */
    @JvmStatic fun attach(m: MainActivity) {
        activity = WeakReference(m)
        if (!hooked) { hooked = true; Player.listeners.add(follow) }
        url = null
        follow()
    }

    private fun follow() {
        val m = activity?.get() ?: return
        if (!active(m)) return
        val t = Player.track
        val u = t?.artSmall ?: t?.art
        if (u == url) return
        url = u
        if (u == null) return
        Img.load(u) { b: Bitmap? -> if (u == url && b != null) apply(m, pick(b)) }
    }

    private fun apply(m: MainActivity, c: Int) {
        if (c == color) return
        color = c
        val want = if (c == 0) Ui.ACCENT_DEFAULT else c
        if (!active(m) || Ui.ACCENT == want) return
        Ui.ACCENT = want
        m.accentChanged()
    }

    /** The accent for a cover: its most colourful corner, readable on the theme; 0 for a grey cover. */
    @JvmStatic fun pick(b: Bitmap): Int = readable(AlbumTint.pick(Img.palette(b))[0])

    /** [c] with enough colour and the right brightness to read as an accent on the theme (0 when it has no colour). */
    @JvmStatic fun readable(c: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(c, hsv)
        if (hsv[1] < 0.12f) return 0
        hsv[1] = Ui.clamp(hsv[1], 0.5f, 0.9f)
        hsv[2] = if (Ui.dark) Ui.clamp(hsv[2], 0.755f, 0.95f) else Ui.clamp(hsv[2], 0.5f, 0.775f)   // (0.755 / 0.775: still 75% / 78% after 8-bit rounding)
        return Color.HSVToColor(hsv)
    }
}
