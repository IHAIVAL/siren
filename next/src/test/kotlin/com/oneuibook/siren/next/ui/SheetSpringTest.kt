package com.oneuibook.siren.next.ui

import androidx.compose.runtime.BroadcastFrameClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/CIDER_MOTION_PLAN.md stage 2 (user 12-23 "애니메이션 쫀쫀함이 너무 달라"): the queue's sheet goes on from the finger's
 * speed on a spring that never passes its end (no "또잉").
 */
class SheetSpringTest {
    private val clock = BroadcastFrameClock()
    private val scope = CoroutineScope(Dispatchers.Unconfined + clock + Job())
    private val motion = PlayerMotion(scope, open = true)

    @After fun stop() = scope.cancel()

    /** The sheet's place every [ms] (8: 120 Hz) until it rests. */
    private fun way(ms: Long = 8): List<Float> {
        val out = ArrayList<Float>()
        var t = 0L
        clock.sendFrame(t) // (the frame that starts it)
        while (motion.sheet.isRunning) { t += ms * 1_000_000L; clock.sendFrame(t); out += motion.sheet.value; assertTrue("it comes to rest", t < 2_000_000_000L) }
        return out
    }

    @Test fun afterTheFingerItGoesOnAtTheFingersSpeed() {
        for ((from, v) in listOf(0.4f to 3f, 0.2f to 6f, 0.7f to -4f)) {
            motion.drag(motion.sheet, from - motion.sheet.value)
            motion.release(motion.sheet, v)
            // (its first millisecond: after it the spring speeds a slow one up)
            val first = (way(1).first() - from) / 0.001f
            assertEquals("from $from at $v", 1f, first / v, 0.1f)
        }
    }

    @Test fun itNeverPassesItsEndAndRestsExactlyThere() {
        for (from in listOf(0.05f, 0.3f, 0.6f, 0.95f)) for (v in listOf(-30f, -8f, -2f, 0f, 2f, 8f, 30f)) {
            motion.drag(motion.sheet, from - motion.sheet.value)
            motion.release(motion.sheet, v)
            val end = Settle.target(from, v)
            val way = way()
            assertTrue("from $from at $v: $way", way.all { it in 0f..1f })
            assertEquals("from $from at $v", end, motion.sheet.value)
            // (once it goes towards its end it never turns back)
            val back = way.zipWithNext().count { (a, b) -> if (end == 1f) b < a - 1e-4f else b > a + 1e-4f }
            assertEquals("from $from at $v turns back: $way", 0, back)
        }
    }

    @Test fun aTapStartsItFromRest() {
        motion.toggleSheet()
        val way = way()
        val steps = (listOf(0f) + way).zipWithNext { a, b -> b - a }
        assertTrue("it gathers speed: $steps", steps[0] < steps[1] && steps[1] < steps[2])
        val t90 = (way.indexOfFirst { it >= 0.9f } + 1) * 8
        assertTrue("90 % of the way in $t90 ms", t90 in 120..170)
        assertEquals(1f, motion.sheet.value)
    }
}
