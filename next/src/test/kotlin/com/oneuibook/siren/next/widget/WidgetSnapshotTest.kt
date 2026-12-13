package com.oneuibook.siren.next.widget

import android.content.Context
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** 2.5.2 B-4: what the home screen widget shows, kept apart from the player and across the end of the process. */
@RunWith(RobolectricTestRunner::class)
class WidgetSnapshotTest {
    private fun t(id: String) = Track(TrackId.of(Source.LOCAL, id), "Song $id", "Artist $id", "Album $id", 180_000)
    private fun st(id: String?, playing: Boolean) = PlayerState(track = id?.let(::t), playback = Playback(playing = playing))

    @Test fun theSongAndPlayStateAreTaken() {
        val w = WidgetSnapshot.of(st("1", true), WidgetSnapshot())
        assertEquals("local:1", w.key)
        assertEquals("Song 1", w.title); assertEquals("Artist 1", w.artist); assertEquals("Album 1", w.album)
        assertTrue(w.playing)
        assertFalse("no cover written for it yet", w.hasArt)
    }

    @Test fun aCoverIsKeptOnlyForItsOwnSong() {
        val a = WidgetSnapshot.withArt(WidgetSnapshot.of(st("1", true), WidgetSnapshot()), "local:1")
        assertTrue(a.hasArt)
        // ⏸: the same song keeps its cover
        assertTrue(WidgetSnapshot.of(st("1", false), a).hasArt)
        // the next song: the default picture until its own cover is written
        val b = WidgetSnapshot.of(st("2", true), a)
        assertFalse(b.hasArt)
        // a cover written for a song that is no longer playing is not put on the new one
        assertFalse(WidgetSnapshot.withArt(b, "local:1").hasArt)
    }

    @Test fun withNothingLoadedTheLastSongStaysShownPaused() {
        val kept = WidgetSnapshot.withArt(WidgetSnapshot.of(st("1", true), WidgetSnapshot()), "local:1")
        val w = WidgetSnapshot.of(st(null, false), kept)
        assertEquals("Song 1", w.title)
        assertFalse(w.playing)
        assertTrue(w.hasArt)
        assertFalse(WidgetSnapshot.of(st(null, false), WidgetSnapshot()).hasSong)
    }

    @Test fun itIsKeptAcrossTheEndOfTheProcess() {
        val p = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences(WidgetSnapshot.PREFS, Context.MODE_PRIVATE)
        p.edit().clear().commit()
        assertEquals(WidgetSnapshot(), WidgetSnapshot.read(p))
        val w = WidgetSnapshot("local:9", "제목", "가수", "앨범", true, "local:9")
        w.write(p)
        assertEquals(w, WidgetSnapshot.read(p))
    }

    // ---- the card widget's times (user 12-13)

    private fun at(id: String, playing: Boolean, pos: Long, clock: Long) =
        PlayerState(track = t(id), playback = Playback(playing = playing, positionMs = pos, reportedAtMs = clock, durationMs = 180_000))

    @Test fun thePlaceRunsOnByItselfWhileItPlays() {
        val w = WidgetSnapshot.of(at("1", true, 10_000, 1_000), WidgetSnapshot())
        assertEquals(180_000, w.durationMs)
        assertEquals(10_000, w.positionAt(1_000))
        assertEquals(15_000, w.positionAt(6_000))
        assertEquals("never past the song's end", 180_000, w.positionAt(999_000))
        // paused: it stays
        assertEquals(10_000, WidgetSnapshot.of(at("1", false, 10_000, 1_000), WidgetSnapshot()).positionAt(6_000))
    }

    @Test fun thePlayersSteadyReportsChangeNothing() {
        val a = WidgetSnapshot.of(at("1", true, 10_000, 1_000), WidgetSnapshot())
        // five seconds on, the player says 15.2 s: the widget's own clock already has it
        assertEquals(a, WidgetSnapshot.of(at("1", true, 15_200, 6_000), a))
        // a seek is taken at once
        val b = WidgetSnapshot.of(at("1", true, 90_000, 6_000), a)
        assertEquals(90_000, b.positionAt(6_000))
        // ⏸ is taken at once, at the place the player names
        val c = WidgetSnapshot.of(at("1", false, 15_200, 6_000), a)
        assertFalse(c.playing); assertEquals(15_200, c.positionAt(60_000))
        // paused, the same place again: nothing changes; another place (a seek while paused): taken
        assertEquals(c, WidgetSnapshot.of(at("1", false, 15_200, 9_000), c))
        assertEquals(40_000, WidgetSnapshot.of(at("1", false, 40_000, 9_000), c).positionAt(9_000))
        // the next song starts from its own place
        assertEquals(0, WidgetSnapshot.of(at("2", true, 0, 7_000), a).positionAt(7_000))
    }

    @Test fun theLengthAndThePlaceAreKeptAcrossTheEndOfTheProcessButNotTheClock() {
        val p = (RuntimeEnvironment.getApplication() as Context).getSharedPreferences(WidgetSnapshot.PREFS, Context.MODE_PRIVATE)
        p.edit().clear().commit()
        WidgetSnapshot.of(at("1", true, 10_000, 1_000), WidgetSnapshot()).write(p)
        val r = WidgetSnapshot.read(p)
        assertEquals(180_000, r.durationMs); assertEquals(10_000, r.positionMs)
        assertEquals("another start of the phone has another clock", 0, r.atMs)
        assertEquals(10_000, r.positionAt(500_000))
        // with nothing loaded the last song stays, paused where it was
        val kept = WidgetSnapshot.of(st(null, false), WidgetSnapshot.of(at("1", true, 10_000, 1_000), WidgetSnapshot()))
        assertFalse(kept.playing); assertEquals(10_000, kept.positionAt(500_000))
    }
}
