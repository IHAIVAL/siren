package com.oneuibook.siren.next.desktop.design

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import com.oneuibook.siren.next.ui.ControlsClock
import java.awt.Cursor
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage
import kotlinx.coroutines.delay

/** Whether the mouse, the keys and the screen have been let alone long enough for what lies over a video to go, by the phone's clock ([ControlsClock]). */
@Stable
internal class Stillness {
    private val clock = ControlsClock().apply { opened(SystemClock.elapsedRealtime()) }
    private var before = Offset.Unspecified
    internal var stirs by mutableIntStateOf(0)
    var gone by mutableStateOf(false)
        private set

    /** Any key. */
    fun key() { val t = SystemClock.elapsedRealtime(); clock.touchDown(t); clock.touchUp(t); stir() }

    internal fun hear(e: PointerEvent) {
        val at = e.changes.firstOrNull()?.position ?: return
        val t = SystemClock.elapsedRealtime()
        // (what lies under a resting mouse may move, and that is told as the mouse's moving)
        val moved = at != before
        before = at
        when {
            e.type == PointerEventType.Press || e.changes.any { it.pressed } -> clock.touchDown(t)
            e.type == PointerEventType.Release || e.type == PointerEventType.Scroll || moved -> { clock.touchDown(t); clock.touchUp(t) }
            else -> return
        }
        stir()
    }

    private fun stir() { gone = false; stirs++ }

    internal fun hold(on: Boolean) { clock.hold(on, SystemClock.elapsedRealtime()); if (on) gone = false }

    internal suspend fun wait() {
        while (true) {
            val t = SystemClock.elapsedRealtime()
            gone = !clock.shown(t)
            delay((clock.hideAt(t) ?: return) - t)
        }
    }
}

/** [held]: nothing goes for now, however long nobody touches anything. */
@Composable
internal fun rememberStillness(held: Boolean): Stillness {
    val s = remember { Stillness() }
    LaunchedEffect(held, s.stirs) { s.hold(held); s.wait() }
    return s
}

/** Everything the pointer does here is heard by [s], and the pointer itself goes with what lies over the video. */
internal fun Modifier.stirs(s: Stillness): Modifier = hears { e, pass -> if (pass == PointerEventPass.Initial) s.hear(e) }
    .then(if (s.gone) Modifier.pointerHoverIcon(NONE, overrideDescendants = true) else Modifier)

/** While [gone] a press on what is there but not seen does nothing but bring it back; what lies under it hears of none. */
internal fun Modifier.unless(gone: Boolean): Modifier = hears(through = false) { e, pass -> if (gone && pass == PointerEventPass.Initial && e.type == PointerEventType.Press) e.changes.forEach { it.consume() } }

private val NONE by lazy {
    // (a machine without a screen has no pointer to hide)
    runCatching { PointerIcon(Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "none")) }.getOrElse { PointerIcon(Cursor(Cursor.DEFAULT_CURSOR)) }
}
