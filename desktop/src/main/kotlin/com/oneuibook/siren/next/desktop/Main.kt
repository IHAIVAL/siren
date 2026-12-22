package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.delay
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.io.File

/** The PC app's own version (docs/RUST_PC_PLAN.md question 7 is open). */
const val VERSION = "0.1.1"

/** `--check <folder>`: what CI runs, see [SelfCheck]; otherwise the app. */
fun main(args: Array<String>) {
    Libraries.find()
    val check = args.indexOf("--check").takeIf { it >= 0 }?.let { File(args.getOrElse(it + 1) { "." }) }
    val dir = check?.resolve("data") ?: PcApp.dataDir
    val one = OnlyOne.of(dir) ?: return
    val app = PcApp(dir)
    // (never larger than the screen: a handheld has 1280×720 dp, less its taskbar)
    val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val size = DpSize(
        (app.settings.int("window_w") ?: 1200).coerceIn(MIN_W, maxOf(MIN_W, screen.width)).dp,
        (app.settings.int("window_h") ?: 760).coerceIn(MIN_H, maxOf(MIN_H, screen.height)).dp,
    )
    val full = if (app.settings["window_full"] == "true") WindowPlacement.Maximized else WindowPlacement.Floating
    app.start()
    application {
        val state = rememberWindowState(full, position = WindowPosition(Alignment.Center), size = size)
        Window(
            onCloseRequest = {
                app.settings["window_full"] = "${state.placement == WindowPlacement.Maximized}"
                if (state.placement == WindowPlacement.Floating) {
                    app.settings["window_w"] = "${state.size.width.value.toInt()}"
                    app.settings["window_h"] = "${state.size.height.value.toInt()}"
                }
                app.close()
                exitApplication()
            },
            title = "Siren",
            state = state,
            onKeyEvent = { e ->
                // (what a text field did not take)
                val f = when {
                    e.type != KeyEventType.KeyDown -> null
                    e.key == Key.Spacebar -> app::toggle
                    e.key == Key.DirectionRight && e.isCtrlPressed -> app::next
                    e.key == Key.DirectionLeft && e.isCtrlPressed -> app::previous
                    else -> null
                }
                f?.invoke()
                f != null
            },
        ) {
            remember { window.minimumSize = Dimension(MIN_W, MIN_H) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(500)
                    if (one.called()) { state.isMinimized = false; window.toFront(); window.requestFocus() }
                }
            }
            if (check != null) LaunchedEffect(Unit) { SelfCheck(app, check).run(window) }
            PcScreen(app)
        }
    }
}

private const val MIN_W = 420
private const val MIN_H = 560
