package com.oneuibook.siren.next.golden

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.core.ffi.sharedSavedPlaylist
import com.oneuibook.siren.next.local.Focus
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.local.LocalPlayback
import com.oneuibook.siren.next.core.ffi.Far
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.Voice
import com.oneuibook.siren.next.playback.PlayRouter
import com.oneuibook.siren.next.playlist.MixedQueue
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Playlist
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.InAppDevice
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.core.ffi.SongLinkFile
import com.oneuibook.siren.next.spotify.SpotifyAuth
import com.oneuibook.siren.next.spotify.SpotifyMapping
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.spotify.UpNext
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.PlayerStore
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.YtmFallback
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.time.Duration
import java.util.Random

/**
 * Every player at once, as the app has them: the router, 폴백 모드 inside a Spotify list, a shared playlist's queue, the sleep timer.
 *
 * `spotify`: the songs there are (an id and its length); `lists`: what a playlist or album has. Spotify itself is made up here: it
 * plays what it is asked to, goes on by itself, goes past the songs in `blocked` and stays at the start of those in `stuck`.
 * `files`: the songs on the phone. `ytm`: what a search on YouTube Music finds for a Spotify song (its video id; "none", "fails").
 * `named`: what the lists said of a song (true: plays, false: does not), `playlists`: shared ones. The rest (`fallback`, `product`,
 * `signedOut`, `order`: the sources' order, `refuses`: what Spotify says to a play, `remote`, `gone` files, songs `silent` without a stream, `same`: the same song elsewhere) holds until a step
 * says otherwise. A step first lets the time go on to its `at`.
 */
private class AllPlayers(start: JSONObject) : Steps.Player {
    private val app = RuntimeEnvironment.getApplication() as Context
    private val prefs = app.getSharedPreferences("golden_router", Context.MODE_PRIVATE).also { it.edit().clear().commit() }
    private val main = Handler(Looper.getMainLooper())
    private val zero = SystemClock.elapsedRealtime()
    private val calls = ArrayList<Any>()
    private fun call(vararg what: Any?) { calls.add(what.toList()) }
    private fun now() = SystemClock.elapsedRealtime()
    private fun later(ms: Long, f: () -> Unit) { main.postDelayed(f, ms) }

    private val lengths = start.getJSONObject("spotify").let { o -> o.keys().asSequence().associateWith { o.getLong(it) } }
    private val lists = start.optJSONObject("lists")?.let { o -> o.keys().asSequence().associateWith { k -> o.texts(k) } }.orEmpty()
    private val files = start.list<LocalSong>("files")
    private val playlists = start.list<Playlist>("playlists").associateBy { it.id }
    private var blocked = emptySet<String>()
    private var stuck = emptySet<String>()
    private var ytm = emptyMap<String, String>()
    private var lookMs = 400L
    private var fallback = true
    private var product: String? = "premium"
    private var signedOut = false
    private var refuses: JSONObject? = null
    private var elsewhere: JSONObject? = null
    private var remoteOn = false
    private var silent = emptySet<String>()
    private var order = ""
    private var gone = emptySet<String>()
    private var same = emptyMap<String, Entry>()
    private var random = 0L

    // ---------------------------------------------------------------------------------------------- Spotify, made up

