package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.playlist.UnifiedPlaylists

/**
 * 폴백 모드 inside a Spotify list (2.8.1). User 12-13 on b104, three reports with recordings: "풀백 안하고 스킵됨" (⏭ from
 * Theme of Stone Ocean: Spotify went straight past il vento d'oro and BLOODY STREAM to Heaven's falling down, never
 * showing them), "곡 누르면 정식곡 안나오고 다른거 나옴" (BLOODY STREAM tapped, a later song of the list played as if it
 * were it), "플리에서 풀백곡 누르면 다음재생이 플리가 아님" (the playlist was replaced by a list of whatever was found).
 *
 * The list Spotify was asked to play is kept here with its order. A song of it that Spotify can't play on this phone
 * plays from YouTube Music, that one song only ([Act.StandIn]); the songs after it are the list's own, and the list
 * goes on with Spotify from the next song ([Act.Spotify]). Which song Spotify could not play is read from the order:
 * - the song asked for did not start and another one of the list did;
 * - after ⏭, ⏮ or a song's end, Spotify landed further than the next song: the ones between were passed over;
 * - a song Spotify showed and left by itself without ever playing it, or that stays at its start "playing";
 * - Spotify refused the play just asked ([refused]).
 * Replaces FallbackWatch (b102), which saw only the songs Spotify showed for a moment, and handed everything after one
 * to YouTube Music. Pure: the app plays what this says. Main thread.
 */
