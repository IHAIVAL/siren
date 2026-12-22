package com.oneuibook.siren.next.lyrics

import android.content.Context
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.Executors

/**
 * P4 4.3 (old LyricsBorrowTest, all its cases): synced lyrics of another version of a song shown timed for this
 * recording, the loose lookup that finds them, and the per-song start and shift kept (4.1). Made-up lyrics, no network.
 */
@RunWith(RobolectricTestRunner::class)
class LyricsBorrowTest {
    private val ctx: Context = RuntimeEnvironment.getApplication()

    private fun studio(srcMs: Long = 200_000, loose: Boolean = true, synced: Boolean = true) = Lyrics(listOf(
        Line(0, 0, "作词 : Somebody"),
        Line(20_000, 23_000, "First line of the song", listOf(Word(20_000, 1_000, "First "), Word(21_000, 2_000, "line"))),
        Line(30_000, 0, "Second line of the song", trans = "두 번째 줄"),
    ), synced, "LRCLIB", srcMs, loose = loose)

    // (user 2026-12-02, "싱크가사랑 파일 시간 비교해서 /2로 맞추기": half the extra length, was a third)
    @Test fun startGuessMovesTheFirstLineByHalfTheExtraLengthAtMostTenSeconds() {
        assertEquals(26_000L, LyricsBorrow.guessStartMs(20_000, 200_000, 212_000))
        assertEquals(30_000L, LyricsBorrow.guessStartMs(20_000, 200_000, 300_000))
        assertEquals("shorter recording", 20_000L, LyricsBorrow.guessStartMs(20_000, 200_000, 180_000))
        assertEquals("length unknown", 20_000L, LyricsBorrow.guessStartMs(20_000, 0, 180_000))
    }

    @Test fun creditLinesAreNotTheStart() {
        val d = LyricsBorrow.forTrack(studio(), "Made Up Song", 200_000, 35_000, null)!!
        assertEquals("the line moved to the marked start is the first sung one", 1, d.lines.indexOfFirst { it.startMs == 35_000L })
    }

    @Test fun retimeShiftsEveryLineAndWordKeepingTheSpacing() {
        val d = LyricsBorrow.forTrack(studio(), "Made Up Song", 200_000, 35_000, null)!!
        assertEquals(15_000L, d.lines[0].startMs)           // the credit line keeps its place before the song
        assertEquals(35_000L, d.lines[1].startMs)
        assertEquals(38_000L, d.lines[1].endMs)
        assertTrue(d.lines[1].explicitEnd)
        assertEquals(36_000L, d.lines[1].words!![1].startMs)
        assertEquals(2_000L, d.lines[1].words!![1].durMs)
        assertEquals(45_000L, d.lines[2].startMs)
        assertEquals("두 번째 줄", d.lines[2].trans)
        assertTrue(d.synced); assertTrue(d.loose); assertEquals("LRCLIB", d.source)
    }

    @Test fun onlySpedUpAndSlowedVersionsAreScaled() {
        assertEquals(1.0, LyricsBorrow.rateFor("Made Up Song - Live at the Hall", 200_000, 260_000), 0.0)
        assertEquals(1.25, LyricsBorrow.rateFor("Made Up Song (Sped Up)", 200_000, 160_000), 1e-9)
        assertEquals(0.8, LyricsBorrow.rateFor("Made Up Song - slowed + reverb", 200_000, 250_000), 1e-9)
        val d = LyricsBorrow.forTrack(studio(), "Made Up Song (Sped Up)", 160_000, -1, null)!!
        assertEquals(16_000L, d.lines[1].startMs)
        assertEquals(24_000L, d.lines[2].startMs)
        assertEquals(800L, d.lines[1].words!![0].durMs)
    }

