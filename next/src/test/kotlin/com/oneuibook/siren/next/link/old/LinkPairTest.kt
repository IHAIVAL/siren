package com.oneuibook.siren.next.link.old

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.atomic.AtomicReference

/**
 * 2.9.5 (user 12-14 "코드 6자리까지 줄여도"): pairing with a one-time 6-digit code ([LinkPair]). Two ends run over piped
 * streams on two threads, as two devices over a socket.
 */
class LinkPairTest {
    private class Ends {
        private val hIn = PipedInputStream(1 shl 16); private val jOut = PipedOutputStream(hIn)
        private val jIn = PipedInputStream(1 shl 16); private val hOut = PipedOutputStream(jIn)
        val host = DataInputStream(hIn) to DataOutputStream(hOut)
        val join = DataInputStream(jIn) to DataOutputStream(jOut)
        fun closeHost() { runCatching { hOut.close() }; runCatching { hIn.close() } }
        fun closeJoin() { runCatching { jOut.close() }; runCatching { jIn.close() } }
    }

    /** Runs both sides; the host's failure (or null) and what the joiner got (or its failure). */
    private fun pair(hostCode: String, joinCode: String, secret: ByteArray): Pair<Throwable?, Result<ByteArray>> {
        val e = Ends()
        val hostErr = AtomicReference<Throwable?>(null)
        val t = Thread {
            runCatching { LinkPair.host(e.host.first, e.host.second, hostCode, secret) }.onFailure { hostErr.set(it) }
            e.closeHost()
        }
        t.start()
        val got = runCatching { LinkPair.join(e.join.first, e.join.second, joinCode) }
        e.closeJoin()
        t.join(10_000)
        return hostErr.get() to got
    }

    @Test fun theSameCodeHandsTheGroupSecretOver() {
        val secret = LinkCode.newSecret()
        val (hostErr, got) = pair("482913", "482 913", secret)
        assertNull(hostErr)
        assertArrayEquals(secret, got.getOrThrow())
    }

    /** A 2.9.0 group's code (20 characters as bytes) goes over as it is: that group stays the same. */
    @Test fun anOldGroupsCodeGoesOverToo() {
        val old = "23456789ABCDEFGHJKLM".toByteArray()
        val (hostErr, got) = pair("000001", "000001", old)
        assertNull(hostErr)
        assertEquals(LinkCode.group("23456789ABCDEFGHJKLM"), LinkCode.group(got.getOrThrow()))
    }

    /** A wrong code fails on both sides and nothing of the secret arrives; one wrong bit is enough. */
    @Test fun aWrongCodeFailsOnBothSides() {
        for (wrong in listOf("482912", "999999", "000000")) {
            val (hostErr, got) = pair("482913", wrong, LinkCode.newSecret())
            assertNotNull("host must fail for $wrong", hostErr)
            assertTrue("joiner must fail for $wrong", got.isFailure)
        }
    }

    @Test fun codesAreSixDigitsReadLoosely() {
        repeat(50) { val c = LinkPair.makeCode(); assertEquals(6, c.length); assertTrue(c.all { it in '0'..'9' }) }
        assertEquals("012345", LinkPair.normalize(" 012 345 "))
        assertEquals("012345", LinkPair.normalize("012-345"))
        assertEquals("012 345", LinkPair.format("012345"))
        assertNull(LinkPair.normalize("12345"))
        assertNull(LinkPair.normalize("1234567"))
        assertNull(LinkPair.normalize("12a456"))
    }

    /** All 20 bits of 999 999 (the largest code) are used, lowest first. */
    @Test fun theCodesBits() {
        val b = LinkPair.bits("999999")
        assertEquals(LinkPair.BITS, b.size)
        assertEquals(999_999, b.withIndex().sumOf { (i, v) -> v shl i })
        assertTrue(999_999 < (1 shl LinkPair.BITS))
    }

    /** A commitment names its side: the host's can't be sent back as the joiner's. */
    @Test fun commitmentsAreBoundToTheirSide() {
        val n = ByteArray(LinkPair.NONCE) { it.toByte() }
        val a = ByteArray(65) { 1 }; val b = ByteArray(65) { 2 }
        assertFalse(LinkPair.commit(n, "H", a, b, 1).contentEquals(LinkPair.commit(n, "J", a, b, 1)))
        assertFalse(LinkPair.commit(n, "H", a, b, 1).contentEquals(LinkPair.commit(n, "H", a, b, 0)))
        assertFalse(LinkPair.commit(n, "H", a, b, 1).contentEquals(LinkPair.commit(n, "H", b, a, 1)))
    }

    /** The other side hanging up midway is a failure, not a hang. */
    @Test fun aClosedStreamFails() {
        val e = Ends()
        e.closeHost()
        assertTrue(runCatching { LinkPair.join(e.join.first, e.join.second, "123456") }.exceptionOrNull() is LinkPair.Failed)
    }
}
