package com.oneuibook.siren.next.playback

import androidx.media3.common.Player
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/** The media session shows the store and hands its buttons to the source. */
@RunWith(RobolectricTestRunner::class)
class StorePlayerTest {
    private var state = PlayerState(
        track = Track(TrackId("spotify:T"), "Song", "Artist", "Album", 200_000),
        playback = Playback(playing = false, positionMs = 1000, durationMs = 200_000),
    )
    private val calls = mutableListOf<String>()
    private val controls = object : PlayerControls {
        override fun toggle() { calls += "toggle"; state = state.copy(playback = state.playback.copy(playing = !state.playback.playing)) }
        override fun next() { calls += "next" }
        override fun previous() { calls += "previous" }
        override fun seek(ms: Long) { calls += "seek $ms" }
        override fun toggleShuffle() { calls += "shuffle" }
        override fun cycleRepeat() {
            calls += "repeat"
            state = state.copy(repeat = when (state.repeat) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF })
        }
    }

    @Test fun showsTheStoreAndForwardsButtons() {
        val p = StorePlayer({ state }, controls)
        assertEquals("Song", p.mediaMetadata.title.toString())
        assertEquals(Player.STATE_READY, p.playbackState)
        p.play(); ShadowLooper.idleMainLooper()
        p.seekToNext(); p.seekToPrevious(); p.seekTo(5000)
        p.repeatMode = Player.REPEAT_MODE_ONE
        ShadowLooper.idleMainLooper()
        assertEquals(listOf("toggle", "next", "previous", "seek 5000", "repeat", "repeat"), calls)
        assertEquals(RepeatMode.ONE, state.repeat)
    }

    @Test fun theLockScreenLineTakesTheArtistRowUnderTheTitle() {
        // (2.5.2 B-3) "♪ line" in the artist's place, "title · artist" as the display title; title and album stay
        val p = StorePlayer({ state }, controls)
        assertEquals("Artist", p.mediaMetadata.artist.toString())
        p.lyricLine = { "a sung line" }
        p.changed(); ShadowLooper.idleMainLooper()
        assertEquals("♪ a sung line", p.mediaMetadata.artist.toString())
        assertEquals("Song", p.mediaMetadata.title.toString())
        assertEquals("Album", p.mediaMetadata.albumTitle.toString())
        assertEquals("Song · Artist", p.mediaMetadata.displayTitle.toString())
        p.lyricLine = { null }
        p.changed(); ShadowLooper.idleMainLooper()
        assertEquals("the song's artist comes back", "Artist", p.mediaMetadata.artist.toString())
        assertEquals("no display title without a line", null, p.mediaMetadata.displayTitle)
    }

    @Test fun aNewLyricLineKeepsTheSameArtAndTheSameSong() {
        // (2.7.0, user 12-12 "가사 바뀔때마다 앨범아트가 다시 로딩됨") only the text may change per line: the art's
        // address (what Media3's bitmap cache keys on, so the same bitmap is handed out) and the song's id stay, and no
        // song change is reported. The lock screen's own re-draw on a text change is the system's (AOSP
        // MediaControlPanel.bindSongMetadata → bindArtworkAndColors), not something this player sends.
        state = state.copy(track = state.track!!.copy(artUrl = "https://i.scdn.co/image/abc"))
        val p = StorePlayer({ state }, controls)
        val transitions = mutableListOf<Int>()
        p.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) { transitions += reason }
        })
        val art = p.mediaMetadata.artworkUri
        val id = p.currentMediaItem!!.mediaId
        assertEquals("https://i.scdn.co/image/abc", art.toString())
        for (line in listOf("first line", "second line", null, "third line")) {
            p.lyricLine = { line }
            p.changed(); ShadowLooper.idleMainLooper()
            assertEquals("same art address for line $line", art, p.mediaMetadata.artworkUri)
            assertEquals(null, p.mediaMetadata.artworkData)
            assertEquals(id, p.currentMediaItem!!.mediaId)
        }
        assertEquals("no song change for a new line", emptyList<Int>(), transitions)
        // (an on-device song's key: the picture's own address, the same on every line)
        state = state.copy(track = state.track!!.copy(id = TrackId("local:7"), artUrl = "content://media/external/audio/albumart/3#song=7"))
        p.changed(); ShadowLooper.idleMainLooper()
        val localArt = p.mediaMetadata.artworkUri
        p.lyricLine = { "a line" }
        p.changed(); ShadowLooper.idleMainLooper()
        assertEquals("content://media/external/audio/albumart/3", localArt.toString())
        assertEquals(localArt, p.mediaMetadata.artworkUri)
    }

    @Test fun nothingPlayingIsIdle() {
        state = PlayerState(output = OutputDevice.THIS_PHONE)
        assertTrue(StorePlayer({ state }, controls).playbackState == Player.STATE_IDLE)
    }
}
