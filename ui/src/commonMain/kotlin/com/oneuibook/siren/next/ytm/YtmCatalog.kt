package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.spotify.Http
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/*
 * YouTube Music's catalogue, read only and signed out (user 12-11 "prism에서 제거한 유튜브 뮤직 복구").
 *
 * What came back from the old app's YouTubeMusic.java (Prism fork-base; deleted by M1 bdbbfa2f, 2026-11-29): search
 * (top result, songs, videos, artists, albums, playlists), Home / charts shelves, and album / playlist / artist pages,
 * with the old parsing rules. What did not come back, on purpose (CLAUDE.md "하지 않는 것", roadmap 5.2): the hidden
 * WebView player and anything that reads a stream (no `player` request at all), cookies and SAPISIDHASH, the sign-in
 * WebView, the library / likes / Recap reads that need an account, the ad blocker and YtmVpn. Since 12-12 (user "직접받기")
 * a YouTube Music song plays from its stream ([YtmStream], its own player request, not this class's); this catalogue
 * still asks search and browse only.
 *
 * An experimental adapter (roadmap 5.2): YouTube Music has no public API, so this speaks the web app's own InnerTube
 * requests, which carry no support promise and can change or stop without notice. Nothing in the app calls it yet; the
 * account popup's YTM toggle and the search chips are unchanged.
 */

/** What a YouTube Music row is. [SONG] and [VIDEO] can be handed to another source to play; the rest open a page. */
enum class YtmKind { SONG, VIDEO, ALBUM, ARTIST, PLAYLIST }

/** One row of YouTube Music (old Widgets.Item with type ytm_*). [id]: a video id for songs and videos, else a browse id. */
data class YtmItem(
    val kind: YtmKind,
    val id: String,
    val title: String,
    val subtitle: String = "",
    /** Songs and videos: the artist read from the subtitle (old cleanSubtitleArtist), "" when unknown. */
    val artist: String = "",
    val album: String = "",
    val albumId: String = "",
    val artistId: String = "",
    val thumb: String = "",
    /** 0 when YouTube Music did not say (the old app guessed 3:30; this leaves it unknown). */
    val durationMs: Long = 0,
    /**
     * Songs and videos: what YouTube Music says the video is ("MUSIC_VIDEO_TYPE_ATV" a song's official audio,
     * "…_OMV" an official music video, "…_UGC" a user's upload), "" when it did not say. b97 (user 12-13 "유튜브를
     * 가져온건지 유튜브 뮤직이 맞는지"): kept so the self test can tell which one played.
     */
    val videoType: String = "",
) {
    val playable: Boolean get() = kind == YtmKind.SONG || kind == YtmKind.VIDEO
    /**
     * A video and not a song's own audio: a row of a videos' shelf, or one YouTube Music types as anything but a song's
     * audio. b106 (user 12-13 "똑같은 괴꽃 검색시 뜨는 정보 차이"): the signed-in phone's search comes as one list without
     * shelves (self test 15:50), uploads and music videos among the songs, told apart by the type alone.
     */
    val isVideo: Boolean get() = kind == YtmKind.VIDEO || (kind == YtmKind.SONG && videoType.isNotEmpty() && !videoType.endsWith("_ATV"))
    /** A video the artist or the label put up (an official music video), not a listener's upload. */
    val official: Boolean get() = videoType.endsWith("_OMV") || videoType.endsWith("_OFFICIAL_SOURCE_MUSIC")
}

/** A search's answer (old SearchBundle). */
data class YtmSearch(
    val top: YtmItem? = null,
    val songs: List<YtmItem> = emptyList(),
    val videos: List<YtmItem> = emptyList(),
    val artists: List<YtmItem> = emptyList(),
    val albums: List<YtmItem> = emptyList(),
    val playlists: List<YtmItem> = emptyList(),
) {
    val isEmpty: Boolean get() = top == null && songs.isEmpty() && videos.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()
    /** Artists, albums or playlists came and not one song or video (2.8.2, the user's phone 12-13). */
    val lacksSongs: Boolean get() = top?.playable != true && songs.isEmpty() && videos.isEmpty() && (artists.isNotEmpty() || albums.isNotEmpty() || playlists.isNotEmpty())
}

/** An album, playlist or artist page (old DetailData). */
data class YtmDetail(
    val browseId: String,
    val kind: YtmKind,
    val title: String = "",
    val subtitle: String = "",
    val meta: String = "",
    val image: String = "",
    val artistId: String = "",
    val tracks: List<YtmItem> = emptyList(),
    val shelves: Map<String, List<YtmItem>> = emptyMap(),
    /** The album's or artist's own name (the header's strapline), "" when none (YTM pages, 12-12). */
    val artist: String = "",
    /** An artist page: the playlist of all its songs (its songs shelf's own link), "" when none (YTM pages, 12-12). */
    val moreSongs: String = "",
    /** The channel its subscribe button names, "" when the page has none (upstream Prism B1A2, 12-12 item 3). */
    val channelId: String = "",
    /** Whether the signed-in account subscribes to [channelId]; null when the page has no subscribe button. */
    val subscribed: Boolean? = null,
)

/** A YouTube Music request that failed: [code] is the HTTP status, or -1 when there was no answer. */
class YtmError(val code: Int, message: String) : Exception(message)

/**
 * The signed-out InnerTube calls. Blocking: call from a worker thread. [http] is the app's network seam (tests answer
 * from fixtures); [hl] / [gl]: the language and country YouTube Music answers for (old default ko / KR).
 */
