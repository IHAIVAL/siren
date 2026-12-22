package com.oneuibook.siren.next.golden

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.Focus
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.local.LevelFade
import com.oneuibook.siren.next.local.Voice
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playback.SleepTimer
import com.oneuibook.siren.next.playlist.MixedQueue
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Playlist
import com.oneuibook.siren.next.spotify.PlayReasons
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.ListFallback
import com.oneuibook.siren.next.ytm.StandInPlace
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmItem
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.robolectric.RuntimeEnvironment
import java.util.Random

/** A step's `draws`: the numbers a shuffle draws, each below the bound it is asked for (java.util.Collections.shuffle's order). */
private class Draws(private val numbers: List<Int>) : Random(0) {
    private var i = 0
    override fun nextInt(bound: Int): Int = numbers[i++].also { require(it in 0 until bound) { "draw $i is $it, not below $bound" } }
    fun allUsed() = check(i == numbers.size) { "$i of ${numbers.size} draws used" }
}

private fun JSONObject.draws(): List<Int> = optJSONArray("draws")?.let { a -> (0 until a.length()).map(a::getInt) }.orEmpty()

/** `known` / `songs` of the case hold until a step brings others; a null in `known` is "not looked up". */
private class ListFallbackPlayer(start: JSONObject) : Steps.Player {
    private var now = 0L
    private val songs = HashMap<String, YtmFallback.Want>()
    private val known = HashMap<String, Boolean?>()
    private val noted = ArrayList<String>()
    private var checks = 0
    private val l = ListFallback({ now }, { songs[it] }, { known[it] }, { noted += it }, {}, { checks++ })
    private var uris = emptyList<String>()
    private var context: String? = null

    init { world(start) }

    private fun world(o: JSONObject) {
        o.list<YtmFallback.Want>("songs").forEach { songs[it.uri] = it }
        o.optJSONObject("known")?.let { k -> k.keys().forEach { known[it] = if (k.isNull(it)) null else k.getBoolean(it) } }
    }

    private fun act(a: ListFallback.Act?): Any? = when (a) {
        null -> null
        is ListFallback.Act.StandIn -> mapOf("standIn" to a.index, "dir" to a.dir, "parked" to a.parked)
        is ListFallback.Act.Spotify -> mapOf("spotify" to a.index, "dir" to a.dir)
    }

    override fun step(s: JSONObject): Map<String, Any?> {
        now = s.getLong("at")
        world(s)
        noted.clear(); checks = 0
        val out = LinkedHashMap<String, Any?>()
        when (val what = s.getString("do")) {
            "asked" -> l.asked(s.text("context"), s.texts("uris"), s.getInt("index"), s.optInt("dir"), s.getBoolean("exact"))
            "moved" -> l.moved(s.getInt("dir"))
            "clear" -> l.clear()
            "away" -> l.away()
            "standingIn" -> l.standingIn(s.getInt("index"))
            "spotify" -> out["act"] = act(l.spotify(s.getString("uri"), s.getString("title"), s.getString("artist"), s.optBoolean("playing"),
                s.optLong("posMs"), s.optLong("durMs"), s.optLong("heardMs"), s.optBoolean("shuffle"), s.optBoolean("repeatOne"), s.text("context"), s.texts("upNext")))
            "refused" -> out["act"] = act(l.refused(s.optBoolean("wholesale")))
            "from" -> out["act"] = act(l.from(s.getInt("index"), s.getInt("dir"), s.optBoolean("repeatAll"), s.optBoolean("always")))
            "notFound" -> out["act"] = act(l.notFound(ListFallback.Act.StandIn(s.getInt("index"), s.optInt("dir"), s.optBoolean("parked")), s.optBoolean("repeatAll"), s.optBoolean("always")))
            "at" -> out["act"] = act(l.at(s.getInt("index"), s.getInt("dir"), s.optBoolean("always")))
            "step" -> out["act"] = act(l.step(s.getInt("dir"), s.optBoolean("shuffle")))
            "after" -> out["uris"] = l.after(s.getInt("index"), s.optInt("max", ListFallback.UP_NEXT_MAX))
            "ahead" -> out["uris"] = l.ahead(s.getInt("from"), s.optInt("max", 2))
            "cant" -> out["cant"] = l.cant(s.getString("uri"))
            else -> error("no step \"$what\"")
        }
        if (noted.isNotEmpty()) out["noted"] = noted.toList()
        if (checks > 0) out["checked"] = checks
        out["standIn"] = l.standIn
        out["spotifyAt"] = l.spotifyAt
        if (l.down) out["down"] = true
        if (l.uris != uris || l.contextUri != context) { uris = l.uris; context = l.contextUri; out["list"] = mapOf("context" to context, "uris" to uris) }
        return out
    }
}

