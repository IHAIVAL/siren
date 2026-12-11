package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.TrackId
import java.util.Random

/**
 * A shared playlist playing (old UnifiedPlaylist's mixed queue, PORT_PLAN 3.2): the app holds the queue and hands each
 * song to its own source, one at a time. A song on the phone goes to the on-device player as a one-song list; a Spotify
 * song is played as a single uri, and its end is read from the in-app device's states ([onSpotifyState]). A song one
 * source cannot play is played from the other: a file gone from the phone from Spotify (by ISRC, else title and first
 * artist), a Spotify song while signed out from the phone. Any other play turns the queue off ([clearActive]; not while
 * a song is being handed over, [dispatching]). Main thread.
 */
class MixedQueue(
    private val backend: Backend,
    private val clock: () -> Long,
    private val random: () -> Random = { Random() },
) {
    /** What playing needs from the rest of the app. */
    interface Backend {
        /** The file's song, when it is still on the phone (once the library has loaded; before, it is taken as there). */
        fun localPlayable(e: Entry): Boolean
        /** Plays the file [e] alone, the playlist [title] named as where it plays from. */
        fun playLocal(e: Entry, sourceUri: String, title: String)
        /** Plays the Spotify song [uri] alone. */
        fun playSpotify(uri: String)
        fun loggedIn(): Boolean
        /** The same song among the phone's music, or null. */
        fun findLocal(e: Entry): Entry?
        /** The same song on Spotify, or null; [done] on the main thread. */
        fun findOnSpotify(e: Entry, done: (Entry?) -> Unit)
        /**
         * Only the name matched (no same ISRC): asks before [same] plays in [e]'s place (roadmap P3, user "이름만 같은 곡은
         * 확인 후 재생"); [answer] on the main thread, true to play it. Without a way to ask, it plays as before.
         */
        fun confirm(e: Entry, same: Entry, answer: (Boolean) -> Unit) = answer(true)
        fun say(res: Int)
        fun position(): Long
        fun seek(ms: Long)
        fun repeat(): RepeatMode
        /** The end of the list with repeat off: the player stops where it is. */
        fun stopped()
        /** The queue or its order changed: the player state follows ([overlay]). */
        fun changed()
    }

    companion object {
        /** A Spotify song's first states are not read (old: 1.5 s). */
        const val START_GRACE_MS = 1500L
        /** How many of the songs after this one the player state lists (old queue panel: 500). */
        const val UP_NEXT_MAX = 500
    }

    var active = false
        private set
    /** A song is being handed to its source: the play that does it does not turn the queue off. */
    var dispatching = false
        private set
    var playlistId = ""
        private set
    private var name = ""
    private var art: String? = null
    private val queue = ArrayList<Entry>()
    private val original = ArrayList<Entry>()
    /** Each queued song's place in [original] (the same song can be listed twice: shuffle off goes back to this one). */
    private val slots = ArrayList<Int>()
    var index = 0
        private set
    var shuffle = false
        private set
    private var playGen = 0
    private var spotifyStart = 0L
    /** The song played in place of the listed one (a file gone, signed out), for the player state. */
    private var standIn: Entry? = null
    private var spotifyExpected = ""
    private var spotifySawPlaying = false
    private var lastPos = 0L

    val isActive: Boolean get() = active && queue.isNotEmpty()
    fun fullQueue(): List<Entry> = ArrayList(queue)
    val sourceUri: String get() = UnifiedPlaylists.URI_PREFIX + playlistId

    fun clearActive() {
        if (dispatching) return
        val was = active
        active = false
        playlistId = ""; name = ""; art = null
        queue.clear(); original.clear(); slots.clear()
        index = 0
        standIn = null
        spotifyExpected = ""
        spotifySawPlaying = false
        if (was) backend.changed()
    }

    /** Plays [pl] from its [start]-th song; [shuffle]: the rest in a random order (old play: Player.shuffle = shuffle). */
    fun play(pl: UnifiedPlaylists.Playlist, start: Int, shuffle: Boolean) {
        if (pl.tracks.isEmpty()) return
        active = true
        playlistId = pl.id; name = pl.name; art = pl.coverArt().ifEmpty { null }
        original.clear(); original.addAll(pl.tracks)
        queue.clear(); queue.addAll(pl.tracks)
        slots.clear(); slots.addAll(pl.tracks.indices)
        index = start.coerceIn(0, queue.size - 1)
        this.shuffle = shuffle
        if (shuffle) shuffleRest()
        playCurrent()
    }

    private fun shuffleRest() {
        if (queue.isEmpty()) return
        // (the songs and their places move together)
        val cur = slots[index]
        val rest = ArrayList(slots)
        rest.removeAt(index)
        rest.shuffle(random())
        slots.clear(); slots.add(cur); slots.addAll(rest)
        queue.clear(); for (i in slots) queue.add(original[i])
        index = 0
    }

    fun setShuffle(on: Boolean) {
        if (!isActive) return
        val cur = slots[index]
        shuffle = on
        if (on) shuffleRest()
        else { queue.clear(); queue.addAll(original); slots.clear(); slots.addAll(original.indices); index = cur.coerceIn(0, queue.size - 1) }
        backend.changed()
    }

    fun toggleShuffle() = setShuffle(!shuffle)

    fun jumpTo(absIndex: Int) {
        if (!isActive || absIndex !in queue.indices) return
        index = absIndex
        playCurrent()
    }

    fun next() {
        if (!isActive) return
        index = (index + 1) % queue.size
        playCurrent()
    }

    /** ⏮: past 3 s back to the start, else the song before (old prev). */
    fun prev() {
        if (!isActive) return
        if (backend.position() > 3000) { backend.seek(0); return }
        prevTrack()
    }

    fun prevTrack() {
        if (!isActive) return
        index = (index - 1 + queue.size) % queue.size
        playCurrent()
    }

    /** The song ended by itself (a file's player, or Spotify's state); true when the queue took it. */
    fun onEnded(): Boolean {
        if (!isActive) return false
        val r = backend.repeat()
        when {
            r == RepeatMode.ONE -> playCurrent()
            index + 1 < queue.size -> { index++; playCurrent() }
            r == RepeatMode.ALL -> { index = 0; playCurrent() }
            else -> backend.stopped()
        }
        return true
    }

    /**
     * A state of the in-app Spotify device while a Spotify song of the queue plays. Old rule: after 1.5 s, once it has
     * been seen playing, a pause at 0 or within 1.5 s of the end is the end. Added for Next (PORT_PLAN 3.2's risk): a
     * single uri played with repeat on starts over by itself (position back near 0 after the end), and Spotify's own
     * autoplay moves on to another song; both are the end too. With repeat one Spotify's own loop is left alone.
     * [later] runs the move on the main thread.
     */
    fun onSpotifyState(trackId: String, paused: Boolean, posMs: Long, durMs: Long, later: (() -> Unit) -> Unit) {
        if (!isActive || index !in queue.indices) return
        val cur = standIn ?: queue[index]
        if (cur.local) return
        if (clock() - spotifyStart < START_GRACE_MS) return
        if (backend.repeat() == RepeatMode.ONE) { lastPos = posMs; return }
        val mine = spotifyExpected.isEmpty() || spotifyExpected == trackId
        val looped = spotifySawPlaying && mine && !paused && durMs > 5000L && lastPos >= durMs - 4000L && posMs < 2000L
        val movedOn = spotifySawPlaying && !mine && trackId.isNotEmpty()
        val stoppedAtEnd = spotifySawPlaying && paused && mine && (posMs == 0L || (durMs > 5000L && posMs >= durMs - 1500L))
        if (looped || movedOn || stoppedAtEnd) {
            spotifySawPlaying = false
            lastPos = 0L
            val g = playGen
            later { if (g == playGen && isActive) onEnded() }
            return
        }
        if (!paused && posMs > 500L && mine) spotifySawPlaying = true
        if (mine) lastPos = posMs
    }

    private fun playCurrent() {
        if (!isActive || index !in queue.indices) return
        playGen++
        standIn = null
        val e = queue[index]
        dispatching = true
        try {
            if (e.local) {
                if (!backend.localPlayable(e)) {
                    // (the file is gone or can't be read: the same song on Spotify, when there is one)
                    playOnSpotifyInstead(e, playGen)
                    return
                }
                playLocal(e)
            } else {
                if (!backend.loggedIn()) {
                    // (signed out: the same song among the device's music, when it is there)
                    val same = backend.findLocal(e)
                    if (same == null) { backend.say(R.string.login_needed); return }
                    val gen = playGen
                    askThen(e, same, gen) {
                        backend.say(sayFor(e, same, R.string.upl_fallback_local, R.string.upl_fallback_local_name))
                        standIn = same
                        dispatching = true
                        try { playLocal(same) } finally { dispatching = false }
                        backend.changed()
                    }
                    return
                }
                playSpotify(e)
            }
        } finally {
            dispatching = false
        }
        backend.changed()
    }

    private fun playLocal(e: Entry) {
        spotifyExpected = ""
        spotifySawPlaying = false
        backend.playLocal(e, sourceUri, name)
    }

    private fun playSpotify(e: Entry) {
        spotifyStart = clock()
        spotifyExpected = e.id
        spotifySawPlaying = false
        lastPos = 0L
        backend.playSpotify(e.uri)
    }

    private fun playOnSpotifyInstead(e: Entry, gen: Int) {
        backend.findOnSpotify(e) { same ->
            if (gen != playGen || !isActive) return@findOnSpotify
            if (same == null) { backend.say(R.string.upl_not_found); return@findOnSpotify }
            askThen(e, same, gen) {
                backend.say(sayFor(e, same, R.string.upl_fallback_spotify, R.string.upl_fallback_spotify_name))
                standIn = same
                dispatching = true
                try { playSpotify(same) } finally { dispatching = false }
                backend.changed()
            }
        }
    }

    /**
     * [play] at once for the same ISRC; for a name match only after the user says yes, and only while the queue is
     * still on that song (a skip or a new list meanwhile: the late answer does nothing). No: nothing plays.
     */
    private fun askThen(e: Entry, same: Entry, gen: Int, play: () -> Unit) {
        if (UnifiedPlaylists.match(e, same) == UnifiedPlaylists.Match.ISRC) { play(); return }
        backend.confirm(e, same) { yes -> if (yes && gen == playGen && isActive) play() }
    }

    /** What is said when [same] plays in [e]'s place: [exact] for the same ISRC, [byName] when only the name matched (roadmap P3). */
    private fun sayFor(e: Entry, same: Entry, exact: Int, byName: Int) =
        if (UnifiedPlaylists.match(e, same) == UnifiedPlaylists.Match.ISRC) exact else byName

    /** The song the player should be showing now: the listed one, or the one playing in its place. */
    private fun playingNow(): Entry? = standIn ?: queue.getOrNull(index)

    /**
     * The player state while the queue plays: where it plays from (the playlist, its picture and song count, old
     * playingSourceUri "upl:<id>"), the songs after this one, and shuffle. Unchanged when off, or when the player is not
     * on the queue's song (yet).
     */
    fun overlay(s: PlayerState): PlayerState {
        if (!isActive) return s
        val now = playingNow()?.trackId() ?: return s
        if (s.track?.id != now) return s
        val ctx = PlayContext(ContextKind.PLAYLIST, name, art, sourceUri, queue.size)
        val after = (index + 1 until minOf(queue.size, index + 1 + UP_NEXT_MAX)).mapNotNull { queue[it].toTrack() }
        return if (s.context == ctx && s.upNext == after && s.shuffle == shuffle) s else s.copy(context = ctx, upNext = after, shuffle = shuffle)
    }

    /** Whether [id] is the queue's song now (the player's own end handling then stays out of the way). */
    fun playing(id: TrackId?): Boolean = isActive && id != null && playingNow()?.trackId() == id
}
