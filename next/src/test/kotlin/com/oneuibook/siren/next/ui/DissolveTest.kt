package com.oneuibook.siren.next.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** b68 D7: the dissolve starts all leaving, ends all new, and no point ever goes back on the way. */
class DissolveTest {
    @Test fun curveRunsForwardOnly() {
        assertEquals(0f, Dissolve.curve(0f), 0f)
        assertEquals(1f, Dissolve.curve(1f), 1e-5f)
        var last = -1f
        for (i in 0..100) { val v = Dissolve.curve(i / 100f); assertTrue(v >= last); last = v }
    }

    @Test fun maskWholeAtTheStartGoneAtTheEndNeverBack() {
        for (i in 0..20) {
            val n = i / 20f
            assertEquals("all leaving at 0, n=$n", 1f, Dissolve.alpha(n, 0f), 1e-4f)
            assertEquals("all new at 1, n=$n", 0f, Dissolve.alpha(n, 1f), 1e-4f)
            var last = 2f
            for (k in 0..50) { val a = Dissolve.alpha(n, k / 50f); assertTrue("n=$n t=${k / 50f}", a <= last + 1e-6f); last = a }
        }
    }

    /** docs/FULL_SPEC_PLAN.md F1: it runs its whole length, straight, and the frame record has it by its style. */
    @Test fun aSongsChangeIsInTheRecord() {
        val dv = Dissolve(null, null, null, 1f, false)
        var t = 0L; var half = 0f
        val frames = object : androidx.compose.runtime.MonotonicFrameClock {
            override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R { kotlinx.coroutines.yield(); val r = onFrame(t); if (t == 200_000_000L) half = dv.k.value; t += 10_000_000L; return r }
        }
        kotlinx.coroutines.runBlocking(frames) { dv.run() }
        assertEquals(0.5f, half, 0.03f); assertEquals(1f, dv.k.value, 0f); assertTrue("$t", t in 400_000_000L..430_000_000L)
        val l = com.oneuibook.siren.next.ci.FrameStats.movesLine()
        assertTrue(l, "  song change, fade x1: " in l)
    }

    @Test fun onlyChangesWithoutASlide() {
        assertTrue(Dissolve.wanted(slid = false, hadSong = true, leavingArt = true, incomingArt = true, open = true, animations = true))
        assertFalse("a slide", Dissolve.wanted(true, true, true, true, true, true))
        assertFalse("the first song", Dissolve.wanted(false, false, true, true, true, true))
        assertFalse("no art", Dissolve.wanted(false, true, false, true, true, true))
        assertFalse("shut", Dissolve.wanted(false, true, true, true, false, true))
        assertFalse("animations off", Dissolve.wanted(false, true, true, true, true, false))
    }

    /** 2.0.1 D8 (b69 item 7, "자동전환 1초 튐"): a new dissolve starts at 0, so the leaving stage covers all on the change. */
    @Test fun aNewDissolveCoversAllOnItsFirstFrame() {
        val old = Dissolve(null, null, null, 1f, true)
        kotlinx.coroutines.runBlocking { old.k.snapTo(1f) }
        val dv = Dissolve(null, null, null, 2f, true)
        assertEquals(0f, dv.k.value, 0f)
        for (i in 0..20) assertEquals(1f, Dissolve.alpha(i / 20f, Dissolve.curve(dv.k.value)), 1e-4f)
    }

    /** The share of the picture ([wc] by [hc] cells) still leaving at progress [t], on a finer grid than the knots'. */
    private fun leftShare(wc: Float, hc: Float, seed: Float, t: Float): Float {
        val k = Dissolve.knots(wc, hc, seed)
        var sum = 0f; val nx = 150; val ny = (150 * hc / wc).toInt()
        for (j in 0 until ny) for (i in 0 until nx)
            sum += Dissolve.alpha(Dissolve.even(Dissolve.noise((i + 0.31f) / nx * wc, (j + 0.77f) / ny * hc, seed), k), t)
        return sum / (nx * ny)
    }

    /**
     * 2.0.1 D9 (b69 item 7, "자동전환 1초 튐": 0.6 s with nothing, then all in 0.15 s): the wiped share follows the
     * progress, 25 / 50 / 75 % (±8) on every picture, the 폴드 울트라's main pane and cover screen and a phone.
     */
    @Test fun blotchesSpreadEvenlyOverTheProgress() {
        val shapes = listOf(3.6f to 4.2f, 2.6f to 4.6f, 2.6f to 5.6f, 5.2f to 3.0f)
        val rnd = java.util.Random(7)
        for ((wc, hc) in shapes) repeat(12) {
            val seed = rnd.nextFloat() * 97f
            for (t in floatArrayOf(0.25f, 0.5f, 0.75f)) {
                val wiped = 1f - leftShare(wc, hc, seed, t)
                assertEquals("cells ${wc}x$hc seed $seed at $t", t, wiped, 0.08f)
            }
        }
    }

    /** D9: the first blotch shows within 0.1 s and the last stays until 0.1 s before the end (of [Dissolve.MS]). */
    @Test fun firstBlotchEarlyLastBlotchLate() {
        val edge = 100f / Dissolve.MS
        val early = Dissolve.curve(edge); val late = Dissolve.curve(1f - edge)
        for (seed in floatArrayOf(3f, 41f, 88f)) {
            assertTrue("something wiped at 0.1 s", 1f - leftShare(3.6f, 4.2f, seed, early) > 0.005f)
            assertTrue("something left 0.1 s before the end", leftShare(3.6f, 4.2f, seed, late) > 0.005f)
        }
    }

    @Test fun thresholdRunsFromNothingToAll() {
        assertEquals(-Dissolve.SOFT, Dissolve.threshold(0f), 0f)
        assertEquals(1f + Dissolve.SOFT, Dissolve.threshold(1f), 0f)
        var last = -1f
        for (i in 0..100) { val v = Dissolve.threshold(i / 100f); assertTrue(v >= last); last = v }
    }

    /** D11: the self test's line: the leaving stage whole on the first frame, the wiped shares as the progress. */
    @Test fun selfTestLine() {
        val dv = Dissolve(null, null, null, 13f, true)
        dv.knots(3.6f, 4.2f)
        dv.firstK = 0f
        val line = dv.line()
        assertTrue(line, line.startsWith("dissolve: first frame covered 100 %"))
        for (t in floatArrayOf(0.25f, 0.5f, 0.75f)) assertEquals(t, 1f - dv.leftAt(t), 0.08f)
    }
}