/**
 * The world is a case's (or a step's) `world`: `gone` files, `signedOut`, `localSame` and `spotifySame` (what a search for the
 * same song finds, by the listed song's id), `position`, `repeat`. A search on Spotify and a question to the user are answered by a later step
 * ("found", "answer", by their place among those asked), and so is a move put off ("later"). Every play calls back
 * clearActive, as the app's PlayRouter does.
 */
private class MixedQueuePlayer(start: JSONObject) : Steps.Player, MixedQueue.Backend {
    private var now = 0L
    private var draws = Draws(emptyList())
    private val calls = ArrayList<Any>()
    private val playlists = start.list<Playlist>("playlists").associateBy { it.id }
    private var gone = emptySet<String>()
    private var signedOut = false
    private var localSame = emptyMap<String, Entry>()
    private var spotifySame = emptyMap<String, Entry>()
    private var position = 0L
    private var repeat = RepeatMode.OFF
    private val searches = ArrayList<() -> Unit>()
    private val questions = ArrayList<(Boolean) -> Unit>()
    private val putOff = ArrayList<() -> Unit>()
    private var kept: MixedQueue.Saved? = null
    private var shown = emptyList<String>()
    private val q = MixedQueue(this, { now }, { draws })

    init { world(start.optJSONObject("world")) }

    private fun same(o: JSONObject) = o.keys().asSequence().associateWith { o.one<Entry>(it) }

    private fun world(w: JSONObject?) {
        if (w == null) return
        if (w.has("gone")) gone = w.texts("gone").toSet()
        if (w.has("signedOut")) signedOut = w.getBoolean("signedOut")
        w.optJSONObject("localSame")?.let { localSame = same(it) }
        w.optJSONObject("spotifySame")?.let { spotifySame = same(it) }
        if (w.has("position")) position = w.getLong("position")
        if (w.has("repeat")) repeat = RepeatMode.valueOf(w.getString("repeat"))
    }

    private fun call(vararg what: Any?) { calls.add(what.toList()) }

    override fun localPlayable(e: Entry) = e.id !in gone
    override fun playLocal(e: Entry, sourceUri: String, title: String) { q.clearActive(); call("playLocal", e.id, sourceUri, title) }
    override fun playSpotify(uri: String, positionMs: Long) { q.clearActive(); call("playSpotify", uri, positionMs) }
    override fun playYtm(e: Entry, sourceUri: String, title: String) { q.clearActive(); call("playYtm", e.id, sourceUri, title) }
    override fun loggedIn() = !signedOut
    override fun findLocal(e: Entry): Entry? = localSame[e.id]
    override fun findOnSpotify(e: Entry, done: (Entry?) -> Unit) { call("findOnSpotify", e.id); val same = spotifySame[e.id]; searches += { done(same) } }
    override fun confirm(e: Entry, same: Entry, answer: (Boolean) -> Unit) { call("confirm", e.id, same.id); questions += answer }
    override fun keep(saved: MixedQueue.Saved?) { kept = saved; call("keep", saved?.let { mapOf("index" to it.index, "slots" to it.slots, "shuffle" to it.shuffle) }) }
    override fun showPaused(e: Entry) = call("showPaused", e.id)
    override fun say(res: Int) = call("say", RuntimeEnvironment.getApplication().resources.getResourceEntryName(res))
    override fun position() = position
    override fun seek(ms: Long) = call("seek", ms)
    override fun repeat() = repeat
    override fun stopped() = call("stopped")
    override fun changed() = call("changed")

