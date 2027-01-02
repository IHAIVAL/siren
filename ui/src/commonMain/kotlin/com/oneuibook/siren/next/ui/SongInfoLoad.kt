package com.oneuibook.siren.next.ui

import android.content.Context
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.ArtistLoad
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Elsewhere
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.YtmPages
import com.oneuibook.siren.next.local.FileFacts
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmFacts
import com.oneuibook.siren.next.ytm.YtmFactsKeep
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Locale

/** Where a song stands on one source: it plays from there, is found there, is not there, or was not looked for. */
internal enum class There { HERE, FOUND, ABSENT, UNKNOWN }

/** A source's row in "이 곡이 있는 곳"; [id]: the player's id of the song found there. */
internal data class Place(val source: Source, val there: There, val id: String? = null)

/** What Spotify tells of its own song: the answers the panel always asked for, and the web player's page of the artist. */
internal class SpotifyPart(
    val artist: BrowseItem?, val featured: List<BrowseItem>, val album: BrowseItem?, val more: List<BrowseItem>,
    val details: List<Pair<String, String>>, val label: String, val copyrights: List<String>, val songs: List<String>,
)

internal class SpotifyArtist(val about: String, val monthly: Long, val alike: List<BrowseItem>)

/** A file on the device: its artist's and album's places in the library, and the file. */
internal class DevicePart(val song: LocalSong, val artist: BrowseItem?, val album: BrowseItem?, val file: FileFacts?, val quality: Quality?, /** What ReplayGain does to it now, in dB. */ val gainDb: Float?, /** The album's songs, by name. */ val songs: List<String>)

/** What has come in of a song's info; each part is there once its source answered. */
internal data class SongParts(
    val stats: RecapStore.SongStats? = null,
    val spot: SpotifyPart? = null,
    val spotArtist: SpotifyArtist? = null,
    val spotRanks: List<String> = emptyList(),
    val device: DevicePart? = null,
    val ytm: YtmFacts? = null,
    /** Songs like it, each as the file on this device where it is here. */
    val similar: List<BrowseItem> = emptyList(),
    val places: List<Place> = emptyList(),
    val lists: List<BrowseItem> = emptyList(),
    /** The first cards (artist, album) are what they will be, or their source did not answer. */
    val head: Boolean = false,
    val done: Boolean = false,
)

/** The artist's card; [spotifyId]: whom the follow button follows, [page]: whom the subscribe button subscribes to. */
internal class Who(val item: BrowseItem, val line: String, val about: String, val spotifyId: String = "", val page: YtmPages.Page? = null)

internal class Record(val item: BrowseItem, val line: String, val about: String)

/** The cards as they are shown, whatever source filled them; an empty one is left out. */
internal class SongCards(
    val artist: Who? = null, val featured: List<BrowseItem> = emptyList(), val credits: List<Pair<String, String>> = emptyList(), val creditsFrom: Int = 0,
    val album: Record? = null, val more: List<BrowseItem> = emptyList(), val details: List<Pair<String, String>> = emptyList(),
    val file: List<Pair<String, String>> = emptyList(), val label: String = "", val copyrights: List<String> = emptyList(), val ranks: List<String> = emptyList(),
    val similar: List<BrowseItem> = emptyList(), val alike: List<BrowseItem> = emptyList(), val picks: List<BrowseItem> = emptyList(), val songs: List<String> = emptyList(),
) {
    /** Nothing was told by anyone. */
    val none: Boolean get() = artist == null && featured.isEmpty() && credits.isEmpty() && album == null && more.isEmpty() && details.isEmpty() && file.isEmpty() &&
        label.isEmpty() && copyrights.isEmpty() && ranks.isEmpty() && similar.isEmpty() && alike.isEmpty() && picks.isEmpty()
}

/**
 * What the song info shows of [track], from whichever source can tell (docs/UNIFIED_GAPS_PLAN.md 2): Spotify's own song from
 * the answers it was always filled from, YouTube Music's from its pages, a file from its tags; Spotify's songs and files are
 * filled up from the same song on YouTube Music ([Looks.infoYtm]). What YouTube Music told is kept ([YtmFactsKeep]). Spotify's
 * developer API is asked for its own songs only, for the same answers as before.
 */
