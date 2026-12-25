package com.oneuibook.siren.next.desktop.frame

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.FontHinting
import androidx.compose.ui.text.FontRasterizationSettings
import androidx.compose.ui.text.FontSmoothing
import androidx.compose.ui.text.font.FontFamily
import java.awt.Component
import java.awt.Container
import java.awt.RenderingHints
import java.awt.Toolkit
import org.jetbrains.skia.PixelGeometry
import org.jetbrains.skiko.SkiaLayer

/**
 * How letters are drawn (docs/PC_FOUNDATION_PLAN.md 4.3): as Windows draws its own. With ClearType on, as it is unless the user
 * switched it off, along the screen's three colours; else in greys. The three ways and Windows' own letters were laid beside each
 * other at 100, 125 and 150 %: this one keeps the even spaces of the greys and has Windows' sharp stems.
 *
 * Compose has no setting of this for a whole app, and its one for each text does not reach the shared screens. So what it works
 * out for itself at the first letter is put there before it does ([put]). Where that is not to be had, it stays as Compose has it.
 */
@OptIn(ExperimentalTextApi::class)
object Letters {
    /**
     * Windows' fonts, the first that has a letter draws it. Japanese before Korean: Malgun Gothic has some of a Japanese title's
     * characters and not others, which then stood in two hands within one word. No language misses one of the two weights.
     */
    internal val FAMILIES = listOf("Segoe UI", "Yu Gothic UI", "Malgun Gothic", "Microsoft YaHei UI", "Microsoft JhengHei UI")

    /** For the report: what was asked for, and what is in the way of it. */
    @Volatile var says = "letters: Compose's own"; private set
    private var colours: PixelGeometry? = null

    /** Before the first letter is measured. */
    fun set() {
        if (!System.getProperty("os.name").startsWith("Windows")) return
        colours = geometry(hint())
        says = "letters: " + runCatching {
            put(colours != null, FAMILIES)
            if (colours != null) "ClearType, $colours" else "greys, as Windows is set"
        }.getOrElse { "Compose's own, $it" }
    }

    /** The window's surface knows of the screen's colours, before anything is drawn on it. */
    fun on(window: ComposeWindow) {
        val c = colours ?: return
        runCatching { SkiaLayer::class.java.getDeclaredField("pixelGeometry").apply { isAccessible = true }.set(layer(window)!!, c) }.onFailure { says = "letters: greys, $it" }
    }

    private fun layer(c: Component): SkiaLayer? = c as? SkiaLayer ?: (c as? Container)?.components?.firstNotNullOfOrNull(::layer)

    /** What Windows is set to, as Java reads it. */
    private fun hint(): Any? = (Toolkit.getDefaultToolkit().getDesktopProperty("awt.font.desktophints") as? Map<*, *>)?.get(RenderingHints.KEY_TEXT_ANTIALIASING)

    internal fun geometry(hint: Any?): PixelGeometry? = when (hint) {
        RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB -> PixelGeometry.RGB_H
        RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HBGR -> PixelGeometry.BGR_H
        RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_VRGB -> PixelGeometry.RGB_V
        RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_VBGR -> PixelGeometry.BGR_V
        else -> null
    }

    /** Compose's two answers for the whole app; what was there before, for a test to put back. */
    internal fun put(colour: Boolean, families: List<String>): () -> Unit {
        val how = lazyOf(Class.forName("androidx.compose.ui.text.SkikoText"), "defaultFontRasterizationSettings")
        val fonts = lazyOf(Class.forName("androidx.compose.ui.text.platform.PlatformFont_skikoKt"), "GenericFontFamiliesMapping")
        val value = Class.forName("kotlin.SynchronizedLazyImpl").getDeclaredField("_value").apply { isAccessible = true }
        val before = value.get(how) to value.get(fonts)
        @Suppress("UNCHECKED_CAST") val all = (fonts as Lazy<Map<String, List<String>>>).value
        value.set(how, FontRasterizationSettings(if (colour) FontSmoothing.SubpixelAntiAlias else FontSmoothing.AntiAlias, if (colour) FontHinting.Full else FontHinting.Normal, true, false))
        value.set(fonts, all + (FontFamily.SansSerif.name to families))
        return { value.set(how, before.first); value.set(fonts, before.second) }
    }

    private fun lazyOf(of: Class<*>, name: String): Any = of.getDeclaredField("$name\$delegate").apply { isAccessible = true }.get(null)
}
