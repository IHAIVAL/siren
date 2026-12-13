package com.oneuibook.prism

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Borrowed timing (user 2026-12-01): synced lyrics of another version of a song shown timed for this recording.
 * All lyrics here are made-up sentences; no network.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LyricsBorrowTest {
    private lateinit var ctx: Context
    private val savedAppContext = Img.appContext
    private val savedTrack = Player.track
    private val savedTransport = LyricsNet.transport

    @Before fun setUp() {
        ctx = RuntimeEnvironment.getApplication()
        Img.appContext = ctx
    }

    @After fun tearDown() {
        Player.track = savedTrack
        LyricsNet.transport = savedTransport
        Lyrics.clearCache(ctx)
        Img.appContext = savedAppContext
    }

    private fun studio(srcMs: Long = 200_000): Lyrics.Result {
        val r = Lyrics.Result()
        r.synced = true; r.loose = true; r.source = "LRCLIB"; r.srcDurationMs = srcMs
        r.lines.add(Lyrics.Line(0, "作词 : Somebody"))
        r.lines.add(Lyrics.Line(20_000, 23_000, "First line of the song",
            listOf(Lyrics.Word(20_000, 1_000, "First "), Lyrics.Word(21_000, 2_000, "line"))))
        r.lines.add(Lyrics.Line(30_000, "Second line of the song"))
        r.lines[2].trans = "두 번째 줄"
        return r
    }

    private fun track(id: String, name: String, durMs: Long): Player.Track {
        val t = Player.Track()
        t.id = id; t.name = name; t.artist = "Some Band"; t.album = ""; t.duration = durMs
        return t
    }

    // (user 2026-12-02, "싱크가사랑 파일 시간 비교해서 /2로 맞추기": half the extra length, was a third)
    @Test fun startGuessMovesTheFirstLineByHalfTheExtraLengthAtMostTenSeconds() {
        assertEquals(26_000L, LyricsBorrow.guessStartMs(20_000, 200_000, 212_000))
        assertEquals(30_000L, LyricsBorrow.guessStartMs(20_000, 200_000, 300_000))
        assertEquals("shorter recording", 20_000L, LyricsBorrow.guessStartMs(20_000, 200_000, 180_000))
        assertEquals("length unknown", 20_000L, LyricsBorrow.guessStartMs(20_000, 0, 180_000))
    }

    @Test fun creditLinesAreNotTheStart() {
        assertEquals(1, LyricsBorrow.firstSung(studio()))
    }

    @Test fun retimeShiftsEveryLineAndWordKeepingTheSpacing() {
        val d = LyricsBorrow.retime(studio(), 35_000, 1.0)
        assertEquals(15_000L, d.lines[0].time)           // the credit line keeps its place before the song
        assertEquals(35_000L, d.lines[1].time)
        assertEquals(38_000L, d.lines[1].endTime)
        assertTrue(d.lines[1].explicitEnd)
        assertEquals(36_000L, d.lines[1].words[1].start)
        assertEquals(2_000L, d.lines[1].words[1].duration)
        assertEquals(45_000L, d.lines[2].time)
        assertEquals("두 번째 줄", d.lines[2].trans)
        assertTrue(d.synced); assertTrue(d.loose); assertEquals("LRCLIB", d.source)
    }

    @Test fun onlySpedUpAndSlowedVersionsAreScaled() {
        assertEquals(1.0, LyricsBorrow.rateFor("Made Up Song - Live at the Hall", 200_000, 260_000), 0.0)
        assertEquals(1.25, LyricsBorrow.rateFor("Made Up Song (Sped Up)", 200_000, 160_000), 1e-9)
        assertEquals(0.8, LyricsBorrow.rateFor("Made Up Song - slowed + reverb", 200_000, 250_000), 1e-9)
        val d = LyricsBorrow.forTrack(ctx, "b-speed", "Made Up Song (Sped Up)", 160_000, studio(), null)!!
        assertEquals(16_000L, d.lines[1].time)
        assertEquals(24_000L, d.lines[2].time)
        assertEquals(800L, d.lines[1].words[0].duration)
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

    @Test fun theUsersStartWinsAndClearsTheNudge() {
        val id = "b-start"
        Lyrics.setSyncOffsetMs(ctx, id, 750)
        assertTrue(LyricsBorrow.setStartHere(ctx, id, 41_000))
        assertEquals(0L, Lyrics.syncOffsetMs(ctx, id))
        val d = LyricsBorrow.forTrack(ctx, id, "Made Up Song (Live)", 260_000, studio(), "note")!!
        assertEquals("note", d.lines[0].text)
        assertEquals(0L, d.lines[0].time)
        assertEquals(41_000L, d.lines[2].time)
        assertEquals(51_000L, d.lines[3].time)
        LyricsBorrow.clearStart(ctx, id)
        assertEquals(-1L, LyricsBorrow.savedStart(ctx, id))
        assertEquals("guess again", 30_000L, LyricsBorrow.forTrack(ctx, id, "Made Up Song (Live)", 260_000, studio(), null)!!.lines[1].time)
    }

    // (user 2026-12-03, "aa 확장메뉴에서는 가사 여기서 시작 무조건 보여줘"): this recording's own lyrics start here by the nudge
    @Test fun ownLyricsStartHereByTheNudge() {
        val own = studio(); own.loose = false
        assertEquals("first sung line 20 s, now 26 s: lyrics 6 s later", -6_000L, LyricsBorrow.nudgeToStartAt(own, 26_000))
        assertEquals("now 15 s: 5 s earlier", 5_000L, LyricsBorrow.nudgeToStartAt(own, 15_000))
        assertEquals("within the nudge's range", -LyricsSync.MAX_NUDGE_MS, LyricsBorrow.nudgeToStartAt(own, 200_000))
        val plain = studio(); plain.synced = false
        assertNull("plain lyrics have no timing to move", LyricsBorrow.nudgeToStartAt(plain, 26_000))
    }

    @Test fun lyricsScreensShowBorrowedLyricsTimedWithANote() {
        Player.track = track("b-show", "Made Up Song - Live at the Hall", 230_000)
        val r = studio()
        val d = Lyrics.forDisplay(ctx, "b-show", r)
        assertTrue("timed, not plain", d.synced)
        assertEquals(ctx.getString(R.string.lyr_other_version_timed), d.lines[0].text)
        assertEquals(30_000L, d.lines[2].time)               // +10 s: half of 30 s, at most 10 s
        assertEquals("the cached result is untouched", 20_000L, r.lines[1].time)

        // lyrics of the same length, or plain lyrics, are shown as they are
        val same = studio(); same.loose = false
        assertSame(same, Lyrics.forDisplay(ctx, "b-show", same))
        val plain = studio(); plain.synced = false
        assertSame(plain, Lyrics.forDisplay(ctx, "b-show", plain))
        assertFalse(LyricsBorrow.applies(plain))
    }

    @Test fun looseLookupBorrowsFromTheStudioVersionFirst() {
        val e = MainActivity.prefs(ctx).edit()
        for (p in Lyrics.PROVIDER_IDS) e.putBoolean(Lyrics.providerPrefKey(p), p == Lyrics.SRC_LRCLIB)
        e.commit()
        try {
            fun item(title: String, durSec: Int) = """{"id":${title.length + durSec},"trackName":"$title","artistName":"Some Band",
                "albumName":"","duration":$durSec,"instrumental":false,"plainLyrics":"First line of the song",
                "syncedLyrics":"[00:01.00]First line of the song\n[00:05.00]Second line of the song"}"""
            val body = "[" + item("Made Up Song (Live)", 295) + "," + item("Made Up Song", 200) + "]"
            LyricsNet.transport = LyricsNet.Transport { url, _, _, _ -> if (url.contains("lrclib.net/api/search?track_name=")) body else null }
            val r = LyricsSearch.loose(ctx, track("b-loose", "Made Up Song - Live at the Hall", 300_000), false)!!
            assertEquals("the studio version, though the other live one is closer in length", 200_000L, r.srcDurationMs)
            assertTrue(r.loose)
        } finally {
            val x = MainActivity.prefs(ctx).edit()
            for (p in Lyrics.PROVIDER_IDS) x.remove(Lyrics.providerPrefKey(p))
            x.commit()
        }
    }
}
