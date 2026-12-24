package com.oneuibook.siren.next.desktop

import android.widget.Toast
import androidx.activity.compose.BackStack
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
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
import com.oneuibook.siren.next.settings.PcSettings
import kotlinx.coroutines.delay
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import javax.imageio.ImageIO

/** The PC app's own version (docs/RUST_PC_PLAN.md question 7 is open). */
const val VERSION = "0.6.0"

/** `--check <folder>`: what CI runs, see [SelfCheck]; otherwise the app. */
fun main(args: Array<String>) {
    Libraries.find()
    val check = args.indexOf("--check").takeIf { it >= 0 }?.let { File(args.getOrElse(it + 1) { "." }) }
    val dir = check?.resolve("data") ?: PcApp.dataDir
    val one = OnlyOne.of(dir) ?: return
    var made: PcApp? = null
    EventQueue.invokeAndWait { made = PcApp(dir) }
    val app = made!!
    PcSettings.page = { _, page, padding, root -> PcSettingsPage(app, page, padding, root) }
    Toast.shown = { app.browse.menu.say(it) }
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
                    e.key == Key.Escape || e.key == Key.DirectionLeft && e.isAltPressed -> ({ BackStack.back(); Unit })
                    e.key == Key.DirectionRight && e.isAltPressed -> ({ app.trail.forward(); Unit })
                    e.key == Key.K && e.isCtrlPressed -> ({ app.layout.search(app.browse) })
                    e.key == Key.Spacebar -> app.play::toggle
                    e.key == Key.DirectionRight && e.isCtrlPressed -> app.play::next
                    e.key == Key.DirectionLeft && e.isCtrlPressed -> app.play::previous
                    else -> null
                }
                f?.invoke()
                f != null
            },
        ) {
            remember {
                window.minimumSize = Dimension(MIN_W, MIN_H)
                // (the phone's icon: next/src/main/res/drawable/ic_launcher_siren_*.xml)
                window.iconImage = ImageIO.read(PcApp::class.java.getResource("/siren.png"))
            }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(500)
                    if (one.called()) { state.isMinimized = false; window.toFront(); window.requestFocus() }
                }
            }
            if (check != null) LaunchedEffect(Unit) { SelfCheck(app, check).run(window) }
            LaunchedEffect(state.isMinimized) { app.visible = !state.isMinimized; app.browse.onScreen(app.visible) }
            DisposableEffect(Unit) {
                val seen = object : WindowAdapter() { override fun windowGainedFocus(e: WindowEvent) = app.inFront() }
                window.addWindowFocusListener(seen)
                onDispose { window.removeWindowFocusListener(seen) }
            }
            LaunchedEffect(Unit) { app.keys.start(window.windowHandle) }
            LaunchedEffect(Unit) { app.touch = Touch.on(window) { app.trail.forward() } }
            PcShell(app, screen = screen.width.toFloat() to screen.height.toFloat())
        }
    }
}

private const val MIN_W = 420
private const val MIN_H = 560