internal class SongInfoLoad(private val app: SirenApp, private val ctx: Context, private val track: Track) {
    private val flow = MutableStateFlow(SongParts())
    val parts: StateFlow<SongParts> = flow
    private val from = track.id.source
    private val there: Elsewhere? get() = app.browse.elsewhere

    /** The song as the browse side has it. */
    val item: BrowseItem? by lazy { itemOf(app, track) }

    suspend fun run() = withContext(Dispatchers.IO) {
        coroutineScope {
            launch { val st = runCatching { RecapStore.statsFor(ctx, track) }.getOrNull(); flow.update { it.copy(stats = st) } }
            if (from == Source.LOCAL) runCatching { device() }.getOrNull()?.let { d -> flow.update { it.copy(device = d) } }
            places()
            launch { runCatching { spotifyLists() + sharedLists() }.getOrNull()?.let { l -> flow.update { it.copy(lists = l) } } }
            if (from == Source.SPOTIFY) launch { spotify() }
            ytm()
        }
        flow.update { it.copy(head = true, done = true) }
    }

    // ---- the song's own source

    private fun device(): DevicePart? {
        val song = app.library.song(track.id.value) ?: return null
        val by = app.library.group(false)[song.artistKey].orEmpty()
        val album = app.library.group(true)[song.albumKey].orEmpty()
        val named = song.artist.isNotEmpty() && song.artist != ctx.getString(R.string.unknown_artist)
        return DevicePart(song, if (named && by.isNotEmpty()) LocalLibrary.groupItem(song.artistKey, by, album = false) else null,
            if (song.album.isNotEmpty() && album.isNotEmpty()) LocalLibrary.groupItem(song.albumKey, album, album = true) else null,
            app.library.fileOf(song), app.store.value.takeIf { it.track?.id == track.id }?.let { Quality.of(it) }, app.library.gainOf(song),
            if (song.album.isNotEmpty()) LocalLibrary.sorted(album, "track").map { it.title } else emptyList())
    }

    private suspend fun spotify() = coroutineScope {
        val s = app.browse.spotify
        fun get(p: String): JSONObject? = runCatching { s.get(p) }.getOrNull()
        // (API diet A8: with the album and artist ids the player gave, the song's own entry is read from its album's list,
        // which the info shows anyway; /tracks is asked only when an id is missing or the album's first page lacks the song)
        val knownAlbum = track.albumId.ifEmpty { null }?.let { get("/albums/$it") }
        val tr = fromAlbum(knownAlbum, track.id.local)?.takeIf { track.artistId.isNotEmpty() } ?: get("/tracks/${track.id.local}")
        val artists = tr?.optJSONArray("artists")
        val artistId = track.artistId.ifEmpty { null } ?: artists?.optJSONObject(0)?.optString("id")?.ifEmpty { null }
        val albumId = tr?.optJSONObject("album")?.optString("id")?.ifEmpty { null }
        val artist = async { artistId?.let { get("/artists/$it") } }
        val more = async { artistId?.let { get("/artists/$it/albums?include_groups=album,single&limit=10") } }
        val album = async { knownAlbum ?: albumId?.let { get("/albums/$it") } }
        val ranks = async { if (tr == null) emptyList() else spotifyRanks(::get, artistId) }
        val al = album.await()
        val part = SpotifyPart(
            artist = Items.item(artist.await())?.takeIf { it.title.isNotEmpty() },
            featured = Items.of(artists).drop(1).filter { it.title.isNotEmpty() },
            album = Items.item(al)?.takeIf { it.title.isNotEmpty() },
            more = Items.of(more.await()?.optJSONArray("items")).filter { it.id != albumId }.take(MORE),
            details = spotifyDetails(tr), label = al?.optString("label").orEmpty(), copyrights = copyrights(al),
            songs = al?.optJSONObject("tracks")?.optJSONArray("items")?.let { l -> (0 until l.length()).mapNotNull { l.optJSONObject(it)?.optString("name") } }.orEmpty())
        flow.update { it.copy(spot = part, head = true) }
        // (the web player's page of the artist: what the artist's own page shows, never the developer API)
        launch { artistId?.let(ArtistLoad::overviewPath)?.let { p -> runCatching { s.web(p, true) }.getOrNull() }?.let { o -> flow.update { it.copy(spotArtist = overview(o)) } } }
        ranks.await().let { r -> flow.update { it.copy(spotRanks = r) } }
    }

