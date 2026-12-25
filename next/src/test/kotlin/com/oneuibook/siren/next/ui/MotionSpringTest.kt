package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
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
 * docs/CIDER_MOTION_PLAN.md stage 2 (user 12-23 "애니메이션 쫀쫀함이 너무 달라"): every movement of the player goes on from the
 * finger's speed on a spring that never passes its end (no "또잉").
 */
class MotionSpringTest {
    private val clock = BroadcastFrameClock()
    private val scope = CoroutineScope(Dispatchers.Unconfined + clock + Job())
    private val motion = PlayerMotion(scope)
    private val all = mapOf("open" to motion.open, "expand" to motion.expand, "lyrics" to motion.lyrics, "sheet" to motion.sheet, "pane2" to motion.pane2)
    private var t = 0L

    @After fun stop() = scope.cancel()

    private fun frame(ms: Long) { t += ms * 1_000_000L; clock.sendFrame(t) }

    /** The place of [a] every [ms] (8: 120 Hz) until it rests. */
    private fun way(a: Animatable<Float, *>, ms: Long = 8): List<Float> {
        val out = ArrayList<Float>()
        val t0 = t
        frame(0) // (the frame that starts it)
        while (a.isRunning) { frame(ms); out += a.value; assertTrue("it comes to rest", t - t0 < 2_000_000_000L) }
        return out
    }

    @Test fun afterTheFingerItGoesOnAtTheFingersSpeed() {
        for ((name, a) in all) for ((from, v) in listOf(0.4f to 3f, 0.2f to 6f, 0.7f to -4f)) {
            motion.drag(a, from - a.value)
            motion.release(a, v)
            // (its first millisecond: after it the spring speeds a slow one up)
            val first = (way(a, 1).first() - from) / 0.001f
            assertEquals("$name from $from at $v", 1f, first / v, 0.1f)
        }
    }

    /** docs/PLAYER_STUTTER_PLAN.md T0: where the frame record has a movement at a frame is where it is. */
    @Test fun theRecordKnowsWhereOnItsWayAMovementIs() {
        fun check(a: Animatable<Float, *>, stiffness: Float, to: Float, v: Float?) {
            val from = a.value
            motion.run(a, to, v)
            val way = way(a)
            // (T1: from rest the player itself stands for two frames more, while its pictures are made)
            val still = way.takeWhile { it == from }.size
            assertEquals("frames it waits", if (a === motion.open && v == null) 2 else 0, still)
            way.drop(still).forEachIndexed { i, x -> if (x != to) assertEquals("$i from $from at $v", x,
                from + (to - from) * com.oneuibook.siren.next.browse.Grow.share((i + 1) * 0.008f, stiffness, (v ?: 0f) / (to - from)), 0.002f) }
        }
        for ((a, s) in listOf(motion.open to PlayerMotion.PLAYER_SPRING, motion.sheet to PlayerMotion.PANEL_SPRING)) {
            check(a, s.stiffness, 1f, null); check(a, s.stiffness, 0f, null)
            motion.drag(a, 0.3f); check(a, s.stiffness, 1f, 4f)
            motion.drag(a, -0.2f); check(a, s.stiffness, 0f, -2f)
        }
    }

