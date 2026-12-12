package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.apple.AppleMusic
import com.oneuibook.siren.next.apple.ApplePlayback
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmCatalog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.coroutines.resume

/*
 * The search page while a term is typed and not yet sent (b83 round item 2, like Apple Music): suggested terms as rows,
 * then the picked scope's top results with their covers, from the top of the page (under the scope chips) so the
 * keyboard doesn't hide them. What is asked and when: [SearchPeek].
 */

const val TAG_PEEK = "search_peek"

/**
 * The preview's rows: [found] suggestions (the typed term first; a tap searches it), then each of [sections]' results.
 * Their keys hold no term, so a source's last results stay while the next term is waited for.
 */
internal fun LazyListScope.peek(m: BrowseModel, a: BrowseActions, s: SearchState, q: String, scope: SearchScope, sections: List<Source>, found: List<String>) {
    item(key = "peek:sug") {
        Column(Modifier.testTag(TAG_PEEK).padding(top = 6.dp)) {
            SearchPeek.suggestions(q, found).forEach { t -> SuggestRow(t) { s.submit(t) } }
        }
    }
    for (src in sections) item(key = "peek:${scope.key}:${src.prefix}") {
        val head = scope == SearchScope.ALL
        val shape = SearchPeek.shape(scope)
        when (src) {
            Source.LOCAL -> PeekLocal(m, a, s, q, shape, head)
            Source.SPOTIFY -> PeekSpotify(m, a, s, q, shape, head)
            Source.APPLE -> PeekApple(m, a, s, q, shape, head)
            Source.YTM -> PeekYtm(s, q, shape)
        }
    }
}

