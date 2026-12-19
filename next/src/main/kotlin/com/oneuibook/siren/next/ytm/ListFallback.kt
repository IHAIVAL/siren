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
    /**
     * What an earlier YouTube Music lookup of a song came to: true found (it can start at once), false not there, null
     * not looked up yet. 2.8.2, user 12-13 "넘겨놓고 찾는건 어색하잖아" (recording: Spotify had gone on to STONE OCEAN and
     * played it while il vento d'oro was looked for, was not found, BLOODY STREAM was not found, and STONE OCEAN was
     * then started again from 0): a song known not to be on YouTube Music either is passed as Spotify passes it, and
     * one known to be there takes over from the song before it as that one ends ([spotify], [ahead]).
     */
    private val known: (String) -> Boolean? = { null },
    /** A song Spotify was found not to play on this phone: its rows in the lists say so from then on. */
    private val noted: (String) -> Unit = {},
    /** Why a song was taken for one Spotify can't play here, or why a jump was not (the self test's stand-in log). */
    private val say: (String) -> Unit = {},
    /**
     * Asks the player itself where its song is now (the page's own state, not its last report). 2.11.1, user 12-15
     * "strobo의 괴꽃을 넘겨줄때 풀백 넘어가려던거" (self test of the Tab S10+): the song handed over played, Spotify's own
     * answers said 1.4 s and then 11.8 s, but the page's last report for it was "playing 0.1s" (an earlier one 0.8 s) and
     * none came after it, so after 8 s it was taken for one stuck at its start and went to YouTube Music.
     */
    private val check: () -> Unit = {},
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

    private fun pass(uri: String) { passed += uri; noted(uri) }

    /**
     * The list says in so many words that Spotify plays [uri] for this account. 2.10.2, user 12-14 "스포티파이 재생되는걸
     * 갑자기 넘겨버림" (screenshot: LOOM, every song of it on Spotify here, rows 2 to 9 marked and Nice to Meet You
     * playing from YouTube Music): Spotify landing somewhere else than the order says (a song added by hand, its own
     * shuffle, a late or stray state) was read as passing over every song between. A jump over a song the list says
     * plays is no such sign; only the song's own stall or Spotify's refusal says it can't.
     */
    private fun plays(uri: String): Boolean = names(uri)?.let { it.listed && it.playable } == true

    /** The [from]-th to [until]-th songs (either way, [until] left out), one of them listed as playing ([plays]). */
    private fun anyPlays(from: Int, until: Int): Boolean {
        val r = if (from <= until) from until until else (until + 1)..from
        return r.any { it in uris.indices && plays(uris[it]) }
    }

    private fun no(what: String): Nothing? { say(what); return null }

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
    private var checkedAt = Long.MIN_VALUE / 2
    private var checks = 0
    private var dir = 0
    private var dirAt = 0L

    /** Spotify refused a play a moment ago for a reason that is not the song's: nothing plays there now (the request limit, no Premium, no device). */
    val down: Boolean get() = clock() - downAt <= DOWN_MS

    /** Spotify does not play [uri] here: it passed over it or refused it before, or the list itself says so. */
    fun cant(uri: String): Boolean = uri in passed || uri in refusedOnes || names(uri)?.playable == false

    /** The place of Spotify's song now in the list, or -1. */
    val spotifyAt: Int get() = curAt

    /**
     * The songs after the [from]-th that Spotify can't play here and that were not looked up yet, the next [max] in a
     * row: looked up while the song before them plays, so that their turn starts at once.
     */
    fun ahead(from: Int, max: Int = 2): List<String> {
        val out = ArrayList<String>()
        var i = from + 1
        while (i in uris.indices && cant(uris[i]) && out.size < max) { if (known(uris[i]) == null) out += uris[i]; i++ }
        return out
    }

    /**
     * ⏭ (1) or ⏮ (-1) while Spotify plays the list's [spotifyAt]-th song: when the song that way is one Spotify can't
     * play here, its stand-in (Spotify is not asked to move, so it does not go on to a song further on and play that
     * first); the ones known not to be on YouTube Music either are passed. Null: Spotify moves by itself.
     */
    fun step(d: Int, shuffle: Boolean): Act.StandIn? {
        if (d == 0 || shuffle || curAt !in uris.indices) return null
        var i = curAt + d
        while (i in uris.indices && cant(uris[i]) && known(uris[i]) == false) i += d
        return if (i in uris.indices && cant(uris[i])) Act.StandIn(i, d, parked = true) else null
    }

    private var handed = false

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
            // (the song is at its end and the list's next song is one Spotify can't play here whose stand-in is found
            // already: it takes over now, before Spotify goes on to a song further on by itself)
            if (curPlayed && !handed && !shuffle && !repeatOne && curDur > 0 && posMs >= curDur - HANDOVER_MS && curAt in uris.indices) {
                var i = curAt + 1
                while (i in uris.indices && cant(uris[i]) && known(uris[i]) == false) i++
                if (i in uris.indices && cant(uris[i]) && known(uris[i]) == true) { handed = true; return Act.StandIn(i, 1, parked = true) }
            }
            // (2.11.1: a song not heard past its first second for a while: the player is asked where it is, every 2 s,
            // before it is taken for stuck; its answer comes as a state, which [heardMs] then holds)
            if (!curPlayed && !stalled && now - since >= CHECK_MS && now - since < STALL_MS && now - checkedAt >= CHECK_EVERY_MS) {
                checkedAt = now; checks++
                check()
            }
            if (!curPlayed && !stalled && now - since >= STALL_MS) {
                stalled = true
                pending = -1
                say("#$curAt stuck at its start ${(now - since) / 1000} s while playing (player asked $checks times): Spotify can't play it here")
                pass(uri)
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
        cur = uri; curAt = at; curPos = posMs; curDur = durMs; since = now; stalled = false; handed = false
        checkedAt = Long.MIN_VALUE / 2; checks = 0
        curPlayed = heardMs >= PLAYED_MS; curPlaying = playing
        if (p >= 0) {
            pending = -1
            if (!asked || at < 0 || at == p || (shuffle && !pendingExact)) return null
            // (Spotify started another song of the list than the one asked for: that one, and any it went past after it;
            // 2.10.2: not when the list says Spotify plays one of them)
            if (if (at > p) anyPlays(p, at) else plays(uris[p])) return no("#$p asked, Spotify played #$at: one between plays on Spotify, left alone")
            say("#$p asked, Spotify played #$at: " + (if (at > p) "#$p to #${at - 1}" else "#$p") + " taken as not on Spotify here")
            if (at > p) for (i in p until at) pass(uris[i]) else pass(uris[p])
            return if (at > p) firstToFind(p, at, 1, pendingDir) else standInAt(p, pendingDir)
        }
        if (leftSkipped && moved == 0 && !plays(left)) {
            say("#$leftAt left by Spotify without playing it: taken as not on Spotify here")
            pass(left)
            return standInAt(placeOrAdopt(leftAt, left, uri, context, upNext), 1)
        }
        if (shuffle || repeatOne || at < 0 || leftAt < 0) return null
        val d = if (moved != 0) moved else if (leftEnded) 1 else 0
        if ((d > 0 && at > leftAt + 1) || (d < 0 && at < leftAt - 1)) {
            val why = if (moved != 0) "after ${if (moved > 0) "⏭" else "⏮"}" else "at the song's end"
            if (anyPlays(leftAt + d, at)) return no("Spotify went from #$leftAt to #$at $why: one between plays on Spotify, left alone")
            say("Spotify went from #$leftAt to #$at $why: #${leftAt + d} to #${at - d} taken as not on Spotify here")
        }
        if (d > 0 && at > leftAt + 1) {
            for (i in leftAt + 1 until at) pass(uris[i])
            return firstToFind(leftAt + 1, at, 1, 1)
        }
        if (d < 0 && at < leftAt - 1) {
            for (i in at + 1 until leftAt) pass(uris[i])
            return firstToFind(leftAt - 1, at, -1, -1)
        }
        return null
    }

    private fun standInAt(index: Int, dir: Int): Act.StandIn? =
        if (index in uris.indices && known(uris[index]) != false) Act.StandIn(index, dir, parked = true) else null

    /**
     * Of the songs Spotify went past, from the [from]-th to before the [until]-th going [step]: the first that is not
     * known to be missing from YouTube Music too. None: Spotify's own song plays on, as it does without 폴백 모드.
     */
    private fun firstToFind(from: Int, until: Int, step: Int, dir: Int): Act.StandIn? {
        var i = from
        while (i != until && i in uris.indices) {
            if (known(uris[i]) != false) return Act.StandIn(i, dir, parked = true)
            i += step
        }
        return null
    }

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
        if (wholesale) downAt = clock() else { refusedOnes += uris[p]; noted(uris[p]) }
        return Act.StandIn(p, pendingDir)
    }

    /**
     * Where the list goes from its [index]-th song: [dir] 1 (⏭, the song's end) or -1 (⏮); [repeatAll]: the end wraps;
     * [always]: nothing plays on Spotify (an account that can't play through it). Null: the list is over.
     */
    fun from(index: Int, dir: Int, repeatAll: Boolean, always: Boolean = false): Act? {
        if (dir == 0 || uris.isEmpty()) return null
        var i = index + dir
        // (a song on neither Spotify nor YouTube Music is passed without being asked for again)
        while (i in uris.indices && (always || down || cant(uris[i])) && known(uris[i]) == false) i += dir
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
        /** Not heard past its first second this long while "playing": the player is asked where it is ([check]). */
        const val CHECK_MS = 3_000L
        /** ... and again this often until [STALL_MS]. */
        const val CHECK_EVERY_MS = 2_000L
        /** Played: the player itself reported this much of it. */
        const val PLAYED_MS = 1_000L
        /** A song this close to its end hands over to the next song's stand-in. */
        const val HANDOVER_MS = 1_500L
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

/**
 * Where a stand-in plays from: the list's playlist or album, as the "재생 중" strip names it (user b106 "풀백에서 재생목록 이름
 * 안뜨는 문제"). Spotify's player gives the place without a name and the name is asked while its song plays, so a place
 * known by its address alone is still [nameless] and its name has to be asked.
 */
object StandInPlace {
    /** The place at [uri] out of the ones the player [known] (a named one first), else one made from the address. */
    fun of(uri: String?, count: Int, known: List<com.oneuibook.siren.next.state.PlayContext>): com.oneuibook.siren.next.state.PlayContext {
        if (uri == null) return com.oneuibook.siren.next.state.PlayContext(com.oneuibook.siren.next.state.ContextKind.NONE, count = count)
        val same = known.filter { it.uri == uri }
        return same.firstOrNull { it.name.isNotEmpty() } ?: same.firstOrNull()
            ?: com.oneuibook.siren.next.state.PlayContext(if (uri.contains(":album:")) com.oneuibook.siren.next.state.ContextKind.ALBUM
                else com.oneuibook.siren.next.state.ContextKind.PLAYLIST, uri = uri, count = count)
    }

    /** A playlist or album whose name is not known yet. */
    fun nameless(c: com.oneuibook.siren.next.state.PlayContext): Boolean = c.uri != null && c.name.isEmpty()
}