class YtmCatalog(
    private val http: Http,
    hl: String = Locale.getDefault().language,
    gl: String = Locale.getDefault().country,
    /**
     * The signed-in account's headers (Cookie, Authorization SAPISIDHASH, X-Goog-AuthUser; [YtmAuth.headers]), asked
     * on every request; null or an answer of null = signed out. YTM mode (docs/YTM_MODE.md, user 12-12).
     */
    private val auth: (() -> Map<String, String>?)? = null,
) {
    private val hl = hl.ifEmpty { "ko" }
    private val gl = gl.ifEmpty { "KR" }

    /** What the last full search answered, for the self test: counts only, never the words searched. */
    @Volatile var lastSearch: String = "none yet"
        private set

    companion object {
        /** A search's second request goes out beside the first (no thread is kept when nothing is searched). */
        private val pair = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r, "siren-ytm-search").apply { isDaemon = true } }

        const val ORIGIN = "https://music.youtube.com"
        const val API_BASE = "$ORIGIN/youtubei/v1/"
        /** The web app's client (old value; InnerTube may ask for a newer one some day). */
        const val CLIENT_NAME = "WEB_REMIX"
        const val CLIENT_ID = "67"
        const val CLIENT_VERSION = "1.20250317.01.00"
        /** The Songs filter of a search (old SEARCH_PARAMS_SONGS). */
        const val PARAMS_SONGS = "EgWKAQIIAWoMEAMQBBAJEAoQBRAV"
        /**
         * The Videos filter (the Songs filter's form with the videos' kind, "IQ" for "II"): music videos and uploads such
         * as live performances (user 12-13 "영상으로 올라오는 라이브 버전도 추가 가능하게").
         */
        const val PARAMS_VIDEOS = "EgWKAQIQAWoMEAMQBBAJEAoQBRAV"
        /** The Artists filter (old resolveArtistBrowseId). */
        const val PARAMS_ARTISTS = "EgWKAQIgAWoKEAMQBBAJEAoQBQ=="
        /** The Albums filter (b106, the search page's kinds; the Artists filter's form with the albums' kind). */
        const val PARAMS_ALBUMS = "EgWKAQIYAWoKEAMQBBAJEAoQBQ=="

        /**
         * The only requests this makes: search and browse, and for a signed-in account (YTM mode) the up-next list,
         * likes and playlist edits. Never `player` (stream URLs are [YtmStream]'s own, signed out).
         */
        private val ENDPOINTS = setOf("search", "browse", "next", "music/get_queue", "like/like", "like/removelike", "like/dislike",
            "browse/edit_playlist", "playlist/create", "account/account_menu", "subscription/subscribe", "subscription/unsubscribe")
        /** Of [ENDPOINTS], the ones that only make sense signed in (they change the account or read it). */
        val ACCOUNT_ENDPOINTS = setOf("like/like", "like/removelike", "like/dislike", "browse/edit_playlist", "playlist/create", "account/account_menu",
            "subscription/subscribe", "subscription/unsubscribe")

        fun isAllowedUrl(url: String): Boolean {
            if (!url.startsWith(API_BASE)) return false
            val endpoint = url.substring(API_BASE.length).substringBefore('?')
            return endpoint in ENDPOINTS
        }

        /**
         * Pages that answer only for a signed-in account (library, likes, history, Recap): this adapter never signs in,
         * so it does not ask for them.
         */
        fun needsAccount(browseId: String): Boolean = browseId == "VLLM" || browseId == "LM" ||
            browseId.startsWith("FEmusic_liked") || browseId.startsWith("FEmusic_library") ||
            browseId.startsWith("FEmusic_history") || browseId.startsWith("FEmusic_listening_review") ||
            browseId.startsWith("MPLY") || browseId.startsWith("FEmusic_library_privately_owned")
    }

    private fun context(): JSONObject = JSONObject().put("client", JSONObject()
        .put("clientName", CLIENT_NAME).put("clientVersion", CLIENT_VERSION).put("hl", hl).put("gl", gl))

    /**
     * The request's headers. Signed out (no [auth], or it answers null): no Cookie, Authorization or X-Goog-AuthUser
     * (old postJson with sendAuth false). Signed in: the account's headers on top.
     */
    internal fun headers(): Map<String, String> = linkedMapOf(
        "Content-Type" to "application/json; charset=UTF-8",
        "Origin" to ORIGIN,
        "Referer" to "$ORIGIN/",
        "X-YouTube-Client-Name" to CLIENT_ID,
        "X-YouTube-Client-Version" to CLIENT_VERSION,
    ).also { h -> account()?.let { h.putAll(it) } }

    private fun account(): Map<String, String>? = auth?.invoke()?.takeIf { it.isNotEmpty() }

    /** A signed-in account is behind the requests (library, likes, personal home). */
    val signedIn: Boolean get() = account() != null

    /**
     * One InnerTube call ([endpoint] from [ENDPOINTS]), for the YTM-mode readers outside this file (library, up next,
     * home feed). [body] gets the client context; [query] is added to the URL as is ("&ctoken=…"). Throws [YtmError];
     * an account endpoint while signed out is a [YtmError] 401 without a request.
     */
    fun call(endpoint: String, body: JSONObject, query: String = ""): JSONObject {
        if (endpoint in ACCOUNT_ENDPOINTS && !signedIn) throw YtmError(401, "signed out")
        return post(endpoint, body, query)
    }

    /** The next page of a list or a feed: [token] from [YtmParse.continuation]. */
    fun more(endpoint: String, token: String): JSONObject {
        val enc = java.net.URLEncoder.encode(token, "UTF-8")
        return post(endpoint, JSONObject().put("continuation", token), "&ctoken=$enc&continuation=$enc&type=next")
    }

    private fun post(endpoint: String, body: JSONObject, query: String = ""): JSONObject {
        val url = API_BASE + endpoint + "?prettyPrint=false" + query
        check(isAllowedUrl(url)) { "not a YouTube Music catalogue request: $endpoint" }
        val r = try {
            http.request("POST", url, headers(), body.put("context", context()).toString())
        } catch (e: java.io.IOException) {
            throw YtmError(-1, e.message ?: "network")
        }
        if (r.code >= 400 || r.body.isEmpty()) throw YtmError(r.code, "HTTP ${r.code}")
        return try { JSONObject(r.body) } catch (e: Exception) { throw YtmError(r.code, "not JSON") }
    }

    private fun ask(query: String, params: String?): JSONObject {
        val body = JSONObject().put("query", query)
        if (!params.isNullOrEmpty()) body.put("params", params)
        com.oneuibook.siren.next.browse.SearchTrace.sent(com.oneuibook.siren.next.state.Source.YTM)
        return post("search", body)
    }

    internal fun browse(browseId: String): JSONObject = post("browse", JSONObject().put("browseId", browseId))

    /**
     * A full search (old searchAll): the unfiltered answer (top result and its shelves) and the Songs-filtered one, so
     * songs come first instead of any video. Throws [YtmError] only when both fail.
     *
     * 2.8.2 (user 12-13, recording: the phone's search gave artists, albums and playlists and not one song or video):
     * what came is written down as counts in [lastSearch] for the self test. Asked from the cloud 12-13, a signed-out
     * search's rows were the same with and without a visitor id and a country: where the connection is and whether an
     * account is behind the request decide them.
     *
     * Search speed plan R4: the two are asked at the same time (they were one after the other), and [first] gets what
     * the one that comes first has, on a worker thread, before this returns; what is returned is the same as ever.
     */
    fun search(query: String, first: ((YtmSearch) -> Unit)? = null): YtmSearch {
        val q = query.trim()
        if (q.isEmpty()) return YtmSearch()
        val r = searchOnce(q, first)
        lastSearch = r.second
        return r.first
    }

    /**
     * The Videos-filtered search: official videos and uploads (live versions, covers), each once, as [YtmKind.VIDEO], at
     * most [max]. Picking songs for a shared playlist lists them (the plain search keeps only a few). Throws [YtmError].
     */
    fun searchVideos(query: String, max: Int = 20): List<YtmItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val b = YtmParse.SearchBuilder()
        YtmParse.parseSearch(ask(q, PARAMS_VIDEOS), b, songsOnly = true)
        return b.songs.filter { it.playable && YtmStream.isVideoId(it.id) }.distinctBy { it.id }.take(max).map { it.copy(kind = YtmKind.VIDEO) }
    }

    private fun searchOnce(q: String, first: ((YtmSearch) -> Unit)?): Pair<YtmSearch, String> {
        val given = java.util.concurrent.atomic.AtomicBoolean(first == null)
        fun give(all: JSONObject?, songs: JSONObject?) {
            if ((all ?: songs) == null || !given.compareAndSet(false, true)) return
            merged(all, songs).takeIf { it.songs.isNotEmpty() || it.videos.isNotEmpty() || it.albums.isNotEmpty() || it.artists.isNotEmpty() || it.playlists.isNotEmpty() }
                ?.let { first?.invoke(it) }
        }
        var err: YtmError? = null
        val beside = java.util.concurrent.FutureTask { ask(q, PARAMS_SONGS).also { give(null, it) } }
        pair.execute(beside)
        val all = try { ask(q, null).also { if (!beside.isDone) give(it, null) } } catch (e: YtmError) { err = e; null }
        val songs = try { beside.get() } catch (e: java.util.concurrent.ExecutionException) { err = e.cause as? YtmError ?: throw e.cause ?: e; null }
        if (all == null && songs == null) throw err!!
        val r = merged(all, songs)
        val shape = "top " + (r.top?.kind?.name ?: "-") + ", songs ${r.songs.size}, videos ${r.videos.size}, artists ${r.artists.size}, albums ${r.albums.size}, " +
            "playlists ${r.playlists.size}; plain: " + (if (all == null) "failed" else YtmParse.shape(all)) + "; songs filter: " +
            (if (songs == null) "failed" else YtmParse.shape(songs)) + "; " + (if (signedIn) "signed in" else "signed out")
        return r to shape
    }

    /** One search out of its two answers (either may be missing). */
    private fun merged(all: JSONObject?, songs: JSONObject?): YtmSearch {
        val b = YtmParse.SearchBuilder()
        // (b106: the Songs filter's rows first, in YouTube Music's own order for songs; the plain answer's rows, the top
        // card's other songs among them, came before them and pushed the searched song down the list)
        if (songs != null) YtmParse.parseSearch(songs, b, songsOnly = true)
        if (all != null) YtmParse.parseSearch(all, b, songsOnly = false)
        return b.build()
    }

    /**
     * Songs for a search that came without any (2.8.2: on the user's phone the albums still come, and an album's page
     * still lists its songs, recording 12-13): the songs of the answer's first [max] albums, those whose title has the
     * searched words first. Blocking; a page that fails is left out.
     */
    fun albumSongs(r: YtmSearch, query: String, max: Int = 3): List<YtmItem> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.length >= 2 }
        val out = ArrayList<YtmItem>()
        for (a in r.albums.take(max)) {
            val d = runCatching { detail(a.id, YtmKind.ALBUM, a.title) }.getOrNull() ?: continue
            for (t in d.tracks) if (t.playable && out.none { it.id == t.id }) out += t
        }
        fun hits(t: YtmItem) = words.count { t.title.lowercase().contains(it) }
        return out.sortedByDescending { hits(it) }
    }

    /**
     * The self test's look at what a search really answers on this phone (2.8.2, user 12-13: no songs in the search,
     * signed in or out, while a US runner gets them): for a fixed [query], the plain and the Songs-filtered answer,
     * each as its shape ([YtmParse.shape]) and its first rows as they came ([YtmParse.rowShape]) with what the app made
     * of each. Public catalogue words only; nothing of the account but whether one is behind the request.
     */
    fun probe(query: String, rows: Int = 10): String {
        val sb = StringBuilder(if (signedIn) "signed in" else "signed out").append(", client ").append(CLIENT_NAME).append(' ').append(CLIENT_VERSION)
            .append(", hl ").append(hl).append(", gl ").append(gl).append('\n')
        for ((name, params) in listOf("plain" to null, "songs filter" to PARAMS_SONGS)) {
            val res = try { ask(query, params) } catch (e: YtmError) { sb.append(name).append(": failed, ").append(e.message).append('\n'); continue }
            sb.append(name).append(": ").append(YtmParse.shape(res)).append('\n')
            val list = ArrayList<JSONObject>()
            YtmParse.rowsOf(res, list)
            for (r in list.take(rows)) sb.append("  ").append(YtmParse.rowShape(r)).append('\n')
            // (b106's report: songs read off an album's page came without their lengths when signed in; the first
            // album's page, its rows as they came with their fixed columns, where the length is)
            if (params == null) list.firstNotNullOfOrNull { r -> YtmParse.listItem(r)?.takeIf { it.kind == YtmKind.ALBUM } }?.let { al ->
                val page = try { browse(al.id) } catch (e: YtmError) { sb.append("album page '").append(al.title.take(28)).append("': failed, ").append(e.message).append('\n'); null }
                if (page != null) {
                    val tr = ArrayList<JSONObject>()
                    YtmParse.rowsOf(page, tr)
                    sb.append("album page '").append(al.title.take(28)).append("': ").append(tr.size).append(" rows\n")
                    for (r in tr.take(3)) sb.append("  ").append(YtmParse.rowShape(r)).append(", fixed ").append(r.optJSONArray("fixedColumns")?.toString()?.take(220) ?: "none")
                        .append(", read as ").append(YtmParse.listItem(r)?.let { "${it.durationMs / 1000}s by '${it.artist.take(20)}'" } ?: "-").append('\n')
                }
            }
        }
        return sb.toString().trimEnd()
    }

    /** One filtered list (old search(query, filterParams)): rows in YouTube Music's order, at most 30. */
    fun searchList(query: String, params: String? = null): List<YtmItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val out = ArrayList<YtmItem>()
        YtmParse.items(ask(q, params), out, 30)
        return out
    }

    /** Home's shelves, signed out (old fetchHome without the account): two more pages, Explore when Home is thin. */
    fun home(): Map<String, List<YtmItem>> {
        val shelves = LinkedHashMap<String, MutableList<YtmItem>>()
        runCatching {
            val res = browse("FEmusic_home")
            YtmParse.shelves(res, shelves)
            var cont = YtmParse.continuation(res)
            var page = 0
            while (page < 2 && cont.isNotEmpty() && shelves.size < 10) {
                val enc = java.net.URLEncoder.encode(cont, "UTF-8")
                val next = runCatching { post("browse", JSONObject(), "&ctoken=$enc&continuation=$enc&type=next") }.getOrNull() ?: break
                YtmParse.shelves(next, shelves)
                val n = YtmParse.continuation(next)
                if (n == cont) break
                cont = n
                page++
            }
        }
        if (shelves.size < 5) runCatching { YtmParse.shelves(browse("FEmusic_explore"), shelves) }
        if (shelves.isEmpty()) YtmParse.shelves(browse("FEmusic_charts"), shelves)
        return shelves
    }

    /** The charts page's rows, shelf after shelf (old fetchExploreCharts). */
    fun charts(): List<YtmItem> {
        val shelves = LinkedHashMap<String, MutableList<YtmItem>>()
        YtmParse.shelves(browse("FEmusic_charts"), shelves)
        return shelves.values.flatten()
    }

    /**
     * An album, playlist or artist page (old fetchDetail). An artist page that came back without album shelves (a topic
     * channel) gets them from a search for the artist's name, as before.
     */
    fun detail(browseId: String, kind: YtmKind? = null, fallbackTitle: String = ""): YtmDetail {
        require(browseId.isNotEmpty() && (signedIn || !needsAccount(browseId))) { "not a public page: $browseId" }
        val k = kind ?: YtmParse.kindOf(browseId, "")
        val id = if (k == YtmKind.ARTIST) YtmParse.normalizeArtistId(browseId) else browseId
        var d = YtmParse.parseDetail(browse(id), id, k, fallbackTitle)
        if (k == YtmKind.ARTIST && d.shelves.isEmpty() && d.title.isNotEmpty()) {
            runCatching {
                val all = ArrayList<YtmItem>()
                YtmParse.items(ask(d.title, null), all, 40)
                val albums = all.filter { it.kind == YtmKind.ALBUM }.distinctBy { it.id }
                val lists = all.filter { it.kind == YtmKind.PLAYLIST }.distinctBy { it.id }
                val more = LinkedHashMap<String, List<YtmItem>>()
                if (albums.isNotEmpty()) more["albums"] = albums
                if (lists.isNotEmpty()) more["playlists"] = lists
                d = d.copy(shelves = more)
            }
        }
        return d
    }

    /**
     * Subscribes the signed-in account to the channel [channelId] ([on]) or ends it (upstream Prism B1A2,
     * subscription/subscribe|unsubscribe; 12-12 item 3). Throws [YtmError] (401 signed out, without a request).
     */
    fun subscribe(channelId: String, on: Boolean) {
        require(channelId.isNotEmpty())
        call(if (on) "subscription/subscribe" else "subscription/unsubscribe", JSONObject().put("channelIds", JSONArray().put(channelId)))
    }

    /**
     * Gives the song [videoId] the signed-in account's dislike (upstream Prism B1A1 rate "dislike"; 12-12 item 3: the
     * player then skips it). Throws [YtmError] (401 signed out, without a request).
     */
    fun dislike(videoId: String) {
        require(YtmStream.isVideoId(videoId))
        call("like/dislike", JSONObject().put("target", JSONObject().put("videoId", videoId)))
    }

    /** An artist's public channel id by name (old resolveArtistBrowseId), "" when none. */
    fun artistId(name: String): String {
        val clean = name.split(Regex(",|&|feat\\.|ft\\."))[0].trim()
        if (clean.isEmpty()) return ""
        val res = runCatching { ask(clean, PARAMS_ARTISTS) }.getOrNull() ?: ask(clean, null)
        val all = ArrayList<YtmItem>()
        YtmParse.items(res, all, 20)
        all.firstOrNull { it.kind == YtmKind.ARTIST && it.id.isNotEmpty() }?.let { return YtmParse.normalizeArtistId(it.id) }
        return all.firstOrNull { it.playable && it.artistId.isNotEmpty() }?.artistId.orEmpty()
    }
}

