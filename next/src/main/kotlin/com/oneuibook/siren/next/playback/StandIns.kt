package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.MixedQueue
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.ListFallback
import com.oneuibook.siren.next.ytm.StandInPlace
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmItem

/** 폴백 모드 inside the Spotify list playing: what [ListFallback] says, done: which of its songs YouTube Music plays in Spotify's place. */
class StandIns(
    private val store: PlayerStore,
    private val local: LocalPlayback,
    private val spotify: SpotifyPlayback,
    private val play: PlayRouter,
    private val host: Host,
    private val clock: () -> Long,
) {
    /** What it asks of the app. */
    interface Host {
        /** 폴백 모드 is on and YouTube Music signed in to. */
        fun on(): Boolean
        /** The Spotify account's kind, as last read. */
        fun product(): String?
        /** Songs may be looked up before their turn. */
        fun looksAhead(): Boolean
        /** [w] on YouTube Music (a worker thread). */
        fun lookUp(w: YtmFallback.Want): YtmFallback.Found
        /** The stream of a song found before its turn is asked for (a worker thread). */
        fun prepare(videoId: String)
        /** The name and picture of a playlist or album (a worker thread). */
        fun place(uri: String): Pair<String, String?>?
        fun io(job: () -> Unit)
        fun main(job: () -> Unit)
        fun say(res: Int, title: String)
        /** Another Siren plays and this one is its remote. */
        fun remote(): Boolean
        /** A row of 이어서 재생 is played from: the rows before it and itself go. */
        fun playedFrom(i: Int)
        /** The shared playlist's queue, once it is there. */
        fun mixed(): MixedQueue?
    }

    val list = ListFallback(clock,
        known = { YtmFallback.known(it, clock()) },
        noted = { YtmFallback.noteCant(it) },
        say = { YtmFallback.log.add("list: $it") },
        check = { spotify.askState() })
    /** A stand-in is being looked up and its song is shown in the player meanwhile: the song shown before it, to put back. */
    private var lookingBack: PlayerState? = null
    private var looking = false
    /** One stand-in at a time: a newer one, or another play, makes an older lookup's answer stale. */
    private var gen = 0
    /** While a stand-in plays: its id, where the list plays from and the list's songs after it ([overlay]). */
    private var id: TrackId? = null
    private var context: PlayContext? = null
    private var after: List<Track> = emptyList()
    /** Where Spotify last said it plays from, on this phone. */
    private var lastSpotifyContext: PlayContext? = null
    private var lastSawTrack: TrackId? = null

    init {
        // (the Spotify list asked for is kept with its order; an account that can't play through Spotify, or a Spotify
        // that just refused everything, goes to YouTube Music at once)
        play.listAsked = { ctx, uris, i, exact ->
            forget()
            list.asked(ctx, uris, i, 0, exact)
            // (2.8.2: a song the list itself says Spotify can't play, or that Spotify passed over before, is not asked of it)
            if (host.on() && i in uris.indices && (always() || list.down || (exact && list.cant(uris[i])))) {
                go(ListFallback.Act.StandIn(i, 0), fresh = true); true
            } else { lookAhead(i); false }
        }
        // (2.8.2: ⏭ / ⏮ onto a song Spotify can't play here: its stand-in at once, Spotify is not asked to move first)
        play.beforeMove = { d ->
            val act = if (!host.on() || !spotify.inAppActive || (d < 0 && store.value.playback.positionAt(clock()) > 3000)) null
                else list.step(d, store.value.shuffle)
            if (act != null) go(act, fresh = true)
            act != null
        }
        // (⏮ past 3 s only goes back to the song's start: not a move to another song)
        play.moved = { d -> if (d > 0 || store.value.playback.positionAt(clock()) <= 3000) list.moved(d) }
        play.standIn = object : PlayRouter.StandIn {
            override fun next(): Boolean {
                val k = now() ?: return false
                // (the list's last song with repeat off: ⏭ has nowhere to go)
                go(list.from(k, 1, repeatAll(), always()))
                return true
            }
            override fun previous(): Boolean {
                val k = now() ?: return false
                if (store.value.playback.positionAt(clock()) > 3000) return false
                val act = list.from(k, -1, repeatAll(), always()) ?: return false
                go(act)
                return true
            }
            override fun clear() { list.clear(); forget() }
        }
    }

    /** 폴백 모드 on with an account that can't play through Spotify at all: every play goes to YouTube Music. */
    private fun always(): Boolean = host.on() && YtmFallback.cantPlay(host.product())

    private fun repeatAll(): Boolean = store.value.repeat == RepeatMode.ALL

    /** The list place of the stand-in playing now, or null. */
    private fun now(): Int? = list.standIn.takeIf { it >= 0 && id != null && store.value.track?.id == id && local.owns }

    private fun forget() { gen++; id = null; context = null; after = emptyList(); looking = false; lookingBack = null }

    private fun trackOf(w: YtmFallback.Want) = Track(TrackId.of(Source.SPOTIFY, w.uri.removePrefix("spotify:track:")), w.title, w.artist, w.album, w.durationMs, w.art, albumId = w.albumId)

    /**
     * 2.8.2 (user 12-13 "넘겨놓고 찾는건 어색하잖아"): while [w] is looked up, the player shows it, paused at 0, not the song
     * Spotify went on to (which has let go). Spotify's own states are not read meanwhile ([looking]).
     */
    private fun showLooking(w: YtmFallback.Want) {
        val s = store.value
        if (!looking) lookingBack = s
        looking = true
        val t = trackOf(w)
        if (s.track?.id != t.id) store.update { it.withTrack(t, it.palette).let { n -> n.copy(playback = n.playback.copy(playing = false, positionMs = 0, reportedAtMs = clock())) } }
    }

    /** The lookup is over and nothing plays in its place: the song shown before it is back, paused. */
    private fun endLooking(restore: Boolean) {
        val back = lookingBack
        looking = false; lookingBack = null
        if (restore && back != null && !local.owns) back.track?.let { t ->
            store.update { it.withTrack(t, back.palette, back.upNext).let { n -> n.copy(playback = back.playback.copy(playing = false, positionMs = back.playback.positionAt(clock()), reportedAtMs = clock())) } }
        }
    }

    /** The songs after the list's [from]-th that Spotify can't play here are looked up now (and their streams asked for), before their turn. */
    private fun lookAhead(from: Int) {
        if (!host.on() || !host.looksAhead()) return
        val fb = YtmFallback
        for (u in list.ahead(from)) fb.wanted(u)?.let { w ->
            host.io {
                val f = host.lookUp(w)
                fb.log.add("looked up ahead '${w.title.take(40)}': " + (if (f is YtmFallback.Found.Song) "found" else if (f is YtmFallback.Found.None) "not there" else "no answer"))
                if (f is YtmFallback.Found.Song) host.prepare(f.item.id)
            }
        }
    }

    /**
     * What [ListFallback] says, done: a song of the list from YouTube Music, or the list from Spotify again. [fresh]:
     * Spotify was just found not to play the song (said on screen); [budget]: how many songs that are on neither may be
     * passed in a row.
     */
    private fun go(act: ListFallback.Act?, fresh: Boolean = false, budget: Int = 12) {
        when (act) {
            null -> {}
            is ListFallback.Act.Spotify -> {
                val uris = list.uris
                val ctx = list.contextUri
                val uri = uris.getOrNull(act.index) ?: return
                YtmFallback.log.add("list #${act.index} from Spotify again (dir ${act.dir})")
                forget()
                lookAhead(act.index)
                // (Spotify's own half of the router's play: the list kept stays, asked with the way it was moving)
                list.asked(ctx, uris, act.index, act.dir)
                local.stopForOther()
                if (ctx != null) spotify.playContext(ctx, uri, uris, act.index) else spotify.playUris(uris, act.index)
            }
            is ListFallback.Act.StandIn -> standIn(act, fresh, budget)
        }
    }

    /** The list's song [act] names, looked up on YouTube Music and played from there; not found: said, and the list goes on. */
    private fun standIn(act: ListFallback.Act.StandIn, fresh: Boolean, budget: Int) {
        val fb = YtmFallback
        val uri = list.uris.getOrNull(act.index) ?: return
        val g = ++gen
        fb.log.add("list #${act.index} of ${list.uris.size} stands in (dir ${act.dir}" + (if (act.parked) ", Spotify went on" else "") + (if (fresh) ", found out now" else "") + ")")
        // (Spotify went on to another song by itself: it lets go at once, so that song is not heard while this one is looked up)
        if (act.parked && spotify.inAppActive && !local.owns) spotify.yieldToOther()
        // (on neither: the list goes on in the way it was moving; a tapped song leaves things as they are)
        fun onward() {
            val next = if (budget > 0) list.notFound(act, repeatAll(), always()) else null
            if (next == null) endLooking(restore = true)
            go(next, false, budget - 1)
        }
        // (폴백 모드 went off meanwhile, signed out of YouTube Music: nothing is looked up, the list goes on with Spotify's songs)
        if (!host.on()) { onward(); return }
        val w = fb.wanted(uri)
        // (an episode, the owner's own file: nothing to look for)
        if (w == null) { onward(); return }
        val already = fb.known(uri, clock())
        // (not looked up yet: said, and the player shows the song being looked for instead of the one Spotify went on to)
        if (already == null) {
            if (fresh || act.parked) host.say(R.string.fallback_looking, w.title)
            if (act.parked && !local.owns) showLooking(w)
        }
        host.io {
            val found = host.lookUp(w)
            host.main {
                if (g != gen) return@main
                when (found) {
                    is YtmFallback.Found.Song -> start(act, found.item)
                    else -> {
                        // (said once: a song known to be on neither is passed quietly the next time round; a tapped one is always answered)
                        if (already == null || act.dir == 0) host.say(if (found is YtmFallback.Found.Failed) R.string.fallback_failed else R.string.fallback_none, w.title)
                        onward()
                    }
                }
            }
        }
    }

    private fun start(act: ListFallback.Act.StandIn, item: YtmItem) {
        val fb = YtmFallback
        looking = false; lookingBack = null
        fb.standIns = fb.standIns + item.id
        list.standingIn(act.index)
        // (a row read off an album's page signed in comes without its length, self test 12-13 "0s (from its album's
        // page)": the list's song's length until the player knows the recording's)
        val song = LocalSong.ofYtm(if (item.durationMs > 0) item else item.copy(durationMs = fb.wanted(list.uris[act.index])?.durationMs ?: 0L))
        id = song.trackId
        // (the list's row of the song it plays for wears the playing mark, b106)
        fb.stoodFor(song.trackId.value, list.uris[act.index])
        // (a shared playlist's Spotify song: the place and the next songs are that playlist's)
        val shared = host.mixed()?.takeIf { it.isActive }?.place()
        after = shared?.second ?: list.after(act.index).mapNotNull { u -> fb.wanted(u)?.let(::trackOf) }
        val ctxUri = list.contextUri
        // (Spotify's place comes without its name, and the name is asked while its song plays: a stand-in that starts
        // before that had none, user b106 "풀백에서 재생목록 이름 안뜨는 문제")
        val place = StandInPlace.of(ctxUri, list.uris.size, listOfNotNull(store.value.context, lastSpotifyContext))
        context = shared?.first ?: place
        play.standingIn = true
        try { play.playLocal(listOf(song), 0, null, context?.name?.ifEmpty { null } ?: "YouTube Music") } finally { play.standingIn = false }
        store.update { overlay(it) }
        val g = gen
        // (the playlist's or album's name and picture, when the player did not have them: read the way its page reads it)
        if (shared == null && ctxUri != null && StandInPlace.nameless(place)) host.io {
            host.place(ctxUri)?.let { (name, art) ->
                host.main {
                    if (g != gen) return@main
                    context = context?.copy(name = name, artUrl = context?.artUrl ?: art)
                    store.update { s -> overlay(s) }
                }
            }
        }
        // (the song after it, when it too needs a stand-in, is looked up while this one plays)
        (list.from(act.index, if (act.dir < 0) -1 else 1, repeatAll(), always()) as? ListFallback.Act.StandIn)?.let { n ->
            fb.wanted(list.uris[n.index])?.let { w -> host.io { host.lookUp(w) } }
        }
        lookAhead(act.index)
    }

    /**
     * The player state while a stand-in plays (user 12-13 "플리에서 풀백곡 누르면 다음재생이 플리가 아님"): it plays from the
     * list's own place, and the songs after it are the list's.
     */
    fun overlay(s: PlayerState): PlayerState {
        val id = id ?: return s
        val ctx = context ?: return s
        if (list.standIn < 0 || s.track?.id != id) return s
        // (a shared playlist's queue since on its own copy of this very recording says what comes next itself: two answers
        // would replace each other without end)
        if (host.mixed()?.playing(id) == true) return s
        return if (s.context == ctx && s.upNext == after) s else s.copy(context = ctx, upNext = after)
    }

    /** The stand-in's song ended by itself: the list's next song; false when this is not a stand-in's end to take. */
    fun ended(): Boolean {
        val k = now() ?: return false
        // (repeat one: the phone's player plays it again itself)
        if (local.wantedRepeat == RepeatMode.ONE) return false
        val act = list.from(k, 1, local.wantedRepeat == RepeatMode.ALL, always())
        if (act == null) {
            // (the list is over: a shared playlist's queue goes on with its own next song; else the player stops)
            val mixed = host.mixed()
            if (mixed != null && mixed.isActive) { list.clear(); forget(); return mixed.onEnded() }
            return false
        }
        go(act)
        return true
    }

    /**
     * A Spotify play problem: a play just asked that Spotify couldn't start: the song asked for plays from YouTube Music,
     * and the list goes on after it (true). Not for a play on another device: nothing is moved to this phone unasked. A
     * late problem of a play whose song already plays finds no ask waiting, b97.
     */
    fun refused(p: SpotifyPlayback.Problem): Boolean {
        val elsewhere = spotify.reportedDevice != null && !spotify.inAppActive
        if (!host.on() || elsewhere ||
            !YtmFallback.answers(p.code, SpotifyPlayback.STARTING, intArrayOf(SpotifyPlayback.REMOTE_GONE, SpotifyPlayback.TRANSFER_FAILED))) return false
        val act = list.refused(YtmFallback.wholesale(p.code, p.detail, p.message)) ?: return false
        YtmFallback.log.add("Spotify refused the play asked: " + p.code + " " + p.reason.ifEmpty { p.detail }.take(40))
        go(act, fresh = true)
        return true
    }

    /**
     * (user 12-12 "넘기기 했을때 폴백이 안되고 걍 건너뛰어버림", 12-13 "풀백 안하고 스킵됨"): every state of Spotify's song on
     * this phone, and one a second, goes to the list's watch, which says when a song was passed over or can't start here.
     */
    fun watch() {
        val s = store.value
        val t = s.track
        val here = spotify.inAppActive && !play.localOwns
        // (a stand-in is being looked up: the song shown is the one looked for, not Spotify's)
        if (looking) return
        // (2.11.0: a remote of another Siren plays nothing here: the song shown is that device's)
        if (t == null || t.id.source != Source.SPOTIFY || !here || host.remote()) { list.away(); return }
        fun uriOf(x: Track) = "spotify:track:" + x.id.local
        val next = s.upNext.filter { it.id.source == Source.SPOTIFY }
        lastSpotifyContext = s.context
        val changed = t.id != lastSawTrack
        if (changed) {
            lastSawTrack = t.id
            (listOf(t) + next).forEach { YtmFallback.saw(uriOf(it), it.title, it.artist, it.durationMs, it.artUrl, it.album, it.albumId) }
        }
        val now = clock()
        val act = list.spotify(uriOf(t), t.title, t.artist, s.playback.playing, s.playback.positionAt(now),
            if (t.durationMs > 0) t.durationMs else s.playback.durationMs, spotify.heardMs(t.id.local), s.shuffle,
            s.repeat == RepeatMode.ONE, s.context.uri, next.map(::uriOf))
        if (act != null && host.on()) go(act, fresh = true)
        else if (changed && list.spotifyAt >= 0) lookAhead(list.spotifyAt)
    }

    /**
     * A row of 이어서 재생 tapped (old Player.playFromActiveQueue, diff item 29): that song plays, with the list after it
     * as the fallback, from the playlist / album it plays from when there is one, else as a plain list.
     */
    fun playFromQueue(i: Int) {
        host.mixed()?.takeIf { it.isActive }?.let { q -> q.jumpTo(q.index + 1 + i); return }
        // (a stand-in plays: the row is the Spotify list's own song)
        now()?.let { k ->
            // (the row's own song in the list: a song of no known name has no row, so rows and list places can differ)
            val uri = store.value.upNext.getOrNull(i)?.let { "spotify:track:" + it.id.local } ?: return
            val at = list.uris.withIndex().firstOrNull { it.index > k && it.value == uri }?.index ?: return
            go(list.at(at, 1, always()))
            return
        }
        if (local.owns) { local.jumpUpNext(i); return }
        val s = store.value
        val spot = s.upNext.filter { it.id.source == Source.SPOTIFY }
        val t = s.upNext.getOrNull(i)?.takeIf { it.id.source == Source.SPOTIFY } ?: return
        val uris = spot.map { "spotify:track:" + it.id.local }
        val at = spot.indexOfFirst { it.id == t.id }.coerceAtLeast(0)
        host.playedFrom(i)
        val ctx = s.context.uri
        if (ctx != null && (ctx.contains(":playlist:") || ctx.contains(":album:"))) play.playContext(ctx, uris[at], uris, at)
        else play.playUris(uris, at)
    }
}
