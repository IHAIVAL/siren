package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.core.ffi.PlayBrain
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry

/**
 * A shared playlist playing (old UnifiedPlaylist's mixed queue, PORT_PLAN 3.2): the core holds the queue and hands each
 * song to its own source, one at a time (siren-play's mixed.rs). Any other play turns it off. Main thread.
 */
class MixedQueue(private val brain: PlayBrain) {
    companion object {
        /** The app's settings key of the kept queue. */
        const val PREF_SAVED = "mixed_queue"
    }

    val isActive: Boolean get() = brain.shared().active
    val playlistId: String get() = brain.shared().playlist
    val index: Int get() = brain.shared().index.toInt()
    /** Brought back after a restart and not played yet: ▶ plays the song it was on. */
    val waiting: Boolean get() = brain.shared().waiting
    fun fullQueue(): List<Entry> = brain.sharedQueue().map { Entry.of(it) }

    /** Plays [pl] from its [start]-th song, that one from [startMs]; [shuffle]: the rest in a random order. */
    fun play(pl: UnifiedPlaylists.Playlist, start: Int, shuffle: Boolean, startMs: Long = 0) = brain.sharedPlay(pl.wire(), start, shuffle, startMs)

    fun clearActive() = brain.sharedClear()

    /**
     * After a restart (user "이어가"): the queue kept as [saved] is back on [pl], nothing played. False (nothing back) for
     * another playlist, an empty one, or the song gone from it.
     */
    fun restore(saved: String, pl: UnifiedPlaylists.Playlist): Boolean = brain.sharedRestore(saved.wire(), pl.wire())

    /** A state of the in-app Spotify device: the end of a Spotify song of the queue is read from these. */
    fun onSpotifyState(trackId: String, paused: Boolean, posMs: Long, durMs: Long) = brain.sharedSpotifyState(trackId.wire(), paused, posMs, durMs)
}
