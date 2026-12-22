package com.oneuibook.siren.next.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 2.0.1 b69 item 4 (user "캔버스 켜지면 상단바 안보일때 있네"): who says how the status bar's icons are drawn, one place.
 * Each says "dark icons" (true), "light icons" (false) or nothing (null); the player over the bar wins over a page, a page
 * over the app's theme.
 *
 *  - S1 the player, while it has the whole top or stands beside the pages at the right (3.8.1): by what lies under the bar;
 *  - S3 the app's own theme (Settings > Theme), not the system's: dark icons in the light theme;
 *  - the artist page's photo top (C3) as before.
 */
object StatusInk {
    /** The app's theme (S3): dark icons in the light theme. */
    var theme by mutableStateOf<Boolean?>(null)
    /** A page's top under the bar (the artist page's photo, C3). */
    var page by mutableStateOf<Boolean?>(null)
    /** The player over the bar (S1). */
    var player by mutableStateOf<Boolean?>(null)

    /** Whether the icons are dark now, or null: as the window has them. */
    fun darkIcons(): Boolean? = player ?: page ?: theme

    /**
     * The player's say (S1): only while its pane has the window's whole top ([fullTop]); light icons on the lyrics page
     * ([lyrics]); else by how light what lies under the bar is ([light], [TopLight]: cover, mirror or clip). Not known yet:
     * light icons over a clip under the bar ([clipUnderBar]), else none.
     *
     * 3.8.1: also while it stands beside the pages at the window's right ([beside]), where One UI has the battery and the
     * clock. Android draws a window's whole status bar in one colour, so the pane under the more important end says it, and
     * dark icons are said only where the pages ([pagesLight]) are light too: light icons can be helped by a veil over the
     * light pane ([veil]), dark ones on a dark pane by nothing.
     */
    fun playerSays(fullTop: Boolean, clipUnderBar: Boolean, lyrics: Boolean, light: Boolean? = null, beside: Boolean = false, pagesLight: Boolean = true): Boolean? {
        if (!fullTop && !beside) return null
        val own = if (lyrics) false else light ?: if (clipUnderBar) false else null
        return if (own == true && beside && !pagesLight) false else own
    }

    /** ⋮'s ink (0 white .. 1 the plateau's dark ink): white on the lyrics, else by how light what is behind it is ([light], 3.8.1); not known yet: white in the dark theme and over a shown clip (S1). */
    fun moreInk(dark: Boolean, lyrics: Boolean, overClip: Boolean, light: Boolean? = null): Float = when {
        lyrics -> 0f
        light != null -> if (light) 1f else 0f
        else -> if (dark || overClip) 0f else 1f
    }

    /** 3.8.1: the split view's veil over a pane under the bar: only where the icons are light ([icons] false) and the pane is too. */
    fun veil(beside: Boolean, icons: Boolean?, paneLight: Boolean): Boolean = beside && icons == false && paneLight

    /**
     * Puts the say on [window]: the status bar's icons as [darkIcons] says; the navigation bar's as the app's theme (S3).
     * Its own small scope, so a change of the say redraws nothing else.
     */
    @androidx.compose.runtime.Composable
    fun Apply(window: android.view.Window) {
        val icons = darkIcons()
        val nav = theme
        androidx.compose.runtime.SideEffect {
            val ctl = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            if (icons != null && ctl.isAppearanceLightStatusBars != icons) ctl.isAppearanceLightStatusBars = icons
            if (nav != null && ctl.isAppearanceLightNavigationBars != nav) ctl.isAppearanceLightNavigationBars = nav
        }
    }

    /**
     * The status and the navigation bar's styles for the activity's edge-to-edge helper. The helper sets the icons again
     * on every configuration change (unfolding, turning), by the phone's theme unless told otherwise: b170's icons went
     * black over a dark clip and stayed so, as what [Apply] wants had not changed. So it asks here, and both write one
     * colour. (The scrims are the helper's own for old Androids; from 10 on it leaves them clear.)
     */
    fun barStyles(): Pair<androidx.activity.SystemBarStyle, androidx.activity.SystemBarStyle> {
        fun style(dark: () -> Boolean?) = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { res ->
            val night = res.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
            !(dark() ?: !night)
        }
        return style { darkIcons() } to style { theme }
    }

    /** S2: the veil at a shown clip's top, black this strong at the top to nothing at the foot. */
    const val VEIL = 0.28f
    /** S2: the veil's height under the status bar. */
    const val VEIL_BELOW = 16f
    /**
     * 3.8.1: the split view's veil over the light pane under light icons, this strong at the top, out softly over
     * [SPLIT_VEIL_BELOW] past the bar. Light over the pages, whose own icons there are the notifications' alone; stronger
     * over a light cover, where the clock and the battery are.
     */
    const val SPLIT_VEIL_PAGES = 0.30f
    const val SPLIT_VEIL_COVER = 0.46f
    const val SPLIT_VEIL_BELOW = 32f
}
