package com.oneuibook.siren.next.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.browse.ArtistLook
import com.oneuibook.siren.next.look.Glass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The accent on the bottom bar's glass ([AccentFit.onGlass]). */
@RunWith(RobolectricTestRunner::class)
class BarAccentTest {
    @Config(sdk = [35])
    /** The user's screenshot of 12-27: an olive album's page, the bar over it washed olive, its picked tab in the cover's olive. */
    @Test fun aTabInTheAccentIsToldFromTheBarOverAPageInTheCoversColour() {
        val ink = Color(0xFFFCFCFF); val olive = Color(0xFF8A8F5F); val page = Color(0xFFB0B880)
        val bar = Glass.over(page, true).toArgb()
        assertTrue("as it was: ${ArtistLook.contrast(olive.toArgb(), bar)}", ArtistLook.contrast(olive.toArgb(), bar) < 1.3)
        assertEquals(ink, AccentFit.onGlass(olive, page, true, ink))
        assertTrue("the ink reads", ArtistLook.contrast(ink.toArgb(), bar) >= 3.0)
        // (over the theme's own ground, and over a page it is told from, the accent is as it was picked)
        assertEquals(olive, AccentFit.onGlass(olive, null, true, ink))
        assertEquals(olive, AccentFit.onGlass(olive, Color(0xFF203050), true, ink))
        val red = Color(AppPrefs.ACCENT_DEFAULT)
        assertEquals(red, AccentFit.onGlass(red, Color(0xFFF0E8E0), false, Color(0xFF010102)))
    }

    /** Where the bar is not blurred it does not take the page's colour on. */
    @Config(sdk = [33])
    @Test fun aBarWithoutBlurKeepsTheAccent() {
        val olive = Color(0xFF8A8F5F)
        assertEquals(olive, AccentFit.onGlass(olive, Color(0xFFB0B880), true, Color.White))
    }
}