/** The old parsing rules, on InnerTube's JSON (kept apart from the network so tests feed it fixtures). */
object YtmParse {
    class SearchBuilder {
        var top: YtmItem? = null
        val songs = ArrayList<YtmItem>()
        val videos = ArrayList<YtmItem>()
        val artists = ArrayList<YtmItem>()
        val albums = ArrayList<YtmItem>()
        val playlists = ArrayList<YtmItem>()

        /** Old classifyIntoBundle: a song found as a song is taken out of the videos. */
        fun add(it: YtmItem, asVideo: Boolean) {
            when (it.kind) {
                YtmKind.SONG, YtmKind.VIDEO -> if (asVideo) {
                    if (songs.none { s -> s.id == it.id } && videos.none { v -> v.id == it.id }) videos += it.copy(kind = YtmKind.VIDEO)
                } else {
                    // (a song listed already keeps its place and takes what the other answer's row knows of it and it did
                    // not: its album's page, its length)
                    val at = songs.indexOfFirst { s -> s.id == it.id }
                    if (at < 0) songs += it else songs[at] = filled(songs[at], it)
                    videos.removeAll { v -> v.id == it.id }
                }
                YtmKind.ARTIST -> if (artists.none { a -> a.id == it.id }) artists += it
                YtmKind.ALBUM -> if (albums.none { a -> a.id == it.id }) albums += it
                YtmKind.PLAYLIST -> if (playlists.none { a -> a.id == it.id }) playlists += it
            }
        }

