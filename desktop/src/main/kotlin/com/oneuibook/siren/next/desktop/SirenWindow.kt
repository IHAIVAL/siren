package com.oneuibook.siren.next.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.awt.SwingWindow
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import com.oneuibook.siren.next.desktop.design.Motion
import org.jetbrains.skiko.SkiaLayerAnalytics
import java.awt.Dimension
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.JFrame

/**
 * Siren's window: what Compose's own `Window` does with [state], over a window that is made here, so that its drawing can be told
 * to [drawing] (Compose has no way to ask for that later). [state] and the window follow each other: what the user does with the
 * window is in [state] at once, what the app sets there reaches the window with the next frame. [first]: with the window before
 * anything is in it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SirenWindow(
    state: WindowState, visible: Boolean, title: String, smallest: Dimension, drawing: SkiaLayerAnalytics, onClose: () -> Unit,
    onPreviewKeyEvent: (KeyEvent) -> Boolean, onKeyEvent: (KeyEvent) -> Boolean, first: (ComposeWindow) -> Unit = {},
    content: @Composable FrameWindowScope.() -> Unit,
) {
    val close by rememberUpdatedState(onClose)
    val scope = rememberCoroutineScope()
    val there = remember { WindowSync() }
    SwingWindow(
        visible = visible,
        onPreviewKeyEvent = onPreviewKeyEvent,
        onKeyEvent = onKeyEvent,
        create = {
            ComposeWindow(skiaLayerAnalytics = drawing, coroutineContext = scope.coroutineContext + Motion).apply {
                defaultCloseOperation = JFrame.DO_NOTHING_ON_CLOSE
                this.title = title
                minimumSize = smallest
                addWindowListener(object : WindowAdapter() { override fun windowClosing(e: WindowEvent) = close() })
                there.hear(this, state)
                first(this)
            }
        },
        dispose = { it.dispose() },
        update = { there.give(it, state) },
        content = content,
    )
}

/** Keeps a window and its [WindowState] the same: each side's last word is remembered, so that neither hears itself. */
private class WindowSync {
    private var size: DpSize? = null
    private var position: WindowPosition? = null
    private var placement: WindowPlacement? = null
    private var minimized: Boolean? = null

    fun hear(w: ComposeWindow, state: WindowState) {
        w.addWindowStateListener {
            placement = w.placement.also { state.placement = it }
            minimized = w.isMinimized.also { state.isMinimized = it }
        }
        w.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(e: ComponentEvent) {
                placement = w.placement.also { state.placement = it }
                size = DpSize(w.width.dp, w.height.dp).also { state.size = it }
            }
            override fun componentMoved(e: ComponentEvent) { position = WindowPosition(w.x.dp, w.y.dp).also { state.position = it } }
        })
    }

    fun give(w: ComposeWindow, state: WindowState) {
        // (a window that fills the screen keeps its size and place; one not shown yet gets those it has when it no longer does)
        val free = !w.isVisible || state.placement == WindowPlacement.Floating
        if (state.size != size) {
            if (free) w.setSize(state.size.width.value.toInt(), state.size.height.value.toInt())
            size = state.size
        }
        if (state.position != position) {
            if (free) w.put(state.position)
            position = state.position
        }
        if (state.placement != placement) { w.placement = state.placement; placement = state.placement }
        if (state.isMinimized != minimized) { w.isMinimized = state.isMinimized; minimized = state.isMinimized }
    }

    /** At its place, or in the middle of its screen's free part when none is said. */
    private fun Window.put(at: WindowPosition) {
        if (at.isSpecified) { setLocation(at.x.value.toInt(), at.y.value.toInt()); return }
        val screen = graphicsConfiguration.bounds
        val bars = Toolkit.getDefaultToolkit().getScreenInsets(graphicsConfiguration)
        setLocation(screen.x + bars.left + (screen.width - bars.left - bars.right - width) / 2, screen.y + bars.top + (screen.height - bars.top - bars.bottom - height) / 2)
    }
}
