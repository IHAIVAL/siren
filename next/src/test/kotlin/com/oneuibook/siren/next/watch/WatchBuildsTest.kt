package com.oneuibook.siren.next.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 폰에서 워치 앱 설치: which Siren the watch has, from what the system lists and what its Siren said last. */
class WatchBuildsTest {
    private val hour = 3_600_000L
    private fun of(vararg listed: String, said: Long? = null, ago: Long = 0) = WatchBuilds.of(listed.toSet(), said, ago)

    @Test fun noneWithoutAWordOfIt() { assertNull(of()); assertNull(of("something_else", "siren_watch_bx")) }
    @Test fun whatTheSystemLists() { assertEquals(190L, of("siren_watch_b190")); assertEquals(190L, of("siren_watch_b190", said = 183, ago = hour)) }
    /** The list is minutes behind an install. */
    @Test fun whatItJustSaidGoesFirst() { assertEquals(190L, of("siren_watch_b183", said = 190, ago = 1000)); assertEquals(190L, of(said = 190, ago = 1000)) }
    @Test fun oneTakenOffIsGone() { assertNull(of(said = 190, ago = hour)) }
    /** Before 3.14.0 it neither lists nor says its build, but it does say something. */
    @Test fun anOldOneIsOld() { assertEquals(0L, of(said = 0, ago = 30 * 24 * hour)) }
}
