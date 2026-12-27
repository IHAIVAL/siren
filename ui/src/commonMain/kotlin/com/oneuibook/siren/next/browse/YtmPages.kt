package com.oneuibook.siren.next.browse

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAges
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmDetail
import com.oneuibook.siren.next.ytm.YtmError
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/*
 * YouTube Music's album, playlist and artist pages (YTM mode, docs/YTM_MODE.md "페이지"). They are the app's own pages,
 * the ones Spotify's lists open ([DetailPage] with [AlbumHead], [ArtistPage]), fed from YouTube Music through the app's
 * one client ([Ytm.catalog], browse only) instead of Spotify. Items are [Ytm.item]'s ("yalbum", "yplaylist",
 * "yartist", songs "ysong" / "yvideo", uri "ytm:" + id); a row's song plays from YouTube Music's stream with the rest of
 * the page as the queue ([BrowseActions.playYtm]).
 */
object YtmPages {
    /**
     * A page as read: its [head] (the opened item filled in: title, artist, cover, year), its [songs] in order, and on
     * an artist page its [releases] (albums and singles, newest first), [related] artists, [about] text and
     * [moreSongs] (the playlist of all its songs, "" none).
     */
    data class Page(
        val head: BrowseItem,
        val songs: List<BrowseItem>,
        val releases: List<BrowseItem> = emptyList(),
        val related: List<BrowseItem> = emptyList(),
        val about: String = "",
        val moreSongs: String = "",
        /** An artist's channel and whether the account subscribes to it (null: no subscribe button), 12-12 item 3. */
        val channelId: String = "",
        val subscribed: Boolean? = null,
        /** An artist's subscribers and listeners of a month, in YouTube Music's words. */
        val heard: String = "",
        /** The playlist an album's songs are, and whether the account has the album in its library (null: signed out). */
        val listId: String = "",
        val saved: Boolean? = null,
        /** [songs] go to the album's end; false: YouTube Music did not give the rest of them. */
        val whole: Boolean = true,
        /** The answer had a list of songs; how many rows came in it, and how many of them greyed out ([YtmNothing.ofList]). */
        val listed: Boolean = false,
        val rowsCame: Int = 0,
        val greyed: Int = 0,
    ) {
        /** Nothing came to show under the head. */
        val nothing: Boolean get() = songs.isEmpty() && releases.isEmpty() && related.isEmpty()
    }

    init { YtmAuth.whenGone { synchronized(kept) { kept.clear() } } }