    private fun overview(o: JSONObject): SpotifyArtist {
        val about = o.optJSONObject("about")
        return SpotifyArtist(about?.optString("biography").orEmpty().ifEmpty { null }?.let { android.text.Html.fromHtml(it, 0).toString().trim() }.orEmpty(),
            about?.optLong("monthly_listeners", 0) ?: 0, Items.of(o.optJSONArray("artists")).filter { it.isArtist }.take(MORE))
    }

    /** Spotify's top lists over 4 weeks, 6 months and all time: where this song and its artist are (old fetchSpotifyRanks). */
    private fun spotifyRanks(get: (String) -> JSONObject?, artistId: String?): List<String> = buildList {
        val ranges = listOf("short_term" to R.string.np_range_short, "medium_term" to R.string.np_range_medium, "long_term" to R.string.np_range_long)
        fun idx(o: JSONObject?, id: String): Int {
            val items = o?.optJSONArray("items") ?: return 0
            for (k in 0 until items.length()) if (items.optJSONObject(k)?.optString("id") == id) return k + 1
            return 0
        }
        for ((r, l) in ranges) idx(get("/me/top/tracks?limit=50&time_range=$r"), track.id.local).takeIf { it > 0 }
            ?.let { add(ctx.getString(R.string.np_rank_spotify_song, it, ctx.getString(l))) }
        if (artistId != null) for ((r, l) in ranges) idx(get("/me/top/artists?limit=50&time_range=$r"), artistId).takeIf { it > 0 }
            ?.let { add(ctx.getString(R.string.np_rank_spotify_artist, track.artist.split(", ").first(), it, ctx.getString(l))) }
    }

    private fun spotifyDetails(tr: JSONObject?): List<Pair<String, String>> = buildList {
        if (tr == null) return@buildList
        val album = tr.optJSONObject("album")
        val rel = album?.optString("release_date").orEmpty()
        if (rel.isNotEmpty()) add(ctx.getString(R.string.np_detail_release) to releaseDate(rel))
        place(ctx, tr.optInt("track_number", 0), album?.optInt("total_tracks", 0) ?: 0, tr.optInt("disc_number", 1))?.let { add(it) }
        length(ctx, tr.optLong("duration_ms", 0L))?.let { add(it) }
        if (tr.optBoolean("explicit", false)) add(ctx.getString(R.string.np_detail_rating) to ctx.getString(R.string.np_detail_explicit))
    }

    private fun copyrights(al: JSONObject?): List<String> = buildList {
        val cr = al?.optJSONArray("copyrights") ?: return@buildList
        for (k in 0 until cr.length()) {
            val x = cr.optJSONObject(k) ?: continue
            var text = x.optString("text").trim()
            if (text.isEmpty()) continue
            val sign = if (x.optString("type") == "P") "℗" else "©"
            if (!text.startsWith("©") && !text.startsWith("℗") && !text.startsWith("(C)") && !text.startsWith("(P)")) text = "$sign $text"
            add(text)
        }
    }

    // ---- YouTube Music: its own song, or the same one as [track]

    private fun ytm() {
        val id = if (from == Source.YTM) track.id.local else {
            val e = there
            val x = item
            if (e == null || x == null || !Looks.infoYtm) null
            else runCatching { e.find(x, Source.YTM) }.getOrNull().also { found -> placed(Source.YTM, found) }?.substringAfter(':')
        } ?: return
        val f = runCatching { YtmFactsKeep.of(ctx.cacheDir).of(id, YtmPages.catalog()) }.getOrNull() ?: return
        flow.update { it.copy(ytm = f, head = it.head || from != Source.SPOTIFY) }
        // (each is held against every song of the device: here, once, and no more of them than are shown)
        val like = f.songs.asSequence().filter { it.playable && it.id != f.song?.id }.map { onDevice(YtmPages.song(it)) }.filter { it.uri != item?.uri }.distinctBy { it.uri }.take(SIMILAR).toList()
        flow.update { it.copy(similar = like) }
    }

