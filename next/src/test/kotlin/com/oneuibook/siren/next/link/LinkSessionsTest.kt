package com.oneuibook.siren.next.link

import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Progress
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Siren 링크 §5: what plays here as a session for each owner, and how a remote shows another device's. */
class LinkSessionsTest {
    private fun file(id: Long, title: String, artist: String = "아이유", ms: Long = 200_000) =
        LocalSong(id, "content://media/external/audio/media/$id", title, artist, "Album", 1, ms, 0, 0, 0, "a")
    private val ytmSong = LocalSong.ofYtm("abcdefghijk", "Idol", "YOASOBI", "THE BOOK 3", 213_000, "https://lh3/x")
    private fun sp(id: String, title: String = id) = Track(TrackId("spotify:$id"), title, "Artist", durationMs = 180_000)

    @Test fun windowKeepsAFewBeforeAndFillsTheRest() {
        assertEquals(0 until 5, LinkSessions.window(5, 3))
        assertEquals(80 until 280, LinkSessions.window(1000, 100))
        assertEquals(800 until 1000, LinkSessions.window(1000, 990))
        assertEquals(0 until 200, LinkSessions.window(1000, 5))
        assertTrue(LinkSessions.window(0, 0).isEmpty())
    }

    @Test fun spotifyGoesWithItsPlaceAndNextSongs() {
        val st = PlayerState(track = sp("a"), upNext = listOf(sp("b"), Track(TrackId("ytm:abcdefghijk"), "x", "y"), sp("c")),
            context = PlayContext(ContextKind.PLAYLIST, "Mix", null, "spotify:playlist:p1"),
            playback = Playback(playing = true, positionMs = 10_000, reportedAtMs = 1000), shuffle = true, repeat = RepeatMode.ALL)
        val s = LinkSessions.spotify(st, nowWall = 50_000, nowClock = 3000, device = "me000001")!!
        assertEquals(LinkSession.SPOTIFY, s.owner)
        assertEquals(listOf("a", "b", "c"), s.songs.map { it.id })
        assertEquals(0, s.index)
        assertEquals("spotify:playlist:p1", s.contextUri)
        assertEquals(12_000, s.positionMs)
        assertEquals(50_000, s.atMs)
        assertTrue(s.shuffle)
        assertEquals("all", s.repeat)
        // (not a Spotify song: not Spotify's to send)
        assertNull(LinkSessions.spotify(st.copy(track = ytmSong.track()), 0, 0, "me000001"))
    }

    @Test fun thisPhonesQueueGoesAsItIsWithItsFiles() {
        val q = listOf(file(1, "밤편지"), ytmSong, file(3, "Love wins all"))
        val st = PlayerState(track = ytmSong.track(), playback = Playback(playing = false, positionMs = 61_000))
        val s = LinkSessions.device(q, 1, st, 9, 0, "me000001", radio = false)!!
        assertEquals(listOf("local", "ytm", "local"), s.songs.map { it.src })
        assertEquals(1, s.index)
        assertEquals("content://media/external/audio/media/1", s.songs[0].uri)
        assertEquals("", s.songs[0].art)     // a file's picture is this device's only
        assertEquals(61_000, s.positionMs)
        assertEquals("me000001", s.device)
        // (a long queue: cut around the playing song, the index follows)
        val long = (1..500L).map { file(it, "s$it") }
        val cut = LinkSessions.device(long, 300, st, 0, 0, "me000001", false)!!
        assertEquals(200, cut.songs.size)
        assertEquals("s301", cut.current.title)
    }

