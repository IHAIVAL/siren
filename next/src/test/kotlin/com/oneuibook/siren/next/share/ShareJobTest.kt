package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.lyrics.Backing
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which lyric lines there are to choose from for a picture, and which one the share screen opens with. */
@RunWith(RobolectricTestRunner::class)
class ShareJobTest {
    private val t = Track(TrackId("spotify:job1"), "Paper Moon", "Made Up Band", "album", 180_000)
    private val words = Lyrics(listOf(
        Line(0, 0, "borrowed timing", note = true),
        Line(500, 0, "作词 : Someone"),
        Line(8_000, 11_000, "first", trans = "첫 줄", pron = "퍼스트"),
        Line(12_000, 15_000, "again"),
        Line(16_000, 17_000, ""),
        Line(18_000, 20_000, "again"),
        Line(22_000, 24_000, "last", trans = "마지막"),
    ), synced = true)

    /** Credits, blanks and the borrowed-timing note never go on a picture; a line's translation does, its pronunciation does not. */
    @Test fun onlySungLinesWithTheirTranslations() {
        val job = ShareJob.lyrics(t, words, 1)
        assertEquals(listOf(ShareLine("first", "첫 줄"), ShareLine("again"), ShareLine("again"), ShareLine("last", "마지막")), job.lines.map { it.copy(sung = null) })
        // when each is sung goes with it, for a film; lyrics without times have none
        assertEquals(listOf(8_000L, 12_000L, 18_000L, 22_000L), job.lines.map { it.sung!!.startMs })
        for (l in job.lines) assertEquals(l.text.length, l.sung!!.spans.last().toChar)
        assertEquals(listOf(null, null), ShareJob.lyrics(t, Lyrics(listOf(Line(-1, 0, "one"), Line(-1, 0, "two")), synced = false), 0).lines.map { it.sung })
        assertEquals(1, job.at)
        assertEquals("Paper Moon" to "Made Up Band", job.title to job.artist)
    }

    private val duet = Lyrics(listOf(
        Line(500, 0, "作词 : Someone"),
        Line(1_000, 4_000, "Leave the light on", trans = "불을 켜 둬", voice = 1, backing = Backing(3_500, 5_500, "light on", trans = "켜 둬")),
        Line(5_000, 7_000, "I will be home", trans = "집에 갈게", voice = 2, backing = Backing(6_500, 7_800, "be home")),
        Line(8_000, 9_000, "Two windows", voice = -1),
        Line(10_000, 11_000, "One more mile", voice = 2),
    ), synced = true)

    /** (user 12-26, "공유할때 좌우로 안떠") a duet's lines go on the picture on the side they have on the lyrics page, with their background vocals. */
    @Test fun aDuetsLinesKeepTheirSides() {
        val lines = ShareJob.lyrics(t, duet, 0).lines
        val page = LyricsTimeline.shown(duet, sing = false, preview = false).filter { !it.credit }
        assertEquals(listOf(false, true, false, true), page.map { it.right })
        assertEquals(page.map { Triple(it.text, it.right, it.behind?.text) }, lines.map { Triple(it.text, it.right, it.behind) })
        assertEquals(listOf("light on", "be home", null, null), lines.map { it.behind })
        // some of them: each where it was, also where the first chosen is the other singer's
        assertEquals(listOf(true, false), ShareLine.together(lines.slice(1..2)).map { it.right })
        assertEquals(lines, ShareLine.together(lines))
        // only one singer's: as any song's
        for (one in listOf(listOf(1, 3), listOf(0, 2), listOf(1))) assertEquals(one.map { lines[it].copy(right = false, behind = null) }, ShareLine.together(one.map { lines[it] }))
    }

    /** A line held on the lyrics page is the same line among those to choose from, also one sung twice; a credit is none. */
    @Test fun theLineHeldOnThePageIsTheOneChosen() {
        val rows = ShareJob.rows(words)
        for (sing in listOf(false, true)) {
            val page = LyricsTimeline.shown(words, sing, preview = false)
            for ((i, l) in page.withIndex()) {
                val at = ShareJob.rowOf(rows, page, i)
                if (l.credit) assertEquals(-1, at) else assertEquals("line $i, sing=$sing", l.text to l.startMs, rows[at].let { it.text to it.startMs })
            }
            assertEquals(4, page.indices.map { ShareJob.rowOf(rows, page, it) }.filter { it >= 0 }.distinct().size)
        }
        assertEquals(-1, ShareJob.rowOf(rows, LyricsTimeline.shown(words, false, preview = false), 99))
    }

    /** From the Aa menu it is the line sung now; none before the first and for lyrics without times. */
    @Test fun theLineSungNow() {
        val rows = ShareJob.rows(words)
        assertEquals(listOf(-1, 0, 0, 1, 2, 3), listOf(100L, 8_000L, 11_500L, 12_100L, 19_000L, 170_000L).map { ShareJob.sung(rows, it) })
        assertEquals(-1, ShareJob.sung(ShareJob.rows(Lyrics(listOf(Line(-1, 0, "one"), Line(-1, 0, "two")), synced = false)), 9_000))
    }
}
