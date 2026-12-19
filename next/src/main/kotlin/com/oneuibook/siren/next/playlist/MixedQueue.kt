package com.oneuibook.siren.next.playlist

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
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
        /** Plays the Spotify song [uri] alone, from [positionMs] (2.10.5: a song handed over from another Siren). */
        fun playSpotify(uri: String, positionMs: Long = 0)
        /** A YouTube Music song of the playlist on this phone's player (user 12-12). */
        fun playYtm(e: Entry, sourceUri: String, title: String) {}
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
        /** The queue to keep for the next start of the app ([Saved.encode]), or null when it is off (user "이어가"). */
        fun keep(saved: Saved?) {}
        /** After a restart, with nothing in the player: [e] shown paused, so ▶ is there to go on with it. */
        fun showPaused(e: Entry) {}
        fun say(res: Int)
        fun position(): Long
        fun seek(ms: Long)
        fun repeat(): RepeatMode
        /** The end of the list with repeat off: the player stops where it is. */
        fun stopped()
        /** The queue or its order changed: the player state follows ([overlay]). */
        fun changed()
    }

    /**
     * What is kept across a restart: the playlist, its songs as they were (their uris, to see whether it was edited
     * since), the queue's order as places in that list, where it is, and shuffle.
     */
    data class Saved(val playlistId: String, val uris: List<String>, val slots: List<Int>, val index: Int, val shuffle: Boolean) {
        /** Lines: a version, the id, shuffle, the index, the places, then one uri a line. */
        fun encode(): String = (listOf("1", playlistId, if (shuffle) "1" else "0", index.toString(), slots.joinToString(",")) + uris).joinToString("\n")

        companion object {
            fun decode(text: String?): Saved? {
                val l = text?.split("\n") ?: return null
                if (l.size < 6 || l[0] != "1" || l[1].isEmpty()) return null
                val slots = if (l[4].isEmpty()) emptyList() else l[4].split(",").map { it.toIntOrNull() ?: return null }
                val uris = l.drop(5)
                val index = l[3].toIntOrNull() ?: return null
                if (slots.isEmpty() || index !in slots.indices || slots.any { it !in uris.indices }) return null
                return Saved(l[1], uris, slots, index, l[2] == "1")
            }
        }
    }

    companion object {
        /** The app's settings key of the kept queue ([Saved.encode]). */
        const val PREF_SAVED = "mixed_queue"
        /** A Spotify song's first states are not read (old: 1.5 s). */
        const val START_GRACE_MS = 1500L
        /** How many of the songs after this one the player state lists (old queue panel: 500). */
        const val UP_NEXT_MAX = 500
        /**
         * 2.10.5: a pause at 0 is the song's end only when it played this close to its end by the clock (the song's
         * last reported place plus the time since): mid-song it is another device taking the account's playback.
         */
        const val END_SLACK_MS = 8_000L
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
    /** When [lastPos] was reported (clock ms) and whether the song was playing then. */
    private var lastPosAt = 0L
    private var lastPlaying = false
    /** Brought back after a restart and not played yet: ▶ plays the song it was on ([resume]). */
    var waiting = false
        private set
    /** The song the player showed when the queue came back ([restore]); another song after it is the outside's. */
    private var restoredOn: TrackId? = null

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
        waiting = false
        if (was) { backend.keep(null); backend.changed() }
    }

    /** Plays [pl] from its [start]-th song; [shuffle]: the rest in a random order (old play: Player.shuffle = shuffle). */
    fun play(pl: UnifiedPlaylists.Playlist, start: Int, shuffle: Boolean, startMs: Long = 0) {
        if (pl.tracks.isEmpty()) return
        active = true
        playlistId = pl.id; name = pl.name; art = pl.coverArt().ifEmpty { null }
        original.clear(); original.addAll(pl.tracks)
        queue.clear(); queue.addAll(pl.tracks)
        slots.clear(); slots.addAll(pl.tracks.indices)
        index = start.coerceIn(0, queue.size - 1)
        this.shuffle = shuffle
        if (shuffle) shuffleRest()
        playCurrent(startMs)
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
        kept()
        backend.changed()
    }

    private fun kept() = backend.keep(Saved(playlistId, original.map { it.uri }, ArrayList(slots), index, shuffle))

    /**
     * After a restart (user "이어가"): the queue kept in [saved] is back on [pl], nothing played. When the playlist was
     * edited since, it goes on from the same song in the list as it is now. [playerOn]: the song the player shows (a file
     * the phone's player brought back paused): when it is this queue's song ▶ just goes on with it, else ▶ plays it
     * here ([resume]). False (nothing back) for another playlist, an empty one, or the song gone from it.
     */
    fun restore(saved: Saved, pl: UnifiedPlaylists.Playlist, playerOn: TrackId?): Boolean {
        if (isActive || pl.id != saved.playlistId || pl.tracks.isEmpty()) return false
        val same = pl.tracks.map { it.uri } == saved.uris
        val at = if (same) -1 else pl.tracks.indexOfFirst { it.uri == saved.uris[saved.slots[saved.index]] }
        if (!same && at < 0) return false
        active = true
        playlistId = pl.id; name = pl.name; art = pl.coverArt().ifEmpty { null }
        original.clear(); original.addAll(pl.tracks)
        slots.clear(); slots.addAll(if (same) saved.slots else pl.tracks.indices.toList())
        queue.clear(); for (i in slots) queue.add(original[i])
        index = if (same) saved.index else at
        shuffle = saved.shuffle
        if (!same && shuffle) shuffleRest()
        standIn = null
        val cur = queue[index]
        waiting = cur.trackId() != playerOn
        restoredOn = playerOn
        if (waiting && playerOn == null) backend.showPaused(cur)
        if (!cur.phone) { spotifyStart = clock(); spotifyExpected = cur.id; spotifySawPlaying = false; lastPos = 0L }
        kept()
        backend.changed()
        return true
    }

    /**
     * The player's song and whether it plays, on every change (2.5.2 review R3): while the queue waits after a restart,
     * another song playing, or another song than the one shown at the restore (a Connect device's state, a play started
     * outside the router), means the queue is not the one going on: it is put away, so ⏸ / ▶ is that song's and never
     * starts the shared playlist on this phone (no playback moved unless asked).
     */
    fun follow(id: TrackId?, playing: Boolean) {
        if (!waiting || !isActive || id == null) return
        val cur = queue.getOrNull(index)?.trackId() ?: return
        if (id != cur && (playing || id != restoredOn)) clearActive()
    }

    /** ▶ after a restart: the song the queue was on plays (from its start); false when there is nothing to resume. */
    fun resume(): Boolean {
        if (!waiting || !isActive) return false
        playCurrent()
        return true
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
        if (cur.phone) return
        if (clock() - spotifyStart < START_GRACE_MS) return
        if (backend.repeat() == RepeatMode.ONE) { lastPos = posMs; return }
        val mine = spotifyExpected.isEmpty() || spotifyExpected == trackId
        val looped = spotifySawPlaying && mine && !paused && durMs > 5000L && lastPos >= durMs - 4000L && posMs < 2000L
        val movedOn = spotifySawPlaying && !mine && trackId.isNotEmpty()
        val byClock = lastPos + if (lastPlaying) clock() - lastPosAt else 0L
        val stoppedAtEnd = spotifySawPlaying && paused && mine &&
            ((posMs == 0L && (durMs <= 0L || byClock >= durMs - END_SLACK_MS)) || (durMs > 5000L && posMs >= durMs - 1500L))
        if (looped || movedOn || stoppedAtEnd) {
            spotifySawPlaying = false
            lastPos = 0L
            val g = playGen
            later { if (g == playGen && isActive) onEnded() }
            return
        }
        if (!paused && posMs > 500L && mine) spotifySawPlaying = true
        if (mine) { lastPos = posMs; lastPosAt = clock(); lastPlaying = !paused }
    }

    /** [startMs]: where a Spotify song starts (2.10.5, in the play itself: a seek after it came too early). */
    private fun playCurrent(startMs: Long = 0) {
        waiting = false
        if (!isActive || index !in queue.indices) return
        playGen++
        standIn = null
        kept()
        val e = queue[index]
        dispatching = true
        try {
            if (e.ytm) {
                // (a YouTube Music song: this phone's player, from its stream; nothing stands in for it)
                spotifyExpected = ""
                spotifySawPlaying = false
                backend.playYtm(e, sourceUri, name)
            } else if (e.local) {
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
                playSpotify(e, startMs)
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

    private fun playSpotify(e: Entry, startMs: Long = 0) {
        spotifyStart = clock()
        spotifyExpected = e.id
        spotifySawPlaying = false
        lastPos = startMs; lastPosAt = spotifyStart; lastPlaying = false
        backend.playSpotify(e.uri, startMs)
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
        val (ctx, after) = place() ?: return s
        return if (s.context == ctx && s.upNext == after && s.shuffle == shuffle) s else s.copy(context = ctx, upNext = after, shuffle = shuffle)
    }

    /**
     * Where the queue plays from and the songs after the one it is on; null when off. Also for a song that plays in the
     * place of the queue's Spotify song from YouTube Music (폴백 모드's stand-in, 2.8.1): it is still this playlist's.
     */
    fun place(): Pair<PlayContext, List<Track>>? {
        if (!isActive) return null
        val ctx = PlayContext(ContextKind.PLAYLIST, name, art, sourceUri, queue.size)
        val after = (index + 1 until minOf(queue.size, index + 1 + UP_NEXT_MAX)).mapNotNull { queue[it].toTrack() }
        return ctx to after
    }

    /** Whether [id] is the queue's song now (the player's own end handling then stays out of the way). */
    fun playing(id: TrackId?): Boolean = isActive && id != null && playingNow()?.trackId() == id
}