    @Test fun sharedPlaylistGoesWithItsIdAndOrder() {
        val entries = listOf(
            UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_SPOTIFY, "sp1", "spotify:track:sp1", "A", "B", isrc = "US1"),
            UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_YTM, "abcdefghijk", "ytm:abcdefghijk", "Idol", "YOASOBI"),
            UnifiedPlaylists.Entry(UnifiedPlaylists.SRC_LOCAL, "7", "content://media/external/audio/media/7", "밤편지", "아이유"))
        val s = LinkSessions.mixed(entries, 2, "p9", "드라이브", null, PlayerState(), 0, 0, "me000001")!!
        assertEquals(LinkSession.MIXED, s.owner)
        assertEquals("p9", s.playlistId)
        assertEquals("upl:p9", s.contextUri)
        assertEquals(listOf("spotify", "ytm", "local"), s.songs.map { it.src })
        assertEquals("밤편지", s.current.title)
        assertEquals("US1", s.songs[0].isrc)
    }

    @Test fun aRemoteShowsTheOtherDevicesPlayback() {
        val peer = Peer("bbbbbbbb2", "탭 S10+", "TABLET")
        val s = LinkSession(LinkSession.DEVICE, "PLAYLIST", "드라이브", "", "", "", listOf(LinkSessions.song(file(5, "밤편지")), LinkSessions.song(ytmSong)),
            0, 30_000, true, false, "one", atMs = 100_000, device = "bbbbbbbb2")
        val base = PlayerState(track = sp("here"), progress = Progress(open = 1f))
        val v = LinkSessions.view(base, s, peer, nowWall = 102_000, nowClock = 7_000)
        assertEquals("밤편지", v.track!!.title)
        // (another device's file never takes this device's file of the same number)
        assertEquals("local:link.bbbbbbbb2.5", v.track!!.id.value)
        assertNull(v.track!!.artUrl)
        assertEquals(listOf("Idol"), v.upNext.map { it.title })
        assertEquals(32_000, v.playback.positionMs)
        assertEquals(7_000, v.playback.reportedAtMs)
        assertEquals(RepeatMode.ONE, v.repeat)
        assertEquals(OutputDevice("bbbbbbbb2", "탭 S10+", OutputDevice.Kind.SIREN, "TABLET"), v.output)
        assertTrue(v.output.remote)
        assertEquals(1f, v.progress.open)    // the layout is this device's own
    }

    /** The playing song's quality for the remotes: only while the session's song is the one the figures are of. */
    @Test fun theStateCarriesThePlayingSongsQualityOnly() {
        val aac = Quality("AAC", 130, 0, 44.1f)
        val st = PlayerState(track = ytmSong.track(), fileQuality = aac)
        val s = LinkSessions.device(listOf(file(1, "밤편지"), ytmSong), 1, st, 0, 0, "me000001", false)!!
        assertNull(s.quality)
        assertEquals(aac, LinkSessions.withQuality(s, st).quality)
        assertNull("not read yet", LinkSessions.withQuality(s, st.copy(fileQuality = null)).quality)
        // (the queue stands on the next song, the store still on the last one: its figures do not go with it)
        assertNull(LinkSessions.withQuality(s.copy(index = 0), st).quality)
        val f = file(1, "밤편지")
        val flac = Quality("FLAC", 900, 16, 44.1f)
        assertEquals(flac, LinkSessions.withQuality(s.copy(index = 0), PlayerState(track = f.track(), fileQuality = flac)).quality)
        // Spotify in Siren's own player: the web player's; on a speaker: not known
        val web = PlayerState(track = sp("a"))
        val w = LinkSessions.spotify(web, 0, 0, "me000001")!!
        assertEquals(Quality.SPOTIFY_WEB, LinkSessions.withQuality(w, web).quality)
        assertNull(LinkSessions.withQuality(w, web.copy(output = OutputDevice("x", "Speaker", OutputDevice.Kind.CONNECT))).quality)
    }

    @Test fun aRemoteShowsTheQualityOfThisSongOnly() {
        val peer = Peer("bbbbbbbb2", "RogAlly", "PC")
        val flac = Quality("FLAC", 0, 24, 44.1f)
        val s = LinkSession(LinkSession.DEVICE, songs = listOf(LinkSessions.song(file(5, "밤편지")), LinkSessions.song(ytmSong)), quality = flac)
        val own = PlayerState(track = ytmSong.track(), fileQuality = Quality("AAC", 130))
        val v = LinkSessions.view(own, s, peer, 0, 0)
        assertEquals(flac, Quality.of(v))
        // (the next song, nothing said of it yet)
        assertNull(Quality.of(LinkSessions.view(v, s.copy(index = 1, quality = null), peer, 0, 0)))
        // (the same song said without one)
        assertNull(Quality.of(LinkSessions.view(v, s.copy(quality = null), peer, 0, 0)))
    }

    @Test fun thePinKeepsTheRemoteViewOverLocalWrites() {
        val store = PlayerStore(PlayerState(track = sp("mine")))
        val far = PlayerState(track = sp("far"), playback = Playback(playing = true), output = OutputDevice("b", "Tab", OutputDevice.Kind.SIREN))
        store.pin = { n -> n.copy(track = far.track, playback = far.playback, output = far.output) }
        assertEquals("far", store.value.track!!.id.local)
        // (this phone's player reports its own song: not shown; the layout still moves)
        store.update { it.copy(track = sp("local again"), playback = Playback(playing = false), progress = Progress(lyrics = 1f)) }
        assertEquals("far", store.value.track!!.id.local)
        assertTrue(store.value.playback.playing)
        assertEquals(1f, store.value.progress.lyrics)
        store.pin = null
        store.update { it.copy(track = sp("back")) }
        assertEquals("back", store.value.track!!.id.local)
    }

    @Test fun aFileIsFoundByNameAndLength() {
        val mine = listOf(file(11, "밤편지", "아이유", 253_000), file(12, "Love wins all", "IU", 271_000))
        assertEquals(11L, LinkMatch.file(LinkSong("local", "99", "밤 편지", "아이유", durationMs = 254_500), mine)?.id)
        assertNull(LinkMatch.file(LinkSong("local", "99", "밤편지", "아이유", durationMs = 260_000), mine))
        assertNull(LinkMatch.file(LinkSong("local", "99", "Love wins all", "아이유", durationMs = 271_000), mine))
        assertNull(LinkMatch.file(LinkSong("local", "99", "", "", durationMs = 0), mine))
    }

    @Test fun serviceNamesOfTheGroupOnly() {
        val n = LinkNet.Names
        assertEquals("bbbbbbbb2", n.peerId("siren-c2560939462e-bbbbbbbb2", "c2560939462e", "aaaaaaaa1"))
        assertEquals("bbbbbbbb2", n.peerId("siren-c2560939462e-bbbbbbbb2 (2)", "c2560939462e", "aaaaaaaa1"))
        assertNull(n.peerId("siren-000000000000-bbbbbbbb2", "c2560939462e", "aaaaaaaa1"))
        assertNull(n.peerId("siren-c2560939462e-aaaaaaaa1", "c2560939462e", "aaaaaaaa1"))
        assertNull(n.peerId("Living room TV", "c2560939462e", "aaaaaaaa1"))
        assertTrue(n.dials("aaaaaaaa1", "bbbbbbbb2"))
        assertTrue(!n.dials("bbbbbbbb2", "aaaaaaaa1"))
    }
}
