package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.FontRasterizationSettings
import androidx.compose.ui.text.FontSmoothing
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.GenericFontFamily
import com.oneuibook.siren.next.desktop.frame.Letters
import java.awt.RenderingHints
import org.jetbrains.skia.PixelGeometry
import org.jetbrains.skiko.SkiaLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What [Letters] puts into Compose is Compose's own business: a newer one may have it elsewhere, and then this fails and not the user's screen. */
@OptIn(ExperimentalTextApi::class)
class LettersTest {
    /** The fonts of what names none. */
    private fun fonts() = Class.forName("androidx.compose.ui.text.platform.PlatformFont_skikoKt").getMethod("getAliases", GenericFontFamily::class.java).invoke(null, FontFamily.SansSerif)

    @Test fun `every letter is drawn as is said once, in the said fonts`() {
        // (Compose says who draws its letters when the first window is made)
        ImageComposeScene(8, 8) { }.close()
        val before = FontRasterizationSettings.PlatformDefault to fonts()
        val back = Letters.put(true, Letters.FAMILIES)
        try {
            assertEquals(FontSmoothing.SubpixelAntiAlias, FontRasterizationSettings.PlatformDefault.smoothing)
            assertEquals(Letters.FAMILIES, fonts())
        } finally { back() }
        assertEquals(before, FontRasterizationSettings.PlatformDefault to fonts())
    }

    @Test fun `the window's surface has a place for the screen's colours`() = assertEquals(PixelGeometry::class.java, SkiaLayer::class.java.getDeclaredField("pixelGeometry").type)

    @Test fun `Windows' own setting is followed`() {
        assertEquals(PixelGeometry.RGB_H, Letters.geometry(RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB))
        assertEquals(PixelGeometry.BGR_H, Letters.geometry(RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HBGR))
        for (off in listOf(RenderingHints.VALUE_TEXT_ANTIALIAS_GASP, RenderingHints.VALUE_TEXT_ANTIALIAS_ON, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF, null)) assertNull(Letters.geometry(off))
    }
}
