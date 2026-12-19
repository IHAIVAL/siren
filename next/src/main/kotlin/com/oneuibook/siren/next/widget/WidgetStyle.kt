package com.oneuibook.siren.next.widget

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color

/**
 * How every Siren widget is coloured and shaped (plan G and H, 12-19, the user's pick "크기 + 색 + 모양 전부", the
 * approved pictures widget-plan/2_colors.jpg and 3_shapes.jpg). One for all widgets, kept with the widget's own
 * preferences ([WidgetSnapshot.PREFS]) so the launcher's own draw has it too. The default is the look before 12-19.
 */
data class WidgetStyle(
    val surface: Surface = Surface.DARK,
    /** [Surface.CUSTOM]'s colour. */
    val custom: Int = DEFAULT_CUSTOM,
    /** How much of the surface shows, 0–100: only the surface (and the dimmed cover on it); words, cover and buttons stay. */
    val opacity: Int = 100,
    /** The dimmed cover showing through the surface (on before 12-19, always). */
    val dimCover: Boolean = true,
    val frame: Frame = Frame.DEFAULT,
    val cover: CoverShape = CoverShape.ROUNDED,
    val buttons: Backing = Backing.NONE,
) {
    /** The widget's surface: dark (before 12-19), the cover's colour, light, the phone's (wallpaper) colour, or the user's. */
    enum class Surface { DARK, ALBUM, LIGHT, SYSTEM, CUSTOM }

    /**
     * The widget's outline: the launcher's corner (before 12-19), a larger squircle corner, or square (drawn a little
     * inside the widget, so a launcher that rounds widgets by itself does not cut its corners).
     */
    enum class Frame { DEFAULT, SQUIRCLE, SQUARE }

    /** The small cover: rounded (before 12-19), squircle, circle, or a record (a black disc with the cover as its label; it does not turn). */
    enum class CoverShape { ROUNDED, SQUIRCLE, CIRCLE, RECORD }

    /** What is behind the buttons: nothing (before 12-19, the plateau's rule), or a squircle or circle behind ▶/⏸ only or every button. */
    enum class Backing(val shape: Int, val all: Boolean) {
        NONE(0, false), SQUIRCLE_TOGGLE(1, false), CIRCLE_TOGGLE(2, false), SQUIRCLE_ALL(1, true), CIRCLE_ALL(2, true);

        fun on(toggle: Boolean): Int = if (toggle || all) shape else 0
    }

    fun write(p: SharedPreferences) {
        p.edit().putString(P_SURFACE, surface.name).putInt(P_CUSTOM, custom).putInt(P_OPACITY, opacity.coerceIn(0, 100))
            .putBoolean(P_DIM, dimCover).putString(P_FRAME, frame.name).putString(P_COVER, cover.name).putString(P_BUTTONS, buttons.name).apply()
    }

    companion object {
        /** A wine red (the colour of the user's approved picture's custom example). */
        const val DEFAULT_CUSTOM = 0xFF7A1E3A.toInt()
        private const val P_SURFACE = "style_surface"
        private const val P_CUSTOM = "style_custom"
        private const val P_OPACITY = "style_opacity"
        private const val P_DIM = "style_dim_cover"
        private const val P_FRAME = "style_frame"
        private const val P_COVER = "style_cover"
        private const val P_BUTTONS = "style_buttons"

        private inline fun <reified E : Enum<E>> name(p: SharedPreferences, key: String, d: E): E =
            p.getString(key, null)?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: d

        fun read(p: SharedPreferences): WidgetStyle = WidgetStyle(
            name(p, P_SURFACE, Surface.DARK), p.getInt(P_CUSTOM, DEFAULT_CUSTOM), p.getInt(P_OPACITY, 100).coerceIn(0, 100),
            p.getBoolean(P_DIM, true), name(p, P_FRAME, Frame.DEFAULT), name(p, P_COVER, CoverShape.ROUNDED), name(p, P_BUTTONS, Backing.NONE))

        fun read(c: Context): WidgetStyle = read(NowPlayingWidget.prefs(c))

        /** Sets it and draws every widget again. */
        fun write(c: Context, s: WidgetStyle) {
            s.write(NowPlayingWidget.prefs(c))
            NowPlayingWidget.nudge()
        }
    }
}

/**
 * The colours a widget is drawn in: [text] for the words and glyphs (white, or dark on a light surface) and its quieter
 * parts. The white one is the look before 12-19 ([CardLook.INK] …).
 */
data class Ink(val text: Int, val dim: Int, val faint: Int, val side: Int, val lyricTrans: Int, val lyricNext: Int, val lyricNextTrans: Int) {
    val light: Boolean get() = Color.luminance(text) > 0.5f

    companion object {
        /** The parts as shares of the ink (the white look's alphas). */
        fun of(rgb: Int): Ink {
            fun a(alpha: Int) = (rgb and 0xFFFFFF) or (alpha shl 24)
            return Ink(a(0xFF), a(0xE6), a(0x99), a(0xB3), a(0xD9), a(0x8C), a(0x66))
        }
        val WHITE = of(0xFFFFFFFF.toInt())
        /** The dark ink on a light surface. */
        const val DARK_RGB = 0xFF1B1D20.toInt()
        val DARK = of(DARK_RGB)
    }
}