    // ---- where it is

    /** Its own source, and the others that can play it now: what is known of them already, and the device's music looked through. */
    private fun places() {
        val x = item ?: return
        val e = there ?: return
        val order = PlayOrder.of(app.browse.prefs)
        val l = (listOf(from) + e.sources(x)).distinct().sortedBy { if (it == from) -1 else order.indexOf(it) }
        flow.update { p -> p.copy(places = l.map { s ->
            if (s == from) Place(s, There.HERE)
            else if (s == Source.LOCAL || e.isFound(x, s)) place(s, runCatching { e.find(x, s) }.getOrNull())
            else Place(s, There.UNKNOWN)
        }) }
    }

    private fun place(s: Source, id: String?) = Place(s, if (id != null) There.FOUND else There.ABSENT, id)

    private fun placed(s: Source, id: String?) = flow.update { p -> p.copy(places = p.places.map { if (it.source == s) place(s, id) else it }) }

    /** "찾기" on [s]'s row: looked for there now. */
    suspend fun look(s: Source) = withContext(Dispatchers.IO) { item?.let { x -> placed(s, runCatching { there?.find(x, s) }.getOrNull()) } ?: Unit }

    /** Starts the song's radio: Spotify's for its own song, else YouTube Music's of the same song; null where there is none to have. */
    fun radio(a: BrowseActions, name: String): (() -> Unit)? {
        val x = item
        if (from == Source.SPOTIFY && app.browse.loggedIn()) return if (x == null) null else ({
            app.browse.menu.radio(x) { p -> if (p != null) app.main.post { a.playContext(p.uri, null, emptyList(), 0) } }
        })
        val y = flow.value.ytm?.song
        return if (y == null || !YtmPages.catalog().signedIn) null else ({ a.ytmRadio(y, name) })
    }

    // ---- the user's playlists with the song in them

    /** The player's ids the song goes by: its own, and those of the other sources known to be the same. */
    private fun ids(): Set<String> = flow.value.places.mapNotNullTo(HashSet(setOf(track.id.value))) { it.id }

    private fun sharedLists(): List<BrowseItem> {
        val ids = ids()
        return app.playlists.list().filter { p -> p.id != UnifiedPlaylists.LIKED_ID && p.tracks.any { it.trackId()?.value in ids } }.map { p ->
            BrowseItem("shared", p.id, UnifiedPlaylists.URI_PREFIX + p.id, p.name,
                ctx.getString(R.string.np_list_shared) + " · " + ctx.getString(R.string.n_tracks, p.tracks.size), p.coverArt().ifEmpty { null })
        }
    }

    /** The user's Spotify playlists, those whose songs the app has kept: nothing is asked. */
    private fun spotifyLists(): List<BrowseItem> {
        val id = ids().firstOrNull { it.startsWith("spotify:") } ?: return emptyList()
        val s = app.browse.spotify
        val mine = Items.of(s.saved(SpotifyBrowse.MY_PLAYLISTS)?.optJSONArray("items"))
        val by = mine.flatMap { p -> listOf("/playlists/${p.id}" to p, "/playlists/${p.id}/items?limit=50" to p) }.toMap()
        return s.keepWords(by.keys.toList(), "spotify:track:" + id.substringAfter(':') + "\"").mapNotNull { by[it] }.distinctBy { it.id }.map { p ->
            p.copy(subtitle = ctx.getString(R.string.nav_source_spotify) + if (p.count > 0) " · " + ctx.getString(R.string.n_tracks, p.count) else "")
        }
    }

    // ---- the cards