        private fun filled(a: YtmItem, o: YtmItem) = a.copy(artist = a.artist.ifEmpty { o.artist }, album = a.album.ifEmpty { o.album },
            albumId = a.albumId.ifEmpty { o.albumId }, artistId = a.artistId.ifEmpty { o.artistId }, thumb = a.thumb.ifEmpty { o.thumb },
            durationMs = if (a.durationMs > 0) a.durationMs else o.durationMs, videoType = a.videoType.ifEmpty { o.videoType })

        /** No songs but videos: the videos stand in as the songs (old). */
        fun build(): YtmSearch {
            if (songs.isEmpty() && videos.isNotEmpty()) { songs += videos; videos.clear() }
            return YtmSearch(top, songs.toList(), videos.toList(), artists.toList(), albums.toList(), playlists.toList())
        }
    }

    /** Old parseSearchResponse: the top result card, then each shelf by its own title so songs and videos never mix. */
    fun parseSearch(res: JSONObject, b: SearchBuilder, songsOnly: Boolean) {
        if (!songsOnly) {
            val cards = ArrayList<JSONObject>()
            collect(res, "musicCardShelfRenderer", cards)
            for (card in cards) {
                val top = topCard(card)
                if (top != null && b.top == null) { b.top = top; b.add(top, false) }
                card.optJSONArray("contents")?.let { sub ->
                    val subItems = ArrayList<YtmItem>()
                    items(sub, subItems, 6)
                    subItems.forEach { b.add(it, false) }
                }
            }
        }
        val shelves = ArrayList<JSONObject>()
        collect(res, "musicShelfRenderer", shelves)
        if (shelves.isNotEmpty()) {
            for (shelf in shelves) {
                val t = text(shelf.optJSONObject("title")).lowercase(Locale.ROOT)
                if (!songsOnly && isNonMusicShelf(t)) continue
                val videoShelf = !songsOnly && isVideoShelf(t)
                val list = ArrayList<YtmItem>()
                items(shelf.optJSONArray("contents"), list, if (songsOnly) 18 else 15)
                for (it in list) {
                    if (songsOnly) { if (it.playable && b.songs.size < 20) b.add(it, false) }
                    else b.add(it, videoShelf)
                }
            }
            return
        }
        val flat = ArrayList<YtmItem>()
        items(res, flat, if (songsOnly) 18 else 35)
        for (it in flat) if (!songsOnly || it.playable) b.add(it, false)
    }

    /**
     * An answer's shape for the self test: each shelf's title with its rows, and how many list rows carry no video id
     * (rows YouTube Music shows and does not let play). Titles are YouTube Music's own shelf names, never the search.
     */
    fun shape(res: JSONObject): String {
        val shelves = ArrayList<JSONObject>()
        collect(res, "musicShelfRenderer", shelves)
        val cards = ArrayList<JSONObject>()
        collect(res, "musicCardShelfRenderer", cards)
        val rows = ArrayList<JSONObject>()
        collect(res, "musicResponsiveListItemRenderer", rows)
        val bare = rows.count { videoIdIn(it).isEmpty() && browseIdIn(it.optJSONObject("navigationEndpoint")).isEmpty() }
        return "${cards.size} card, shelves [" + shelves.joinToString(", ") { sh ->
            text(sh.optJSONObject("title")).take(16) + " " + (sh.optJSONArray("contents")?.length() ?: 0)
        } + "], ${rows.size} rows ($bare without an id)"
    }

