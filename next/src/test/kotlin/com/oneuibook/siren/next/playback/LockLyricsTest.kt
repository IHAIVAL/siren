package com.oneuibook.siren.next.playback

import android.content.Context
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** 2.5.2 B-3: the lock screen's lyric line (standard media session path). */
@RunWith(RobolectricTestRunner::class)
class LockLyricsTest {
    private val synced = Lyrics(listOf(Line(1000, text = "first line"), Line(5000, 9000, "second line", explicitEnd = true),
        Line(20_000, text = "  third  ")), synced = true)
    private val a = Track(TrackId("local:a"), "Song A", "Artist")
    private val b = Track(TrackId("local:b"), "Song B", "Artist")
    private val prefs = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences("lock_lyrics_test", Context.MODE_PRIVATE)

    private var now = 0L
    private var state = PlayerState(track = a, playback = Playback(playing = true, positionMs = 0, durationMs = 200_000))
    private val words = mutableMapOf<TrackId, LyricsFor>(a.id to LyricsFor.Found(synced))
    private var shift = 0L
    private val pending = mutableListOf<Pair<Long, () -> Unit>>()
    private var changes = 0
    private lateinit var ll: LockLyrics

    @Before fun setUp() {
        prefs.edit().clear().putBoolean(LockLyrics.PREF, true).commit()
        ll = LockLyrics(prefs, { state }, { words[it] }, { shift }, { now }, { ms, f -> pending += (now + ms) to f }, { changes++ })
    }

    private fun at(ms: Long) {
        // the clock moves and every tick due by then runs (the playback's own report stays at 0, so position = clock)
        while (true) {
            val due = pending.filter { it.first <= ms }.minByOrNull { it.first } ?: break
            pending -= due; now = due.first; due.second()
        }
        now = ms
    }

    @Test fun pureLineForSyncedLyrics() {
        val f = LyricsFor.Found(synced)
        assertNull(LockLyrics.lineFor(f, 500))
        assertEquals("first line", LockLyrics.lineFor(f, 1000))
        assertEquals("second line", LockLyrics.lineFor(f, 6000))
        assertEquals("second line", LockLyrics.lineFor(f, 12_000))
        assertNull("a long gap after a line with its own end", LockLyrics.lineFor(f, 13_500))
        assertEquals("third", LockLyrics.lineFor(f, 20_000))
    }

    @Test fun nothingWithoutUsableLyrics() {
        assertNull(LockLyrics.lineFor(null, 5000))
        assertNull(LockLyrics.lineFor(LyricsFor.Looking, 5000))
        assertNull(LockLyrics.lineFor(LyricsFor.None, 5000))
        assertNull("unsynced", LockLyrics.lineFor(LyricsFor.Found(synced.copy(synced = false)), 5000))
        assertNull("borrowed timing", LockLyrics.lineFor(LyricsFor.Found(synced.copy(loose = true)), 5000))
        assertNull("blank line", LockLyrics.lineFor(LyricsFor.Found(Lyrics(listOf(Line(0, text = "   ")), true)), 100))
        assertNull("credit line", LockLyrics.lineFor(LyricsFor.Found(Lyrics(listOf(Line(0, text = "x", note = true)), true)), 100))
    }

    @Test fun aLongLineIsCut() {
        val long = "가".repeat(300)
        assertEquals(LockLyrics.MAX_CHARS, LockLyrics.lineFor(LyricsFor.Found(Lyrics(listOf(Line(0, text = long)), true)), 10)!!.length)
    }

    @Test fun followsTheSongAndTellsOnlyOfChanges() {
        ll.follow()
        assertNull(ll.line); assertEquals(0, changes)
        at(1200); assertEquals("first line", ll.line); assertEquals(1, changes)
        at(4000); assertEquals("still the same line: no new report", 1, changes)
        at(5300); assertEquals("second line", ll.line); assertEquals(2, changes)
    }

    @Test fun theUsersOffsetMovesTheLine() {
        shift = 2000; ll.follow()
        at(2500); assertNull("2.5 s on the clock is 0.5 s in the lyrics", ll.line)
        at(3100); assertEquals("first line", ll.line)
    }

    @Test fun aNewSongDropsTheOldLineAtOnce() {
        ll.follow(); at(6000); assertEquals("second line", ll.line)
        state = PlayerState(track = b, playback = Playback(playing = true, positionMs = 0, reportedAtMs = now, durationMs = 200_000))
        ll.follow()
        assertNull("song B has no lyrics yet", ll.line)
        words[b.id] = LyricsFor.Found(Lyrics(listOf(Line(0, text = "b line")), true))
        ll.follow(); assertEquals("b line", ll.line)
    }

    @Test fun pausedStopsTheTickButKeepsTheLine() {
        ll.follow(); at(1200)
        state = state.copy(playback = state.playback.copy(playing = false, positionMs = 1200, reportedAtMs = now))
        ll.follow(); at(30_000)
        assertEquals("first line", ll.line)
        assertTrue("no tick left once paused", pending.isEmpty())
    }

    @Test fun offByDefaultAndTurningItOffClearsTheLine() {
        ll.follow(); at(1200); assertEquals("first line", ll.line)
        prefs.edit().putBoolean(LockLyrics.PREF, false).commit()
        ll.follow(); assertNull(ll.line)
        prefs.edit().remove(LockLyrics.PREF).commit()
        assertTrue(!ll.on)
    }

    /** The session is one for the lock screen and the car: while a car is on, the car's own switch says (off by default). */
    @Test fun aCarHasItsOwnSwitch() {
        var car: Boolean? = false
        ll = LockLyrics(prefs, { state }, { words[it] }, { shift }, { now }, { ms, f -> pending += (now + ms) to f }, { changes++ }) { car }
        ll.follow(); at(1200); assertNull("the lock screen's is on, the car's is off", ll.line)
        car = null; ll.follow(); assertEquals("the car is gone", "first line", ll.line)
        prefs.edit().putBoolean(LockLyrics.PREF, false).commit()
        ll.follow(); assertNull(ll.line)
        car = true; ll.follow(); assertEquals("first line", ll.line)
    }

    @Test fun theTitleRowCarriesTheArtist() {
        assertEquals("ユリイカ · サカナクション", LockLyrics.titleWithArtist("ユリイカ", "サカナクション"))
        assertEquals("no artist: the title alone", "Song", LockLyrics.titleWithArtist("Song", " "))
    }

    @Test fun oneTickAtATime() {
        repeat(5) { ll.follow() }
        assertEquals(1, pending.size)
    }
}