    /** The pages read this run, newest last (a page opened again shows at once and, once it is old ([YtmAges]), is read again behind it). */
    private val kept = object : LinkedHashMap<String, Page>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Page>?) = size > 40
    }

    fun kept(key: String): Page? = synchronized(kept) { kept[key] }

    /** The client pages read from (the app's one, [Ytm.catalog]; tests answer from fixtures). */
    @Volatile var catalog: () -> YtmCatalog = { Ytm.catalog }

    /** Forget what was read (tests). */
    fun clear() { synchronized(kept) { kept.clear() }; YtmAges.clear() }

    /** Reads [item]'s page (blocking: a worker thread). Throws [YtmError] when YouTube Music doesn't answer. */
    fun load(item: BrowseItem, catalog: YtmCatalog = this.catalog()): Page = YtmAges.ask(item.uri, { it.whole && !it.nothing && !Ytm.lost }) {
        when (item.type) {
            Ytm.TYPE_ARTIST -> artist(catalog.detail(item.id, YtmKind.ARTIST, item.title), item)
            Ytm.TYPE_ALBUM -> list(catalog.detail(item.id, YtmKind.ALBUM, item.title), item, album = true)
            else -> list(catalog.detail(playlistId(item.id), YtmKind.PLAYLIST, item.title), item, album = false)
        }.also { synchronized(kept) { if (it.nothing) kept.remove(item.uri) else kept[item.uri] = it } }
    }

    /** The page [key] as it was read last, while that is new enough to stand as it is ([YtmAges]). */
    internal fun current(key: String): Page? = kept(key)?.takeIf { YtmAges.fresh(key) }

    /** The songs of an artist's all-songs playlist ([Page.moreSongs]), at most [max]. */
    fun moreSongs(browseId: String, max: Int = 20, catalog: YtmCatalog = this.catalog()): List<BrowseItem> {
        val key = "more:$browseId"
        kept(key)?.let { return it.songs }
        val d = catalog.detail(playlistId(browseId), YtmKind.PLAYLIST)
        val songs = d.tracks.filter { it.playable }.take(max).map { song(it) }
        synchronized(kept) { kept[key] = Page(BrowseItem(Ytm.TYPE_PLAYLIST, browseId, "ytm:$browseId", d.title), songs) }
        return songs
    }

    /**
     * Subscribes to [page]'s artist ([on]) or ends it, on the signed-in account (blocking: a worker thread); the kept page
     * says so after. Throws [YtmError].
     */
    fun subscribe(key: String, page: Page, on: Boolean, catalog: YtmCatalog = this.catalog()) {
        catalog.subscribe(page.channelId, on)
        synchronized(kept) { kept[key]?.let { kept[key] = it.copy(subscribed = on) } }
        com.oneuibook.siren.next.ytm.YtmFactsKeep.app?.forget(page.channelId)
    }

    /**
     * Keeps [page]'s album in the signed-in account's library ([on]) or lets it go (blocking: a worker thread); whether it
     * is there after, as YouTube Music's page of it says. Throws [YtmError].
     */
    fun saveAlbum(item: BrowseItem, page: Page, on: Boolean, catalog: YtmCatalog = this.catalog()): Boolean {
        com.oneuibook.siren.next.ytm.YtmLibrary(catalog).saveAlbum(page.listId, on)
        UnifiedPicks.albumsChanged()
        return runCatching { load(item, catalog).saved }.getOrNull() ?: on
    }

    /** A playlist is browsed as "VL" + its id (cards give "VLPL…", songs' links "PL…" / "OLAK5uy_…"). */
    fun playlistId(id: String): String = if (id.startsWith("VL") || id.startsWith("MPRE")) id else "VL$id"

    /** An album or playlist page: the opened item filled in from the header, the songs numbered. */
    fun list(d: YtmDetail, opened: BrowseItem, album: Boolean): Page {
        val y = year(d.subtitle)
        val cover = d.image.ifEmpty { opened.bigImage ?: opened.image.orEmpty() }
        val artist = d.artist.ifEmpty { opened.artistName }
        val head = opened.copy(
            title = d.title.ifEmpty { opened.title },
            subtitle = if (album) artist.ifEmpty { opened.subtitle } else d.subtitle.ifEmpty { opened.subtitle },
            image = cover.ifEmpty { null } ?: opened.image, bigImage = bigThumb(cover) ?: opened.bigImage,
            releaseDate = y.ifEmpty { opened.releaseDate },
            albumType = if (album) releaseType(d.subtitle.substringAfter(" · ")) else opened.albumType,
            artistUri = d.artistId.ifEmpty { opened.artistUri }, artistName = artist,
            count = d.tracks.count { it.playable },
        )
        val songs = d.tracks.filter { it.playable }.mapIndexed { i, t ->
            song(t, if (album) i + 1 else 0).let { s ->
                if (album) s.copy(image = s.image ?: head.image, releaseDate = y, albumName = s.albumName.ifEmpty { head.title },
                    albumUri = s.albumUri.ifEmpty { head.id }) else s
            }
        }
        return Page(head, songs, about = d.about, listId = if (album) d.listId else "", saved = if (album) d.saved else null, whole = !d.cut,
            listed = d.listed, rowsCame = d.rowsCame, greyed = d.greyed)
    }

    /**
     * An artist page: its songs shelf, its albums and singles (a shelf named as singles, or a card that says it is one,
     * is a single; the rest albums), the artists on its "fans also like" shelf, its description.
     */
    fun artist(d: YtmDetail, opened: BrowseItem): Page {
        val photo = d.image.ifEmpty { opened.bigImage ?: opened.image.orEmpty() }
        val head = opened.copy(title = d.title.ifEmpty { opened.title }, image = photo.ifEmpty { null } ?: opened.image,
            bigImage = bigThumb(photo) ?: opened.bigImage)
        val releases = ArrayList<BrowseItem>()
        val related = ArrayList<BrowseItem>()
        for ((name, list) in d.shelves) {
            val singles = isSinglesShelf(name)
            for (c in list) when (c.kind) {
                YtmKind.ALBUM -> if (releases.none { it.id == c.id }) releases += release(c, singles)
                YtmKind.ARTIST -> if (c.id != opened.id && c.id != d.artistId && related.none { it.id == c.id })
                    related += related(c)
                else -> {}
            }
        }
        val songs = d.tracks.filter { it.playable }.map { song(it) }
        return Page(head, songs, Items.newestFirst(releases), related, d.about.ifEmpty { d.meta }, d.moreSongs, d.channelId, d.subscribed,
            listOf(d.subscribers, d.listeners).filter { it.isNotEmpty() }.joinToString(" · "))
    }

    /** An album card on an artist page as a release (its year, album or single). */
    fun release(c: YtmItem, singlesShelf: Boolean): BrowseItem = Ytm.item(c).copy(
        subtitle = cardArtist(c.subtitle), bigImage = bigThumb(c.thumb), releaseDate = year(c.subtitle),
        albumType = if (singlesShelf) "single" else releaseType(c.subtitle),
    )

    /** An artist card (its line, "구독자 450만명", kept; the picture as large as the artist page's head). */
    fun related(c: YtmItem): BrowseItem = Ytm.item(c).copy(bigImage = bigThumb(c.thumb))

    /** A song row: the artist as its line (the album page shows it only when it isn't the album's). */
    fun song(t: YtmItem, n: Int = 0): BrowseItem =
        Ytm.item(t).copy(subtitle = t.artist.ifEmpty { t.subtitle }, trackNumber = n)

    /** [Page.about] and [Page.heard] in the form the artist page's About card reads (its "biography", shown as text). */
    fun aboutJson(text: String, heard: String = ""): JSONObject? {
        val t = text.trim()
        if (t.isEmpty() && heard.isEmpty()) return null
        val html = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")
        return JSONObject().put("biography", html).put("heard", heard)
    }

    /** The page's address on YouTube Music (share), from a "ytm:" item; null for anything else. */
    fun webUrl(it: BrowseItem): String? = when (it.type) {
        Ytm.TYPE_SONG, Ytm.TYPE_VIDEO -> "https://music.youtube.com/watch?v=${it.id}"
        Ytm.TYPE_ARTIST -> "https://music.youtube.com/channel/${it.id}"
        Ytm.TYPE_ALBUM -> "https://music.youtube.com/browse/${it.id}"
        Ytm.TYPE_PLAYLIST -> "https://music.youtube.com/playlist?list=${it.id.removePrefix("VL")}"
        else -> null
    }

    /**
     * A picture as large as a page head draws it: YouTube Music's googleusercontent pictures take their size in the
     * address ("=w120-h120…", "=s192"); a video's i.ytimg still is asked at its largest (b106; [Images] asks the next
     * one down where a video has none that large).
     */
    fun bigThumb(u: String, px: Int = 1080): String? {
        if (u.isEmpty()) return null
        if (!u.contains("googleusercontent.com") && !u.contains("ggpht.com")) return com.oneuibook.siren.next.ytm.YtmArt.big(u)
        val sized = Regex("=w\\d+-h\\d+").replace(u, "=w$px-h$px")
        return if (sized != u) sized else Regex("=s\\d+").replace(u, "=s$px")
    }

    /** The year in a subtitle ("앨범 • 2023", "2023", "Single • Vaundy • 2021"), "" when none. */
    fun year(sub: String): String = Regex("(?<!\\d)(19|20)\\d{2}(?!\\d)").findAll(sub).lastOrNull()?.value.orEmpty()

    private val SINGLE_WORDS = setOf("single", "싱글", "シングル", "ep")
    private val TYPE_WORDS = SINGLE_WORDS + setOf("album", "앨범", "アルバム", "playlist", "재생목록", "プレイリスト")

    private fun parts(sub: String) = sub.split('•', '·').map { it.trim() }.filter { it.isNotEmpty() }

    /** "single" for a single or EP's card or header ("싱글 • 2025", "EP • 2024"), else "album". */
    fun releaseType(sub: String): String = if (parts(sub).firstOrNull()?.lowercase() in SINGLE_WORDS) "single" else "album"

    /** An artist page's singles shelf ("싱글", "Singles", "Singles & EPs", "シングル"). */
    fun isSinglesShelf(name: String): Boolean {
        val n = name.lowercase()
        return n.contains("single") || n.contains("싱글") || n.contains("シングル") || n.split(Regex("\\W+")).contains("ep")
    }

    /** A card's artist: its subtitle without the type and the year ("앨범 • Vaundy • 2023" → "Vaundy"). */
    fun cardArtist(sub: String): String = parts(sub).filter { p -> year(p) != p && p.lowercase() !in TYPE_WORDS }.joinToString(", ")
}

