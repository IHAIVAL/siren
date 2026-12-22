package com.oneuibook.siren.next.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** 3.8.1 (the golden records' finding, user "ㅇㅇ" 12-22): a time in the middle of an LRC line no longer cuts off what stands before it. */
class LrcMidTimeTest {
    private fun lines(lrc: String) = LyricsText.parse(lrc, null)!!.lines
    private fun shown(lrc: String) = lines(lrc).map { it.startMs to it.text }

    @Test fun aTimeInTheMiddleKeepsTheWholeLine() {
        assertEquals(listOf(10_000L to "one two", 15_000L to "three"), shown("[00:10.00]one [00:12.00]two\n[00:15.00]three"))
        assertEquals("spaces on both sides of the mark", listOf(10_000L to "one two"), shown("[00:10.00]one [00:12.00] two"))
        assertEquals("no space where the line has none", listOf(10_000L to "夜に駆ける"), shown("[00:10.00]夜に[00:12.00]駆ける"))
        assertEquals("several", listOf(10_000L to "a b c"), shown("[00:10.00]a [00:11.00]b [00:12.00]c"))
    }

    @Test fun aTimeAtTheEndKeepsTheLine() = assertEquals(listOf(15_000L to "three"), shown("[00:15.00]three[00:16.00]"))

    @Test fun aRepeatedLineIsStillShownAtEachOfItsTimes() {
        assertEquals(listOf(2_000L to "again", 10_000L to "again"), shown("[00:10.00][00:02.00]again"))
        assertEquals("its times apart", listOf(2_000L to "again", 10_000L to "again"), shown("[00:10.00] [00:02.00] again"))
        assertEquals("and with a mark inside", listOf(2_000L to "a b", 10_000L to "a b"), shown("[00:10.00][00:02.00]a [00:12.00]b"))
    }

    @Test fun oneStrayMarkDoesNotMakeTheFileWordSynced() = assertFalse(LyricsText.parse("[00:10.00]one [00:12.00]two", null)!!.wordSynced)

    @Test fun whatStandsBeforeTheFirstWordTimeIsSungFromTheLinesTime() {
        val l = lines("[00:01.00]la <00:01.20>one <00:01.90>two").single()
        assertEquals("la one two", l.text)
        assertEquals(listOf(Word(1000, 200, "la "), Word(1200, 700, "one "), Word(1900, 500, "two")), l.words)
        assertEquals("a singer's mark is no lyric", "one", lines("[00:01.00]v1: <00:01.00>one").single().text)
    }

    @Test fun aLineWithoutMarksIsAsItWas() {
        assertEquals("inner spaces kept", listOf(1_000L to "a  b"), shown("[00:01.00] a  b "))
        assertNull(lines("[00:01.00]a").single().words)
    }
}
