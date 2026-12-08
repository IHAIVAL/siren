package com.oneuibook.siren.next.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 2.0.1 b69 item 4 (user "캔버스 켜지면 상단바 안보일때 있네"): who says how the status bar's icons are drawn, one place.
 * Each says "dark icons" (true), "light icons" (false) or nothing (null); the player over the bar wins over a page, a page
 * over the app's theme.
 *
 *  - S1 the player, while it has the whole top: light icons over a clip under the bar or over the lyrics page, else no say;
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
     * The player's say (S1): only while its pane has the window's whole top ([fullTop]); light icons when a clip is
     * shown under the bar ([clipUnderBar]) or the lyrics page is ([lyrics]), else none (the stage under it follows the theme).
     */
    fun playerSays(fullTop: Boolean, clipUnderBar: Boolean, lyrics: Boolean): Boolean? =
        if (!fullTop) null else if (clipUnderBar || lyrics) false else null

    /** ⋮'s ink (0 white .. 1 the plateau's dark ink): white in the dark theme, on the lyrics, and over a shown clip (S1). */
    fun moreInk(dark: Boolean, lyrics: Boolean, overClip: Boolean): Float = if (dark || lyrics || overClip) 0f else 1f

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

    /** S2: the veil at a shown clip's top, black this strong at the top to nothing at the foot. */
    const val VEIL = 0.28f
    /** S2: the veil's height under the status bar. */
    const val VEIL_BELOW = 16f
}