/** [Loaded] with its value turned into another. */
internal fun <T, R> Loaded<T>.map(f: (T) -> R): Loaded<R> = when (this) {
    is Loaded.Ok -> Loaded.Ok(f(value), fresh)
    is Loaded.Failed -> this
    Loaded.Loading -> Loaded.Loading
}

/**
 * A YouTube Music page for [item]: what was read this run at once, then, unless that is new enough ([YtmPages.current]), read
 * again from YouTube Music off the main thread ([attempt]: asked again, the failed line's retry). Never asks on the main thread.
 */
@Composable
internal fun rememberYtmPage(item: BrowseItem, attempt: Int = 0): Loaded<YtmPages.Page> {
    var v by remember(item.uri) { mutableStateOf<Loaded<YtmPages.Page>>(YtmPages.kept(item.uri)?.let { Loaded.Ok(it, false) } ?: Loaded.Loading) }
    // (another account signed in to while the page stands: it is that one's page now)
    val account by YtmAuth.account.collectAsState()
    PageEffect(item.uri, attempt, account) {
        if ((v as? Loaded.Ok)?.value?.nothing == true) v = Loaded.Loading
        YtmPages.current(item.uri)?.let { p -> if ((v as? Loaded.Ok)?.value !== p) whenLanded { v = Loaded.Ok(p, true) }; return@PageEffect }
        val r = withContext(Dispatchers.IO) { runCatching { YtmPages.load(item) } }
        r.onSuccess { whenLanded { v = Loaded.Ok(it, true) } }
        r.onFailure { e ->
            if (e is kotlinx.coroutines.CancellationException) throw e
            whenLanded { if (v !is Loaded.Ok) v = Loaded.Failed((e as? YtmError)?.code ?: 0, e.message ?: "") }
        }
    }
    return v
}

/** An artist's all-songs playlist read behind its page (the first [max] songs), empty until it is in or when none. */
@Composable
internal fun rememberYtmMore(browseId: String, max: Int = 20): List<BrowseItem> {
    var v by remember(browseId) { mutableStateOf(emptyList<BrowseItem>()) }
    if (browseId.isNotEmpty()) PageEffect(browseId) {
        val got = withContext(Dispatchers.IO) { runCatching { YtmPages.moreSongs(browseId, max) }.getOrDefault(emptyList()) }
        whenLanded { v = got }
    }
    return v
}
