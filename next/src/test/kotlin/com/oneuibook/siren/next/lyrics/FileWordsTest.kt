package com.oneuibook.siren.next.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The .lrc beside a song on a music server (docs/NETWORK_SOURCES_PLAN.md 8). */
@RunWith(RobolectricTestRunner::class)
class FileWordsTest {
    private val timed = "\uFEFF[ar:가수]\r\n[00:01.00]夜明け\r\n[00:01.00]새벽\r\n[00:05.50]二行目\r\n[00:05.50]둘째 줄\r\n[00:09.00]三行目\r\n[00:09.00]셋째 줄\r\n"
    private fun provider(synced: Boolean) = Lyrics(listOf(Line(0, text = "p")), synced, "LRCLIB")

    @Test fun timedWordsComeFirst() {
        val l = FileWords.of(timed, "가사 파일", 60_000, true)!!
        assertTrue(l.synced)
        assertEquals("가사 파일", l.source)
        assertEquals(listOf("夜明け", "二行目", "三行目"), l.lines.filter { it.text.isNotBlank() }.map { it.text })
        assertEquals("새벽", l.lines.first { it.text == "夜明け" }.trans)
        var asked = false
        assertEquals(l, FileWords.first(l) { asked = true; provider(true) })
        assertFalse("no provider is asked", asked)
    }

    @Test fun wordsWithoutTimesOnlyWhenNobodyHasSyncedOnes() {
        val l = FileWords.of("첫 줄\n둘째 줄\n[후렴]\n셋째 줄", "가사 파일", 60_000, true)!!
        assertFalse(l.synced)
        assertEquals("LRCLIB", FileWords.first(l) { provider(true) }!!.source)
        assertEquals("가사 파일", FileWords.first(l) { null }!!.source)
        assertNull(FileWords.of("  \n", "x", 0, false)); assertNull(FileWords.of(null, "x", 0, false))
    }
}
