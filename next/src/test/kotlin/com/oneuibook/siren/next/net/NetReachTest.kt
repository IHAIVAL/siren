package com.oneuibook.siren.next.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

/** Which servers are away (plan 4): asked on Wi-Fi, for 30 s; never asked on mobile data alone. */
class NetReachTest {
    private val a = NetServer("aaaaaaaa", NetServer.SMB, "", "nas", 445, "Music", listOf(""))
    private val b = a.copy(id = "bbbbbbbb", host = "pc")
    private val l = listOf(a, b)
    private var time = 0L
    private var there = setOf("nas")
    private val asked = ArrayList<String>()
    private val jobs = ArrayDeque<Runnable>()
    private val r = NetReach(Executor { jobs.addLast(it) }, { h, _ -> asked += h; h in there }, { time })
    private fun run() { while (jobs.isNotEmpty()) jobs.removeFirst().run() }

    @Test fun anAnswerIsUsedForHalfAMinute() {
        r.check(l); assertTrue("not asked yet: there", r.down.value.isEmpty())
        run(); assertEquals(setOf(b.id), r.down.value)
        time = 29_000; r.check(l); run(); assertEquals(2, asked.size)
        there = setOf("nas", "pc")
        time = 31_000; r.check(l); run(); assertEquals(4, asked.size); assertTrue(r.down.value.isEmpty())
        r.check(l, again = true); run(); assertEquals(6, asked.size)
    }

    @Test fun outsideEveryServerIsAwayWithoutBeingAsked() {
        assertTrue(r.onNetwork("cell", false, l)); run()
        assertEquals(setOf(a.id, b.id), r.down.value); assertTrue(asked.isEmpty())
        r.check(l, again = true); r.found(a.id); run()
        assertEquals(setOf(a.id, b.id), r.down.value); assertTrue(asked.isEmpty())
        // (home again)
        var done = 0
        assertTrue(r.onNetwork("wifi", true, l) { done++ }); run()
        assertEquals(setOf(b.id), r.down.value); assertEquals(1, done)
        assertFalse("the same network told again", r.onNetwork("wifi", true, l))
    }

    @Test fun anAnswerFromTheNetworkBeforeIsNotKept() {
        there = setOf("nas", "pc")
        r.onNetwork("wifi", true, l)
        r.onNetwork("cell", false, l)
        run()
        assertEquals(setOf(a.id, b.id), r.down.value)
    }

    @Test fun aServerThatStopsAnsweringIsAwayUntilItIsAskedAgain() {
        there = setOf("nas", "pc"); r.check(l); run()
        time = 10_000; r.lost(a.id); assertEquals(setOf(a.id), r.down.value)
        time = 41_000; r.check(l); run(); assertTrue(r.down.value.isEmpty())
        r.lost(a.id); r.forget(a.id); assertTrue(r.down.value.isEmpty())
    }
}
