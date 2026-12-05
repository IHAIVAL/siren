package com.oneuibook.siren.next

import android.app.Activity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.ui.PlateauActions
import com.oneuibook.siren.next.ui.PlayerHost
import com.oneuibook.siren.next.ui.PlayerMotion
import com.oneuibook.siren.next.ui.PlayerScreen

/**
 * The signed-in app (N6): the pages with the player over them. Until N8 the pages are the test screen; then the browse
 * pages (the browse thread's BrowseHost) and the bottom bar take its place.
 */
@Composable
fun AppShell(app: SirenApp, pages: @Composable (Modifier, () -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    val motion = remember { PlayerMotion(scope) }
    var picker by remember { mutableStateOf(false) }
    val activity = LocalContext.current as Activity
    val d = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val bars = WindowInsets.systemBars
        val display = activity.windowManager.maximumWindowMetrics.bounds
        val win = WindowSpec(
            maxWidth.value, maxHeight.value,
            Insets(bars.getTop(d) / d.density, bars.getBottom(d) / d.density),
            maxOf(display.width(), display.height()) / d.density, minOf(display.width(), display.height()) / d.density,
        )
        // a split window shows the player beside the pages from the start
        if (WindowKind.of(win).split && motion.open.targetValue < 1f) motion.run(motion.open, 1f)
        val actions = remember {
            object : PlateauActions {
                override fun toggle() = app.spotify.toggle()
                override fun next() = app.spotify.next()
                override fun previous() = app.spotify.previous()
                override fun seek(ms: Long) = app.spotify.seek(ms)
                override fun shuffle() = app.spotify.toggleShuffle()
                override fun repeat() = app.spotify.cycleRepeat()
                override fun like() {}
                override fun add() {}
                override fun more() {}
                override fun output() { picker = true }
            }
        }
        val host = remember { object : PlayerHost { override fun output() { picker = true } } }
        PlayerScreen(app, win, motion, host, actions) { m -> pages(m) { motion.run(motion.open, 1f) } }
    }
    if (picker) OutputPickerHost(app, activity) { picker = false }
}