    /** [p] as cards. On the main thread, again for each part that came in: nothing here goes through the device's songs. */
    fun cards(p: SongParts): SongCards {
        val y = p.ytm
        val page = y?.artist?.let { d -> y.artists.firstOrNull()?.let { (name, id) -> YtmPages.artist(d, BrowseItem(Ytm.TYPE_ARTIST, id, "ytm:$id", name, artistName = name)) } }
        val from = p.device?.file?.composer.orEmpty().let { c -> if (c.isEmpty() || y?.credits.orEmpty().any { it.second.contains(c, ignoreCase = true) }) emptyList() else listOf(ctx.getString(R.string.np_credit_composer) to c) }
        // (the tag's composer and YouTube Music's, often one person written two ways: one line)
        val credits = (from + y?.credits.orEmpty()).groupBy({ it.first }, { it.second }).map { (role, who) -> role to who.distinct().joinToString(", ") }
        val file = p.device?.let { fileLines(it) }.orEmpty()
        return SongCards(
            artist = who(p, page), featured = p.spot?.featured ?: if (this.from == Source.YTM) y?.artists.orEmpty().drop(1).map { (name, id) -> BrowseItem(Ytm.TYPE_ARTIST, id, "ytm:$id", name) } else emptyList(),
            credits = credits, creditsFrom = if (from.isEmpty()) R.string.np_from_ytm else if (y?.credits.isNullOrEmpty()) R.string.np_from_tags else R.string.np_from_tags_ytm,
            album = record(p), more = p.spot?.more ?: if (this.from == Source.YTM) page?.releases.orEmpty().filter { it.id != y?.album?.browseId }.take(MORE) else emptyList(),
            details = p.spot?.details?.ifEmpty { null } ?: details(p), file = file, label = p.spot?.label.orEmpty(), copyrights = p.spot?.copyrights.orEmpty(),
            ranks = ranks(p.stats) + p.spotRanks,
            similar = p.similar,
            alike = p.spotArtist?.alike?.ifEmpty { null } ?: y?.alike.orEmpty().map(YtmPages::related).ifEmpty { page?.related.orEmpty() }.take(MORE),
            picks = y?.playlists.orEmpty().take(PICKS).map { Ytm.item(it).let { l -> l.copy(subtitle = l.subtitle.ifEmpty { ctx.getString(R.string.nav_source_ytm) }) } },
            songs = p.spot?.songs?.ifEmpty { null } ?: albumSongs(p))
    }

    private fun who(p: SongParts, page: YtmPages.Page?): Who? {
        val d = p.ytm?.artist
        val words = listOfNotNull(d?.subscribers?.ifEmpty { null }, d?.listeners?.ifEmpty { null }).joinToString(" · ")
        val about = d?.about.orEmpty()
        val spot = p.spot?.artist
        if (spot != null) {
            val listeners = p.spotArtist?.monthly?.takeIf { it > 0 }?.let { ctx.getString(R.string.artist_monthly, java.text.NumberFormat.getIntegerInstance().format(it)) }
            return Who(spot, (listOfNotNull(listeners) + spot.genres.take(if (listeners == null) 3 else 2)).joinToString(" · "),
                p.spotArtist?.about.orEmpty().ifEmpty { if (p.spotArtist != null || p.done) about else "" }, spotifyId = spot.id)
        }
        val mine = p.device?.artist
        if (mine != null) return Who(if (page == null) mine else mine.copy(image = page.head.image ?: mine.image),
            if (page == null) ctx.getString(R.string.n_tracks, mine.count) else listOf(words, ctx.getString(R.string.np_from_ytm)).filter { it.isNotEmpty() }.joinToString(" · "), about, page = page)
        if (from == Source.SPOTIFY && !p.done) return null
        if (page != null) return Who(page.head, words, about, page = page)
        return if (from != Source.YTM) null else p.ytm?.artists?.firstOrNull()?.let { (name, id) -> Who(BrowseItem(Ytm.TYPE_ARTIST, id, "ytm:$id", name), "", "") }
    }

    private fun record(p: SongParts): Record? {
        val d = p.ytm?.album
        fun line(type: String, year: String, songs: Int) = listOfNotNull(when (type) {
            "single" -> ctx.getString(R.string.np_type_single)
            "compilation" -> ctx.getString(R.string.np_type_compilation)
            "album" -> ctx.getString(R.string.np_type_album)
            else -> null
        }, year.takeIf { it.length == 4 && it != "0000" }, songs.takeIf { it > 0 }?.let { ctx.getString(R.string.n_tracks, it) }).joinToString(" · ")
        // (another source's words only for the record of the same name)
        fun about(name: String) = d?.about?.takeIf { UnifiedPlaylists.norm(d.title) == UnifiedPlaylists.norm(name) }.orEmpty()
        p.spot?.album?.let { return Record(it, line(it.albumType, it.releaseDate.take(4), it.count), about(it.title)) }
        p.device?.album?.let { return Record(it, line("album", year(p.device.file?.year ?: 0), it.count), about(it.title)) }
        if (from != Source.YTM || d == null) return null
        val head = YtmPages.list(d, BrowseItem(Ytm.TYPE_ALBUM, d.browseId, "ytm:" + d.browseId, d.title), album = true).head
        return Record(head, line(head.albumType, head.releaseDate, head.count), d.about)
    }