class ListFallback(
    private val clock: () -> Long,
    private val names: (String) -> YtmFallback.Want? = { YtmFallback.wanted(it) },
) {
    sealed interface Act {
        /**
         * The list's [index]-th song from YouTube Music; [dir]: how the list was moving (1 on, -1 back, 0 a tapped song);
         * [parked]: Spotify went on to another song by itself (or sits on this one, stuck) and is to let go at once.
         */
        data class StandIn(val index: Int, val dir: Int, val parked: Boolean = false) : Act
        /** Spotify plays the list from its [index]-th song. */
        data class Spotify(val index: Int, val dir: Int) : Act
    }

    /** The playlist or album the list is, when it is one. */
    var contextUri: String? = null
        private set
    var uris: List<String> = emptyList()
        private set
    /** The place in [uris] of the song YouTube Music plays in Spotify's place now; -1: none. */
    var standIn = -1
        private set

    /** Songs Spotify passed over or could not start on this phone (kept while the app runs). */
    private val passed = HashSet<String>()
    /** Songs whose play Spotify refused. */
    private val refusedOnes = HashSet<String>()
    private var downAt = Long.MIN_VALUE / 2

    private var pending = -1
    private var pendingAt = 0L
    private var pendingDir = 0
    private var pendingExact = true

    private var cur = ""
    private var curAt = -1
    private var curPos = 0L
    private var curDur = 0L
    private var curPlayed = false
    private var curPlaying = false
    private var since = 0L
    private var stalled = false
    private var dir = 0
    private var dirAt = 0L

    /** Spotify refused a play a moment ago for a reason that is not the song's: nothing plays there now (the request limit, no Premium, no device). */
    val down: Boolean get() = clock() - downAt <= DOWN_MS

    fun cant(uri: String): Boolean = uri in passed || uri in refusedOnes

    /**
     * Spotify is asked to play [uris] from the [index]-th ([contextUri]: the playlist or album, when it is one). [dir] 0:
     * the user's own tap; 1 / -1: the list going on after a stand-in. [exact] false: no song was named (the list's own
     * play button), so with shuffle on Spotify starts with any song of it.
     */
    fun asked(contextUri: String?, uris: List<String>, index: Int, dir: Int = 0, exact: Boolean = true) {
        this.contextUri = contextUri
        this.uris = uris
        standIn = -1
        pending = if (index in uris.indices) index else -1
        pendingAt = clock()
        pendingDir = dir
        pendingExact = exact
        this.dir = 0
    }

    /** ⏭ (1) or ⏮ (-1) sent to Spotify: the next song change is the user's, in that direction. */
    fun moved(d: Int) { dir = d; dirAt = clock() }

    /** Another play took the player (a phone's song, a YouTube Music list, a shared playlist): nothing is followed. */
    fun clear() {
        contextUri = null; uris = emptyList(); standIn = -1; pending = -1; dir = 0
        cur = ""; curAt = -1; curPlayed = false; curPlaying = false; stalled = false
    }

    /** Spotify does not play on this phone's own player now (another device, another source): its song is not watched. */
    fun away() { cur = ""; curAt = -1; curPlayed = false; curPlaying = false; stalled = false }

    /** The stand-in for the [index]-th song plays now. */
    fun standingIn(index: Int) { standIn = index; pending = -1; away() }

    /**
     * Spotify's song on this phone's own player, on every state and about once a second. [posMs]: where the bar says the
     * song is; [heardMs]: the furthest place the player itself reported for it (the bar's clock runs on while a song is
     * stuck); [context] / [upNext]: where Spotify says it plays from and its next songs' uris, for a song of no list
     * kept here. The song to play from YouTube Music instead, or null.
     */
    fun spotify(uri: String, title: String, artist: String, playing: Boolean, posMs: Long, durMs: Long, heardMs: Long,
                shuffle: Boolean, repeatOne: Boolean, context: String? = null, upNext: List<String> = emptyList()): Act.StandIn? {
        val now = clock()
        if (uri.isEmpty()) return null
        if (uri == cur) {
            curPos = posMs
            if (durMs > 0) curDur = durMs
            if (heardMs >= PLAYED_MS) {
                curPlayed = true
                downAt = Long.MIN_VALUE / 2
                // (the song asked for plays: the ask is answered)
                if (pending >= 0 && curAt == pending) pending = -1
            }
            if (!playing) { since = now; return null }
            curPlaying = true
            if (!curPlayed && !stalled && now - since >= STALL_MS) {
                stalled = true
                pending = -1
                passed += uri
                return standInAt(placeOrAdopt(curAt, uri, null, context, upNext), 1)
            }
            return null
        }
        // another song than the one before
        // (a play was just asked and Spotify shows some other song paused: the one it had before the ask, let go when a
        // stand-in took over. Not its answer yet; the song it starts is.)
        if (pending >= 0 && !playing && now - pendingAt <= ASK_MS) return null
        val left = cur
        val leftAt = curAt
        val leftEnded = curDur > 0 && curPos >= curDur - END_MS
        // (a song that was to play, never did, and that the user didn't leave)
        val leftSkipped = left.isNotEmpty() && curPlaying && !curPlayed && !stalled
        val p = pending
        val asked = p >= 0 && now - pendingAt <= ASK_MS
        val moved = if (dir != 0 && now - dirAt <= MOVE_MS) dir else 0
        dir = 0
        val at = locate(uri, title, artist, if (asked) p else leftAt + (if (moved < 0) -1 else 1))
        cur = uri; curAt = at; curPos = posMs; curDur = durMs; since = now; stalled = false
        curPlayed = heardMs >= PLAYED_MS; curPlaying = playing
        if (p >= 0) {
            pending = -1
            if (!asked || at < 0 || at == p || (shuffle && !pendingExact)) return null
            // (Spotify started another song of the list than the one asked for: that one, and any it went past after it)
            if (at > p) for (i in p until at) passed += uris[i] else passed += uris[p]
            return standInAt(p, pendingDir)
        }
        if (leftSkipped && moved == 0) {
            passed += left
            return standInAt(placeOrAdopt(leftAt, left, uri, context, upNext), 1)
        }
        if (shuffle || repeatOne || at < 0 || leftAt < 0) return null
        val d = if (moved != 0) moved else if (leftEnded) 1 else 0
        if (d > 0 && at > leftAt + 1) {
            for (i in leftAt + 1 until at) passed += uris[i]
            return standInAt(leftAt + 1, 1)
        }
        if (d < 0 && at < leftAt - 1) {
            for (i in at + 1 until leftAt) passed += uris[i]
            return standInAt(leftAt - 1, -1)
        }
        return null
    }

    private fun standInAt(index: Int, dir: Int): Act.StandIn? = if (index in uris.indices) Act.StandIn(index, dir, parked = true) else null

    /**
     * The place of [uri] in the list; for a song of no list kept here (Spotify plays something the app did not start, or
     * past the part of a long playlist its page had read), the list becomes that song, then [then] (the song Spotify
     * went on to) and Spotify's own next songs.
     */
    private fun placeOrAdopt(at: Int, uri: String, then: String?, context: String?, upNext: List<String>): Int {
        if (at in uris.indices && uris[at] == uri) return at
        contextUri = context?.takeIf { it.contains(":playlist:") || it.contains(":album:") }
        uris = (listOf(uri) + listOfNotNull(then) + upNext).distinct()
        curAt = if (then == null) 0 else 1
        return 0
    }

    /** Where [uri] is in the list: by its uri, else by its name (Spotify plays a song under another id where it has two); nearest [prefer]. */
    private fun locate(uri: String, title: String, artist: String, prefer: Int): Int {
        var hits = uris.indices.filter { uris[it] == uri }
        if (hits.isEmpty() && title.isNotEmpty()) hits = uris.indices.filter { i ->
            names(uris[i])?.let { UnifiedPlaylists.sameSong(it.title, it.artist, title, artist) } == true
        }
        return hits.minByOrNull { kotlin.math.abs(it - prefer) } ?: -1
    }

    /**
     * Spotify could not start the play just asked ([asked], within [ASK_MS]): the song asked for, to play from YouTube
     * Music; null when no ask waits (a late problem of a play that went fine). [wholesale]: the reason is not this
     * song's (the request limit, no Premium, no device), so the songs after it are not asked of Spotify for [DOWN_MS]
     * either. A refusal of one song says nothing of the next: two songs in a row that are not in Spotify's catalogue
     * here are just that (the user's playlist: il vento d'oro, BLOODY STREAM).
     */
    fun refused(wholesale: Boolean = false): Act.StandIn? {
        val p = pending
        if (p < 0 || clock() - pendingAt > ASK_MS) return null
        pending = -1
        if (wholesale) downAt = clock() else refusedOnes += uris[p]
        return Act.StandIn(p, pendingDir)
    }

    /**
     * Where the list goes from its [index]-th song: [dir] 1 (⏭, the song's end) or -1 (⏮); [repeatAll]: the end wraps;
     * [always]: nothing plays on Spotify (an account that can't play through it). Null: the list is over.
     */
    fun from(index: Int, dir: Int, repeatAll: Boolean, always: Boolean = false): Act? {
        if (dir == 0 || uris.isEmpty()) return null
        var i = index + dir
        if (i >= uris.size) { if (!repeatAll) return null; i = 0 }
        if (i < 0) return null
        return at(i, dir, always)
    }

    /**
     * [act]'s song is on YouTube Music neither: where the list goes. On in the way it was moving; a tapped song (dir 0)
     * leaves things as they are (user 12-13 "곡 누르면 … 다른거 나옴": nothing else plays in its place), unless Spotify had
     * already gone on to another song by itself, which then plays.
     */
    fun notFound(act: Act.StandIn, repeatAll: Boolean, always: Boolean = false): Act? {
        val dir = if (act.dir != 0) act.dir else if (act.parked) 1 else 0
        return if (dir == 0) null else from(act.index, dir, repeatAll, always)
    }

    /** The list's [index]-th song: from Spotify, or from YouTube Music when Spotify is known not to play it here. */
    fun at(index: Int, dir: Int, always: Boolean = false): Act? = when {
        index !in uris.indices -> null
        always || down || cant(uris[index]) -> Act.StandIn(index, dir)
        else -> Act.Spotify(index, dir)
    }

    /** The songs after the [index]-th, for 이어서 재생 while its stand-in plays. */
    fun after(index: Int, max: Int = UP_NEXT_MAX): List<String> = uris.drop(index + 1).take(max)

    companion object {
        /** A song at its start this long while "playing" can't be played here. */
        const val STALL_MS = 8_000L
        /** Played: the player itself reported this much of it. */
        const val PLAYED_MS = 1_000L
        /** A song left within this much of its end ended by itself. */
        const val END_MS = 8_000L
        /** A song change this soon after ⏭ ⏮ is that skip's. */
        const val MOVE_MS = 6_000L
        /** A play asked this long ago is no longer waited for. */
        const val ASK_MS = 20_000L
        /** After a refusal that was not about the song, Spotify is not asked again for this long. */
        const val DOWN_MS = 10 * 60_000L
        const val UP_NEXT_MAX = 50
    }
}
