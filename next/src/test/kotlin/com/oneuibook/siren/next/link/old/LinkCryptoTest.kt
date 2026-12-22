package com.oneuibook.siren.next.link.old

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siren 링크 §3: sealed messages open only with the group's key, from the device that sealed them, unchanged, once. */
class LinkCryptoTest {
    private val c = LinkCrypto(LinkCode.key("23456789ABCDEFGHJKLM"), "g1")

    @Test fun roundTrip() {
        val box = c.seal("deviceaaaa", "hello".toByteArray())
        assertArrayEquals("hello".toByteArray(), c.open("deviceaaaa", box))
        // (a new nonce each time)
        assertFalse(box.contentEquals(c.seal("deviceaaaa", "hello".toByteArray())))
    }

    @Test fun oneChangedByteIsRefused() {
        val box = c.seal("deviceaaaa", "hello".toByteArray())
        for (i in box.indices) {
            val bad = box.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertNull("byte $i", c.open("deviceaaaa", bad))
        }
    }

    @Test fun anotherSenderOrKeyOrGroupIsRefused() {
        val box = c.seal("deviceaaaa", "hello".toByteArray())
        assertNull(c.open("devicebbbb", box))
        assertNull(LinkCrypto(LinkCode.key("23456789ABCDEFGHJKLN"), "g1").open("deviceaaaa", box))
        assertNull(LinkCrypto(LinkCode.key("23456789ABCDEFGHJKLM"), "g2").open("deviceaaaa", box))
        assertNull(c.open("deviceaaaa", ByteArray(10)))
    }

    @Test fun replaysAndOldMessagesAreDropped() {
        var now = 1_000_000L
        val r = LinkCrypto.Replay { now }
        assertTrue(r.fresh(1, now))
        assertFalse(r.fresh(1, now))                         // the same again
        assertFalse(r.fresh(2, now - 61_000))                // more than a minute old
        assertFalse(r.fresh(3, now + 61_000))                // from a clock far ahead
        assertTrue(r.fresh(4, now - 30_000))
        now += 200_000
        assertTrue(r.fresh(5, now))
    }
}
