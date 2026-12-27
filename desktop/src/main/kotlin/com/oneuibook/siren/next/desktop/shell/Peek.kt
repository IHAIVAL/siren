package com.oneuibook.siren.next.desktop.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.ui.MenuHost
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * The left menu that hides itself: whether the mouse has called it over the page. [since]: from when, ms, what will change that has
 * held without a break; null: nothing is about to.
 */
internal data class Peek(val open: Boolean = false, val since: Long? = null) {
    /** What is so at [now]. */
    fun next(now: Long, s: Signs): Peek {
        if (s.off || open && s.pressed) return Peek()
        val stays = if (open) s.edge || s.over || s.held else !s.edge
        if (stays) return Peek(open)
        val from = since ?: now
        return if (now - from >= limit) Peek(!open) else Peek(open, from)
    }

    /** How long from [now] until it is to be asked again though nothing changes. */
    fun wait(now: Long): Long? = since?.let { (it + limit - now).coerceAtLeast(1) }

    private val limit get() = if (open) OUT_MS else IN_MS

    /**
     * [edge]: the mouse is at the window's left edge; [over]: over the menu; [held]: something of the menu is in use; [pressed]: a press
     * went beside it; [off]: it does not come now.
     */
    data class Signs(val edge: Boolean = false, val over: Boolean = false, val held: Boolean = false, val pressed: Boolean = false, val off: Boolean = false)

    companion object {
        const val IN_MS = 120L
        const val OUT_MS = 200L
        /** dp from the window's edge the mouse calls it at. */
        const val EDGE = 6f
    }
}

/** Where the mouse is in the window, for the menu that hides itself. */
@Stable
internal class PeekPointer {
    /** dp; null: not in the window, or it is a finger. */
    var at by mutableStateOf<Offset?>(null)
    /** One of its buttons is down. */
    var down by mutableStateOf(false)
    /** Where the last press began, the mouse's or a finger's. */
    var pressed by mutableStateOf<Offset?>(null)
    /** The keyboard is in the menu. */
    var keys by mutableStateOf(false)
}

/** Around everything: [p] knows the pointer, and nothing is taken from what is under it. */
internal fun Modifier.follows(p: PeekPointer): Modifier = pointerInput(p) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val c = e.changes.first()
            val at = c.position / density
            p.at = at.takeIf { c.type == PointerType.Mouse && e.type != PointerEventType.Exit }
            p.down = c.pressed
            if (e.type == PointerEventType.Press) p.pressed = at else if (!c.pressed) p.pressed = null
        }
    }
}

/** Brings the menu that hides itself and puts it away, in a window [h] dp high. */
@Composable
internal fun Peeks(app: PcApp, p: PeekPointer, menus: MenuHost, h: Float) {
    val shell = app.shell
    val foot by rememberUpdatedState(h - Sizes.FOOT)
    val mode = LocalInputModeManager.current
    DisposableEffect(shell) { onDispose { shell.peek = Peek(); p.keys = false } }
    LaunchedEffect(shell, p) {
        fun Offset.there() = y >= Sizes.TOP && y <= foot
        fun Offset.over() = there() && x <= shell.menuW - Sizes.GAP
        snapshotFlow {
            val at = p.at
            Peek.Signs(edge = at != null && !p.down && !menus.open && at.there() && at.x <= Peek.EDGE, over = at != null && at.over(),
                held = menus.open || p.keys && (app.desk.typing || mode.inputMode == InputMode.Keyboard),
                pressed = !menus.open && p.pressed?.let { !it.over() } == true, off = shell.whole || shell.mini || shell.drawer)
        }.collectLatest { s ->
            while (true) {
                val now = System.nanoTime() / 1_000_000
                shell.peek = shell.peek.next(now, s)
                delay(shell.peek.wait(now) ?: break)
            }
        }
    }
    // (☰'s goes with a press on the play bar too; one on the page is taken by the shade over it)
    LaunchedEffect(shell, p) { snapshotFlow { p.pressed }.collect { if (it != null && it.y > foot) shell.drawer = false } }
}
