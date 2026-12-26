package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent

/** What the wheel does beside turning pages: Ctrl with it makes everything larger, and over the play bar it is the volume. */
class Wheels {
    /** When it last turned something else than the volume, ms. */
    internal var other = Long.MIN_VALUE / 2
    /** The time before the turn that is being handed down. */
    internal var before = other
    private var part = 0f

    /** Whole notches out of [by], which a touchpad gives in parts; what is left waits for the next. */
    internal fun notches(by: Float): Int {
        if (part != 0f && (part > 0f) != (by > 0f)) part = 0f
        part += by
        return part.toInt().also { part -= it }
    }

    internal companion object {
        /** A page's roll that comes to the play bar goes on this long, ms, before it is one for the volume. */
        const val REST_MS = 400L
    }
}

/** Around everything: Ctrl with the wheel, before any page has it; and any other turn is known to the play bar. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.wheels(app: PcApp, w: Wheels): Modifier = onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { e ->
    val c = e.changes.first()
    w.before = w.other
    w.other = c.uptimeMillis
    if (!e.keyboardModifiers.isCtrlPressed || c.scrollDelta.y == 0f) return@onPointerEvent
    e.changes.forEach { it.consume() }
    w.notches(c.scrollDelta.y).let { if (it != 0) app.zoom.step(-it) }
}

/** The play bar: a notch of the wheel over it is a step of the volume, as over the volume's own line. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.turnsVolume(app: PcApp, w: Wheels): Modifier = onPointerEvent(PointerEventType.Scroll) { e ->
    val c = e.changes.first()
    if (c.isConsumed) { w.other = w.before; return@onPointerEvent }
    if (c.scrollDelta.y == 0f || e.keyboardModifiers.isShiftPressed) return@onPointerEvent
    c.consume()
    // (a page's roll the pointer left on its way here: it stays that one until the wheel rests)
    if (c.uptimeMillis - w.before < Wheels.REST_MS) return@onPointerEvent
    w.other = w.before
    w.notches(c.scrollDelta.y).let { if (it != 0) app.shortcuts.louder(-it) }
}
