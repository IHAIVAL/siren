package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * User 12-12 "폴백모드 재생 자체는 되는데, 넘기기 했을때 폴백이 안되고 걍 건너뛰어버림" (recording: ⏭ from SPIN onto
 * 死ぬか生きるか, which Spotify can't play here; Spotify passed over it, then Dance with STEEL BALL RUN, then Theme of
 * Stone Ocean, each at 0:00 for ~3 s, and none went to YouTube Music).
 */
class FallbackWatchTest {
    private fun t(id: String) = Track(TrackId("spotify:$id"), id, "Yugo Kanno", durationMs = 200_000)
    private val songs = listOf("spin", "shinuka", "dance", "theme", "heaven").map(::t)
    private fun at(i: Int, playing: Boolean = true) =
        PlayerState(track = songs[i], playback = Playback(playing = playing), upNext = songs.drop(i + 1))

    @Test fun aSongSpotifyPassesOverAfterASkipPlaysFromYouTubeMusicWithTheOnesAfterIt() {
        val w = FallbackWatch()
        var now = 0L
        assertNull(w.feed(at(0), true, 30_000, now))
        // ⏭: the user's own change
        w.moved()
        now += 500
        assertNull(w.feed(at(1), true, 0, now))
        now += 1000
        assertNull(w.feed(at(1), true, 0, now))
        // Spotify passes over 死ぬか生きるか by itself, never having played it
        now += 2000
        val list = w.feed(at(2), true, 0, now)
        assertEquals(listOf("shinuka", "dance", "theme", "heaven"), list?.map { it.title })
        // (once: Spotify passing on while YouTube Music is asked doesn't start another)
        now += 3000
        assertNull(w.feed(at(3), true, 0, now))
    }

    @Test fun theUsersOwnSkipsAndSongsThatPlayedAreLeftAlone() {
        val w = FallbackWatch()
        var now = 0L
        w.feed(at(1), true, 0, now)
        // ⏭ twice, quickly: both changes are the user's
        w.moved(); now += 300; assertNull(w.feed(at(2), true, 0, now))
        w.moved(); now += 300; assertNull(w.feed(at(3), true, 0, now))
        // a song that played goes on to the next at its end
        now += 1000; assertNull(w.feed(at(3), true, 1500, now))
        now += 1000; assertNull(w.feed(at(4), true, 0, now))
        // paused at its start: never a stand-in, however long
        val p = FallbackWatch()
        p.feed(at(1, playing = false), true, 0, 0)
        assertNull(p.feed(at(1, playing = false), true, 0, 60_000))
        assertNull(p.feed(at(2), true, 0, 61_000))
    }

    @Test fun aSongStuckAtItsStartWhilePlayingPlaysFromYouTubeMusic() {
        val w = FallbackWatch()
        w.feed(at(1), true, 0, 0)
        assertNull(w.feed(at(1), true, 0, FallbackWatch.STALL_MS - 1))
        assertEquals(listOf("shinuka", "dance", "theme", "heaven"), w.feed(at(1), true, 0, FallbackWatch.STALL_MS)?.map { it.title })
        assertNull("once", w.feed(at(1), true, 0, FallbackWatch.STALL_MS + 5000))
    }

    @Test fun anotherDeviceOrAnotherSourceIsNotWatched() {
        val w = FallbackWatch()
        w.feed(at(1), false, 0, 0)
        assertNull(w.feed(at(1), false, 0, 60_000))
        assertNull(w.feed(at(2), false, 0, 61_000))
        // (a stand-in plays: the watch starts over when Spotify plays here again)
        w.feed(at(1), true, 0, 70_000)
        w.feed(PlayerState(track = Track(TrackId("ytm:abcdefghijk"), "y", "a")), true, 0, 71_000)
        assertNull(w.feed(at(3), true, 0, 72_000))
    }
}
