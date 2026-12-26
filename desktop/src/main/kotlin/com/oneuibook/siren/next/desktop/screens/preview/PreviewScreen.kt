package com.oneuibook.siren.next.desktop.screens.preview

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.preview.PreviewPage
import kotlin.math.abs
import kotlin.math.sign

/**
 * 미리듣기 in the page's sheet (docs/PREVIEW_FEED_PLAN.md 2.2): the shared page as a PC shows it, where the wheel does what a
 * finger's swipe does. Its keys are [com.oneuibook.siren.next.desktop.PcKeys]'. The way back is the window's own.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PreviewScreen(app: PcApp, a: BrowseActions) {
    val feed = app.browse.preview
    val wheel = remember(feed) { SongWheel { feed?.step(it) } }
    Box(Modifier.fillMaxSize().onPointerEvent(PointerEventType.Scroll, PointerEventPass.Initial) { e ->
        val c = e.changes.first()
        c.consume()
        wheel.turn(c.scrollDelta.y)
    }) { PreviewPage(app.browse, a, PaddingValues(), root = true) }
}

/**
 * The wheel over the songs: a notch is a song, and those that come while it is still on its way belong to the same push. What
 * comes in parts of a notch (a touchpad) is added up to one, and its run-out after that is no other push until it has rested.
 */
internal class SongWheel(private val clock: () -> Long = SystemClock::elapsedRealtime, private val step: (Int) -> Unit) {
    private var sum = 0f
    private var last = 0L
    private var shutTo = 0L

    fun turn(by: Float) {
        if (by == 0f) return
        val now = clock()
        val parts = by != by.toInt().toFloat()
        if (now - last > REST_MS || sum != 0f && sum.sign != by.sign) sum = 0f
        last = now
        if (now < shutTo) { if (parts) shutTo = maxOf(shutTo, now + REST_MS); return }
        sum += by
        if (abs(sum) < 1f) return
        step(sum.sign.toInt())
        sum = 0f
        shutTo = now + SWIPE_MS
    }

    private companion object {
        /** About as long as a song is on its way. */
        const val SWIPE_MS = 350L
        const val REST_MS = 150L
    }
}
