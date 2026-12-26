package com.oneuibook.siren.next.spotify.soloist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnounceTest {
    private val now = mutableListOf<String>()
    private var most = 0
    private fun announce() = Announce("Siren") { p -> val s = "${p.name} ${p.port} ${p.path}"; now += s; most = maxOf(most, now.size); AutoCloseable { now -= s } }
    private val line = "\u001B[2m2026-12-26T05:00:00.123Z\u001B[0m \u001B[34mDEBUG\u001B[0m zc: ZeroConf service on port 41234 path /zc/0"

    @Test fun toldOnceBothAreKnownInEitherOrder() {
        announce().use { a -> a.heard(line); assertTrue(now.isEmpty()); a.wait(true); assertEquals(listOf("Siren 41234 /zc/0"), now) }
        assertTrue("taken down with its player", now.isEmpty())
        announce().use { a -> a.wait(true); assertTrue(now.isEmpty()); a.heard(line); assertEquals(listOf("Siren 41234 /zc/0"), now); assertTrue(a.on) }
    }

    @Test fun downWhenThereIsAnAccountAndNeverTwo() {
        val a = announce()
        a.wait(true); a.heard(line); a.wait(true); a.heard(line)
        // (it may listen somewhere else after the network has changed)
        a.heard(line.replace("41234", "50000"))
        assertEquals(listOf("Siren 50000 /zc/0"), now)
        a.wait(false)
        assertTrue(now.isEmpty())
        a.close()
        a.wait(true); a.heard(line)
        assertTrue("nothing any more after its end", now.isEmpty())
        val next = announce()
        next.wait(true); next.heard(line)
        assertEquals(1, now.size)
        assertEquals(1, most)
        next.close()
    }

    @Test fun nothingElseIsTakenFromWhatItWrites() {
        val a = announce()
        assertEquals("no", a.how)
        a.wait(true)
        for (l in listOf("ZeroConf service starting", "ZeroConf service on port 70000 path /zc", "ZeroConf service on port 0 path /zc", "logged in as someone", "")) a.heard(l)
        assertFalse(a.on)
        assertEquals("not yet", a.how)
        a.heard(line)
        assertEquals("Android has not answered", "asked for", a.how)
        a.wait(false)
        assertEquals("no", a.how)
        val fails = Announce("Siren") { throw IllegalStateException("no such service") }
        fails.wait(true); fails.heard(line)
        assertFalse(fails.on)
        assertEquals("refused, IllegalStateException", fails.how)
    }
}