    override fun step(s: JSONObject): Map<String, Any?> {
        now = s.getLong("at")
        world(s.optJSONObject("world"))
        draws = Draws(s.draws())
        calls.clear()
        val out = LinkedHashMap<String, Any?>()
        fun playlist() = playlists.getValue(s.getString("playlist"))
        when (val what = s.getString("do")) {
            "play" -> q.play(playlist(), s.optInt("start"), s.optBoolean("shuffle"), s.optLong("startMs"))
            "restore" -> out["answer"] = q.restore(MixedQueue.Saved.decode(s.getString("saved"))!!, playlist(), s.text("playerOn")?.let(::TrackId))
            "resume" -> out["answer"] = q.resume()
            "follow" -> q.follow(s.text("id")?.let(::TrackId), s.optBoolean("playing"))
            "setShuffle" -> q.setShuffle(s.getBoolean("on"))
            "toggleShuffle" -> q.toggleShuffle()
            "jumpTo" -> q.jumpTo(s.getInt("index"))
            "next" -> q.next()
            "prev" -> q.prev()
            "prevTrack" -> q.prevTrack()
            "ended" -> out["answer"] = q.onEnded()
            "spotifyState" -> q.onSpotifyState(s.getString("id"), s.optBoolean("paused"), s.optLong("posMs"), s.optLong("durMs")) { call("later"); putOff += it }
            "later" -> putOff[s.getInt("nth")]()
            "found" -> searches[s.getInt("nth")]()
            "answer" -> questions[s.getInt("nth")](s.getBoolean("yes"))
            "clear" -> q.clearActive()
            "world" -> {}
            "place" -> out["place"] = q.place()?.let { (c, after) -> mapOf("context" to c, "upNext" to after) }
            "overlay" -> {
                val was = PlayerState(track = Track(TrackId(s.getString("track")), "", ""), shuffle = s.optBoolean("shuffle"))
                val o = q.overlay(was)
                out["same"] = o === was
                if (o !== was) { out["context"] = o.context; out["upNext"] = o.upNext.map { it.id.value }; out["shuffle"] = o.shuffle }
            }
            "saved" -> out["text"] = kept?.encode()
            else -> error("no step \"$what\"")
        }
        draws.allUsed()
        if (calls.isNotEmpty()) out["calls"] = calls.toList()
        out["active"] = q.isActive
        if (q.waiting) out["waiting"] = true
        out["index"] = q.index
        if (q.shuffle) out["shuffled"] = true
        val ids = q.fullQueue().map { it.id }
        if (ids != shown) { shown = ids; out["queue"] = ids }
        return out
    }
}

/**
 * The phone's own player. `prefs`: its settings; `library`: the phone's songs (for ∞ after a list of files); `radio`: YouTube
 * Music's up-next can be asked. A step first lets the time go on to its `at`: a playing voice moves along with it and what was
 * put off runs when it is due. A voice is ready at once, or with `slow` when a "ready" step says so; songs in `broken` can't be opened.
 */
private class LocalQueuePlayer(start: JSONObject) : Steps.Player {
    private val app = RuntimeEnvironment.getApplication() as Context
    private val prefs = app.getSharedPreferences("golden_local_queue", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    private var now = 0L
    private var draws = Draws(emptyList())
    private val calls = ArrayList<Any>()
    private val due = ArrayList<Pair<Long, () -> Unit>>()
    private var slow = false
    private var focusOk = true
    private var broken = emptySet<String>()
    private var holds = false
    private var taken = false
    private val voices = ArrayList<FakeVoice>()
    private val asked = ArrayList<(List<LocalSong>, String?) -> Unit>()
    private val songs = start.list<LocalSong>("songs").associateBy { it.uri }
    private val library = LocalLibrary(app, { it.run() }, prefs, rows = { null }, permitted = { true })
    private val hasRadio = start.optBoolean("radio")
    private var store = PlayerStore()
    private var p = player()

    private inner class FakeVoice(val song: LocalSong) : Voice {
        var from = 0L; var since = 0L; var on = false; var gone = false; var opened = false
        private var l = 1f; private var r = 1f
        /** Fades by the clock; what is written down saw them step by step: a crossfade every 40 ms, a pause every 16. */
        private var step = 1; private var fadeAt = 0L
        private val fades = LevelFade { now }
        private val k get() = if (fades.running) fades.level((now - fadeAt) / step * step) else fades.now
        val left get() = l * k; val right get() = r * k
        var next: FakeVoice? = null
        var ready = {}; var ended = {}; var broke = {}
        override val duration get() = song.durationMs
        override val position get() = if (on) minOf(duration, from + now - since) else from
        override val playing get() = on
        fun go() { if (!on) { since = now; on = true } }
        override fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit) {
            from = seekTo; ended = completed; broke = failed
            ready = { opened = true; prepared() }
            if (!slow) ready()
        }
        override fun start() { call("start", song.uri, position); go() }
        override fun pause() { call("pause", song.uri); from = position; on = false }
        override fun seekTo(ms: Long) { call("seek", song.uri, ms); from = ms; since = now }
        override fun setVolume(left: Float, right: Float) { l = left; r = right }
        override fun fade(curve: FadeCurve, from: Float?, to: Float, ms: Int) {
            step = if (curve == FadeCurve.SMOOTH) 16 else 40; fadeAt = now
            fades.go(curve, from, to, ms)
        }
        override fun follow(next: Voice?): Boolean { this.next = next as FakeVoice?; call("follow", next?.song?.uri); return true }
        override fun release() { call("release", song.uri); from = position; gone = true; on = false }
    }

