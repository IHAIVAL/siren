package com.oneuibook.siren.next.ui

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlin.math.sign

/**
 * One finger along [way], for what is moved by hand (the account picture and its card, the source toggle, a sheet's
 * head): [grab] as it passes the touch slop, [move] by how much more it went (px), [letGo] with its speed at the lift
 * (px a second; none left once it has rested), null when the touch was taken away. [strict]: a drag that is more across
 * than along is left alone. [tap]: where a finger that never went that far was lifted.
 */
internal suspend fun PointerInputScope.fingerDrag(
    way: Orientation, grab: () -> Unit, move: (Float) -> Unit, letGo: (Float?) -> Unit,
    strict: Boolean = false, tap: ((Offset) -> Unit)? = null,
) = awaitEachGesture {
    val flat = way == Orientation.Horizontal
    fun along(o: Offset) = if (flat) o.x else o.y
    val down = awaitFirstDown(requireUnconsumed = false)
    if (tap != null) down.consume()
    var over = 0f
    var across = false
    val reached: (PointerInputChange, Float) -> Unit = { c, o ->
        val d = c.position - down.position
        if (strict && abs(if (flat) d.y else d.x) > abs(along(d))) across = true
        if (!across) { c.consume(); over = o }
    }
    val first = if (flat) awaitHorizontalTouchSlopOrCancellation(down.id, reached) else awaitVerticalTouchSlopOrCancellation(down.id, reached)
    if (first == null) {
        val c = currentEvent.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
        if (tap != null && c.changedToUp() && !c.isOutOfBounds(size, extendedTouchPadding)) { c.consume(); tap(c.position) }
        return@awaitEachGesture
    }
    // (how far the finger went, not where it is on what it moves: that goes with it; a mouse has hardly any slop to go past)
    var gone = over + if (down.type == PointerType.Mouse) 0f else sign(over) * viewConfiguration.touchSlop
    val speed = VelocityTracker()
    speed.addPosition(down.uptimeMillis, Offset.Zero)
    speed.addPosition(first.uptimeMillis, Offset(gone, 0f))
    val on: (PointerInputChange) -> Unit = {
        val by = along(it.positionChange())
        gone += by
        speed.addPosition(it.uptimeMillis, Offset(gone, 0f))
        move(by)
        it.consume()
    }
    var up = false
    grab()
    try {
        move(over)
        up = if (flat) horizontalDrag(first.id, on) else verticalDrag(first.id, on)
        // (moves without a distance are not told above: the lift says how long the finger had been resting)
        if (up) currentEvent.changes.firstOrNull { it.changedToUpIgnoreConsumed() }?.let { speed.addPosition(it.uptimeMillis, Offset(gone, 0f)) }
    } finally {
        letGo(if (up) speed.calculateVelocity().x else null)
    }
}
