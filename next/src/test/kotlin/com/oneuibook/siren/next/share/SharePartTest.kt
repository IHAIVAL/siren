package com.oneuibook.siren.next.share

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.ShareJob
import com.oneuibook.siren.next.browse.ShareLine
import com.oneuibook.siren.next.browse.ShareSung
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsTimeline.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Which part of the user's own song is heard in a film of it, and when the box for it can be ticked (docs/SHARE_SOUND_PLAN.md 3, 4). */
@RunWith(RobolectricTestRunner::class)
class SharePartTest {
    private fun line(from: Long, to: Long) = ShareLine("a line", sung = ShareSung(from, listOf(Span(6, from, to))))

    @Test fun theChosenLinesFromABitBeforeToABitAfterInOnePiece() {
        assertEquals(Stretch(9_100, 5_500), SharePart.ofLines(listOf(line(10_000, 13_000)), 200_000))
        // lines apart, in any order: what is between them is heard too
        assertEquals(Stretch(9_100, 33_500), SharePart.ofLines(listOf(line(40_000, 41_000), line(10_000, 13_000)), 200_000))
        // the song's start and end are as far as it goes; how long it is may not be known
        assertEquals(Stretch(0, 4_900), SharePart.ofLines(listOf(line(300, 3_300)), 200_000))
        assertEquals(Stretch(196_100, 3_900), SharePart.ofLines(listOf(line(197_000, 199_500)), 200_000))
        assertEquals(Stretch(196_100, 5_000), SharePart.ofLines(listOf(line(197_000, 199_500)), 0))
        // lyrics without times, or longer than the song
        assertNull(SharePart.ofLines(listOf(line(10_000, 13_000), ShareLine("no time")), 200_000))
        assertNull(SharePart.ofLines(emptyList(), 200_000))
        assertNull(SharePart.ofLines(listOf(line(210_000, 213_000)), 200_000))
    }

    @Test fun aSongsPartIsWhereItPlaysElseItsLoudest() {
        val starts = listOf(12_000L, 58_000L, 63_000L, 100_000L)
        assertNull("not playing", SharePart.heard(-1, 200_000, starts))
        assertNull("only just begun", SharePart.heard(4_000, 200_000, starts))
        assertEquals("from the line sung there", Stretch(63_000, 30_000), SharePart.heard(66_000, 200_000, starts))
        assertEquals("a line long over is not gone back to", Stretch(90_000, 30_000), SharePart.heard(90_000, 200_000, starts))
        assertEquals(Stretch(90_000, 30_000), SharePart.heard(90_000, 200_000, emptyList()))
        assertEquals("the last thirty seconds", Stretch(170_000, 30_000), SharePart.heard(195_000, 200_000, starts))
        assertEquals("a short song whole", Stretch(0, 20_000), SharePart.heard(9_000, 20_000, starts))
        // the loudest place, from a line just before it; not known, a third in
        assertEquals(Stretch(100_000, 30_000), SharePart.loudest(103_000, 200_000, starts))
        assertEquals(Stretch(120_000, 30_000), SharePart.loudest(120_000, 200_000, starts))
        assertEquals(Stretch(60_000, 30_000), SharePart.loudest(null, 200_000, emptyList()))
        assertEquals(Stretch(0, 30_000), SharePart.loudest(null, 0, emptyList()))
    }

    @Test fun aLongFilmIsNoHeavier() {
        assertEquals("room for it", 6_000_000, SharePart.bits(6_000_000, 20_000))
        for (s in listOf(40, 60)) {
            val b = SharePart.bits(6_000_000, s * 1000L)
            assertTrue("$s s: $b", b < 6_000_000 && (b + SharePart.SOUND_BITS).toLong() * s / 8 <= 25_000_000)
        }
        assertTrue(SharePart.bits(6_000_000, 60_000) > 3_000_000)
    }

    private val file = LocalSong(7, "content://media/7", "Paper Moon", "Made Up Band", "Songs", 1, 200_000, 0, 1, 1, "lalbum:1")
    private fun lyrics(vararg at: Long, synced: Boolean = true) =
        Lyrics(at.map { Line(it, if (it < 0) 0 else it + 3_000, "line at $it") }, synced = synced)
    private fun choice(l: Lyrics, f: LocalSong? = file, last: Boolean = false, late: Long = 0) =
        ShareChoice(ShareJob.lyrics(file.track(), l, 0, late, f), null, null, last)

    @Test fun onlyTheUsersOwnFilesCanBeHeard() {
        val l = lyrics(10_000, 14_000)
        assertTrue(choice(l, last = true).sound)
        assertFalse("off until it is asked for", choice(l).sound)
        // YouTube Music goes through the same player: it never has a file, whatever was chosen last
        val ytm = file.copy(id = 0, uri = "ytm:abc", ytm = "abc")
        for (f in listOf(null, ytm)) {
            val c = choice(l, f, last = true)
            assertNull(c.job.file)
            assertFalse(c.sound); assertNull(c.sungIn)
            c.sound(true)
            assertEquals("${f?.ytm}: no film was asked for by a box that is not there", null, c.job.file)
        }
        assertNull(ShareJob("t", "a", null, null, song = ytm.track(), file = ytm).file)
        // a song played from another of the user's devices: its file is not here
        val lent = LocalSong.lent("local:net.link.a1b2c3d4.77", "t", "a", "b", 90_000, "")!!
        assertEquals("a1b2c3d4", lent.lender)
        assertNull(ShareJob("t", "a", null, null, song = lent.track(), file = lent).file)
    }