    init {
        start.optJSONObject("prefs")?.let(::settings)
        library.javaClass.getDeclaredField("flow").let {
            it.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (it.get(library) as MutableStateFlow<LocalLibrary.State>).value = LocalLibrary.State(true, true, start.texts("library").map(songs::getValue))
        }
        world(start)
    }

    private fun settings(o: JSONObject) {
        val e = prefs.edit()
        for (k in o.keys()) when (val v = o.get(k)) { is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); else -> e.putString(k, v.toString()) }
        e.commit()
    }

    private fun world(o: JSONObject) {
        if (o.has("slow")) slow = o.getBoolean("slow")
        if (o.has("focusRefused")) focusOk = !o.getBoolean("focusRefused")
        if (o.has("broken")) broken = o.texts("broken").toSet()
        if (o.has("sleepAtEnd")) holds = o.getBoolean("sleepAtEnd")
        if (o.has("sharedPlaylist")) taken = o.getBoolean("sharedPlaylist")
    }

    private fun call(vararg what: Any?) { calls.add(what.toList()) }

    private fun player() = LocalPlayback(store, library, prefs,
        open = { s -> call("open", s.uri); if (s.uri in broken) null else FakeVoice(s).also(voices::add) },
        focus = object : Focus {
            override fun request(): Boolean { call("requestFocus"); return focusOk }
            override fun abandon() = call("abandonFocus")
        },
        clock = { now }, random = { draws }, later = { ms, f -> due += now + ms to f }).also {
        it.onTakeOver = { call("takeOver") }
        it.onFailed = { call("sayFailed") }
        it.onStreamHeld = { call("sayHeld") }
        it.endOfSong = { holds.also { holds = false } }
        it.holdsNext = { holds }
        it.foreign = { taken }
        it.ended = { if (taken) call("endedToSharedPlaylist"); taken }
        if (hasRadio) it.radio = { seed, page, done -> call("radio", seed.uri, page); asked += done }
    }

    private fun goOn(until: Long) {
        while (true) {
            val d = due.filter { it.first <= until }.minByOrNull { it.first } ?: break
            due.remove(d)
            now = maxOf(now, d.first)
            d.second()
        }
        now = until
    }

    private fun voice(uri: String) = voices.last { it.song.uri == uri && !it.gone }

    override fun step(s: JSONObject): Map<String, Any?> {
        draws = Draws(s.draws())
        calls.clear()
        goOn(s.getLong("at"))
        world(s)
        val out = LinkedHashMap<String, Any?>()
        fun list() = s.texts("list").map(songs::getValue)
        when (val what = s.getString("do")) {
            "play" -> p.play(list(), s.optInt("index"), s.text("key"), s.text("title"), s.optBoolean("shuffle"))
            "playRadio" -> p.playRadio(songs.getValue(s.getString("song")), s.getString("name"))
            "playNext" -> out["answer"] = p.playNext(songs.getValue(s.getString("song")))
            "next" -> p.next()
            "previous" -> p.previous()
            "prevTrack" -> p.prevTrack()
            "toggle" -> p.toggle()
            "seek" -> p.seek(s.getLong("ms"))
            "jumpUpNext" -> p.jumpUpNext(s.getInt("index"))
            "toggleShuffle" -> p.toggleShuffle()
            "cycleRepeat" -> p.cycleRepeat()
            "focus" -> p.onFocusChange(when (s.getString("change")) { "GAIN" -> LocalPlayback.GAIN; "LOSS" -> LocalPlayback.LOSS; else -> LocalPlayback.LOSS_TRANSIENT })
            "unplugged" -> p.onNoisy()
            "stopForOther" -> p.stopForOther()
            "settings" -> { settings(s.getJSONObject("prefs")); p.soundChanged() }
            "level" -> p.setLevel(s.getDouble("level").toFloat())
            "neighbor" -> out["song"] = p.neighbor(s.getInt("dir"))?.uri
            "wait" -> {}
            // what a voice says
            "ready" -> voice(s.getString("song")).ready()
            "ended" -> voice(s.getString("song")).let { v ->
                // (by itself it ends at its length; `posMs`: a stream that says so earlier)
                v.from = s.optLong("posMs", v.duration); v.since = now
                v.on = false; v.next?.go(); v.ended()
            }
            "broke" -> voice(s.getString("song")).let { v -> v.from = v.position; v.on = false; v.broke() }
            "silent" -> voice(s.getString("song")).let { v -> v.from = v.position; v.on = false }
            "radioAnswer" -> asked[s.getInt("nth")](list(), s.text("page"))
            "restart" -> { voices.clear(); due.clear(); asked.clear(); store = PlayerStore(); p = player(); p.restore() }
            else -> error("no step \"$what\"")
        }
        draws.allUsed()
        if (calls.isNotEmpty()) out["calls"] = calls.toList()
        val st = store.value
        out["song"] = st.track?.id?.value
        out["playing"] = st.playback.playing
        out["positionMs"] = st.playback.positionAt(now)
        out["upNext"] = st.upNext.map { it.id.value }
        out["from"] = st.context
        if (st.shuffle) out["shuffle"] = true
        if (st.repeat != RepeatMode.OFF) out["repeat"] = st.repeat
        if (!p.owns) out["owns"] = false
        if (p.resumeOnGain) out["resumeOnGain"] = true
        voices.filter { it.on }.takeIf { it.isNotEmpty() }?.let { l -> out["sounding"] = l.map { listOf(it.song.uri, it.position, it.left, it.right) } }
        return out
    }
}

