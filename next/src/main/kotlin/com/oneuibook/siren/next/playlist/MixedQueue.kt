package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.core.ffi.PlayBrain
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.state.core

/**
 * The app's own queue (old UnifiedPlaylist's mixed queue, PORT_PLAN 3.2; UNIFIED_MODE_PLAN 4.3): a shared playlist, or any
 * list a song of another source was put into. The core holds it and hands the songs that follow each other on one player
 * to it at once (siren-play's mixed.rs). Any other play turns it off. Main thread.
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

    /**
     * The same for [songs] of any source that are no shared playlist, [from] where the player says they play from (its uri is
     * how a page knows that its list plays). Kept with its songs over a restart.
     */
    fun play(songs: List<Entry>, from: PlayContext, start: Int, shuffle: Boolean, startMs: Long = 0) =
        brain.playList(songs.map { it.wire() }, from.core(), start, shuffle, startMs)

    /** The songs after the one it is on. */
    val left: Int get() = brain.shared().left.toInt()
    /** The [row]-th of them, [id], goes out, or to the place [to] of them. */
    fun remove(row: Int, id: TrackId) = brain.queueRemove(row.toUInt(), id.value.wire())
    fun move(row: Int, id: TrackId, to: Int) = brain.queueMove(row.toUInt(), id.value.wire(), to.toUInt())

    fun clearActive() = brain.sharedClear()

    /**
     * After a restart (user "이어가"): the queue kept as [saved] is back on [pl], nothing played. False (nothing back) for
     * another playlist, an empty one, or the song gone from it. [pl]: null for a queue kept with its songs.
     */
    fun restore(saved: String, pl: UnifiedPlaylists.Playlist?): Boolean = brain.sharedRestore(saved.wire(), pl?.wire())

    /** A state of the in-app Spotify device: the end of a Spotify song of the queue is read from these. */
    fun onSpotifyState(trackId: String, paused: Boolean, posMs: Long, durMs: Long) = brain.sharedSpotifyState(trackId.wire(), paused, posMs, durMs)
}
