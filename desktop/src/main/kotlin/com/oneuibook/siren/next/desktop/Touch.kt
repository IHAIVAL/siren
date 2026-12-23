package com.oneuibook.siren.next.desktop

import androidx.activity.compose.BackStack
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.ComposeScene
import java.awt.AWTEvent
import java.awt.EventQueue
import java.awt.Toolkit
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import javax.swing.SwingUtilities

/**
 * A finger on the PC's screen. Windows hands Java a finger as the mouse, and Compose lets nothing be dragged by a mouse, so
 * no list would move under a finger and no page be pushed aside. What the first button does in [window] is therefore given to
 * the screens as a finger's doing; the wheel, the hovering and the other buttons stay the mouse's. A drag with a mouse moves
 * the lists too, as on the phone's own emulator. The mouse's buttons on the side go back and forward.
 */
@OptIn(InternalComposeUiApi::class)
class Touch private constructor(private val window: ComposeWindow, private val forward: () -> Unit, private val scene: () -> ComposeScene?) : EventQueue() {
    private var down = false

    override fun dispatchEvent(e: AWTEvent) {
        if (e is MouseEvent && take(e)) return
        super.dispatchEvent(e)
    }

    private fun take(e: MouseEvent): Boolean {
        if (SwingUtilities.getWindowAncestor(e.component) !== window && e.component !== window) return false
        if (e.id == MouseEvent.MOUSE_PRESSED && e.button == SIDE) { BackStack.back(); return true }
        if (e.id == MouseEvent.MOUSE_PRESSED && e.button == SIDE + 1) { forward(); return true }
        val type = when {
            e.id == MouseEvent.MOUSE_PRESSED && e.button == MouseEvent.BUTTON1 -> PointerEventType.Press
            e.id == MouseEvent.MOUSE_DRAGGED && down -> PointerEventType.Move
            e.id == MouseEvent.MOUSE_RELEASED && e.button == MouseEvent.BUTTON1 && down -> PointerEventType.Release
            else -> return false
        }
        // (the window's own frame is not the screens')
        val at = SwingUtilities.convertPoint(e.component, e.point, window.contentPane)
        if (type == PointerEventType.Press && !window.contentPane.contains(at)) return false
        val to = scene() ?: return false
        if (type == PointerEventType.Press) {
            // (the mouse that hovered is no longer there: it would be a second pointer beside the finger)
            to.sendPointerEvent(PointerEventType.Exit, place(at.x, at.y), timeMillis = e.`when`, type = PointerType.Mouse)
            e.component.requestFocusInWindow()
        }
        down = type != PointerEventType.Release
        val held = PointerButtons(isPrimaryPressed = down)
        to.sendPointerEvent(type, place(at.x, at.y), timeMillis = e.`when`, type = PointerType.Touch, buttons = held, nativeEvent = e, button = PointerButton.Primary)
        return true
    }

    private fun place(x: Int, y: Int): Offset {
        val k = window.graphicsConfiguration.defaultTransform.scaleX.toFloat()
        return Offset(x * k, y * k)
    }

    companion object {
        private const val SIDE = 4

        /** On the window's thread, once [window] is shown; what became of it, for the report. */
        fun on(window: ComposeWindow, forward: () -> Unit): String {
            val find = { runCatching { sceneOf(window) } }
            find().exceptionOrNull()?.let { return "as a mouse: $it" }
            Toolkit.getDefaultToolkit().systemEventQueue.push(Touch(window, forward) { find().getOrNull() })
            return "ok"
        }

        /** Compose has no way in for a pointer's kind in a window yet, so its scene is taken by the fields' names (Compose 1.13.0). */
        private fun sceneOf(window: ComposeWindow): ComposeScene {
            fun Any.part(name: String): Any {
                var c: Class<*>? = javaClass
                while (c != null) {
                    c.declaredFields.firstOrNull { it.name == name }?.let { f -> f.isAccessible = true; f.get(this)?.let { return it } }
                    c.declaredMethods.firstOrNull { it.parameterCount == 0 && (it.name == name || it.name == "get" + name.replaceFirstChar(Char::uppercase)) }
                        ?.let { m -> m.isAccessible = true; m.invoke(this)?.let { return it } }
                    c = c.superclass
                }
                throw NoSuchFieldException("$name in ${javaClass.name}")
            }
            return window.part("composePanel").part("_composeContainer").part("mediator").part("scene") as ComposeScene
        }
    }
}
