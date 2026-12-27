package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.core.ffi.Sounds
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.state.core
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The quality of a song that another Siren's own Spotify player plays, seen here on Spotify Connect (user 12-27 "리모컨에서 음질 보아게 해달라니까"). */
class ToldQualityTest {
    private val flac = Quality("FLAC", 0, 24, 44.1f)
    private val vorbis = Quality("Vorbis", 320)
    private val speaker = OutputDevice("s2", "Siren PC (MY-LAPTOP)", OutputDevice.Kind.CONNECT, "Speaker")
    private val told = ToldQuality()

    private fun song(id: String, title: String, ms: Long = 200_000) = Track(TrackId("spotify:$id"), title, "A", durationMs = ms)
    private fun seen(t: Track, on: OutputDevice = speaker) = PlayerState(track = t, output = on)
    private fun pc(t: Track, q: Quality?, title: String = t.title) =
        Peer("pcpcpcpc01", "거실PC", "PC", spotifyDevice = "s2", spotifyName = "Siren PC (MY-LAPTOP)", title = title, playing = true, sounds = q?.let { Sounds(t.id.value, t.durationMs, it.core()) })
    private fun shown(s: PlayerState, vararg sirens: Peer) = Quality.of(told.on(s, sirens.toList()))

    @Test fun theSirenThereIsHeard() {
        val a = song("a", "A")
        assertEquals("it has not said", null, shown(seen(a), pc(a, null)))
        assertEquals(flac, shown(seen(a), pc(a, flac)))
        assertEquals("a better or worse one in its middle", vorbis, shown(seen(a), pc(a, vorbis)))
        // (by the name its players have there, whichever of them it is)
        assertEquals(flac, shown(seen(a, speaker.copy(id = "w2", type = "Computer")), pc(a, flac)))
        val s = seen(a).copy(fileQuality = flac)
        assertSame("nothing to change", s, told.on(s, listOf(pc(a, flac))))
    }

    @Test fun theFiguresGoWithTheirSong() {
        val a = song("a", "A"); val b = song("b", "B", 180_000)
        assertEquals(flac, shown(seen(a), pc(a, flac)))
        // (the PC is at its next song before Spotify says so here)
        assertEquals(flac, shown(seen(a), pc(b, vorbis)))
        assertEquals(vorbis, shown(seen(b), pc(b, vorbis)))
        // (and the other way round)
        assertEquals(null, shown(seen(a), pc(b, vorbis)))
    }

    @Test fun oneRecordingHasSeveralIdsAndNames() {
        val here = song("here", "봄날", 274_000)
        assertEquals(flac, shown(seen(here), pc(song("there", "봄날", 290_000), flac)))
        assertEquals(vorbis, shown(seen(here), pc(song("there", "Spring Day", 274_400), vorbis)))
        assertEquals(null, shown(seen(song("x", "Another", 180_000)), pc(song("there", "Spring Day", 274_400), vorbis)))
        // (known by its length alone, it is still that song when its figures change, and the next one of that length is not it)
        assertEquals(vorbis, shown(seen(here), pc(song("there", "Spring Day", 274_400), vorbis)))
        assertEquals(flac, shown(seen(here), pc(song("there", "Spring Day", 274_400), flac)))
        assertEquals(flac, shown(seen(here), pc(song("next", "Next", 274_000), vorbis)))
    }

    @Test fun whatWasToldStaysWithItsSongWhileTheLinkRests() {
        val a = song("a", "A")
        shown(seen(a), pc(a, flac))
        assertEquals(flac, shown(seen(a)))
        assertEquals("another song", null, shown(seen(song("b", "B"))))
        shown(seen(a), pc(a, flac))
        assertEquals("the same on another device", null, shown(seen(a, speaker.copy(id = "tv", name = "TV", type = "TV"))))
    }

    @Test fun onlyWhatIsSeenOnSpotifyConnectIsAskedForHere() {
        val a = song("a", "A")
        val mine = Quality("PCM", 1411)
        val remote = PlayerState(track = a, output = OutputDevice("pcpcpcpc01", "거실PC", OutputDevice.Kind.SIREN), fileQuality = mine)
        assertSame("the link's remote is told with the song", remote, told.on(remote, listOf(pc(a, flac))))
        val file = PlayerState(track = Track(TrackId("local:1"), "S", "A"), fileQuality = mine)
        assertSame(file, told.on(file, listOf(pc(a, flac))))
        // (the song comes back to this phone: the PC's figures are not its own)
        assertEquals(null, told.on(PlayerState(track = a, fileQuality = flac), listOf(pc(a, flac))).fileQuality)
    }
}
