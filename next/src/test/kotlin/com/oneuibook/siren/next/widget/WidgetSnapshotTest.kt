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
}
