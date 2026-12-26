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
import com.oneuibook.siren.next.browse.Desk
import com.oneuibook.siren.next.desktop.ffi.pointer
import com.oneuibook.siren.next.desktop.ffi.watchPointer
import com.oneuibook.siren.next.desktop.meter.Meter
import java.awt.AWTEvent
import java.awt.EventQueue
import java.awt.Toolkit
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import javax.swing.SwingUtilities
import kotlin.math.abs

/**
 * A finger on the PC's screen. Windows hands Java a finger as the mouse, and Compose lets no list be dragged by a mouse, so
 * nothing would move under a finger. What a finger does in the window is therefore given to the screens as a finger's
 * doing, and the mouse's as the mouse's; the native part knows which it is ([Kind]). The mouse's buttons on the side go
 * back and forward.
 */
@OptIn(InternalComposeUiApi::class)
class Touch private constructor(private val window: ComposeWindow, private val kind: Kind, private val hand: Hand, private val forward: () -> Unit,
                                private val scene: () -> ComposeScene?) : EventQueue() {
    /** Who makes the mouse's messages. */
    interface Kind {
        /** Whether a finger made the last one, no more than [ago] ms back; null: not known. */
        fun finger(ago: Long): Boolean?
        /** Looks at the window's panes again: Java may have made new ones. How many it knows. */
        fun watch(): Int
    }

    /** Windows itself, through the native part. */
    private class Windows(private val window: Long) : Kind {
        override fun finger(ago: Long) = runCatching { pointer() }.getOrNull()?.takeIf { it.ago.toLong() <= ago }?.finger
        override fun watch() = runCatching { watchPointer(window).toInt() }.getOrDefault(0)
    }

    override fun dispatchEvent(e: AWTEvent) = Meter.thread.event(e) { if (e !is MouseEvent || !take(e)) super.dispatchEvent(e) }

    private fun take(e: MouseEvent): Boolean {
        if (SwingUtilities.getWindowAncestor(e.component) !== window && e.component !== window) return false
        if (e.id == MouseEvent.MOUSE_PRESSED && e.button == SIDE) { BackStack.back(); return true }
        if (e.id == MouseEvent.MOUSE_PRESSED && e.button == SIDE + 1) { forward(); return true }
        // (the window's own frame is not the screens')
        val at = SwingUtilities.convertPoint(e.component, e.point, window.contentPane)
        if (e.id == MouseEvent.MOUSE_PRESSED && !window.contentPane.contains(at)) return false
        // (Java may come to it late: the message is as old as its event)
        val finger = kind.finger((System.currentTimeMillis() - e.`when`).coerceAtLeast(0) + LATE_MS)
        if (finger == null && e.id == MouseEvent.MOUSE_PRESSED) kind.watch()
        return when (val to = hand.of(e.id, e.button, at.x, at.y, e.`when`, finger, e is MouseWheelEvent)) {
            Hand.To.MOUSE -> false
            Hand.To.NOBODY -> true
            Hand.To.GONE -> { super.dispatchEvent(e); send(PointerEventType.Exit, e, at.x, at.y, PointerType.Mouse, false); true }
            else -> {
                if (to == Hand.To.DOWN && scene() != null) e.component.requestFocusInWindow()
                give(to, finger == false) { what, type, down -> send(what, e, at.x, at.y, type, down) }
            }
        }
    }

    private fun send(what: PointerEventType, e: MouseEvent, x: Int, y: Int, type: PointerType, down: Boolean): Boolean {
        val to = scene() ?: return false
        val k = window.graphicsConfiguration.defaultTransform.scaleX.toFloat()
        val at = Offset(x * k, y * k)
        if (type == PointerType.Mouse) to.sendPointerEvent(what, at, timeMillis = e.`when`, type = type)
        else to.sendPointerEvent(what, at, timeMillis = e.`when`, type = type, buttons = PointerButtons(isPrimaryPressed = down), nativeEvent = e, button = PointerButton.Primary)
        return true
    }

    /**
     * What becomes of each of the mouse's events, as Java has them. [desk] hears who is at the window; [asFinger]: the user
     * has the mouse's first button drag the lists, as a finger does (설정).
     */
    class Hand(private val desk: Desk, private val asFinger: () -> Boolean) {
        /** [DOWN], [DRAG], [UP]: a finger's. [MOUSE]: as it came. [NOBODY]: nothing hears of it. [GONE]: as it came, and then the pointer is gone. */
        enum class To { DOWN, DRAG, UP, MOUSE, NOBODY, GONE }

        /** The first button is down, and given on as a finger. */
        private var touching = false
        /** Where the mouse's own press was, until it has gone [SLACK] from there: a click with a shaking hand is no drag. */
        private var pressX = 0
        private var pressY = 0
        private var still = false
        private var lifted = Long.MIN_VALUE / 2
        /** The second button is a finger's that stayed down (Windows makes that of it). */
        private var byHold = false

        /** [finger]: who made it; null: not known, and then a press is a finger's, as Windows' own touch would have it, and everything else the mouse's. */
        fun of(id: Int, button: Int, x: Int, y: Int, at: Long, finger: Boolean?, wheel: Boolean = false): To {
            if (wheel || finger == false) desk.mouse = true
            if (wheel) return To.MOUSE
            val first = button == MouseEvent.BUTTON1
            return when (id) {
                MouseEvent.MOUSE_PRESSED -> when {
                    first -> {
                        if (finger == true) desk.mouse = false
                        touching = finger != false || asFinger()
                        still = !touching; pressX = x; pressY = y
                        if (touching) To.DOWN else To.MOUSE
                    }
                    finger != true -> To.MOUSE
                    // (a hold the screens have already had as a finger's: its menu is there)
                    touching || at - lifted < HOLD_AFTER_MS -> { byHold = false; To.NOBODY }
                    else -> { desk.mouse = false; byHold = true; To.MOUSE }
                }
                MouseEvent.MOUSE_DRAGGED -> when {
                    touching -> To.DRAG
                    still && abs(x - pressX) <= SLACK && abs(y - pressY) <= SLACK -> To.NOBODY
                    else -> { still = false; if (finger == true) To.NOBODY else To.MOUSE }
                }
                MouseEvent.MOUSE_RELEASED -> when {
                    first && touching -> { touching = false; if (finger != false) lifted = at; To.UP }
                    first -> { still = false; To.MOUSE }
                    finger != true -> To.MOUSE
                    byHold -> { byHold = false; To.GONE }
                    else -> To.NOBODY
                }
                // (a finger leaves nothing lit behind it: Windows moves its unseen mouse there first)
                MouseEvent.MOUSE_MOVED, MouseEvent.MOUSE_ENTERED, MouseEvent.MOUSE_EXITED -> if (finger == true) To.NOBODY else To.MOUSE
                else -> To.MOUSE
            }
        }
    }

    companion object {
        private const val SIDE = 4
        private const val LATE_MS = 500L
        /** dp the mouse may move with its button down and still click: Windows' own measure. */
        internal const val SLACK = 4
        internal const val HOLD_AFTER_MS = 700L
        /** Pref: the mouse's first button drags the lists. */
        const val AS_FINGER = "pc_mouse_finger"

        /** What a finger's [to] is for the screens, handed on one after another by [send], which says whether it could. [stays]: a mouse made it, and is still there. */
        internal fun give(to: Hand.To, stays: Boolean, send: (what: PointerEventType, by: PointerType, down: Boolean) -> Boolean): Boolean {
            // (the mouse that hovered is no longer there: it would be a second pointer beside the finger)
            if (to == Hand.To.DOWN && !send(PointerEventType.Exit, PointerType.Mouse, false)) return false
            val what = when (to) { Hand.To.DOWN -> PointerEventType.Press; Hand.To.DRAG -> PointerEventType.Move; else -> PointerEventType.Release }
            val sent = send(what, PointerType.Touch, to != Hand.To.UP)
            // (what comes with the mouse is back for its next press, without a move in between)
            if (to == Hand.To.UP && stays) send(PointerEventType.Move, PointerType.Mouse, false)
            return sent
        }

        /** On the window's thread, once [window] is shown; what became of it, for the report. */
        fun on(window: ComposeWindow, desk: Desk, asFinger: () -> Boolean, forward: () -> Unit): String {
            val find = { runCatching { sceneOf(window) } }
            find().exceptionOrNull()?.let { return "as a mouse: $it" }
            val kind = Windows(window.windowHandle)
            val panes = kind.watch()
            Toolkit.getDefaultToolkit().systemEventQueue.push(Touch(window, kind, Hand(desk, asFinger), forward) { find().getOrNull() })
            return if (panes > 0) "ok, $panes panes" else "ok, every press a finger's"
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
