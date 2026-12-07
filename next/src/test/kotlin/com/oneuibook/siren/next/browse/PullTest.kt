package com.oneuibook.siren.next.browse

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Fable 0.0.13 b62 analysis, fix 2 (second recording: scrolling up fast, pull to refresh fired twice within two seconds,
 * each time every row asked again): only a drag that begins with the list at the top pulls, and a pull while the last
 * refresh still loads springs back without asking again.
 */
class PullTest {
    private val clock = object : MonotonicFrameClock {
        var t = 0L
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { t += 16_000_000L; return onFrame(t) }
    }

    private fun run(busy: Boolean = false, drag: (androidx.compose.ui.input.nestedscroll.NestedScrollConnection) -> Unit): Int {
        var n = 0
        val p = Pull()
        val c = p.connection(1f, CoroutineScope(Dispatchers.Unconfined), { busy }) { n++ }
        drag(c)
        runBlocking(clock) { withContext(clock) { c.onPreFling(Velocity.Zero) } }
        return n
    }

    private val user = NestedScrollSource.UserInput

    @Test fun aDragFromTheTopPulls() {
        assertEquals(1, run { c -> repeat(10) { c.onPostScroll(Offset.Zero, Offset(0f, 20f), user) } })
    }

    @Test fun aDragThatScrolledTheListToTheTopDoesNot() {
        assertEquals(0, run { c ->
            // the list moves under the finger first (it was not at the top), then reaches it and the finger goes on
            repeat(5) { c.onPostScroll(Offset(0f, 40f), Offset.Zero, user) }
            repeat(10) { c.onPostScroll(Offset.Zero, Offset(0f, 20f), user) }
        })
    }

    @Test fun aPullWhileTheLastRefreshLoadsSpringsBack() {
        assertEquals(0, run(busy = true) { c -> repeat(10) { c.onPostScroll(Offset.Zero, Offset(0f, 20f), user) } })
    }

    @Test fun theNextDragStartsAfresh() {
        var n = 0
        val c = Pull().connection(1f, CoroutineScope(Dispatchers.Unconfined), { false }) { n++ }
        repeat(5) { c.onPostScroll(Offset(0f, 40f), Offset.Zero, user) }
        runBlocking(clock) { c.onPreFling(Velocity.Zero) }
        repeat(10) { c.onPostScroll(Offset.Zero, Offset(0f, 20f), user) }
        runBlocking(clock) { c.onPreFling(Velocity.Zero) }
        assertEquals(1, n)
    }
}
