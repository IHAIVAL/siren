package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension
import java.awt.GraphicsEnvironment
import java.io.File

const val VERSION = "0.0.1"

/** `--check <folder>`: what CI runs, see [SelfCheck]; otherwise the window the user goes through. */
fun main(args: Array<String>) {
    Libraries.find()
    val probe = Probe(VERSION)
    val check = args.indexOf("--check").takeIf { it >= 0 }?.let { SelfCheck(probe, File(args.getOrElse(it + 1) { "." })) }
    probe.start()
    // (never larger than the screen: a handheld has 1280×720 dp, less its taskbar)
    val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
    val size = DpSize(minOf(1120, screen.width).dp, minOf(700, screen.height).dp)
    application {
        Window(
            onCloseRequest = { probe.close(); exitApplication() },
            title = "Siren PC 시험",
            state = rememberWindowState(position = WindowPosition(Alignment.Center), size = size),
        ) {
            remember { window.minimumSize = Dimension(460, 520) }
            LaunchedEffect(Unit) { measure(probe, window) }
            check?.let { LaunchedEffect(Unit) { it.run(window) } }
            ProbeScreen(probe)
        }
    }
}

/** Two seconds of frames, once the window has settled. */
@OptIn(ExperimentalComposeUiApi::class)
private suspend fun measure(probe: Probe, window: ComposeWindow) {
    probe.renderer = window.renderApi.toString()
    probe.scale = window.graphicsConfiguration.defaultTransform.scaleX.toFloat()
    val start = withFrameNanos { it }
    var from = start
    var frames = 0
    while (true) {
        val now = withFrameNanos { it }
        if (now - start < 1_000_000_000L) { from = now; continue }
        frames++
        if (now - from >= 2_000_000_000L) {
            probe.fps = (frames * 1e9 / (now - from)).toInt()
            return
        }
    }
}