    /** Every list row of an answer, in its order. */
    fun rowsOf(res: JSONObject, out: MutableList<JSONObject>) = collect(res, "musicResponsiveListItemRenderer", out)

    /**
     * One list row as it came, for the self test: its title and subtitle (YouTube Music's own words), where the row
     * itself and its title lead (browse with the page type, watch, or nothing), whether it names a video
     * (playlistItemData, the play button), its display policy and video type, and what [listItem] makes of it.
     */
    fun rowShape(rli: JSONObject): String {
        val cols = rli.optJSONArray("flexColumns")
        fun nav(n: JSONObject?): String = when {
            n == null -> "none"
            n.has("browseEndpoint") -> "browse " + pageType(n.optJSONObject("browseEndpoint")).removePrefix("MUSIC_PAGE_TYPE_").ifEmpty { "?" }
            n.has("watchEndpoint") -> "watch"
            n.has("watchPlaylistEndpoint") -> "watchPlaylist"
            else -> n.keys().asSequence().firstOrNull() ?: "none"
        }
        val play = rli.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")?.optJSONObject("playNavigationEndpoint")
        val made = listItem(rli)
        return "'" + (cols?.optJSONObject(0)?.let { text(it) }.orEmpty()).take(28) + "' / '" + (if (cols != null && cols.length() > 1) text(cols.optJSONObject(1)) else "").take(36) +
            "' row " + nav(rli.optJSONObject("navigationEndpoint")) + ", title " + nav(cols?.optJSONObject(0)?.let { firstRunNav(it) }) +
            ", item id " + (if (rli.optJSONObject("playlistItemData")?.optString("videoId", "").isNullOrEmpty()) "no" else "yes") + ", play " + nav(play) +
            rli.optString("musicItemRendererDisplayPolicy", "").removePrefix("MUSIC_ITEM_RENDERER_DISPLAY_POLICY_").let { if (it.isEmpty()) "" else ", policy $it" } +
            videoTypeIn(rli).removePrefix("MUSIC_VIDEO_TYPE_").let { if (it.isEmpty()) "" else ", type $it" } +
            " -> " + (made?.let { it.kind.name + (if (it.playable) "" else " (not playable)") } ?: "left out")
    }

    private fun isVideoShelf(low: String) = low == "동영상" || low == "뮤직비디오" || low == "videos" || low.contains("video")
    private fun isNonMusicShelf(low: String) = low.contains("에피소드") || low.contains("팟캐스트") || low.contains("프로필") ||
        low.contains("episodes") || low.contains("podcasts") || low.contains("profiles")

    /** The "Top result" card (old parseTopResultCard). */
    fun topCard(card: JSONObject): YtmItem? {
        val title = text(card.optJSONObject("title"))
        if (title.isEmpty()) return null
        val sub = text(card.optJSONObject("subtitle"))
        val thumb = bestThumb(card, "")
        val onTap = card.optJSONObject("onTap") ?: firstRunNav(card.optJSONObject("title")) ?: return null
        onTap.optJSONObject("browseEndpoint")?.let { be ->
            val bid = be.optString("browseId", "")
            val pt = pageType(be)
            if (bid.isNotEmpty() && !bid.startsWith("FE") && !isPodcast(pt, bid)) return browseItem(bid, pt, title, sub, thumb)
        }
        onTap.optJSONObject("watchEndpoint")?.let { we ->
            val vid = we.optString("videoId", "")
            if (vid.isNotEmpty()) {
                val l = Links()
                l.read(card.optJSONObject("subtitle")); l.read(card.optJSONObject("menu"))
                return l.apply(song(vid, title, subtitleArtist(sub), sub, thumb, duration(sub), videoTypeIn(onTap)))
            }
        }
        return null
    }

    /** Old extractShelvesAny: carousel, list and grid shelves by their clean titles. */
    fun shelves(root: JSONObject, out: MutableMap<String, MutableList<YtmItem>>) {
        val found = ArrayList<JSONObject>()
        collect(root, "musicCarouselShelfRenderer", found)
        collect(root, "musicShelfRenderer", found)
        collect(root, "gridRenderer", found)
        for (shelf in found) {
            val title = shelfTitle(shelf).ifEmpty { "YouTube Music" }
            val list = ArrayList<YtmItem>()
            items(shelf, list, 25)
            if (list.isEmpty()) continue
            val have = out.getOrPut(title) { ArrayList() }
            for (x in list) if (have.none { it.id == x.id }) have += x
        }
    }

    /** A shelf's own title, without the account name above it or "더보기" / "See all" (old extractShelfTitle). */
    fun shelfTitle(shelf: JSONObject): String {
        var title = ""
        shelf.optJSONObject("header")?.let { h ->
            h.optJSONObject("musicCarouselShelfBasicHeaderRenderer")?.let { title = text(it.optJSONObject("title")) }
            if (title.isEmpty()) h.optJSONObject("gridHeaderRenderer")?.let { title = text(it.optJSONObject("title")) }
            if (title.isEmpty()) title = text(h.optJSONObject("title"))
        }
        if (title.isEmpty()) title = text(shelf.optJSONObject("title"))
        return title.replace(Regex("\\s*(더보기|모두 재생|모두 보기|More|Play all|See all)$"), "").trim()
    }