    // (user 2026-12-02, "BPM 비교해서 간격 조정하기")
    @Test fun otherVersionsAreSpacedByTheirTempos() {
        assertNull("unknown", LyricsBorrow.rateFromBpm(0f, 120f))
        assertNull("within 2 %", LyricsBorrow.rateFromBpm(121f, 120f))
        assertEquals(1.05, LyricsBorrow.rateFromBpm(126f, 120f)!!, 1e-6)
        assertEquals("double counted", 1.05, LyricsBorrow.rateFromBpm(252f, 120f)!!, 1e-6)
        assertEquals("half counted", 1.05, LyricsBorrow.rateFromBpm(63f, 120f)!!, 1e-6)
        assertEquals(1.05, LyricsBorrow.rateFor("Made Up Song - Live at the Hall", 200_000, 260_000, 126f, 120f), 1e-6)
        assertEquals("a sped-up version keeps the lengths' ratio", 1.25, LyricsBorrow.rateFor("Made Up Song (Sped Up)", 200_000, 160_000, 126f, 120f), 1e-9)
        // the lyric version on this recording's clock: first line 20 s → 19.05 s, length 200 s → 190.5 s, then half the extra
        assertEquals(19_048L + 9_762L, LyricsBorrow.guessStartMs(20_000, 200_000, 210_000, 1.05))
    }