/**
 * A widget's colours worked out for one drawing ([WidgetStyle] for the song [tint] and the phone's colours): the
 * surface's colour and how much of it shows, how much of the cover shows through it, and the ink chosen by measured
 * contrast. Pure but for [of] reading the phone's colours.
 */
data class WidgetLook(
    val style: WidgetStyle,
    /** The surface's colour, opaque; [alpha] of it shows (0–1). */
    val surface: Int,
    val alpha: Float,
    /** How much of the cover shows through the surface (0: none). */
    val coverShow: Float,
    val ink: Ink,
) {
    companion object {
        /** The look before 12-19: the dark surface, the cover at 13 %, white. */
        val DEFAULT = WidgetLook(WidgetStyle(), CardLook.BASE, 1f, CardLook.BACK_SHOW, Ink.WHITE)

        const val LIGHT = 0xFFF2F3F5.toInt()
        /** The contrast the words are given at least (WCAG AA for text). */
        const val CONTRAST = 4.5

        /**
         * [style]'s surface for a song whose cover's colour is [tint] (0 not known); [system]: the phone's own colour
         * (Android 12+ wallpaper colours, light or dark as the phone is set).
         */
        fun surfaceOf(style: WidgetStyle, tint: Int, system: Int): Int = when (style.surface) {
            WidgetStyle.Surface.DARK -> CardLook.BASE
            WidgetStyle.Surface.LIGHT -> LIGHT
            WidgetStyle.Surface.SYSTEM -> system or 0xFF000000.toInt()
            WidgetStyle.Surface.CUSTOM -> style.custom or 0xFF000000.toInt()
            WidgetStyle.Surface.ALBUM -> if (tint == 0) CardLook.BASE else FloatArray(3).let { hsv ->
                // (the cover's hue, deep enough to carry the cover and the words: the approved picture's dark teal)
                Color.colorToHSV(tint, hsv)
                hsv[1] = hsv[1].coerceAtMost(0.55f); hsv[2] = hsv[2].coerceIn(0.22f, 0.40f)
                Color.HSVToColor(hsv)
            }
        }

        fun contrast(a: Int, b: Int): Double {
            val la = Color.luminance(a).toDouble(); val lb = Color.luminance(b).toDouble()
            return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
        }

        /** [top] over [under] at [alpha], opaque. */
        fun over(top: Int, under: Int, alpha: Float): Int {
            val k = alpha.coerceIn(0f, 1f)
            fun ch(s: Int) = Math.round(((top shr s) and 255) * k + ((under shr s) and 255) * (1 - k))
            return Color.rgb(ch(16), ch(8), ch(0))
        }

        /**
         * The look for [style] (pure, for tests): the surface for the song's [tint] at [WidgetStyle.opacity] over the
         * home screen's [wallpaper] colour, the cover's [tint] through it when the dimmed cover is on; the ink of white
         * and dark whose contrast with what is under the words (with and without the played part's fill) is the higher.
         * Where neither reaches [CONTRAST] and the surface is mostly what shows, the surface itself is made darker or
         * lighter, a step at a time, until the ink does.
         */
        fun of(style: WidgetStyle, tint: Int, system: Int, wallpaper: Int): WidgetLook {
            if (style == WidgetStyle()) return DEFAULT
            val alpha = style.opacity / 100f
            val show = if (style.dimCover) CardLook.BACK_SHOW else 0f
            var surface = surfaceOf(style, tint, system)
            fun under(s: Int, ink: Ink): List<Int> {
                val plain = over(over(if (tint == 0) s else tint, s, show), wallpaper, alpha)
                val fill = CardLook.playedInk(tint, ink)
                return listOf(plain, over(fill or 0xFF000000.toInt(), plain, (fill ushr 24) / 255f))
            }
            fun worst(ink: Ink, s: Int) = under(s, ink).minOf { contrast(ink.text, it) }
            fun pick(s: Int) = if (worst(Ink.WHITE, s) >= worst(Ink.DARK, s)) Ink.WHITE else Ink.DARK
            var ink = pick(surface)
            if (alpha >= 0.5f) {
                var steps = 0
                while (worst(ink, surface) < CONTRAST && steps < 12) {
                    surface = over(if (ink.light) Color.BLACK else Color.WHITE, surface, 0.12f)
                    steps++
                }
            }
            return WidgetLook(style, surface, alpha, show, ink)
        }

        /**
         * The look now for the song [w], from the style kept, the phone's colours and the home screen's wallpaper
         * (the system's own colours of it: only what shows through a see-through surface).
         */
        fun of(c: Context, w: WidgetSnapshot, style: WidgetStyle = WidgetStyle.read(c)): WidgetLook {
            if (style == WidgetStyle()) return DEFAULT
            val night = (c.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
            val system = runCatching { c.getColor(if (night) android.R.color.system_accent2_800 else android.R.color.system_accent2_100) }.getOrDefault(CardLook.BASE)
            val wall = if (style.opacity >= 100) CardLook.BASE else runCatching {
                val colors = android.app.WallpaperManager.getInstance(c).getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)
                colors?.primaryColor?.toArgb()
            }.getOrNull() ?: CardLook.BASE
            return of(style, w.tint, system, wall)
        }
    }
}
