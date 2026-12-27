package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.ffi.NetHeader
import com.oneuibook.siren.next.core.ffi.YtmAccount
import com.oneuibook.siren.next.core.ffi.YtmClient
import com.oneuibook.siren.next.core.ffi.YtmFailure
import com.oneuibook.siren.next.core.ffi.YtmFirst
import com.oneuibook.siren.next.core.ffi.YtmList
import com.oneuibook.siren.next.core.ffi.YtmPairs
import com.oneuibook.siren.next.core.ffi.ytmFactsWritten
import com.oneuibook.siren.next.core.ffi.ytmNeedsAccount
import com.oneuibook.siren.next.core.ffi.ytmReadContinuation
import com.oneuibook.siren.next.core.ffi.ytmReadDetail
import com.oneuibook.siren.next.core.ffi.ytmReadSearch
import com.oneuibook.siren.next.core.ffi.ytmReadShelves
import com.oneuibook.siren.next.core.ffi.ytmUrlAllowed
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.net
import org.json.JSONObject
import java.util.Locale
import com.oneuibook.siren.next.core.ffi.YtmSearch as CoreSearch

/*
 * YouTube Music's catalogue (user 12-11 "prism에서 제거한 유튜브 뮤직 복구"): search, home and charts, album / playlist /
 * artist pages, and for a signed-in account its library, likes and playlist edits (docs/YTM_MODE.md). The requests and
 * their reading are the core's (core/siren-sources, ytm). A song's stream is [YtmStream]'s own request, never this one's.
 *
 * An experimental adapter (roadmap 5.2): YouTube Music has no public API, so this speaks the web app's own InnerTube
 * requests, which carry no support promise and can change or stop without notice.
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
    /** What YouTube Music tells of the album or artist, with where it is from (its last line). */
    val about: String = "",
    /** An artist's subscribers and listeners of a month, in YouTube Music's words. */
    val subscribers: String = "",
    val listeners: String = "",
    /** An album's songs as a playlist: what is liked to keep the album ([YtmLibrary.saveAlbum]). */
    val listId: String = "",
    /** Whether the signed-in account keeps the album; null on a page without that button. */
    val saved: Boolean? = null,
    /** How often each of [tracks] was played, in YouTube Music's words; empty when the page doesn't say. */
    val plays: List<String> = emptyList(),
    /** [tracks] end before the album does: a next page did not come. */
    val cut: Boolean = false,
    /** The answer had a list of songs, be it empty. */
    val listed: Boolean = false,
    /** How many rows that list came with, and how many of them YouTube Music greyed out. */
    val rowsCame: Int = 0,
    val greyed: Int = 0,
)

/** What YouTube Music tells of a song: its own pages, its album's and its first artist's ([YtmCatalog.facts]). */
data class YtmFacts(
    val song: YtmItem? = null,
    /** Its artists that have a page: name and channel. */
    val artists: List<Pair<String, String>> = emptyList(),
    /** What each did, and who, in YouTube Music's words and order. */
    val credits: List<Pair<String, String>> = emptyList(),
    /** Its "related" tab. */
    val songs: List<YtmItem> = emptyList(),
    val playlists: List<YtmItem> = emptyList(),
    val alike: List<YtmItem> = emptyList(),
    val album: YtmDetail? = null,
    val artist: YtmDetail? = null,
)

/** A YouTube Music request that failed: [code] is the HTTP status, or -1 when there was no answer. */
class YtmError(val code: Int, message: String) : Exception(message)

/**
 * The app's YouTube Music requests. Blocking: call from a worker thread; each throws [YtmError] when YouTube Music did not
 * answer. [http] is the app's network seam (tests answer from fixtures); [hl] / [gl]: the language and country YouTube
 * Music answers for (ko / KR when the phone names none).
 */
