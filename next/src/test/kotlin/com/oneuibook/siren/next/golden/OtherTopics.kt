package com.oneuibook.siren.next.golden

import com.oneuibook.siren.next.core.ffi.FadeCurve
import com.oneuibook.siren.next.core.ffi.fadeCurve
import com.oneuibook.siren.next.core.ffi.SendingFile
import com.oneuibook.siren.next.link.LinkCode
import com.oneuibook.siren.next.link.LinkHand
import com.oneuibook.siren.next.link.LinkSession
import com.oneuibook.siren.next.link.LinkSessions
import com.oneuibook.siren.next.link.LinkSong
import com.oneuibook.siren.next.link.LinkWire
import com.oneuibook.siren.next.link.LyricDocs
import com.oneuibook.siren.next.link.Peer
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.LocalSound
import com.oneuibook.siren.next.local.ReplayGain
import com.oneuibook.siren.next.lyrics.LyricOffsets
import com.oneuibook.siren.next.lyrics.LyricsPins
import com.oneuibook.siren.next.playlist.PlaylistMerge
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.SdkState
import com.oneuibook.siren.next.spotify.SpotifyApi
import com.oneuibook.siren.next.spotify.SpotifyMapping
import com.oneuibook.siren.next.spotify.SpotifyOpenMap
import com.oneuibook.siren.next.spotify.UpNext
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.RepeatMode
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmFeedParse
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmParse
import com.oneuibook.siren.next.ytm.YtmRadioParse
import com.oneuibook.siren.next.ytm.YtmStream
import org.json.JSONObject
import org.robolectric.RuntimeEnvironment
import java.io.File

internal fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
internal fun unhex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

/** The part of the player's state a remote or a session is made from. */
internal fun JSONObject.playerState(k: String): PlayerState = optJSONObject(k)?.let { o ->
    PlayerState(track = o.one<Track?>("track"), upNext = o.list("upNext"), context = o.one<PlayContext?>("context") ?: PlayerState().context,
        playback = o.one<Playback?>("playback") ?: Playback(), shuffle = o.optBoolean("shuffle"), repeat = o.one<RepeatMode?>("repeat") ?: RepeatMode.OFF)
} ?: PlayerState()

internal fun shown(s: PlayerState): Map<String, Any?> = mapOf("track" to s.track, "upNext" to s.upNext, "context" to s.context, "playback" to s.playback,
    "shuffle" to s.shuffle, "repeat" to s.repeat, "output" to s.output)

/** Siren 링크: what goes over the wire, the code and its keys, and what a hand-over takes with it. */
internal val linkTopics = listOf(
    Calls("link/wire-session", "LinkWire.session, json") { LinkWire.session(it.optJSONObject("json"))?.let { s -> mapOf("session" to s, "json" to LinkWire.json(s)) } },
    Calls("link/wire-peer", "LinkWire.peer, json") { LinkWire.peer(it.optJSONObject("json"))?.let { p -> mapOf("peer" to p, "json" to LinkWire.json(p)) } },
    Calls("link/code", "LinkCode.normalize, key, group") {
        LinkCode.normalize(it.getString("typed"))?.let { c -> mapOf("code" to c, "key" to hex(LinkCode.key(c)), "group" to LinkCode.group(c)) }
    },
    Calls("link/hkdf", "LinkCode.hkdf, key, group (a secret of bytes, hex)") {
        val s = unhex(it.getString("secret"))
        val salt = it.text("salt")
        mapOf("hkdf" to hex(if (salt == null) LinkCode.hkdf(s, it.getString("info"), it.getInt("length")) else LinkCode.hkdf(s, it.getString("info"), it.getInt("length"), unhex(salt))),
            "key" to hex(LinkCode.key(s)), "group" to LinkCode.group(s))
    },
    Calls("link/playback-moved", "LinkHand.playbackMoved") { LinkHand.playbackMoved(it.list<Peer>("before"), it.list<Peer>("now")) },
    Calls("link/window", "LinkSessions.window (first and last, none: empty)") {
        val w = LinkSessions.window(it.getInt("n"), it.getInt("index"), it.optInt("max", LinkWire.MAX_SONGS), it.optInt("before", LinkSessions.BEFORE))
        if (w.isEmpty()) emptyList<Int>() else w
    },
    Calls("link/position-at", "LinkSession.positionAt (one answer for each of at)") {
        val s = it.one<LinkSession>("session")
        it.getJSONArray("at").let { a -> (0 until a.length()).map { i -> s.positionAt(a.getLong(i)) } }
    },
    Calls("link/session-spotify", "LinkSessions.spotify") {
        LinkSessions.spotify(it.playerState("state"), it.getLong("wall"), it.getLong("clock"), it.getString("device"), it.optInt("next", LinkWire.MAX_SONGS - 1))
    },
    Calls("link/session-device", "LinkSessions.device") {
        LinkSessions.device(it.list<LocalSong>("queue"), it.optInt("index"), it.playerState("state"), it.getLong("wall"), it.getLong("clock"), it.getString("device"),
            it.optBoolean("radio"), it.optInt("max", LinkWire.MAX_SONGS), it.optInt("before", LinkSessions.BEFORE))
    },
    Calls("link/session-mixed", "LinkSessions.mixed") {
        LinkSessions.mixed(it.list("queue"), it.optInt("index"), it.getString("playlistId"), it.getString("name"), it.text("art"), it.playerState("state"), it.getLong("wall"),
            it.getLong("clock"), it.getString("device"), it.optInt("max", LinkWire.MAX_SONGS), it.optInt("before", LinkSessions.BEFORE))
    },
    Calls("link/session-spotify-list", "LinkSessions.spotifyList") { LinkSessions.spotifyList(it.text("contextUri"), it.texts("uris"), it.optInt("index"), it.getLong("wall"), it.getString("device")) },
    Calls("link/remote-view", "LinkSessions.view (mine: this device's file for a song's id)") {
        shown(LinkSessions.view(it.playerState("state"), it.one("session"), it.one("peer"), it.getLong("wall"), it.getLong("clock"), mine(it)))
    },
    Calls("link/remote-track", "LinkSessions.track") { LinkSessions.track(it.one<LinkSong>("song"), it.getString("peer"), mine(it)) },
)
private fun mine(o: JSONObject): (LinkSong) -> TrackId? = { s -> o.optJSONObject("mine")?.text(s.id)?.let { TrackId(it) } }

