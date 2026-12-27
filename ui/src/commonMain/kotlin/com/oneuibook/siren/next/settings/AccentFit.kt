package com.oneuibook.siren.next.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.browse.AlbumWash
import com.oneuibook.siren.next.browse.ArtistLook
import com.oneuibook.siren.next.look.Glass

/**
 * The playing cover's colour made into an accent the theme can carry (user 12-13 "앨범 컬러 픽해서 강조색 쓰는거중에 일부
 * 다크모드나 라이트모드 배경이랑 조합이 안좋은게 있음": a dark slate cover gave a 셔플 label and a tab glyph that sank into
 * the dark page). The hue stays; only how light the colour is moves, into the range the app's own accents stand in:
 *  - dark theme: luminance [DARK_MIN]..[DARK_MAX]. Below, the colour as a label or a glyph is lost on the dark chip, card
 *    and bar (the app's own red stands at 0.19); above, the white label on a button filled with it is lost (3:1).
 *  - light theme: at most [LIGHT_MAX], where the colour as a label is 3:1 on the light chip (and white reads on it).
 * A colour already inside is returned as it is.
 */
object AccentFit {
    const val DARK_MIN = 0.18
    const val DARK_MAX = 0.30
    const val LIGHT_MAX = 0.235
    private const val STEPS = 24
    /** Below this a tab in the accent is not told from the glass it stands on. */
    const val ON_GLASS_MIN = 2.0

    fun fit(c: Int, dark: Boolean): Int {
        val l = AlbumWash.lum(c)
        val lo = if (dark) DARK_MIN else 0.0
        val hi = if (dark) DARK_MAX else LIGHT_MAX
        if (l in lo..hi) return c
        val h = CoverPalette.hsv(c)
        return if (l > hi) darker(h, hi) else lighter(h, lo)
    }

    /**
     * The accent on the bottom bar over a page in the colour [page] (an album's or an artist's; null: the theme's own
     * ground, where [c] is as it was picked): the bar's glass takes that colour on, and an accent from the same cover was
     * the bar's own colour (user's screenshots 2026-12-27: olive on olive). There it is the bar's ink.
     */
    fun onGlass(c: Color, page: Color?, dark: Boolean, ink: Color): Color =
        if (page == null || ArtistLook.contrast(c.toArgb(), Glass.over(page, dark).toArgb()) >= ON_GLASS_MIN) c else ink

    /** The same hue and saturation, as bright as stays at or under [hi]. */
    private fun darker(h: FloatArray, hi: Double): Int {
        var a = 0f; var b = h[2]
        repeat(STEPS) { val m = (a + b) / 2; if (AlbumWash.lum(of(h[0], h[1], m)) <= hi) a = m else b = m }
        return of(h[0], h[1], a)
    }

    /**
     * The same hue, as light as [lo] asks: brighter first; a colour that is too dark even at full brightness (a deep
     * blue) then gives up only as much saturation as it must.
     */
    private fun lighter(h: FloatArray, lo: Double): Int {
        if (AlbumWash.lum(of(h[0], h[1], 1f)) >= lo) {
            var a = h[2]; var b = 1f
            repeat(STEPS) { val m = (a + b) / 2; if (AlbumWash.lum(of(h[0], h[1], m)) >= lo) b = m else a = m }
            return of(h[0], h[1], b)
        }
        var a = 0f; var b = h[1]
        repeat(STEPS) { val m = (a + b) / 2; if (AlbumWash.lum(of(h[0], m, 1f)) >= lo) a = m else b = m }
        return of(h[0], a, 1f)
    }

    private fun of(h: Float, s: Float, v: Float) = CoverPalette.color(floatArrayOf(h, s, v)) or 0xFF000000.toInt()
}