    @Test fun theUsersStartWinsAndClearsTheShift() {
        val prefs = ctx.getSharedPreferences("borrow1", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
        val o = LyricOffsets(prefs)
        val id = TrackId("spotify:bstart")
        o.setShift(id, -750)
        assertEquals("kept as the old nudge (lyrics time = position + nudge)", 750L, prefs.getLong("lyr_off_bstart", 0))
        o.setStart(id, 41_000)
        assertEquals(0L, o.shiftOf(id))
        assertFalse(prefs.contains("lyr_off_bstart"))
        assertEquals(41_000L, prefs.getLong("lyr_borrow_bstart", -1))
        val d = LyricsBorrow.forTrack(studio(), "Made Up Song (Live)", 260_000, o.startOf(id), "note")!!
        assertEquals("note", d.lines[0].text)
        assertTrue("the note is shown dim, never as the sung line", d.lines[0].credit)
        assertEquals(0L, d.lines[0].startMs)
        assertEquals(41_000L, d.lines[2].startMs)
        assertEquals(51_000L, d.lines[3].startMs)
        o.clearStart(id)
        assertEquals(-1L, o.startOf(id))
        assertEquals("guess again", 30_000L, LyricsBorrow.forTrack(studio(), "Made Up Song (Live)", 260_000, o.startOf(id), null)!!.lines[1].startMs)
    }

    /** 4.1: the shift and the start are kept per song (they lasted only until the app closed) and read back. */
    @Test fun shiftsAreKeptAcrossRunsWithinSixtySeconds() {
        val prefs = ctx.getSharedPreferences("borrow2", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
        val a = TrackId("spotify:kept"); val b = TrackId("local:42")
        LyricOffsets(prefs).apply { setShift(a, 1_250); setShift(b, -90_000); setStart(TrackId("spotify:st"), 12_000) }
        val o = LyricOffsets(prefs)
        assertEquals(0L, o.shiftOf(a))
        o.follow(listOf(a, b, TrackId("spotify:st")))
        assertEquals(1_250L, o.shiftOf(a))
        assertEquals("±60 s", -60_000L, o.shiftOf(b))
        assertEquals(12_000L, o.startOf(TrackId("spotify:st")))
        o.setShift(a, 0)
        assertFalse(prefs.contains("lyr_off_kept"))
        assertTrue("another source keeps its whole id", prefs.contains("lyr_off_local:42"))
    }

    @Test fun lyricsScreensShowBorrowedLyricsTimedWithANote() {
        val r = studio()
        val d = LyricsBorrow.forTrack(r, "Made Up Song - Live at the Hall", 230_000, -1, "(다른 버전 가사 · 시간은 대략)")!!
        assertTrue("timed, not plain", d.synced)
        assertEquals("(다른 버전 가사 · 시간은 대략)", d.lines[0].text)
        assertEquals(30_000L, d.lines[2].startMs)               // +10 s: half of 30 s, at most 10 s
        assertEquals("the kept lyrics are untouched", 20_000L, r.lines[1].startMs)

        // lyrics of the same length, or plain lyrics, are shown as they are
        val same = studio(loose = false, srcMs = 229_000)
        assertSame(same, LyricsBorrow.forTrack(same, "Made Up Song - Live at the Hall", 230_000, -1, "note"))
        val plain = studio(synced = false)
        assertSame(plain, LyricsBorrow.forTrack(plain, "Made Up Song - Live at the Hall", 230_000, -1, "note"))
        assertFalse(LyricsBorrow.applies(plain, 230_000))
    }

    /** 0.0.9 feedback 2: lyrics linked by hand before the mark existed are timed by their own length too. */
    @Test fun unmarkedLyricsOfAnotherLengthAreTimedToo() {
        val linked = studio(loose = false)
        val d = LyricsBorrow.forTrack(linked, "Made Up Song", 230_000, -1, "note")!!
        assertEquals(30_000L, d.lines[2].startMs)
        assertSame("same length: as it is", linked, LyricsBorrow.forTrack(linked, "Made Up Song", 203_000, -1, "note"))
    }

    @Test fun looseLookupBorrowsFromTheStudioVersionFirst() {
        fun item(title: String, durSec: Int) = """{"id":${title.length + durSec},"trackName":"$title","artistName":"Some Band",
            "albumName":"","duration":$durSec,"instrumental":false,"plainLyrics":"First line of the song",
            "syncedLyrics":"[00:01.00]First line of the song\n[00:05.00]Second line of the song"}"""
        val body = "[" + item("Made Up Song (Live)", 295) + "," + item("Made Up Song", 200) + "]"
        val http = LyricsHttp { url, _, _ -> if (url.contains("lrclib.net/api/search?track_name=")) body else null }
        val loose = Loose(listOf(Lrclib(http)), Executors.newFixedThreadPool(2))
        val q = LyricsQuery("Some Band", "Made Up Song - Live at the Hall", "", 300_000)
        val r = loose.find(q, wantKo = false)!!
        assertEquals("the studio version, though the other live one is closer in length", 200_000L, r.srcDurationMs)
        assertTrue(r.loose)
        assertNull("off", Loose(listOf(Lrclib(http)), Executors.newSingleThreadExecutor(), enabled = { false }).find(q, false))
        assertNull("never for karaoke", loose.find(q.copy(title = "Made Up Song (Karaoke)"), false))
        assertEquals("Made Up Song", Loose.baseTitle("Made Up Song [Live] ~2026 ver.~ - Remastered"))
    }

    /** Old order: another version's lyrics are asked in Namuwiki's turn, only when nothing had lyrics. */
    @Test fun looseIsAskedAfterNamuwikiOnlyWhenNothingHadLyrics() {
        val asked = ArrayList<String>()
        fun src(id: String, gives: Lyrics?) = object : FillSource {
            override val id = id
            override fun fill(q: LyricsQuery, base: Lyrics?, wantKo: Boolean): Lyrics? { asked += id; return gives }
        }
        val q = LyricsQuery("Some Band", "Made Up Song", "", 230_000)
        val fill = Fill(listOf(src("tistory", null), src("namu", null), src("web", null)))
        val r = fill.run(q, null, wantKo = false, key = "k1", loose = { asked += "loose"; studio() })
        assertEquals(listOf("tistory", "namu", "loose"), asked)
        assertTrue(r!!.loose)
        asked.clear()
        fill.run(q, null, wantKo = false, key = "k2", ids = listOf("tistory", "web"), loose = { asked += "loose"; null })
        assertEquals("Namuwiki off: after the last source", listOf("tistory", "web", "loose"), asked)
        asked.clear()
        fill.run(q, studio(loose = false), wantKo = false, key = "k3", loose = { asked += "loose"; null })
        assertTrue("lyrics found: never asked", "loose" !in asked)
    }
}