    private fun details(p: SongParts): List<Pair<String, String>> = buildList {
        p.device?.let { d ->
            year(d.file?.year ?: 0).ifEmpty { null }?.let { add(ctx.getString(R.string.np_detail_release) to it) }
            place(ctx, d.song.trackNo, d.album?.count ?: 0, d.song.disc)?.let { add(it) }
            length(ctx, d.song.durationMs)?.let { add(it) }
            d.file?.genre?.ifEmpty { null }?.let { add(ctx.getString(R.string.np_detail_genre) to it) }
            return@buildList
        }
        if (from != Source.YTM) return@buildList
        val d = p.ytm?.album
        val i = d?.let { inAlbum(it, p.ytm.song) } ?: -1
        d?.let { YtmPages.year(it.subtitle) }?.ifEmpty { null }?.let { add(ctx.getString(R.string.np_detail_release) to it) }
        place(ctx, i + 1, d?.tracks?.size ?: 0, 1)?.let { add(it) }
        length(ctx, track.durationMs.takeIf { it > 0 } ?: p.ytm?.song?.durationMs ?: 0)?.let { add(it) }
        d?.plays?.getOrNull(i)?.ifEmpty { null }?.let { add(ctx.getString(R.string.np_detail_plays) to it) }
    }

    /** Where the song is in its album's list: a row of its id, else of its name. */
    private fun inAlbum(d: com.oneuibook.siren.next.ytm.YtmDetail, song: YtmItem?): Int =
        d.tracks.indexOfFirst { it.id == track.id.local }.takeIf { it >= 0 } ?: UnifiedPlaylists.norm(song?.title ?: track.title).let { n -> d.tracks.indexOfFirst { UnifiedPlaylists.norm(it.title) == n } }

    private fun albumSongs(p: SongParts): List<String> = when (from) {
        Source.YTM -> p.ytm?.album?.tracks.orEmpty().map { it.title }
        Source.LOCAL -> p.device?.songs.orEmpty()
        Source.SPOTIFY -> emptyList()
    }