/** What several devices, or a device and Spotify, are brought to agree on, and the files it is kept in. */
internal val syncTopics = listOf(
    Calls("sync/playlist-merge", "PlaylistMerge.merge (a with b, and b with a)") {
        val a = PlaylistMerge.Doc.fromJson(it.getJSONObject("a"))!!; val b = PlaylistMerge.Doc.fromJson(it.getJSONObject("b"))!!
        mapOf("merged" to PlaylistMerge.merge(a, b).toJson(), "sameOtherWay" to (PlaylistMerge.merge(a, b) == PlaylistMerge.merge(b, a)))
    },
    Calls("sync/shared-playlist-file", "UnifiedPlaylists.Playlist.fromJson, toJson (one item of unified_playlists_v1.json)") {
        UnifiedPlaylists.Playlist.fromJson(it.getJSONObject("json"))?.let { p -> mapOf("playlist" to p, "json" to p.toJson(), "cover" to p.coverArt()) }
    },
    Calls("sync/liked-queue-file", "SpotifySync's file read, and as it is written; pending") {
        val dir = File(RuntimeEnvironment.getApplication().cacheDir, "golden-sending").apply { deleteRecursively(); mkdirs() }
        it.optJSONObject("json")?.let { o -> File(dir, "spotify_sync_v1.json").writeText(o.toString()) }
        val f = SendingFile.open(dir.path)
        mapOf("json" to JSONObject(f.json()), "pending" to f.pending().toInt())
    },
    Calls("sync/lyric-link-merge", "LyricDocs.merge (a with b, and b with a)") { o ->
        // (the merge reads its two arguments only: the stores behind it stay empty)
        val app = RuntimeEnvironment.getApplication()
        val d = LyricDocs(LyricsPins(app.cacheDir), LyricOffsets(app.getSharedPreferences("golden", 0)), File(app.cacheDir, "golden-stamps"), {})
        mapOf("ab" to d.merge(o.getJSONObject("a"), o.getJSONObject("b")), "ba" to d.merge(o.getJSONObject("b"), o.getJSONObject("a")))
    },
)

/** What the player does to a song's samples, as numbers. */
internal val audioTopics = listOf(
    Calls("audio/balance", "LocalSound.channelGains", 1e-6) { LocalSound.channelGains(it.getInt("balance")) },
    Calls("audio/balance-slider", "LocalSound.balanceOf") { LocalSound.balanceOf(it.getDouble("x").toFloat()) },
    Calls("audio/fade-curves", "fadeCurve (SMOOTH, CROSS_IN, CROSS_OUT)", 1e-6) {
        val k = it.getDouble("k").toFloat()
        mapOf("pause" to fadeCurve(FadeCurve.SMOOTH, k), "in" to fadeCurve(FadeCurve.CROSS_IN, k), "out" to fadeCurve(FadeCurve.CROSS_OUT, k))
    },
    Calls("audio/replay-gain-tags", "ReplayGain.parse (latin1: the file's bytes, one character each)", 1e-5) { tags(ReplayGain.parse(it.getString("latin1").toByteArray(Charsets.ISO_8859_1))) },
    Calls("audio/replay-gain-factor", "ReplayGain.factor", 1e-6) {
        fun f(k: String) = if (it.has(k)) it.getDouble(k).toFloat() else null
        ReplayGain.factor(ReplayGain.Tags(f("trackGain"), f("trackPeak"), f("albumGain"), f("albumPeak")), it.getString("mode"))
    },
)
private fun tags(t: ReplayGain.Tags) = mapOf("trackGain" to t.trackGain, "trackPeak" to t.trackPeak, "albumGain" to t.albumGain, "albumPeak" to t.albumPeak)