    /** A late frame: the last moves and the lift arrive together, before the first of them has reached the value. */
    @Test fun letGoWhileAFrameIsLateItGoesByWhereTheFingerHasIt() {
        val waiting = ArrayDeque<Runnable>()
        val late = object : kotlinx.coroutines.CoroutineDispatcher() {
            override fun dispatch(context: kotlin.coroutines.CoroutineContext, block: Runnable) { waiting += block }
        }
        fun catchUp() { while (waiting.isNotEmpty()) waiting.removeFirst().run() }
        val scope = CoroutineScope(late + clock + Job())
        val m = PlayerMotion(scope)
        fun rest() { catchUp(); frame(0); catchUp(); repeat(200) { frame(8); catchUp() } }
        try {
            for (a in listOf(m.open, m.expand, m.lyrics, m.sheet, m.pane2, m.tall)) {
                // (slowly up two thirds of the way, the value a third of it behind)
                repeat(6) { m.drag(a, 0.05f) }
                catchUp()
                assertEquals(0.3f, a.value, 1e-4f)
                repeat(7) { m.drag(a, 0.05f) }
                assertEquals("where the finger is", 0.65f, m.at(a), 1e-4f)
                m.release(a, 0.5f)
                rest()
                assertEquals("up", 1f, a.value)
                // (caught as it goes down again: no move is lost, and it is let go of in the upper half)
                m.run(a, 0f)
                catchUp(); frame(0); catchUp(); while (a.value > 0.4f) { frame(8); catchUp() }
                val from = a.value
                repeat(4) { m.drag(a, 0.1f) }
                m.release(a, 0f)
                assertTrue("from $from", from + 0.4f > 0.5f)
                rest()
                assertEquals("up again from $from", 1f, a.value)
                m.run(a, 0f)
                rest()
                assertEquals("down", 0f, a.value)
                assertEquals("nothing is held", 0f, m.at(a))
            }
        } finally { scope.cancel() }
    }

    @Test fun itNeverPassesItsEndAndRestsExactlyThere() {
        for ((name, a) in all) for (from in listOf(0.05f, 0.3f, 0.6f, 0.95f)) for (v in listOf(-30f, -8f, -2f, 0f, 2f, 8f, 30f)) {
            motion.drag(a, from - a.value)
            motion.release(a, v)
            val end = Settle.target(from, v)
            val way = way(a)
            assertTrue("$name from $from at $v: $way", way.all { it in 0f..1f })
            assertEquals("$name from $from at $v", end, a.value)
            // (once it goes towards its end it never turns back)
            val back = way.zipWithNext().count { (x, y) -> if (end == 1f) y < x - 1e-4f else y > x + 1e-4f }
            assertEquals("$name from $from at $v turns back: $way", 0, back)
        }
    }

    @Test fun aTapStartsItFromRestAndIsThereInItsTime() {
        // (docs/CIDER_MOTION_PLAN.md 6: the lyrics and the sheet as Cider's, the others as long as they took before)
        val most = mapOf("lyrics" to 250, "sheet" to 250, "open" to 340, "expand" to 340, "pane2" to 340)
        for ((name, a) in all) {
            motion.run(a, 1f)
            val way = way(a, 1)
            val at8 = (listOf(0f) + way).filterIndexed { i, _ -> i % 8 == 0 }.zipWithNext { x, y -> y - x }
            assertTrue("$name gathers speed: $at8", at8[0] < at8[1] && at8[1] < at8[2])
            val t99 = way.indexOfFirst { it >= 0.99f } + 1
            assertTrue("$name: 99 % of the way in $t99 ms", t99 in most.getValue(name) * 3 / 4..most.getValue(name))
            assertEquals(name, 1f, a.value)
        }
    }

    @Test fun turnedBackOnItsWayItSlowsDownFirst() {
        for ((name, a) in all) {
            motion.run(a, 1f)
            frame(0)
            var last = 0f
            var speed = 0f
            while (a.value < 0.4f) { last = a.value; frame(8); speed = a.value - last }
            last = a.value
            motion.run(a, 0f)
            frame(0)
            frame(1)
            assertTrue("$name turns in one frame: $speed a frame, then ${a.value - last} in 1 ms", a.value - last > speed / 8f * 0.5f)
            way(a)
            assertEquals(name, 0f, a.value)
        }
    }

    @Test fun theLyricsButtonAndTheSecondPaneTakeTheSameSprings() {
        motion.toggleLyrics()
        assertTrue(way(motion.lyrics).indexOfFirst { it >= 0.99f } * 8 in 180..250)
        motion.panes = true
        motion.toggleSheet()
        assertTrue(way(motion.pane2).indexOfFirst { it >= 0.99f } * 8 in 250..340)
        motion.back(split = false)
        way(motion.pane2)
        assertEquals("gone once it is out", null, motion.second)
    }
}