private fun found(f: YtmFallback.Found): Any = when (f) {
    is YtmFallback.Found.Song -> mapOf("found" to f.item.id)
    YtmFallback.Found.None -> "None"
    YtmFallback.Found.Failed -> "Failed"
}

private class LookupPlayer(start: JSONObject) : Steps.Player {
    init { YtmFallback.forgetLookups(); YtmFallback.logClock = { 0 }; start.list<YtmFallback.Want>("listed").forEach { saw(it) } }

    private fun saw(w: YtmFallback.Want) = YtmFallback.saw(w.uri, w.title, w.artist, w.durationMs, w.art, w.album, w.albumId, w.playable.takeIf { w.listed })

    override fun step(s: JSONObject): Map<String, Any?> {
        val now = s.getLong("at")
        val calls = ArrayList<Any>()
        fun rows(k: String): List<YtmItem> = if (s.optString(k) == "fails") throw java.io.IOException("no network") else s.list(k)
        val out = LinkedHashMap<String, Any?>()
        when (val what = s.getString("do")) {
            "lookup" -> out["answer"] = found(YtmFallback.lookup(s.one("want"), now, { calls.add(listOf("songs", it)); rows("songs") }, { calls.add(listOf("all", it)); rows("all") },
                { calls.add(listOf("albums")); rows("albums") }))
            "saw" -> { val w = s.one<YtmFallback.Want>("want"); saw(w); out["kept"] = YtmFallback.wanted(w.uri) }
            "cant" -> YtmFallback.noteCant(s.getString("uri"))
            "forgetMisses" -> YtmFallback.forgetMisses()
            "row" -> out["row"] = YtmFallback.ahead(s.getString("uri"), s.getBoolean("on"), now)
            else -> error("no step \"$what\"")
        }
        if (calls.isNotEmpty()) out["calls"] = calls
        s.text("uri").let { it ?: s.optJSONObject("want")?.getString("uri") }?.let {
            out["known"] = YtmFallback.known(it, now); out["unplayable"] = YtmFallback.unplayable(it); out["hit"] = YtmFallback.hit(it)?.id
        }
        return out
    }
}

