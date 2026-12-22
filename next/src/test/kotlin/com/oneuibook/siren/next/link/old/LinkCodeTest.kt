package com.oneuibook.siren.next.link.old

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

    /** (2.9.5: codes are no longer made, only 2.9.0 groups' kept codes read; new groups get [LinkCode.newSecret]) */
    @Test fun codesAreTwentyOfTheThirtyTwo() {
        assertEquals(20, LinkCode.LENGTH)
        assertEquals(32, LinkCode.ALPHABET.toSet().size)
        assertTrue(LinkCode.ALPHABET.none { it in "01IO" })
    }

    /** 2.9.5: a 2.9.0 group's code read as bytes gives that group's same key and tag (they keep working). */
    @Test fun anOldCodeAsASecretIsTheSameGroup() {
        assertEquals(LinkCode.group(code), LinkCode.group(code.toByteArray()))
        assertTrue(LinkCode.key(code).contentEquals(LinkCode.key(code.toByteArray())))
        val a = LinkCode.newSecret(); val b = LinkCode.newSecret()
        assertEquals(LinkCode.SECRET, a.size)
        assertTrue(!a.contentEquals(b))
        assertNotEquals(LinkCode.group(a), LinkCode.group(b))
    }

    @Test fun typedCodesAreReadLoosely() {
        assertEquals(code, LinkCode.normalize("2345-6789-abcd-efgh-jklm"))
        assertEquals(code, LinkCode.normalize(" 2345 6789 ABCD EFGH JKLM "))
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
