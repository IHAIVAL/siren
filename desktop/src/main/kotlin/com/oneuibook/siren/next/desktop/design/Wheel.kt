package com.oneuibook.siren.next.desktop.design

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.look.Moving
import java.awt.event.MouseWheelEvent
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The wheel over a page as Windows' browsers turn it: a notch goes 100 dp for the three lines Windows is set to by default, and as
 * much more or less as the user has set there; it starts at once and comes to rest in about a sixth of a second, and notches
 * that come meanwhile are added to the way that is left. What comes in parts of a notch (a touchpad) goes as far as it says, at once.
 *
 * It takes the wheel before the shelves on the page do: they have it with Shift, or turned sideways.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.wheel(page: ScrollableState): Modifier = composed {
    val scope = rememberCoroutineScope()
    val roll = remember(page) { Roll(page, scope) }
    DisposableEffect(page) { onDispose { Over.pages -= page } }
    onPointerEvent(PointerEventType.Enter) { if (it.changes.first().type == PointerType.Mouse && page !in Over.pages) Over.pages += page }.onPointerEvent(PointerEventType.Exit) { Over.pages -= page }
        .onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { e ->
        val by = e.changes.first().scrollDelta
        if (by.y == 0f || e.keyboardModifiers.isShiftPressed || abs(by.x) > abs(by.y)) return@onPointerEvent
        e.changes.forEach { it.consume() }
        Moving.scroll()
        roll.turn(by.y * lines(e) / 3f * NOTCH.dp.toPx(), whole = by.y == by.y.toInt().toFloat())
    }
}

/** The pages the mouse is over: only theirs have their bar. */
internal object Over { val pages = mutableStateListOf<ScrollableState>() }

/** What one notch of the wheel goes, dp, with Windows' own three lines. */
internal const val NOTCH = 100f

/** How many lines a notch is for the user (Windows: 설정 > 마우스); a whole screen at a time is taken as nine. */
private fun lines(e: PointerEvent): Float {
    val w = e.awtEventOrNull as? MouseWheelEvent ?: return 3f
    return if (w.scrollType == MouseWheelEvent.WHEEL_BLOCK_SCROLL) 9f else w.scrollAmount.coerceIn(1, 30).toFloat()
}

/** The way a page has still to go. */
internal class Roll(private val page: ScrollableState, private val scope: CoroutineScope) {
    private var left = 0f
    private var going: Job? = null

    fun turn(px: Float, whole: Boolean) {
        // (the other way: what was left of the first way is not gone any more)
        if (left != 0f && (left > 0f) != (px > 0f)) left = 0f
        if (!whole) { going?.cancel(); left = 0f; page.dispatchRawDelta(px); return }
        left += px
        if (going?.isActive == true) return
        going = scope.launch {
            try {
                page.scroll(MutatePriority.Default) {
                    var last = 0L
                    while (abs(left) >= 0.5f) {
                        val now = withFrameNanos { it }
                        val ms = if (last == 0L) FIRST else ((now - last) / 1e6f).coerceIn(1f, 50f)
                        last = now
                        val step = if (abs(left) < 1f) left else left * part(ms)
                        val went = scrollBy(step)
                        left -= step
                        // (the page's end)
                        if (abs(went) < abs(step) * 0.5f && abs(step) > 1f) left = 0f
                    }
                }
            } finally { left = 0f }
        }
    }

    companion object {
        /** Two thirds of the way are gone after this many ms. */
        private const val EASE = 45f
        private const val FIRST = 16f
        /** The part of what is left that is gone in [ms]. */
        fun part(ms: Float): Float = 1f - exp(-ms / EASE)
    }
}