    @Test fun linesThatCantBeHeardSayWhy() {
        val c = choice(lyrics(10_000, 14_000, 75_000), last = true)
        assertEquals(Stretch(9_100, 5_500), c.sungIn); assertNull(c.why)
        c.toggle(2)
        assertEquals("more than a minute", R.string.share_sound_apart, c.why); assertFalse(c.sound)
        assertEquals("then it is a picture again", ShareKind.PICTURE, c.kind)
        c.toggle(2)
        assertTrue("and heard again with the lines together", c.sound); assertEquals(ShareKind.VIDEO, c.kind)
        val plain = choice(lyrics(-1, -1, synced = false), last = true)
        assertEquals(R.string.share_sound_no_times, plain.why); assertFalse(plain.sound)
    }

    /** The user's own shift of a song's lyrics is where they hear the lines sung. */
    @Test fun theLyricsShiftMovesThePartHeard() {
        assertEquals(Stretch(10_600, 5_500), choice(lyrics(10_000), late = 1_500).sungIn)
        assertEquals(Stretch(7_600, 5_500), choice(lyrics(10_000), late = -1_500).sungIn)
        // a line whose end the lyrics do not tell is over when the next begins
        val open = Lyrics(listOf(Line(10_000, 0, "one"), Line(12_000, 0, "two"), Line(30_000, 0, "three")), synced = true)
        assertEquals(12_000 - 9_100 + SharePart.AFTER_MS, choice(open).sungIn!!.lenMs)
        val c = choice(open).apply { toggle(0); toggle(1) }
        assertTrue("no eighteen seconds for one line: ${c.sungIn}", c.sungIn!!.lenMs <= 12_000)
    }

    @Test fun soundMeansAFilmAndAPictureMeansNone() {
        val c = choice(lyrics(10_000, 14_000))
        assertEquals(ShareKind.PICTURE, c.kind)
        c.sound(true); assertEquals(ShareKind.VIDEO, c.kind)
        c.pick(ShareKind.PICTURE); assertFalse(c.sound); assertEquals(ShareKind.PICTURE, c.kind)
        c.pick(ShareKind.VIDEO); assertTrue("as it was", c.sound)
        c.sound(false); assertEquals("a silent film is still a film", ShareKind.VIDEO, c.kind)
        c.pick(ShareKind.PICTURE); c.pick(ShareKind.VIDEO); assertFalse(c.sound)
        // what can't be heard goes back to what was chosen before: no silent film instead
        c.pick(ShareKind.PICTURE); c.sound(true); c.soundless()
        assertEquals(ShareKind.PICTURE, c.kind); assertFalse(c.sound)
        // a song alone, without a clip: the box alone makes it a film
        val alone = ShareChoice(ShareJob("t", "a", null, null, song = file.track(), file = file), null, null)
        assertFalse(alone.moves); assertEquals(ShareKind.PICTURE, alone.kind)
        alone.sound(true); assertEquals(ShareKind.VIDEO, alone.kind)
        alone.sound(false); assertEquals(ShareKind.PICTURE, alone.kind)
    }

    /** The PC's click with Shift: the nearest to where it begins first, and no more than fit. */
    @Test fun aRunOfLines() {
        fun of(n: Int, at: Int) = ShareChoice(ShareJob("t", "a", null, lines = List(n) { ShareLine("$it") }, at = at), null, null)
        of(12, 3).let { c -> assertTrue(c.run(3, 6)); assertEquals(setOf(3, 4, 5, 6), c.lines); assertTrue(c.run(6, 5)); assertEquals(4, c.lines.size) }
        of(12, 9).let { c -> assertFalse(c.run(9, 0)); assertEquals((2..9).toSet(), c.lines); assertFalse(c.run(9, 11)); assertEquals(8, c.lines.size); assertTrue(c.run(4, 6)) }
        of(12, 0).let { c -> c.toggle(5); assertFalse(c.run(2, 11)); assertEquals(setOf(0, 5, 2, 3, 4, 6, 7, 8), c.lines) }
    }

    @Test fun onlyTheSoundsBoxIsRemembered() {
        val p = RuntimeEnvironment.getApplication().getSharedPreferences("share_part", 0)
        choice(lyrics(10_000)).apply { sound(true); keep(p) }
        assertEquals(mapOf(PREF_KIND to "VIDEO", PREF_SOUND to true), p.all)
        // a song that can't be heard leaves it as it is
        choice(lyrics(10_000), null).apply { pick(ShareKind.PICTURE); keep(p) }
        assertEquals(mapOf(PREF_KIND to "PICTURE", PREF_SOUND to true), p.all)
        // a song alone without a clip has no kind to choose
        ShareChoice(ShareJob("t", "a", null, null, song = file.track(), file = file), null, null, true).apply { sound(false); keep(p) }
        assertEquals(mapOf(PREF_KIND to "PICTURE", PREF_SOUND to false), p.all)
    }
}