/** What Spotify and YouTube Music answer, as the app reads it, and which addresses may be asked at all. */
internal val sourcesTopics = listOf(
    Calls("sources/spotify-url-allowed", "SpotifyApi.isAllowedApiUrl") { SpotifyApi.isAllowedApiUrl(it.text("url")) },
    Calls("sources/media-url-allowed", "YtmStream.isAllowedMediaUrl") { YtmStream.isAllowedMediaUrl(it.getString("url")) },
    Calls("sources/ytm-url-allowed", "YtmCatalog.isAllowedUrl") { YtmCatalog.isAllowedUrl(it.getString("url")) },
    Calls("sources/ytm-video-id", "YtmStream.isVideoId") { YtmStream.isVideoId(it.getString("id")) },
    Calls("sources/ytm-needs-account", "YtmCatalog.needsAccount") { YtmCatalog.needsAccount(it.getString("id")) },
    Calls("sources/spotify-request", "SpotifyApi.kind, bucket, refusalKey, isPlayCommand, isBrowsing") {
        val m = it.getString("method"); val p = it.getString("path")
        mapOf("kind" to SpotifyApi.kind(p), "bucket" to SpotifyApi.bucket(p), "refusalKey" to SpotifyApi.refusalKey(p), "play" to SpotifyApi.isPlayCommand(m, p), "browsing" to SpotifyApi.isBrowsing(m, p))
    },
    Calls("sources/spotify-player", "SpotifyMapping.fromPlayer") { SpotifyMapping.fromPlayer(it.optJSONObject("json")) },
    Calls("sources/spotify-queue", "UpNext.parse") { UpNext.parse(it.getJSONObject("json")) },
    Calls("sources/spotify-sdk", "SdkState.parse, SpotifyMapping.trackOf") { SdkState.parse(it.getString("text"))?.let { s -> mapOf("state" to s, "track" to SpotifyMapping.trackOf(s)) } },
    Calls("sources/spotify-devices", "SpotifyMapping.visibleDevices (their ids)") { SpotifyMapping.visibleDevices(it.list<Device>("devices"), it.text("ownId"), it.text("ownName")).map { d -> d.id } },
    Calls("sources/ytm-stream-pick", "YtmStream.pick (client: its place in CLIENTS)", 1e-6) {
        YtmStream.pick(it.getJSONObject("player"), it.getString("videoId"), YtmStream.CLIENTS[it.optInt("client")], it.getLong("now"))
    },
    // ---- whole answers, kept as files: `file` is a path from the repository root
    Calls("sources/spotify-web-plan", "SpotifyOpenMap.plan (what the web player is asked for an API path)") {
        SpotifyOpenMap.plan(it.getString("path"))?.let { p ->
            mapOf("signIn" to p.signIn, "queries" to p.queries.map { q -> mapOf("op" to q.op, "vars" to q.vars, "learnPath" to q.learnPath) })
        }
    },
    Calls("sources/spotify-web-answer", "SpotifyOpenMap.plan(...).build (the web player's answers as the API's)") {
        SpotifyOpenMap.plan(it.getString("path"))!!.build(it.texts("files").map(::answer))
    },
    Calls("sources/ytm-search", "YtmParse.parseSearch") { YtmParse.SearchBuilder().also { b -> YtmParse.parseSearch(answer(it.getString("file")), b, it.optBoolean("songsOnly")) }.build() },
    Calls("sources/ytm-detail", "YtmParse.parseDetail") { YtmParse.parseDetail(answer(it.getString("file")), it.getString("id"), it.one<YtmKind>("kind"), it.text("fallbackTitle").orEmpty()) },
    Calls("sources/ytm-shelves", "YtmParse.shelves, continuation") {
        val res = answer(it.getString("file"))
        mapOf("shelves" to LinkedHashMap<String, MutableList<com.oneuibook.siren.next.ytm.YtmItem>>().also { m -> YtmParse.shelves(res, m) }, "continuation" to YtmParse.continuation(res))
    },
    Calls("sources/ytm-feed", "YtmFeedParse.feed") { YtmFeedParse.feed(answer(it.getString("file"))) },
    Calls("sources/ytm-radio", "YtmRadioParse.page") { YtmRadioParse.page(answer(it.getString("file"))) },
)
private fun answer(file: String) = JSONObject(File(Golden.dir.parentFile, file).readText())
