package com.oneuibook.siren.next.ui

/**
 * Puts the say on [window]: the status bar's icons as [darkIcons] says; the navigation bar's as the app's theme (S3).
 * Its own small scope, so a change of the say redraws nothing else.
 */
@androidx.compose.runtime.Composable
fun StatusInk.Apply(window: android.view.Window) {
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
fun StatusInk.barStyles(): Pair<androidx.activity.SystemBarStyle, androidx.activity.SystemBarStyle> {
    fun style(dark: () -> Boolean?) = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { res ->
        val night = res.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        !(dark() ?: !night)
    }
    return style { darkIcons() } to style { theme }
}
