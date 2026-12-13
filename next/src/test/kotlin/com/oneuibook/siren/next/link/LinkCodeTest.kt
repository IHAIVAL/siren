package com.oneuibook.siren.next.link

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siren 링크 §3: the 연결 코드 and what is made from it (values checked against Python's hmac/hashlib HKDF). */
class LinkCodeTest {
    private val code = "23456789ABCDEFGHJKLM"

    @Test fun keyAndGroupAreFixedForACode() {
        assertEquals("c2560939462e", LinkCode.group(code))
        assertEquals("cf4f914feaf6d2106d48932414791e9e9701fd83ab9c4d50fc3ce355d21e1e0e", LinkCode.key(code).joinToString("") { "%02x".format(it) })
    }

    @Test fun codesAreTwentyOfTheThirtyTwo() {
        val c = LinkCode.make()
        assertEquals(20, c.length)
        assertTrue(c.all { it in LinkCode.ALPHABET })
        assertEquals(32, LinkCode.ALPHABET.toSet().size)
        assertTrue(LinkCode.ALPHABET.none { it in "01IO" })
        assertNotEquals(LinkCode.make(), LinkCode.make())
    }

    @Test fun typedCodesAreReadLoosely() {
        assertEquals(code, LinkCode.normalize("2345-6789-abcd-efgh-jklm"))
        assertEquals(code, LinkCode.normalize(" 2345 6789 ABCD EFGH JKLM "))
        assertEquals("2345-6789-ABCD-EFGH-JKLM", LinkCode.format(code))
        assertNull(LinkCode.normalize("2345-6789-ABCD-EFGH-JKL"))     // one short
        assertNull(LinkCode.normalize("0345-6789-ABCD-EFGH-JKLM"))    // 0 is not one of them
        assertNull(LinkCode.normalize(""))
    }

    @Test fun otherCodesGiveOtherKeys() {
        val other = "23456789ABCDEFGHJKLN"
        assertNotEquals(LinkCode.group(code), LinkCode.group(other))
        assertTrue(!LinkCode.key(code).contentEquals(LinkCode.key(other)))
    }
}