    private fun fileLines(d: DevicePart): List<Pair<String, String>> = buildList {
        val f = d.file
        val q = d.quality
        val format = listOfNotNull(q?.codec ?: f?.format?.ifEmpty { null }, listOfNotNull(q?.bits?.takeIf { it > 0 }?.let { ctx.getString(R.string.np_file_bits, it) },
            q?.khz?.takeIf { it > 0f }?.let { Quality.khzText(it) }).joinToString(" / ").ifEmpty { null }).joinToString(" · ")
        if (format.isNotEmpty()) add(ctx.getString(R.string.np_file_format) to format)
        (q?.kbps?.takeIf { it > 0 } ?: f?.kbps?.takeIf { it > 0 })?.let { add(ctx.getString(R.string.np_file_bitrate) to java.text.NumberFormat.getIntegerInstance().format(it) + " kbps") }
        d.gainDb?.let { add(ctx.getString(R.string.np_file_gain) to String.format(Locale.US, "%+.1f dB", it + 0f)) }
        f?.bytes?.takeIf { it > 0 }?.let { add(ctx.getString(R.string.np_file_size) to size(it)) }
        f?.place?.ifEmpty { null }?.let { add(ctx.getString(R.string.np_file_place) to it) }
        (f?.added?.takeIf { it > 0 } ?: d.song.added.takeIf { it > 0 })?.let { add(ctx.getString(R.string.np_file_added) to java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, Locale.getDefault()).format(java.util.Date(it * 1000))) }
    }

    private fun ranks(st: RecapStore.SongStats?): List<String> = buildList {
        if (st == null) return@buildList
        if (st.rankMonth > 0) add(ctx.getString(R.string.np_rank_song_month, st.rankMonth))
        if (st.rankYear > 0) add(ctx.getString(R.string.np_rank_song_year, st.rankYear))
        if (st.artistRankMonth > 0) add(ctx.getString(R.string.np_rank_artist_month, track.artist, st.artistRankMonth))
        if (st.artistRankYear > 0) add(ctx.getString(R.string.np_rank_artist_year, track.artist, st.artistRankYear))
    }

    /** [song] as the file on this device that is the same one, when there is one. */
    private fun onDevice(song: BrowseItem): BrowseItem {
        val want = UnifiedPlaylists.Entry.fromItem(song) ?: return song
        val same = UnifiedPlaylists.sameSongs(song.title, song.artistName, app.library.songs, { it.title }, { it.artist }).filter { it.ytm == null }.map { LocalLibrary.item(it) }
        val best = UnifiedPlaylists.best(want, same.mapNotNull { UnifiedPlaylists.Entry.fromItem(it) }) ?: return song
        return same.first { it.uri == best.uri }
    }

    companion object {
        private const val MORE = 10
        private const val SIMILAR = 12
        private const val PICKS = 4

        /** The song's entry in its album's track list, with the album's id, date and size put in (as /tracks gives them). */
        fun fromAlbum(album: JSONObject?, id: String): JSONObject? {
            val items = album?.optJSONObject("tracks")?.optJSONArray("items") ?: return null
            for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                if (o.optString("id") != id) continue
                return JSONObject(o.toString()).put("album", JSONObject().put("id", album.optString("id")).put("name", album.optString("name"))
                    .put("release_date", album.optString("release_date")).put("total_tracks", album.optInt("total_tracks", 0)))
            }
            return null
        }

        /** The player's song [t] as the browse side has it; null: a file that is no longer in the library. */
        fun itemOf(app: SirenApp, t: Track): BrowseItem? = when (t.id.source) {
            Source.SPOTIFY -> BrowseItem("track", t.id.local, "spotify:track:" + t.id.local, t.title, t.artist, t.artUrl, t.artUrl, durationMs = t.durationMs,
                albumUri = if (t.albumId.isEmpty()) "" else "spotify:album:" + t.albumId, albumName = t.album,
                artistUri = if (t.artistId.isEmpty()) "" else "spotify:artist:" + t.artistId, artistName = t.artist)
            Source.YTM -> Ytm.item(YtmItem(YtmKind.SONG, t.id.local, t.title, t.artist, t.artist, t.album, t.albumId, t.artistId, t.artUrl.orEmpty(), t.durationMs))
            Source.LOCAL -> app.library.song(t.id.value)?.let { LocalLibrary.item(it) }
        }

        private fun year(y: Int) = if (y in 1000..9999) y.toString() else ""

        private fun place(ctx: Context, n: Int, of: Int, disc: Int): Pair<String, String>? = if (n <= 0) null else
            ctx.getString(R.string.np_detail_track) to ((if (disc > 1) ctx.getString(R.string.np_detail_disc, disc) + " · " else "") +
                // (an album only partly on the device has fewer songs than its last one's number)
                if (of >= n) ctx.getString(R.string.np_detail_track_of, n, of) else "$n")

        private fun length(ctx: Context, ms: Long): Pair<String, String>? = if (ms <= 0) null else
            ctx.getString(R.string.np_file_length) to (ms / 1000).let { String.format(Locale.ROOT, "%d:%02d", it / 60, it % 60) }

        /** A file's size: "52.6 MB". */
        fun size(bytes: Long): String {
            val mb = bytes / 1_000_000.0
            return if (mb >= 1000) String.format(Locale.getDefault(), "%.2f GB", mb / 1000) else String.format(Locale.getDefault(), "%.1f MB", mb)
        }

        private fun releaseDate(raw: String): String {
            if (raw.length < 10) return raw.take(4)
            return runCatching {
                val d = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(raw)!!
                java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, Locale.getDefault()).format(d)
            }.getOrDefault(raw)
        }
    }
}