/** A suggested term: the search mark and the term (Apple Music's rows). */
@Composable
private fun SuggestRow(t: String, onClick: () -> Unit) {
    val look = LocalLook.current
    Column {
        Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick).padding(start = 22.dp, end = 20.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.SEARCH, look.text2, Modifier.size(20.dp), size = 17f)
            BasicText(t, Modifier.padding(start = 14.dp), style = TextStyle(fontSize = 16.sp, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RowSeparator(56.dp, 14.dp)
    }
}

/** An album, playlist or artist of the preview: its cover (an artist's round) and what it is, before its artist. */
@Composable
private fun PeekRow(it: BrowseItem, kind: String, onClick: () -> Unit) {
    val look = LocalLook.current
    val round = it.isArtist
    Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick).padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Art(it.image, Modifier.size(46.dp), if (round) CircleShape else RoundedCornerShape(13.dp), px = 160, glyph = if (round) BIcon.ARTIST else BIcon.NOTE)
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp)) {
            BasicText(it.title, style = Type.rowTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(listOf(kind, it.subtitle).filter { s -> s.isNotEmpty() }.joinToString(" · "), Modifier.padding(top = 3.5.dp),
                style = Type.rowSub.copy(color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A song of the preview: the lists' song row, its line led by what it is. */
@Composable
private fun PeekSong(it: BrowseItem, liked: Boolean, onClick: () -> Unit) {
    val kind = stringResource(R.string.search_kind_song)
    TrackRow(it.copy(subtitle = listOf(kind, it.subtitle).filter { s -> s.isNotEmpty() }.joinToString(" · ")), liked, onClick)
}

/**
 * A source's answer for the typed term: asked [SearchPeek.WAIT_MS] after the last key, once [SearchPeek.asks] and
 * [ready]; a newer term cancels the wait (and drops a late answer). The last answer stays until the next comes; a failed
 * one shows nothing (the search sent with Enter says why).
 */
@Composable
private fun <T> rememberPeek(q: String, ready: Boolean, load: suspend (String) -> T?): T? {
    var v by remember { mutableStateOf<T?>(null) }
    LaunchedEffect(q, ready) {
        if (!ready || !SearchPeek.asks(q)) { v = null; return@LaunchedEffect }
        delay(SearchPeek.WAIT_MS)
        v = try { load(q.trim()) } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    }
    return v
}

/** This device's songs: at once, no wait (nothing is asked over the network). */
@Composable
private fun PeekLocal(m: BrowseModel, a: BrowseActions, s: SearchState, q: String, shape: SearchPeek.Shape, head: Boolean) {
    val lib = m.local ?: return
    val st by lib.state.collectAsState()
    LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
    val checks by m.checks.collectAsState()
    val found = remember(st.songs, q) { LocalLibrary.search(st.songs, q.trim()).map(LocalLibrary::item) }
    if (found.isEmpty()) return
    Column {
        if (head) SourceHead(Source.LOCAL)
        found.take(shape.songs).forEachIndexed { i, t -> PeekSong(t, t.id in checks) { s.keep(q); a.playLocal(found.map { it.id }, i) } }
    }
}

private class SpotifyPeek(val tracks: List<BrowseItem>, val albums: List<BrowseItem>, val artists: List<BrowseItem>)

/**
 * Spotify's: the search Enter sends ([SearchState.PATH], so its kept answer serves that search too), not while
 * Spotify asks to wait.
 */
@Composable
private fun PeekSpotify(m: BrowseModel, a: BrowseActions, s: SearchState, q: String, shape: SearchPeek.Shape, head: Boolean) {
    val liked by m.checks.collectAsState()
    val got = rememberPeek(q, m.loggedIn()) { t ->
        if (m.spotify.browseWaitMs() > 0) return@rememberPeek null
        withContext(Dispatchers.IO) {
            val o = m.spotify.get(SearchState.PATH + SpotifyBrowse.enc(t))
            fun sub(k: String) = Items.of(o.optJSONObject(k)?.optJSONArray("items"))
            SpotifyPeek(sub("tracks"), sub("albums"), sub("artists"))
        }
    } ?: return
    LaunchedEffect(got) { m.liked.check(got.tracks.take(shape.songs).map { it.id }) }
    val rows = SearchPeek.order(q, got.tracks, got.albums, got.artists, shape) { it.title }
    if (rows.isEmpty()) return
    val song = stringResource(R.string.search_kind_song)
    val album = stringResource(R.string.search_kind_album)
    val artist = stringResource(R.string.artist)
    Column {
        if (head) SourceHead(Source.SPOTIFY)
        rows.forEach { r ->
            when {
                r.isTrack -> PeekSong(r, r.id in liked) { s.keep(q); a.playUris(got.tracks.map { it.uri }, got.tracks.indexOf(r)) }
                r.isArtist -> PeekRow(r.copy(subtitle = ""), artist) { s.keep(q); m.openItem(r, a) }
                else -> PeekRow(r, if (r.type == "album") album else song) { s.keep(q); m.openItem(r, a) }
            }
        }
    }
}

/** Apple Music's, once its page is ready (the address its search with Enter asks: kept in [SearchPeek.apple]). */
@Composable
private fun PeekApple(m: BrowseModel, a: BrowseActions, s: SearchState, q: String, shape: SearchPeek.Shape, head: Boolean) {
    val st by AppleMusic.status.collectAsState()
    LaunchedEffect(Unit) { a.startApple() }
    val got = rememberPeek(q, st.ready) { t ->
        val path = ApplePages.searchPath(t)
        SearchPeek.apple.get(path) ?: suspendCancellableCoroutine<JSONObject?> { c -> AppleMusic.api(path) { o, _ -> if (c.isActive) c.resume(o) } }
            ?.also { SearchPeek.apple.put(path, it) }
    } ?: return
    val res = got.optJSONObject("results")
    val songs = ApplePages.entries(res?.optJSONObject("songs")?.optJSONArray("data"))
    val albums = ApplePages.entries(res?.optJSONObject("albums")?.optJSONArray("data")) +
        ApplePages.entries(res?.optJSONObject("playlists")?.optJSONArray("data"))
    val rows = SearchPeek.order(q, songs, albums, emptyList(), shape) { it.item.title }
    if (rows.isEmpty()) return
    val tracks = songs.mapNotNull { it.track }
    Column {
        if (head) SourceHead(Source.APPLE)
        rows.forEach { e ->
            val t = e.track
            if (t != null) PeekSong(e.item, false) { s.keep(q); a.playApple(tracks, tracks.indexOf(t), null, ApplePages.contextOf(null, null, tracks)) }
            else PeekRow(e.item, stringResource(if (e.kind == "playlist") R.string.search_kind_playlist else R.string.search_kind_album)) {
                val path = e.listPath ?: return@PeekRow
                s.keep(q)
                m.open(Route.Listing(e.item.title, ApplePages.kind(path, ApplePlayback.Collection(e.kind!!, e.item.id))))
            }
        }
    }
}

/**
 * YouTube Music's songs (signed out, the chip's own search; kept in [SearchPeek.ytm]). A tap sends the search: its
 * page finds the song on this phone or Spotify ([com.oneuibook.siren.next.ytm.YtmHandoff]) and says when it can't.
 */
@Composable
private fun PeekYtm(s: SearchState, q: String, shape: SearchPeek.Shape) {
    val catalog = remember { YtmCatalog(UrlHttp) }
    val got = rememberPeek(q, true) { t ->
        SearchPeek.ytm.get(t) ?: withContext(Dispatchers.IO) { catalog.search(t) }.also { SearchPeek.ytm.put(t, it) }
    } ?: return
    val songs = ytmRows(got).take(shape.songs)
    if (songs.isEmpty()) return
    Column {
        songs.forEach { y ->
            PeekSong(BrowseItem(YTM_ROW, y.id, "ytm:" + y.id, y.title, y.subtitle.ifEmpty { y.artist }, y.thumb.ifEmpty { null }), false) { s.submit(q) }
        }
    }
}