class YtmCatalog(
    http: Http,
    hl: String = Locale.getDefault().language,
    gl: String = Locale.getDefault().country,
    /**
     * The signed-in account's headers (Cookie, Authorization SAPISIDHASH, X-Goog-AuthUser; [YtmAuth.headers]), asked
     * on every request; null or an answer of null = signed out. They go to music.youtube.com only.
     */
    private val auth: (() -> Map<String, String>?)? = null,
) {
    private val core = YtmClient(http.net(), hl.wire(), gl.wire(), object : YtmAccount {
        override fun headers(): List<NetHeader> = auth?.invoke().orEmpty().map { NetHeader(it.key, it.value.wire()) }
        override fun searched() = com.oneuibook.siren.next.browse.SearchTrace.sent(com.oneuibook.siren.next.state.Source.YTM)
    })

    /** What the last full search answered, for the self test: counts only, never the words searched. */
    val lastSearch: String get() = core.lastSearch()

    companion object {
        const val ORIGIN = "https://music.youtube.com"
        const val API_BASE = "$ORIGIN/youtubei/v1/"
        /** The filters of a search ([searchList]): songs, videos (music videos and uploads such as live performances), artists, albums. */
        const val PARAMS_SONGS = "EgWKAQIIAWoMEAMQBBAJEAoQBRAV"
        const val PARAMS_VIDEOS = "EgWKAQIQAWoMEAMQBBAJEAoQBRAV"
        const val PARAMS_ARTISTS = "EgWKAQIgAWoKEAMQBBAJEAoQBQ=="
        const val PARAMS_ALBUMS = "EgWKAQIYAWoKEAMQBBAJEAoQBQ=="

        /** One of the catalogue's requests, and never `player`. */
        fun isAllowedUrl(url: String): Boolean = ytmUrlAllowed(url.wire())

        /** Pages that answer only for a signed-in account (library, likes, history, Recap). */
        fun needsAccount(browseId: String): Boolean = ytmNeedsAccount(browseId.wire())
    }

    /** A signed-in account is behind the requests (library, likes, personal home). */
    val signedIn: Boolean get() = core.signedIn()

    /** One InnerTube call; an account's request while signed out is a [YtmError] 401 without being sent. */
    fun call(endpoint: String, body: JSONObject, query: String = ""): JSONObject = JSONObject(asking { call(endpoint.wire(), body.toString().wire(), query.wire()) })

    /**
     * A full search: the unfiltered answer and the Songs-filtered one, asked at the same time. [first] gets what the one that
     * comes first has, on a worker thread, before this returns. Fails only when both do.
     */
    fun search(query: String, first: ((YtmSearch) -> Unit)? = null): YtmSearch = asking {
        search(query.wire(), first?.let { f -> object : YtmFirst { override fun came(search: CoreSearch) = f(search.app()) } }).app()
    }

    /** The Videos-filtered search: official videos and uploads (live versions, covers), each once, as [YtmKind.VIDEO], at most [max]. */
    fun searchVideos(query: String, max: Int = 20): List<YtmItem> = asking { searchVideos(query.wire(), max.toUInt()) }.apps()

    /** One filtered list ([params]: [PARAMS_SONGS]…): rows in YouTube Music's order, at most 30. */
    fun searchList(query: String, params: String? = null): List<YtmItem> = asking { searchList(query.wire(), params.wire()) }.apps()

    /** Songs for a search that came without any ([YtmSearch.lacksSongs]): its first [max] albums' songs, those named as the search first. */
    fun albumSongs(r: YtmSearch, query: String, max: Int = 3): List<YtmItem> = core.albumSongs(r.albums.map { it.wire() }, query.wire(), max.toUInt()).apps()

    /** The self test's look at what a search for a fixed [query] really answers on this phone: shapes and rows, nothing of the account. */
    fun probe(query: String, rows: Int = 10): String = core.probe(query.wire(), rows.toUInt())

    /** Home's shelves: two more pages, Explore when Home is thin. */
    fun home(): Map<String, List<YtmItem>> = asking { home() }.shelves()

    /** The charts page's rows, shelf after shelf. */
    fun charts(): List<YtmItem> = asking { charts() }.apps()

    /** An album, playlist or artist page. */
    fun detail(browseId: String, kind: YtmKind? = null, fallbackTitle: String = ""): YtmDetail =
        asking { detail(browseId.wire(), kind?.wire(), fallbackTitle.wire()) }.app()

    /** Subscribes the signed-in account to a channel or ends it (12-12 item 3). */
    fun subscribe(channelId: String, on: Boolean) {
        require(channelId.isNotEmpty())
        changing { subscribe(channelId.wire(), on) }
    }

    /** Gives a song the signed-in account's like, or takes it back. */
    fun like(videoId: String, on: Boolean) = changing { like(videoId.wire(), on) }

    /** Gives a song the signed-in account's dislike (12-12 item 3: the player then skips it). */
    fun dislike(videoId: String) {
        require(YtmStream.isVideoId(videoId))
        changing { dislike(videoId) }
    }

    /** An artist's public channel id by name, "" when none. */
    fun artistId(name: String): String = asking { artistId(name.wire()) }

    /** A song's Lyrics tab: LRC when its lines are timed, else plain text; null when it has none or a call failed. */
    fun lyrics(videoId: String): String? = core.lyrics(videoId.wire())

    /** The up-next list of a song ([playlistId]: of an automix list), without the song; then its next pages. */
    fun radio(videoId: String, playlistId: String? = null): YtmRadio.Page {
        require(YtmStream.isVideoId(videoId)) { "not a video id" }
        return asking { radio(videoId, playlistId?.wire()) }.app()
    }

    /**
     * What is told of the song [videoId]: its own answer and the pages it leads to, five requests at the most; [keep]
     * gets it as it can be kept, when every page answered.
     */
    fun facts(videoId: String, keep: (String) -> Unit = {}): YtmFacts {
        require(YtmStream.isVideoId(videoId)) { "not a video id" }
        val f = asking { facts(videoId) }
        if (f.whole) keep(ytmFactsWritten(f))
        return f.app()
    }

    fun moreRadio(continuation: String): YtmRadio.Page {
        require(continuation.isNotEmpty())
        return asking { moreRadio(continuation.wire()) }.app()
    }

    /** The self test's look at whether this account's up-next of a song pairs songs with their videos: counts only. */
    fun pairs(videoId: String): YtmPairs {
        require(YtmStream.isVideoId(videoId)) { "not a video id" }
        return asking { pairs(videoId.wire()) }
    }

    // ---- [YtmFeeds] and [YtmLibrary]

    internal fun feedHome(chip: String?, country: String): YtmFeed = asking { feedHome(chip?.wire(), country.wire()) }.app()
    internal fun feedMore(token: String): YtmFeed = asking { feedMore(token.wire()) }.app()
    internal fun feedExplore(country: String): YtmFeed = asking { feedExplore(country.wire()) }.app()
    internal fun feedPage(browseId: String, params: String, country: String): YtmFeed = asking { feedPage(browseId.wire(), params.wire(), country.wire()) }.app()
    internal fun library(list: YtmList, limit: Int): YtmLibrary.Read = asking { library(list, limit.toUInt()) }.let { YtmLibrary.Read(it.rows.apps(), it.whole) }
    internal fun playlist(browseId: String): YtmLibrary.Read = asking { playlist(browseId.wire()) }.let { YtmLibrary.Read(it.rows.apps(), it.whole) }
    internal fun profile(): YtmAuth.Account? = core.profile()?.let { YtmAuth.Account(it.name, it.photo) }
    internal fun addToPlaylist(playlist: String, videoId: String) = changing { addToPlaylist(playlist.wire(), videoId.wire()) }
    internal fun saveAlbum(listId: String, on: Boolean) = changing { saveAlbum(listId.wire(), on) }
    internal fun createPlaylist(title: String, videoIds: List<String>): String = changing { createPlaylist(title.wire(), videoIds.wire()) }

    /** [asking] for something that makes the account's lists and pages other than they were. */
    private fun <T> changing(what: YtmClient.() -> T): T = YtmAges.change { asking(what) }

    private fun <T> asking(what: YtmClient.() -> T): T = try {
        core.what()
    } catch (e: YtmFailure) {
        throw when (e) {
            is YtmFailure.Failed -> YtmError(e.code, e.why)
            is YtmFailure.NotAllowed -> IllegalStateException(e.why)
            is YtmFailure.NotPublic -> IllegalArgumentException(e.why)
        }
    }
}

/** The core's reading of an answer by itself (golden/sources, tests). */
object YtmParse {
    fun parseSearch(res: JSONObject, songsOnly: Boolean): YtmSearch = ytmReadSearch(res.toString().wire(), songsOnly).app()

    fun parseDetail(res: JSONObject, browseId: String, kind: YtmKind, fallbackTitle: String = ""): YtmDetail =
        ytmReadDetail(res.toString().wire(), browseId.wire(), kind.wire(), fallbackTitle.wire()).app()

    fun shelves(res: JSONObject): Map<String, List<YtmItem>> = ytmReadShelves(res.toString().wire()).shelves()

    /** The next page's token, "" when there is none. */
    fun continuation(res: JSONObject): String = ytmReadContinuation(res.toString().wire())
}
