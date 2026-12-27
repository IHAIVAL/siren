package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.UrlHttp

/**
 * YTM mode's shared pieces (docs/YTM_MODE.md): ONE catalogue client for the whole app, signed in when [YtmAuth] has an
 * account, and the bridge between YouTube Music rows and the browse pages' [BrowseItem].
 *
 * Every YTM page (home, explore, library, album / playlist / artist, search, radio, likes) uses [catalog]; nothing
 * makes its own InnerTube client.
 */
object Ytm {
    /** The app's InnerTube client (blocking calls: use a worker thread). */
    val catalog: YtmCatalog by lazy { YtmCatalog({ method, url, headers, body -> http.request(method, url, headers, body) }, auth = { YtmAuth.headers() }) }
    /** The network it asks (tests answer from fixtures). */
    @Volatile internal var http: Http = UrlHttp
    /** Whether YouTube still takes the account, as its last answers said; null: nobody looks (tests). */
    val session: YtmSession? get() = http as? YtmSession
    /** YouTube no longer takes the account's sign-in: what it answers now is a stranger's. */
    val lost: Boolean get() = session?.isOver == true
    val library: YtmLibrary by lazy { YtmLibrary(catalog) }

    // ---- YouTube Music rows as browse items (types below; uri "ytm:<id>"; the YtmItem's own fields kept in the item)
    const val TYPE_SONG = "ysong"
    const val TYPE_VIDEO = "yvideo"
    const val TYPE_ALBUM = "yalbum"
    const val TYPE_ARTIST = com.oneuibook.siren.next.browse.TYPE_YTM_ARTIST
    const val TYPE_PLAYLIST = "yplaylist"
    private val TYPES = setOf(TYPE_SONG, TYPE_VIDEO, TYPE_ALBUM, TYPE_ARTIST, TYPE_PLAYLIST)

    fun isYtm(it: BrowseItem): Boolean = it.type in TYPES
    fun isYtmSong(it: BrowseItem): Boolean = it.type == TYPE_SONG || it.type == TYPE_VIDEO

    fun item(y: YtmItem): BrowseItem = BrowseItem(
        type = when (y.kind) {
            YtmKind.SONG -> TYPE_SONG; YtmKind.VIDEO -> TYPE_VIDEO; YtmKind.ALBUM -> TYPE_ALBUM
            YtmKind.ARTIST -> TYPE_ARTIST; YtmKind.PLAYLIST -> TYPE_PLAYLIST
        },
        id = y.id, uri = "ytm:${y.id}", title = y.title, subtitle = y.subtitle,
        image = y.thumb.ifEmpty { null }, bigImage = y.thumb.ifEmpty { null }, durationMs = y.durationMs,
        albumUri = y.albumId, albumName = y.album, artistUri = y.artistId, artistName = y.artist,
    )

    /** Back from [item] (a page opened from a browse item, a song to play). */
    fun ytmItem(b: BrowseItem): YtmItem = YtmItem(
        kind = when (b.type) {
            TYPE_VIDEO -> YtmKind.VIDEO; TYPE_ALBUM -> YtmKind.ALBUM; TYPE_ARTIST -> YtmKind.ARTIST
            TYPE_PLAYLIST -> YtmKind.PLAYLIST; else -> YtmKind.SONG
        },
        id = b.id, title = b.title, subtitle = b.subtitle, artist = b.artistName, album = b.albumName,
        albumId = b.albumUri, artistId = b.artistUri, thumb = b.image.orEmpty(), durationMs = b.durationMs,
    )
}
