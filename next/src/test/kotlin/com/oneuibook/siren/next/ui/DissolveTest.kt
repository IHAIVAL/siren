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
}