    /** The next page's token (old findContinuationToken), "" when none. */
    fun continuation(node: Any?): String {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("nextContinuationData")?.optString("continuation", "")?.let { if (it.isNotEmpty()) return it }
                // (the newer form: continuationItemRenderer > continuationEndpoint > continuationCommand.token)
                node.optJSONObject("continuationCommand")?.optString("token", "")?.let { if (it.isNotEmpty()) return it }
                for (k in node.keys()) {
                    if (k == "header" || k == "menu") continue
                    val f = continuation(node.opt(k))
                    if (f.isNotEmpty()) return f
                }
            }
            is JSONArray -> for (i in 0 until node.length()) { val f = continuation(node.opt(i)); if (f.isNotEmpty()) return f }
        }
        return ""
    }

    /** Old parseDetailResponse: the header, then each shelf's tracks and cards. */
    fun parseDetail(res: JSONObject, browseId: String, kind: YtmKind, fallbackTitle: String = ""): YtmDetail {
        var title = fallbackTitle
        var subtitle = ""
        var meta = ""
        var image = ""
        var artistId = ""
        var headerArtist = ""
        val hdrs = ArrayList<JSONObject>()
        for (key in listOf("musicResponsiveHeaderRenderer", "musicDetailHeaderRenderer", "musicImmersiveHeaderRenderer", "musicVisualHeaderRenderer")) {
            if (hdrs.isEmpty()) collect(res, key, hdrs)
        }
        hdrs.firstOrNull()?.let { h ->
            text(h.optJSONObject("title")).let { if (it.isNotEmpty()) title = it }
            val hs = text(h.optJSONObject("subtitle"))
            val strap = text(h.optJSONObject("straplineTextOne"))
            val ar = artistIdInRuns(h.optJSONObject("straplineTextOne")).ifEmpty { artistIdInRuns(h.optJSONObject("subtitle")) }
            if (ar.isNotEmpty()) artistId = normalizeArtistId(ar)
            if (strap.isNotEmpty()) {
                headerArtist = subtitleArtist(strap)
                subtitle = if (hs.isEmpty()) strap else "$strap · $hs"
            } else if (hs.isNotEmpty()) {
                subtitle = hs
                headerArtist = subtitleArtist(hs)
            }
            meta = text(h.optJSONObject("secondSubtitle")).ifEmpty { text(h.optJSONObject("description")) }
            // the header's own thumbnail first: the artist's strapline picture never replaces an album cover
            var img = directThumb(h.optJSONObject("thumbnail"))
            if (img.isEmpty() && kind == YtmKind.ARTIST) img = directThumb(h.optJSONObject("foregroundThumbnail"))
            if (img.isEmpty()) img = bestThumb(h, "")
            if (img.isNotEmpty() && !img.endsWith("/hqdefault.jpg")) image = img
        }
        if (kind == YtmKind.ARTIST && artistId.isEmpty()) artistId = normalizeArtistId(browseId)
        if (headerArtist.isEmpty() || headerArtist == "YouTube Music") headerArtist = if (kind == YtmKind.ARTIST) title else subtitleArtist(subtitle)

        fun decorate(t: YtmItem): YtmItem {
            var x = t
            if (x.artist.isEmpty() && headerArtist.isNotEmpty() && headerArtist != "YouTube Music") x = x.copy(artist = headerArtist)
            if (x.artistId.isEmpty() && artistId.isNotEmpty()) x = x.copy(artistId = artistId)
            if (kind == YtmKind.ALBUM) {
                if (x.album.isEmpty()) x = x.copy(album = title)
                if (x.albumId.isEmpty()) x = x.copy(albumId = browseId)
                if (image.isNotEmpty() && (x.thumb.isEmpty() || x.thumb.contains("i.ytimg.com/vi/"))) x = x.copy(thumb = image)
            }
            return x
        }

        val tracks = ArrayList<YtmItem>()
        val shelves = LinkedHashMap<String, MutableList<YtmItem>>()
        val raw = LinkedHashMap<String, MutableList<YtmItem>>()
        var moreSongs = ""
        if (kind == YtmKind.ARTIST) {
            // (YTM pages 12-12) an artist's songs are its list shelf, not the first shelf that can play (its videos'
            // carousel comes first in the answer); the shelf's title links to the playlist of all of them
            val lists = ArrayList<JSONObject>()
            collect(res, "musicShelfRenderer", lists)
            lists.firstOrNull()?.let { shelf ->
                val songs = ArrayList<YtmItem>()
                items(shelf, songs, 25)
                for (s in songs) if (s.playable) { val d = decorate(s); if (tracks.none { it.id == d.id }) tracks += d }
                moreSongs = (firstRunNav(shelf.optJSONObject("title"))?.optJSONObject("browseEndpoint")
                    ?: shelf.optJSONObject("bottomEndpoint")?.optJSONObject("browseEndpoint"))?.optString("browseId", "").orEmpty()
            }
        }
        shelves(res, raw)
        for ((name, list) in raw) {
            val songsIn = list.filter { it.playable }
            val cards = list.filter { !it.playable }
            if (cards.isNotEmpty()) {
                val have = shelves.getOrPut(name) { ArrayList() }
                for (c in cards) if (have.none { it.id == c.id }) have += c
            }
            if (songsIn.isNotEmpty()) {
                if (kind == YtmKind.ARTIST && songsIn.all { s -> tracks.any { it.id == s.id } }) continue
                if (tracks.isEmpty() || kind != YtmKind.ARTIST) {
                    for (s in songsIn) { val d = decorate(s); if (tracks.none { it.id == d.id }) tracks += d }
                } else {
                    shelves[name] = songsIn.map { decorate(it) }.toMutableList()
                }
            }
        }
        if (tracks.isEmpty()) {
            val all = ArrayList<YtmItem>()
            items(res, all, 100)
            for (s in all) if (s.playable) { val d = decorate(s); if (tracks.none { it.id == d.id }) tracks += d }
        }
        // (12-12 item 3, upstream Prism B1A2: an artist's or channel's subscribe button, and whether it is on)
        var channelId = ""
        var subscribed: Boolean? = null
        val subs = ArrayList<JSONObject>()
        collect(res, "subscribeButtonRenderer", subs)
        subs.firstOrNull()?.let { sb ->
            val cid = sb.optString("channelId", "").ifEmpty { if (browseId.startsWith("UC")) browseId else "" }
            if (cid.isNotEmpty()) { channelId = cid; subscribed = sb.optBoolean("subscribed", false) }
        }
        return YtmDetail(browseId, kind, title, subtitle, meta, image, artistId, tracks, shelves,
            artist = headerArtist.takeIf { it != "YouTube Music" }.orEmpty(), moreSongs = moreSongs, channelId = channelId, subscribed = subscribed)
    }

    /** Old extractAnyItemsRecursive: every list row and card under [node], up to [limit], each id once. */
    fun items(node: Any?, out: MutableList<YtmItem>, limit: Int) {
        if (out.size >= limit || node == null) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { r ->
                    listItem(r)?.let { if (out.none { o -> o.id == it.id }) out += it }
                    return
                }
                node.optJSONObject("musicTwoRowItemRenderer")?.let { r ->
                    twoRowItem(r)?.let { if (out.none { o -> o.id == it.id }) out += it }
                    return
                }
                for (k in node.keys()) { if (out.size >= limit) break; items(node.opt(k), out, limit) }
            }
            is JSONArray -> for (i in 0 until node.length()) { if (out.size >= limit) break; items(node.opt(i), out, limit) }
        }
    }

    /** A list row (old parseListItemAny): its browse link first, so an album with a play button stays an album. */
    fun listItem(rli: JSONObject): YtmItem? {
        val cols = rli.optJSONArray("flexColumns")
        val title = cols?.optJSONObject(0)?.let { text(it) }.orEmpty()
        val sub = if (cols != null && cols.length() > 1) text(cols.optJSONObject(1)) else ""
        // (2.8.2, user 12-13 on b105 "유튜브 뮤직 검색에 곡은 안나오고 앨범, 아티스트, 플리만 나옴", signed in or out, and
        // "ytm 수정은 빗코드 보라고". The order is BitChord's now: a row that is itself a link (its own navigationEndpoint)
        // is that album, artist or playlist; else a row that names its song (playlistItemData, the play button) is that
        // song; only then is a link inside its title looked at. Before, a link in the title came before the song's own
        // id, so a song row whose title led to its album was listed as an album.)
        fun browse(be: JSONObject?): YtmItem? {
            if (be == null) return null
            val bid = be.optString("browseId", "")
            return if (bid.isNotEmpty() && !bid.startsWith("FE") && title.isNotEmpty()) browseItem(bid, pageType(be), title, sub, bestThumb(rli, "")) else null
        }
        val own = rli.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
        if (own != null && isPodcast(pageType(own), own.optString("browseId", ""))) return null
        browse(own)?.let { return it }
        val named = namedVideo(rli)
        if (named.isNotEmpty()) listSong(rli, cols, title, sub, named)?.let { return it }
        val inTitle = cols?.optJSONObject(0)?.let { firstRunNav(it) }?.optJSONObject("browseEndpoint")
        if (inTitle != null && isPodcast(pageType(inTitle), inTitle.optString("browseId", ""))) return null
        browse(inTitle)?.let { return it }
        listSong(rli, cols, title, sub, "")?.let { return it }
        val bid = browseIdIn(rli)
        if (bid.isEmpty() || isPodcast("", bid) || title.isEmpty()) return null
        return browseItem(bid, "", title, sub, bestThumb(rli, ""))
    }

    /** The video a list row says it is: its playlistItemData, else its play button's (BitChord's two places); "" when it names none. */
    internal fun namedVideo(rli: JSONObject): String {
        val a = rli.optJSONObject("playlistItemData")?.optString("videoId", "").orEmpty()
        if (a.isNotEmpty()) return a
        return rli.optJSONObject("overlay")?.optJSONObject("musicItemThumbnailOverlayRenderer")?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")?.optJSONObject("playNavigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId", "").orEmpty()
    }

    private fun listSong(rli: JSONObject, cols: JSONArray?, title: String, sub: String, named: String): YtmItem? {
        var vid = named
        if (vid.isEmpty()) vid = cols?.optJSONObject(0)?.let { firstRunNav(it) }?.optJSONObject("watchEndpoint")?.optString("videoId", "").orEmpty()
        if (vid.isEmpty()) vid = videoIdIn(rli)
        if (vid.isEmpty() || title.isEmpty()) return null
        var dur = duration(sub)
        if (dur <= 0) dur = duration(text(rli.optJSONArray("fixedColumns")))
        val l = Links()
        l.read(cols); l.read(rli.optJSONObject("menu"))
        return l.apply(song(vid, title, subtitleArtist(sub), sub, bestThumb(rli, vid), dur, videoTypeIn(rli)))
    }

    /** A card (old parseTwoRowItemAny): its browse link first, so an album card with a play button opens the album. */
    fun twoRowItem(two: JSONObject): YtmItem? {
        val title = text(two.optJSONObject("title"))
        val sub = text(two.optJSONObject("subtitle"))
        val be = two.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
            ?: firstRunNav(two.optJSONObject("title"))?.optJSONObject("browseEndpoint")
        if (be != null) {
            val bid = be.optString("browseId", "")
            val pt = pageType(be)
            if (isPodcast(pt, bid)) return null
            if (bid.isNotEmpty() && !bid.startsWith("FE") && title.isNotEmpty()) return browseItem(bid, pt, title, sub, bestThumb(two, ""))
        }
        var vid = two.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId", "").orEmpty()
        if (vid.isEmpty()) vid = videoIdIn(two)
        if (vid.isNotEmpty() && title.isNotEmpty()) {
            val l = Links()
            l.read(two.optJSONObject("subtitle")); l.read(two.optJSONObject("menu"))
            return l.apply(song(vid, title, subtitleArtist(sub), sub, bestThumb(two, vid), 0, videoTypeIn(two)))
        }
        val bid = browseIdIn(two)
        if (bid.isEmpty() || isPodcast("", bid) || title.isEmpty()) return null
        return browseItem(bid, "", title, sub, bestThumb(two, ""))
    }

    private fun song(vid: String, title: String, artist: String, sub: String, thumb: String, dur: Long, type: String = "") = YtmItem(
        YtmKind.SONG, vid, title, sub, artist, thumb = thumb.ifEmpty { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" }, durationMs = dur,
        videoType = type)

    private fun browseItem(bid: String, pageType: String, title: String, sub: String, thumb: String) =
        YtmItem(kindOf(bid, pageType), bid, title, sub, thumb = thumb)

    /** Old typeFromBrowseId. */
    fun kindOf(browseId: String, pageType: String): YtmKind {
        when (pageType) {
            "MUSIC_PAGE_TYPE_ALBUM" -> return YtmKind.ALBUM
            "MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_USER_CHANNEL" -> return YtmKind.ARTIST
            "MUSIC_PAGE_TYPE_PLAYLIST" -> return YtmKind.PLAYLIST
        }
        if (browseId.startsWith("MPREb_") || browseId.startsWith("OLAK")) return YtmKind.ALBUM
        if (browseId.startsWith("UC") || browseId.startsWith("MPLA")) return YtmKind.ARTIST
        return YtmKind.PLAYLIST
    }

    /** A library artist id (MPLAUC…) as the public channel (UC…), so its page holds every album (old). */
    fun normalizeArtistId(bid: String): String = if (bid.startsWith("MPLA") && bid.length > 6) bid.substring(4) else bid

    private fun isPodcast(pageType: String, browseId: String): Boolean =
        pageType == "MUSIC_PAGE_TYPE_NON_MUSIC_AUDIO_TRACK_PAGE" || pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" ||
            (pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" && browseId.startsWith("MPSP")) ||
            browseId.startsWith("MPED") || browseId.startsWith("MPSP")

    private fun pageType(be: JSONObject?): String = be?.optJSONObject("browseEndpointContextSupportedConfigs")
        ?.optJSONObject("browseEndpointContextMusicConfig")?.optString("pageType", "").orEmpty()

    private fun firstRunNav(node: JSONObject?): JSONObject? {
        if (node == null) return null
        val t = node.optJSONObject("text") ?: node.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text") ?: node
        val runs = t.optJSONArray("runs") ?: return null
        return runs.optJSONObject(0)?.optJSONObject("navigationEndpoint")
    }

    /** The album and artist a song's subtitle or menu links to (old enrichTrackLinks). */
    private class Links {
        var album = ""
        var albumId = ""
        var artistId = ""

        fun read(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val runs = node.optJSONArray("runs")
                    if (runs != null) {
                        for (i in 0 until runs.length()) {
                            val r = runs.optJSONObject(i) ?: continue
                            val be = r.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: continue
                            val bid = be.optString("browseId", "")
                            val txt = r.optString("text", "").trim()
                            if (bid.isEmpty() || txt.isEmpty()) continue
                            link(bid, pageType(be), txt)
                        }
                        return
                    }
                    node.optJSONObject("menuNavigationItemRenderer")?.let { m ->
                        m.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")?.let { be ->
                            link(be.optString("browseId", ""), pageType(be), "")
                        }
                        return
                    }
                    for (k in node.keys()) if (k != "overlay" && k != "thumbnailOverlay") read(node.opt(k))
                }
                is JSONArray -> for (i in 0 until node.length()) read(node.opt(i))
            }
        }

        private fun link(bid: String, pt: String, txt: String) {
            if (bid.isEmpty()) return
            if (pt == "MUSIC_PAGE_TYPE_ALBUM" || bid.startsWith("MPREb_")) {
                if (albumId.isEmpty()) { albumId = bid; if (album.isEmpty()) album = txt }
            } else if (pt == "MUSIC_PAGE_TYPE_ARTIST" || bid.startsWith("UC") || bid.startsWith("MPLA")) {
                if (artistId.isEmpty()) artistId = normalizeArtistId(bid)
            }
        }

        fun apply(it: YtmItem) = it.copy(album = it.album.ifEmpty { album }, albumId = it.albumId.ifEmpty { albumId },
            artistId = it.artistId.ifEmpty { artistId })
    }

    private fun artistIdInRuns(node: JSONObject?): String {
        val runs = node?.optJSONArray("runs") ?: return ""
        for (i in 0 until runs.length()) {
            val be = runs.optJSONObject(i)?.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: continue
            val bid = be.optString("browseId", "")
            if (pageType(be) == "MUSIC_PAGE_TYPE_ARTIST" || bid.startsWith("UC") || bid.startsWith("MPLA")) return bid
        }
        return ""
    }

    private fun browseIdIn(node: Any?): String {
        when (node) {
            is JSONObject -> {
                val b = node.optString("browseId", "")
                if (b.length >= 4 && !b.startsWith("FE")) return b
                for (k in node.keys()) { if (k == "menu") continue; val f = browseIdIn(node.opt(k)); if (f.isNotEmpty()) return f }
            }
            is JSONArray -> for (i in 0 until node.length()) { val f = browseIdIn(node.opt(i)); if (f.isNotEmpty()) return f }
        }
        return ""
    }

    /** The first "musicVideoType" under [node] (a row's play endpoint carries it), "" when none. */
    fun videoTypeIn(node: Any?): String {
        when (node) {
            is JSONObject -> {
                val v = node.optString("musicVideoType", "")
                if (v.isNotEmpty()) return v
                for (k in node.keys()) { val f = videoTypeIn(node.opt(k)); if (f.isNotEmpty()) return f }
            }
            is JSONArray -> for (i in 0 until node.length()) { val f = videoTypeIn(node.opt(i)); if (f.isNotEmpty()) return f }
        }
        return ""
    }

    private fun videoIdIn(node: Any?): String {
        when (node) {
            is JSONObject -> {
                val v = node.optString("videoId", "")
                if (v.length == 11) return v
                for (k in node.keys()) { val f = videoIdIn(node.opt(k)); if (f.isNotEmpty()) return f }
            }
            is JSONArray -> for (i in 0 until node.length()) { val f = videoIdIn(node.opt(i)); if (f.isNotEmpty()) return f }
        }
        return ""
    }

    private fun collect(node: Any?, key: String, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(key)?.let { out += it }
                for (k in node.keys()) collect(node.opt(k), key, out)
            }
            is JSONArray -> for (i in 0 until node.length()) collect(node.opt(i), key, out)
        }
    }

    /** The largest picture inside one thumbnail node, never crossing into another (old extractDirectThumb). */
    private fun directThumb(node: JSONObject?): String {
        if (node == null) return ""
        val th = node.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail") ?: node.optJSONObject("thumbnail")
        val arr = th?.optJSONArray("thumbnails") ?: node.optJSONArray("thumbnails") ?: return ""
        return largest(arr)?.let { upscale(it) }.orEmpty()
    }

    private fun largest(arr: JSONArray): String? {
        var best: String? = null
        var bestW = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val u = o.optString("url", "")
            val w = o.optInt("width", 0)
            if (u.isNotEmpty() && w >= bestW) { bestW = w; best = u }
        }
        return best
    }

    private fun upscale(u: String) = u.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")

    /** Old extractBestThumb: the row's own thumbnail, else any but the strapline, menu and badges; else the video's. */
    private fun bestThumb(o: JSONObject?, vid: String): String {
        if (o != null) {
            val d = directThumb(o.optJSONObject("thumbnailRenderer")).ifEmpty { directThumb(o.optJSONObject("thumbnail")) }
            if (d.isNotEmpty()) return d
        }
        val found = ArrayList<JSONObject>()
        thumbRenderers(o, found)
        var best = ""
        var bestW = 0
        for (t in found) {
            val arr = t.optJSONObject("thumbnail")?.optJSONArray("thumbnails") ?: continue
            for (i in 0 until arr.length()) {
                val x = arr.optJSONObject(i) ?: continue
                val u = x.optString("url", "")
                val w = x.optInt("width", 0)
                if (u.isNotEmpty() && w >= bestW) { bestW = w; best = u }
            }
        }
        if (best.isEmpty()) return if (vid.isEmpty()) "" else "https://i.ytimg.com/vi/$vid/hqdefault.jpg"
        return upscale(best)
    }

    private fun thumbRenderers(node: Any?, out: MutableList<JSONObject>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicThumbnailRenderer")?.let { out += it }
                for (k in node.keys()) {
                    if (k == "straplineThumbnail" || k == "menu" || k == "badges" || k == "thumbnailOverlay") continue
                    thumbRenderers(node.opt(k), out)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) thumbRenderers(node.opt(i), out)
        }
    }

    /** The visible text of a runs / simpleText node (old extractText). */
    fun text(node: Any?): String {
        if (node == null) return ""
        val sb = StringBuilder()
        runs(node, sb)
        return sb.toString().trim()
    }

    private fun runs(node: Any?, sb: StringBuilder) {
        when (node) {
            is JSONObject -> {
                val r = node.optJSONArray("runs")
                if (r != null) { for (i in 0 until r.length()) sb.append(r.optJSONObject(i)?.optString("text", "").orEmpty()); return }
                if (node.has("simpleText")) { sb.append(node.optString("simpleText", "")); return }
                for (k in node.keys()) if (k != "accessibility" && k != "navigationEndpoint" && k != "menu") runs(node.opt(k), sb)
            }
            is JSONArray -> for (i in 0 until node.length()) runs(node.opt(i), sb)
        }
    }

    /** The artist in a song's subtitle, past "Song" / "노래", the length and the play count (old cleanSubtitleArtist). */
    fun subtitleArtist(sub: String): String {
        if (sub.isEmpty()) return ""
        for (p in sub.split('•', '·')) {
            val t = p.trim()
            if (t.isEmpty()) continue
            if (t.matches(Regex("\\d+:\\d+(?::\\d+)?"))) continue
            if (t.equals("Song", true) || t.equals("Video", true) || t == "노래" || t == "동영상") continue
            if (t.contains("views") || t.contains("조회") || t.contains("plays") || t.contains("재생")) continue
            return t
        }
        return sub.trim()
    }

    /** "3:12" or "1:02:03" anywhere in [s], in milliseconds; 0 when none (old parseDurationFromText). */
    fun duration(s: String): Long {
        val m = Regex("(\\d+):(\\d{2})(?::(\\d{2}))?").find(s) ?: return 0
        val (a, b, c) = m.destructured
        return if (c.isNotEmpty()) (a.toLong() * 3600 + b.toLong() * 60 + c.toLong()) * 1000 else (a.toLong() * 60 + b.toLong()) * 1000
    }
}