internal val playTopics = listOf(
    Steps("play/list-fallback", "ytm.ListFallback (폴백 모드 inside a Spotify list)", start = ::ListFallbackPlayer),
    Calls("play/stand-in-place", "ytm.StandInPlace.of, nameless") { o ->
        val c = StandInPlace.of(o.text("uri"), o.getInt("count"), o.list<PlayContext>("known"))
        mapOf("place" to c, "nameless" to StandInPlace.nameless(c))
    },
    Steps("play/fallback-lookup", "ytm.YtmFallback.lookup, saw, wanted, known, hit, unplayable, ahead, forgetMisses", start = ::LookupPlayer),
    Calls("play/fallback-album-tracks", "ytm.YtmFallback.albumQuery, albumTracks") { o ->
        val w = o.one<YtmFallback.Want>("want")
        val calls = ArrayList<List<String>>()
        val pages = o.optJSONObject("tracks") ?: JSONObject()
        val rows = YtmFallback.albumTracks(w, { calls.add(listOf("albums", it)); o.optJSONObject("albums")?.list<YtmItem>(it).orEmpty() },
            { calls.add(listOf("tracks", it)); if (pages.optString(it) == "fails") throw java.io.IOException("no network") else pages.list<YtmItem>(it) })
        mapOf("query" to YtmFallback.albumQuery(w), "calls" to calls, "rows" to rows)
    },
    Calls("play/fallback-reason", "ytm.YtmFallback.wholesale, answers, cantPlay") { o ->
        val code = o.getInt("code")
        mapOf("wholesale" to YtmFallback.wholesale(code, o.optString("reason"), o.optString("message")),
            "answers" to YtmFallback.answers(code, SpotifyPlayback.STARTING, intArrayOf(SpotifyPlayback.REMOTE_GONE)),
            "cantPlay" to YtmFallback.cantPlay(o.text("product")))
    },
    Steps("play/mixed-queue", "playlist.MixedQueue (a shared playlist's queue)", start = ::MixedQueuePlayer),
    Calls("play/mixed-saved", "playlist.MixedQueue.Saved.decode, encode") { o ->
        MixedQueue.Saved.decode(o.text("text"))?.let { mapOf("saved" to it, "again" to it.encode()) }
    },
    Steps("play/local-queue", "local.LocalPlayback (the phone's own player: files and YouTube Music songs)", tolerance = 0.002, start = ::LocalQueuePlayer),
    Calls("play/local-saved", "local.LocalPlayback.fromIds, idList, ytmOf, ytmList") { o ->
        val byId = o.list<LocalSong>("library").associateBy { it.id }
        val ytm = LocalPlayback.ytmOf(o.text("ytm"))
        val l = LocalPlayback.fromIds(o.text("ids"), byId, ytm)
        mapOf("songs" to l.map { it.uri }, "ytm" to ytm.toSortedMap().mapValues { (_, v) -> mapOf("song" to v.first, "auto" to v.second) },
            "ids" to LocalPlayback.idList(l, o.optInt("from")), "ytmAgain" to LocalPlayback.ytmList(l, ytm.filter { it.value.second }.keys))
    },
    Calls("play/focus", "local.LocalPlayback.focusAction") { o ->
        val change = when (o.getString("change")) { "GAIN" -> LocalPlayback.GAIN; "LOSS" -> LocalPlayback.LOSS; "LOSS_TRANSIENT" -> LocalPlayback.LOSS_TRANSIENT; else -> -3 }
        LocalPlayback.focusAction(change, o.optBoolean("playing"), o.optBoolean("pausedByFocus"), o.optBoolean("resumeOn"))
    },
    Calls("play/repeat-next", "playback.PlayRouter.nextRepeat") { PlayRouter.nextRepeat(RepeatMode.valueOf(it.getString("repeat"))) },
    Calls("play/unplug-spotify", "playback.PlayRouter.unplugPausesSpotify") {
        PlayRouter.unplugPausesSpotify(it.optBoolean("on"), it.optBoolean("localOwns"), it.optBoolean("inApp"), it.optBoolean("playing"))
    },
    Calls("play/sleep-fade", "playback.SleepTimer.fadeLevel", tolerance = 1e-6) { SleepTimer.fadeLevel(it.getLong("leftMs")) },
    Calls("play/connect-target", "spotify.SpotifyPlayback.target (which Connect device a play goes to)") {
        SpotifyPlayback.target(it.one("reported"), it.text("own"), it.optBoolean("playing"), it.getString("ownName"))
    },
    Calls("play/refusal-reason", "spotify.PlayReasons.kind") { PlayReasons.kind(it.getInt("code"), it.getString("reason"), it.optString("message")) },
    Calls("play/player-error-quiet", "spotify.PlayReasons.quietPlayerError") { PlayReasons.quietPlayerError(it.getString("kind"), it.optBoolean("playingHere")) },
)
