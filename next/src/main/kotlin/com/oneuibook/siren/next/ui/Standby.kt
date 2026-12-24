package com.oneuibook.siren.next.ui

import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 2.5.0 round S1 (user 12-09, ⋮ "스탠바이 모드"): the player left on as a now-playing screen. On, while the player is open:
 * the status and navigation bars hidden (a swipe from the edge shows them for a moment) and the screen kept on. Not saved:
 * off again when the player is left, or when the app is ([on] lives in this run only).
 */
object Standby {
    var on by mutableStateOf(false)

    /** The player is open or not: leaving it turns standby off. */
    fun follow(playerOpen: Boolean) { if (!playerOpen && on) on = false }

    /** Puts standby on [window] or takes it off: the bars and the screen-on flag. */
    fun applyTo(window: Window, active: Boolean) {
        val ctl = WindowCompat.getInsetsController(window, window.decorView)
        if (active) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ctl.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            ctl.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    /** One place in the app: standby follows [playerOpen] and is put on the window while it is on and the player open. */
    @androidx.compose.runtime.Composable
    fun Apply(window: Window, open: () -> Boolean) {
        // (read here: the tap that opens or shuts the player composed the whole shell for it)
        val playerOpen by androidx.compose.runtime.remember(open) { androidx.compose.runtime.derivedStateOf(open) }
        androidx.compose.runtime.SideEffect { follow(playerOpen) }
        val active = on && playerOpen
        androidx.compose.runtime.DisposableEffect(active) {
            if (active) applyTo(window, true)
            onDispose { if (active) applyTo(window, false) }
        }
    }
}