    private val store = PlayerStore()
    private inner class Spotify {
        var queue = emptyList<String>()
        var at = -1
        var context = ""
        var playing = false
        private var from = 0L
        private var since = 0L
        var shuffle = false
        var repeat = 0
        val song get() = queue.getOrNull(at)
        fun length(id: String) = lengths[id] ?: 60_000L
        fun pos(): Long = if (song in stuck) 0 else if (playing) minOf(length(song!!), from + now() - since) else from
        fun set(p: Long) { from = p; since = now() }

        fun ask(body: JSONObject?) {
            if (body == null) { if (song != null) { set(pos()); playing = true; tell() }; return }
            context = body.optString("context_uri")
            queue = if (context.isEmpty()) body.texts("uris").map { it.removePrefix("spotify:track:") } else lists[context].orEmpty()
            val o = body.optJSONObject("offset")
            at = o?.text("uri")?.let { u -> queue.indexOf(u.removePrefix("spotify:track:")).coerceAtLeast(0) } ?: o?.optInt("position") ?: 0
            playing = true
            set(body.optLong("position_ms"))
            passOver(1)
            later(200) { tell() }
        }
        private fun passOver(d: Int) { while (song != null && song in blocked) { at += d; set(0) }; if (song == null) end() }
        private fun end() { at = maxOf(0, minOf(at, queue.size - 1)); while (at >= 0 && song in blocked) at--; playing = false; set(0) }
        fun go(d: Int) {
            if (song == null) return
            playing = true
            at += d; set(0)
            if (at < 0) at = 0
            if (at >= queue.size && repeat == 1) at = 0
            passOver(d)
            tell()
        }
        fun tick() {
            val s = song ?: return
            if (!playing) return
            if (pos() >= length(s) && s !in stuck) { if (repeat == 2) set(0) else { at++; set(0); if (at >= queue.size && repeat == 1) at = 0; passOver(1) } }
            tell()
        }
        private fun state(id: String, paused: Boolean, pos: Long, next: List<SdkState>) = SdkState(paused, pos, length(id), shuffle, repeat, context, id, "spotify:track:$id",
            "Song $id", "Album", "spotify:album:al", listOf("Artist $id"), listOf("spotify:artist:ar"), emptyList(), next)
        fun tell() {
            val id = song ?: return
            val s = state(id, !playing, pos(), queue.drop(at + 1).filter { it !in blocked }.take(2).map { state(it, true, 0, emptyList()) })
            spotify.onSdkState(s)
            if (spotify.inAppActive && !mixed.isActive) SpotifyMapping.trackOf(s)?.let { t -> upNext.fromPlayer(t.id, s.next.mapNotNull(SpotifyMapping::trackOf)) }
            main.post { mixed.onSpotifyState(s.trackId, s.paused, s.positionMs, s.durationMs) }
        }
    }
    private val there = Spotify()

