package com.oneuibook.siren.next.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.browse.AlbumWash
import com.oneuibook.siren.next.browse.ArtistLook
import com.oneuibook.siren.next.browse.Look
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The "album" accent on the theme's own surfaces (user 12-13 "앨범 컬러 픽해서 강조색 쓰는거중에 일부 다크모드나 라이트모드
 * 배경이랑 조합이 안좋은게 있음"; the screenshot: STAND PROUD's dark slate corner as the 셔플 label on its dark chip and as
 * the 홈 tab's glyph). Read against [Look]'s colours, so a changed surface is checked too.
 */
class AccentFitTest {
    private val white = 0xFFFFFFFF.toInt()
    private fun on(a: Int, surface: Color) = ArtistLook.contrast(a, surface.toArgb())
    private fun surfaces(dark: Boolean) = Look(dark).let { listOf("page" to it.bg, "card" to it.card, "chip" to it.chip) }
    private fun hueGap(a: Int, b: Int): Float {
        val d = kotlin.math.abs(CoverPalette.hsv(a)[0] - CoverPalette.hsv(b)[0]); return if (d > 180f) 360f - d else d
    }

    /** Every way the pages use the accent: as a label or glyph on each surface, and as a fill under a white label. */
    private fun reads(what: String, a: Int, dark: Boolean) {
        for ((name, s) in surfaces(dark)) assertTrue("$what as a label on the ${if (dark) "dark" else "light"} $name: ${on(a, s)}", on(a, s) >= 3.0)
        assertTrue("$what under a white label: ${ArtistLook.contrast(white, a)}", ArtistLook.contrast(white, a) >= 3.0)
    }

    @Test fun aDarkSlateCoversAccentReadsOnTheDarkPage() {
        val slate = 0xFF484B66.toInt()                       // the screenshot's 재생 button
        assertTrue("as it was: the 셔플 label on its chip", on(slate, Look(true).chip) < 2.5)
        val a = AccentFit.fit(slate, true)
        reads("slate", a, true)
        assertTrue("the same hue: ${hueGap(a, slate)}", hueGap(a, slate) < 3f)
        assertEquals("and no less of it", CoverPalette.hsv(slate)[1], CoverPalette.hsv(a)[1], 0.03f)
        assertTrue("no lighter than it must be", AlbumWash.lum(a) < AccentFit.DARK_MIN + 0.02)
    }

    @Test fun aPaleCoversAccentReadsOnTheLightPage() {
        val pale = 0xFFB8B45C.toInt()
        assertTrue("as it was", on(pale, Look(false).bg) < 2.5)
        val a = AccentFit.fit(pale, false)
        reads("pale yellow", a, false)
        assertTrue("the same hue: ${hueGap(a, pale)}", hueGap(a, pale) < 3f)
    }

    @Test fun aBrightCoversAccentKeepsTheWhiteLabelOnItsButtonInTheDark() {
        val yellow = 0xFFB8B02E.toInt()
        assertTrue("as it was", ArtistLook.contrast(white, yellow) < 2.5)
        reads("yellow", AccentFit.fit(yellow, true), true)
    }

    @Test fun aDeepBlueGetsLighterAndStaysBlue() {
        val navy = 0xFF0A0A48.toInt()
        val a = AccentFit.fit(navy, true)
        reads("navy", a, true)
        assertTrue("the same hue: ${hueGap(a, navy)}", hueGap(a, navy) < 3f)
        assertTrue("still a colour: ${CoverPalette.hsv(a)[1]}", CoverPalette.hsv(a)[1] > 0.4f)
    }

    @Test fun aColourThatAlreadyFitsIsLeftAsItIs() {
        for (c in listOf(AppPrefs.ACCENT_DEFAULT, 0xFF387AFF.toInt(), 0xFF7B61FF.toInt())) for (dark in listOf(true, false))
            assertEquals(Integer.toHexString(c), c, AccentFit.fit(c, dark))
        val grey = AccentFit.fit(0xFF484848.toInt(), true)
        assertEquals("grey stays grey", 0f, CoverPalette.hsv(grey)[1], 0.001f)
    }

    /** All a cover's corner can be (CoverPalette.corners: brightness 0.28–0.72) and beyond, in both themes. */
    @Test fun everyCoverColourReadsInBothThemes() {
        for (h in 0 until 360 step 15) for (s in 0..4) for (v in 0..10) {
            val c = CoverPalette.color(floatArrayOf(h.toFloat(), s / 4f, v / 10f))
            for (dark in listOf(true, false)) {
                val a = AccentFit.fit(c, dark)
                reads("h$h s${s / 4f} v${v / 10f}", a, dark)
                assertEquals("fitting twice changes nothing", a, AccentFit.fit(a, dark))
                if (s > 0 && v > 0) assertTrue("hue of h$h s${s / 4f} v${v / 10f}: ${hueGap(a, c)}", CoverPalette.hsv(a)[1] < 0.02f || hueGap(a, c) < 4f)
            }
        }
    }
}
