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

    @Test fun nothingPlayingIsIdle() {
        state = PlayerState(output = OutputDevice.THIS_PHONE)
        assertTrue(StorePlayer({ state }, controls).playbackState == Player.STATE_IDLE)
    }
}