    private val device = object : InAppDevice {
        override val ready get() = !signedOut
        override val deviceId get() = if (signedOut) null else "PHONE"
        override val failed = false
        override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) {
            call("spotify", if (wasPlaying) "pause" else "play")
            there.set(there.pos()); there.playing = !wasPlaying && there.song != null; main.post { there.tell() }
        }
        override fun next() { call("spotify", "next"); main.post { there.go(1) } }
        override fun previous() { call("spotify", "previous"); main.post { there.go(-1) } }
        override fun seek(ms: Long) { call("spotify", "seek", ms); there.set(ms); main.post { there.tell() } }
        override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) { call("spotify", "switch", currentId); there.set(there.pos()); there.playing = false; send() }
        override fun askState() { call("spotify", "askState"); there.tell() }
    }

    private val http = Http { method, url, _, body ->
        if (url.startsWith("https://accounts")) return@Http HttpResponse(200, """{"access_token":"AT","expires_in":36000000}""")
        val path = url.removePrefix(SpotifyApi.API)
        val b = body?.ifEmpty { null }?.let(::JSONObject)
        if (path.startsWith("/me/player/play") || method != "GET") call("spotify", "$method $path", b)
        val r = refuses
        when {
            method == "GET" -> elsewhere?.let { HttpResponse(200, it.toString()) } ?: HttpResponse(204, "")
            r != null && path.startsWith("/me/player/play") -> HttpResponse(r.getInt("code"), JSONObject().put("error", JSONObject().put("reason", r.optString("reason")).put("message", r.optString("message"))).toString())
            else -> {
                if (path.startsWith("/me/player/play")) { if (elsewhere == null || "device_id=PHONE" in path) there.ask(b) }
                else if (path.startsWith("/me/player/next")) main.post { there.go(1) }
                else if (path.startsWith("/me/player/previous")) main.post { there.go(-1) }
                else if (path.startsWith("/me/player/seek")) { there.set(path.substringAfter("position_ms=").substringBefore('&').toLong()); main.post { there.tell() } }
                else if (path.startsWith("/me/player/pause")) { there.set(there.pos()); there.playing = false }
                else if (path.startsWith("/me/player/repeat")) there.repeat = if ("state=off" in path) 0 else if ("state=context" in path) 1 else 2
                else if (path.startsWith("/me/player/shuffle")) there.shuffle = "state=true" in path
                HttpResponse(204, "")
            }
        }
    }

    // ---------------------------------------------------------------------------------------------- the phone's own player

    private val voices = ArrayList<FakeVoice>()
    private inner class FakeVoice(val song: LocalSong) : Voice {
        private var from = 0L; private var since = 0L
        private var ended = {}
        private var turn = 0
        var on = false
        override val duration get() = song.durationMs
        override val position get() = if (on) minOf(duration, from + now() - since) else from
        override val playing get() = on
        private fun aim() { val t = ++turn; if (on) later(maxOf(0, duration - position)) { if (t == turn && on) { from = duration; on = false; ended() } } }
        override fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit) {
            from = seekTo; ended = completed
            later(30) { if (this in voices) { if (song.uri in silent) failed() else prepared() } }
        }
        override fun start() { if (!on) { call("phone", "start", song.uri, position); since = now(); on = true; aim() } }
        override fun pause() { if (on) { call("phone", "pause", song.uri); from = position; on = false; turn++ } }
        override fun seekTo(ms: Long) { call("phone", "seek", song.uri, ms); from = ms; since = now(); aim() }
        override fun setVolume(left: Float, right: Float) { level = left }
        override fun fade(curve: FadeCurve, from: Float?, to: Float, ms: Int) {}
        override fun follow(next: Voice?) = false
        override fun release() { from = position; on = false; turn++; voices -= this }
    }
    private var level = 1f

    private val library = PhoneLibrary(app, { it.run() }, prefs, rows = { null }, permitted = { true })
    private val spotify: SpotifyPlayback
    private val local: LocalPlayback
    private val play: PlayRouter
    private val mixed get() = play.mixed
    private val sleep get() = play.sleep
    private val upNext: UpNext
    /** Every video a search could find: whether one of them stood in for a song so far. */
    private val videos = HashSet<String>()
    private val questions = ArrayList<(Boolean) -> Unit>()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var shown: Any? = null
    private var fallbackShown: Any? = null
    private var queueShown = emptyList<String>()

    init {
        YtmFallback.forgetLookups(); YtmFallback.logClock = { 0 }
        YtmFallback.songs.keepLinks(SongLinkFile.open(java.nio.file.Files.createTempDirectory("links").toString()))
        start.optJSONObject("named")?.let { n -> n.keys().forEach { id -> saw(id, n.getBoolean(id)) } }
        start.texts("known").forEach { saw(it, null) }
        start.optJSONObject("prefs")?.let { o -> val e = prefs.edit(); for (k in o.keys()) when (val v = o.get(k)) { is Boolean -> e.putBoolean(k, v); is Int -> e.putInt(k, v); else -> e.putString(k, v.toString()) }; e.commit() }
        LocalLibrary::class.java.getDeclaredField("flow").let {
            it.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            (it.get(library) as MutableStateFlow<LocalLibrary.State>).value = LocalLibrary.State(true, true, files)
        }
        world(start)
        prefs.edit().putString("client_id", "c").apply()
        com.oneuibook.siren.next.SecureVault.put(prefs, "refresh_token", "RT")
        var wall = 0L
        val api = SpotifyApi(SpotifyAuth(prefs, http) { 0L }, prefs, http, { wall += 86_400_000L; wall }, {}, { "20261222" })
        spotify = SpotifyPlayback(store, api, prefs, device, io = { main.post(it) }, later = ::later, clock = ::now, inAppName = "Siren")
        spotify.onProblem = { p -> play.problem(p) }
        local = LocalPlayback(store, library, prefs, open = { s -> call("phone", "open", s.uri); FakeVoice(s).also(voices::add) },
            focus = object : Focus { override fun request() = true; override fun abandon() {} },
            clock = ::now, random = { Random(random) }, later = ::later)
        local.onTakeOver = { spotify.yieldToOther() }
        upNext = UpNext(store, { JSONObject().put("queue", JSONArray()) },
            fallback = { uri, id, _ -> lists[uri]?.let { l -> l.drop(l.indexOf(id) + 1).map(::track) } },
            nameOf = { uri -> "Name of $uri" to (lists[uri]?.size ?: 0) }, io = { main.post(it) }, later = ::later, clock = ::now)
        play = PlayRouter(local, spotify, object : PlayRouter.Host {
            override fun order() = order
            override fun fallbackOn() = fallback
            override fun product() = product
            override fun looksAhead() = true
            override fun lookUp(w: YtmFallback.Want): YtmFallback.Found {
                call("look up", w.title)
                val id = w.uri.removePrefix("spotify:track:")
                val rows = when (val v = ytm[id]) {
                    null, "fails" -> emptyList()
                    "none" -> listOf(YtmItem(YtmKind.SONG, "other", "Something else", artist = "Nobody", durationMs = 1000))
                    else -> listOf(YtmItem(YtmKind.SONG, v, w.title, artist = w.artist, durationMs = w.durationMs, videoType = "MUSIC_VIDEO_TYPE_ATV"))
                }
                return YtmFallback.lookup(w, now(), { rows }, { emptyList() })
            }
            override fun prepare(videoId: String) = call("prepare", videoId)
            override fun place(uri: String): Pair<String, String?>? { call("name of", uri); return if (uri in lists) "Name of $uri" to "art" else null }
            override fun io(job: () -> Unit) = later(lookMs, job)
            override fun main(job: () -> Unit) { main.post(job) }
            override fun say(res: Int, title: String?) = if (title == null) call("say", name(res)) else call("say", name(res), title)
            override fun playedFrom(i: Int) = upNext.playedFrom(i)
            override fun problem(p: SpotifyPlayback.Problem) = call("problem", p.code, p.detail)
            override fun libraryRead() = true
            override fun file(e: Entry) = files.firstOrNull { it.id.toString() == e.id && e.id !in gone }
            override fun loggedIn() = !signedOut
            override fun findLocal(e: Entry) = same[e.id]
            override fun findOnSpotify(e: Entry, done: (Entry?) -> Unit) { call("find on Spotify", e.id); later(300) { done(same[e.id]) } }
            override fun confirm(e: Entry, same: Entry, answer: (Boolean) -> Unit) { call("ask", e.id, same.id); questions += answer }
            override fun pageLevel(k: Float) { level = k }
        })
        play.remote = object : PlayRouter.Remote {
            override val on get() = remoteOn
            override fun far(what: Far) = when (what) {
                Far.Toggle -> call("remote", "toggle", 0L)
                Far.Next -> call("remote", "next", 0L)
                Far.Previous -> call("remote", "prev", 0L)
                is Far.Seek -> call("remote", "seek", what.ms)
                Far.Shuffle -> call("remote", "shuffle", 0L)
                Far.Repeat -> call("remote", "repeat", 0L)
                is Far.Spotify -> call("remote", "spotify", what.context, what.uris, what.index)
                is Far.Phone -> call("remote", "phone", what.list.map { LocalSong.of(it).uri }, what.index, what.key, what.title, what.shuffled)
                is Far.Radio -> call("remote", "radio", LocalSong.of(what.seed).uri, what.name)
                is Far.Add -> call("remote", "add", what.songs.map { it.uri }, what.next)
                is Far.Queue, is Far.Volume -> error("no case asks for it")
            }
        }
        scope.launch { store.state.collect { play.watch() } }
        scope.launch { store.state.collect(::follow) }
        fun every(ms: Long, f: () -> Unit) { later(ms) { f(); every(ms, f) } }
        every(1000) { there.tick() }
        every(1000) { play.watch() }
    }

    /** As the app follows every state. */
    private fun follow(s: PlayerState) {
        play.follow()
        if (!mixed.isActive && s.track?.id?.source.let { it != Source.LOCAL && it != Source.YTM }) upNext.follow(s)
    }

    private fun name(res: Int) = app.resources.getResourceEntryName(res)
    private fun track(id: String) = Track(TrackId.of(Source.SPOTIFY, id), "Song $id", "Artist $id", "Album", there.length(id))
    /** A song's row, as a menu has it. */
    private fun entry(uri: String) = files.firstOrNull { it.uri == uri }?.let { Entry(UnifiedPlaylists.SRC_LOCAL, it.id.toString(), uri, it.title, it.artist, durationMs = it.durationMs) }
        ?: if (uri.startsWith("ytm:")) Entry(UnifiedPlaylists.SRC_YTM, uri.removePrefix("ytm:"), uri, "Song $uri", "A", durationMs = 45_000)
        else uri.removePrefix("spotify:track:").let { Entry(UnifiedPlaylists.SRC_SPOTIFY, it, uri, "Song $it", "Artist $it", durationMs = there.length(it)) }
    private fun saw(id: String, plays: Boolean?) = YtmFallback.saw("spotify:track:$id", "Song $id", "Artist $id", lengths[id] ?: 0, null, "Album", "al", plays)

    private fun world(o: JSONObject) {
        if (o.has("blocked")) blocked = o.texts("blocked").toSet()
        if (o.has("stuck")) stuck = o.texts("stuck").toSet()
        o.optJSONObject("ytm")?.let { y -> ytm = y.keys().asSequence().associateWith { y.getString(it) }; videos += ytm.values }
        if (o.has("lookMs")) lookMs = o.getLong("lookMs")
        if (o.has("fallback")) fallback = o.getBoolean("fallback")
        if (o.has("product")) product = o.text("product")
        if (o.has("signedOut")) signedOut = o.getBoolean("signedOut")
        if (o.has("refuses")) refuses = o.optJSONObject("refuses")
        if (o.has("elsewhere")) elsewhere = o.optJSONObject("elsewhere")
        o.text("order")?.let { order = it }
        if (o.has("silent")) silent = o.texts("silent").toSet()
        if (o.has("remote")) remoteOn = o.getBoolean("remote")
        if (o.has("gone")) gone = o.texts("gone").toSet()
        o.optJSONObject("same")?.let { s -> same = s.keys().asSequence().associateWith { s.one<Entry>(it) } }
        if (o.has("random")) random = o.getLong("random")
    }

    override fun step(s: JSONObject): Map<String, Any?> {
        calls.clear()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(maxOf(0, zero + s.getLong("at") - now())))
        world(s)
        val out = LinkedHashMap<String, Any?>()
        fun songs(k: String) = s.texts(k).map { u -> files.firstOrNull { it.uri == u } ?: LocalSong.ofYtm(u.removePrefix("ytm:"), "Song $u", "A", "", 45_000, "") }
        when (val what = s.getString("do")) {
            "wait" -> {}
            "playContext" -> play.playContext(s.getString("context"), s.text("uri"), s.texts("uris"), s.optInt("index"), s.optLong("ms"), s.optBoolean("here"))
            "playUris" -> play.playUris(s.texts("uris"), s.optInt("index"), s.optLong("ms"), s.optBoolean("here"))
            "playPhone" -> play.playLocal(songs("list"), s.optInt("index"), s.text("key"), s.text("title"), s.optBoolean("shuffle"))
            "playList" -> mixed.play(s.texts("list").map(::entry), PlayContext(ContextKind.PLAYLIST, s.getString("title"), uri = s.text("key")), s.optInt("index"), s.optBoolean("shuffle"), s.optLong("ms"))
            "playShared" -> mixed.play(playlists.getValue(s.getString("playlist")), s.optInt("index"), s.optBoolean("shuffle"), s.optLong("ms"))
            "radio" -> play.playYtmRadio(songs("list")[0], "Radio")
            "enqueue" -> out["answer"] = play.enqueue(entry(s.getString("song")), s.optBoolean("next"))
            "remove", "move" -> {
                val i = s.getInt("row")
                val id = store.value.upNext[i].id
                if (what == "remove") mixed.remove(i, id) else mixed.move(i, id, s.getInt("to"))
            }
            "toggle" -> play.toggle()
            "next" -> play.next()
            "previous" -> play.previous()
            "seek" -> play.seek(s.getLong("ms"))
            "shuffle" -> play.toggleShuffle()
            "repeat" -> out["answer"] = play.repeat()
            "row" -> play.playFromQueue(s.getInt("nth"))
            "sleep" -> sleep.start(app, s.getInt("minutes"))
            "sleepAtEnd" -> sleep.stopAtEndOfSong(app)
            "sleepOff" -> sleep.cancel(app)
            "unplugged" -> { play.onNoisy(true); local.onNoisy() }
            "refresh" -> spotify.refresh(true)
            "answer" -> if (questions.isNotEmpty()) questions.removeAt(0)(s.getBoolean("yes"))
            "notThis" -> { out["standsIn"] = play.standingIn; play.notThis() }
            "clear" -> { mixed.clearActive(); play.clearStandIn() }
            "restore" -> {
                // (the app starts again: the kept queue on its playlist, nothing in the player)
                val saved = prefs.getString(MixedQueue.PREF_SAVED, null) ?: s.text("saved")
                out["answer"] = !store.value.playback.playing && !mixed.isActive && play.standInFor().at < 0 && saved != null &&
                    sharedSavedPlaylist(saved).let { of -> (of == null || of in playlists) && mixed.restore(saved, playlists[of]) }
            }
            else -> error("no step \"$what\"")
        }
        // (what goes to the main thread at once is done)
        shadowOf(Looper.getMainLooper()).idle()
        if (calls.isNotEmpty()) out["calls"] = calls.toList()
        val st = store.value
        out["song"] = st.track?.id?.value
        out["playing"] = st.playback.playing
        out["positionMs"] = st.playback.positionAt(now())
        val where = mapOf("from" to st.context, "upNext" to st.upNext.map { it.id.value })
        if (GoldenJson.line(GoldenJson.encode(where)) != shown) { shown = GoldenJson.line(GoldenJson.encode(where)); out["place"] = where }
        if (st.shuffle) out["shuffle"] = true
        if (st.repeat != RepeatMode.OFF) out["repeat"] = st.repeat
        if (there.playing) out["spotifyPlays"] = there.song
        voices.filter { it.on }.map { it.song.uri }.takeIf { it.isNotEmpty() }?.let { out["phonePlays"] = it }
        if (level != 1f) out["level"] = level
        if (mixed.isActive) {
            out["shared"] = mixed.index
            if (mixed.waiting) out["waiting"] = true
            val q = mixed.fullQueue().map { it.id }
            if (q != queueShown) { queueShown = q; out["queue"] = q }
        }
        val fb = play.standInFor().let { mapOf("standIn" to it.at, "at" to it.spotifyAt, "list" to it.songs.toInt(), "down" to it.down) }
        if (fb != fallbackShown) { fallbackShown = fb; out["fallback"] = fb }
        if (videos.any(YtmFallback::isStandIn)) out["standsFor"] = st.track?.let { YtmFallback.standsFor(it.id.value) }
        if (sleep.active()) out["sleep"] = mapOf("endOfSong" to sleep.endOfSong, "leftMs" to sleep.remainingMs())
        return out
    }

    override fun over() { scope.cancel(); main.removeCallbacksAndMessages(null) }
}

internal val routerTopic = Steps("play/router", "playback.PlayRouter with both players, 폴백 모드, a shared playlist's queue and the sleep timer", start = ::AllPlayers)
