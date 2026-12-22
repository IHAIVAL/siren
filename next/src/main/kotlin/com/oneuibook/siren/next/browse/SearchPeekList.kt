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
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/*
 * The search page while a term is typed and not yet sent (b83 round item 2, like Apple Music): suggested terms as rows,
 * then the picked scope's top results with their covers, from the top of the page (under the scope chips) so the
 * keyboard doesn't hide them. What is asked and when: [SearchPeek].
 */

const val TAG_PEEK = "search_peek"

/** One source's answer for the typed term [q]; [value] null: it was not asked, failed, or has none. */
internal class Peeked<T>(val q: String, val value: T?)

/**
 * What the preview has for the typed term, filled by [PeekLoads] and read by the page's list; null: nothing came since
 * the term was begun, so the last search's results may still stand in the source's place (search speed plan R1).
 */
@Stable
internal class SearchPeeks {
    var terms by mutableStateOf<List<String>>(emptyList())
    val local = mutableStateOf<Peeked<List<BrowseItem>>?>(null)
    val spotify = mutableStateOf<Peeked<SpotifyPeek>?>(null)
    val ytm = mutableStateOf<Peeked<YtmSearch>?>(null)

    fun answered(src: Source): Boolean = when (src) {
        Source.LOCAL -> local
        Source.SPOTIFY -> spotify
        Source.YTM -> ytm
    }.value != null

    fun clear() { terms = emptyList(); local.value = null; spotify.value = null; ytm.value = null }
}

/** The suggested terms as rows (the typed term first; a tap searches it). */
@Composable
internal fun PeekTerms(s: SearchState, peeks: SearchPeeks) {
    Column(Modifier.testTag(TAG_PEEK).padding(top = 6.dp)) {
        SearchPeek.suggestions(s.text, peeks.terms).forEach { t -> SuggestRow(t) { s.submit(t) } }
    }
}

/** [src]'s preview rows. The key holds no term, so its last rows stay while the next term is waited for. */
internal fun LazyListScope.peek(m: BrowseModel, a: BrowseActions, s: SearchState, scope: SearchScope, src: Source, peeks: SearchPeeks) =
    item(key = "peek:${scope.key}:${src.prefix}") {
        val head = scope == SearchScope.ALL
        val shape = SearchPeek.shape(scope)
        when (src) {
            Source.LOCAL -> PeekLocal(m, a, s, peeks.local.value?.value.orEmpty(), shape, head)
            Source.SPOTIFY -> PeekSpotify(m, a, s, peeks.spotify.value, shape, head)
            Source.YTM -> PeekYtm(m, a, s, peeks.ytm.value, shape)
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
 * Asks for the typed term, for as long as it is not sent: the suggested terms, then each of [sections]' preview. Draws
 * nothing; the page's list reads [peeks].
 */
@Composable
internal fun PeekLoads(m: BrowseModel, s: SearchState, peeks: SearchPeeks, sections: () -> List<Source>) {
    val q = s.text.trim()
    val typing = s.typing
    // suggestions after 120ms; Enter or a pick searches (C6)
    LaunchedEffect(peeks, q, typing) {
        if (!typing) { peeks.clear(); return@LaunchedEffect }
        delay(120)
        val low = q.lowercase()
        val instant = s.history().filter { it.lowercase().contains(low) }.take(3)
        peeks.terms = instant
        val remote = withContext(Dispatchers.IO) { SearchState.suggest(q) }
        peeks.terms = (instant + remote).distinct().take(7)
        if (peeks.terms.isNotEmpty()) SearchTrace.suggested()
    }
    if (!typing) return
    for (src in sections()) key(src) {
        when (src) {
            Source.LOCAL -> LocalLoad(m, q, peeks.local)
            // (the search Enter sends, [SearchState.PATH], so its kept answer serves that search too; not while Spotify
            // asks to wait)
            Source.SPOTIFY -> PeekLoad(q, m.loggedIn(), peeks.spotify, narrowed = { t -> narrowed(m.spotify, t) },
                wait = { t -> if (m.spotify.webNow(SearchState.PATH + SpotifyBrowse.enc(t))) SearchPeek.WAIT_MS else SearchPeek.WAIT_DEVELOPER_MS }) { t, _ ->
                if (m.spotify.browseWaitMs() > 0) null else SpotifyPeek.of(m.spotify.get(SearchState.PATH + SpotifyBrowse.enc(t)))
            }
            // (signed out, the chip's own search; kept in [SearchPeek.ytm])
            Source.YTM -> {
                val catalog = remember { YtmCatalog(UrlHttp) }
                PeekLoad(q, true, peeks.ytm) { t, first -> SearchPeek.ytm.get(t) ?: catalog.search(t, first).also { SearchPeek.ytm.put(t, it) } }
            }
        }
    }
}

/**
 * Search speed plan R3: what a kept answer for fewer of [q]'s letters has for all of them, when that is
 * [SearchPeek.ENOUGH] rows; null: too little is kept, or [q]'s own answer is. From memory only.
 */
private fun narrowed(spotify: SpotifyBrowse, q: String): SpotifyPeek? {
    fun kept(t: String) = runCatching { spotify.fromMemory { spotify.get(SearchState.PATH + SpotifyBrowse.enc(t)) } }.getOrNull()
    if (kept(q) != null) return null
    return SearchPeek.shorter(q).firstNotNullOfOrNull { t -> kept(t)?.let(SpotifyPeek::of)?.fitting(q)?.takeIf { it.size >= SearchPeek.ENOUGH } }
}

/**
 * A source's answer for the typed term: what [narrowed] has at once, else asked [wait] ([SearchPeek.WAIT_MS]) after the last key, once [SearchPeek.asks] and
 * [ready]; a newer term cancels the wait (and drops a late answer). The last answer stays until the next comes; a failed
 * one shows nothing (the search sent with Enter says why). [load] runs off the main thread; what
 * it hands to `first` is shown until its whole answer is there.
 */
@Composable
private fun <T> PeekLoad(q: String, ready: Boolean, to: MutableState<Peeked<T>?>, narrowed: (String) -> T? = { null },
                         wait: (String) -> Long = { SearchPeek.WAIT_MS }, load: (String, first: (T) -> Unit) -> T?) {
    LaunchedEffect(to, q, ready) {
        if (!ready || !SearchPeek.asks(q)) { if (!ready || to.value != null) to.value = Peeked(q, null); return@LaunchedEffect }
        withContext(Dispatchers.IO) { narrowed(q) }?.let { to.value = Peeked(q, it); return@LaunchedEffect }
        delay(wait(q))
        to.value = Peeked(q, try { withContext(Dispatchers.IO) { load(q) { if (isActive) to.value = Peeked(q, it) } } } catch (e: CancellationException) { throw e } catch (e: Exception) { null })
    }
}

/** This device's songs: at once, no wait (nothing is asked over the network), off the main thread (search speed plan R10). */
@Composable
private fun LocalLoad(m: BrowseModel, q: String, to: MutableState<Peeked<List<BrowseItem>>?>) {
    val lib = m.local ?: return
    val st by lib.state.collectAsState()
    LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
    LaunchedEffect(to, st.songs, q) { to.value = Peeked(q, lib.find(st.songs, q)) }
}

/** This device's songs of the preview. */
@Composable
private fun PeekLocal(m: BrowseModel, a: BrowseActions, s: SearchState, found: List<BrowseItem>, shape: SearchPeek.Shape, head: Boolean) {
    val checks by m.checks.collectAsState()
    if (found.isEmpty()) return
    LaunchedEffect(found) { SearchTrace.previewed(Source.LOCAL) }
    Column {
        if (head) SourceHead(Source.LOCAL)
        found.take(shape.songs).forEachIndexed { i, t -> PeekSong(t, t.id in checks) { s.keep(s.text); a.playLocal(found.map { it.id }, i) } }
    }
}

internal class SpotifyPeek(val tracks: List<BrowseItem>, val albums: List<BrowseItem>, val artists: List<BrowseItem>) {
    val size get() = tracks.size + albums.size + artists.size

    /** The rows [q] is in, by title or artist. */
    fun fitting(q: String): SpotifyPeek {
        fun List<BrowseItem>.fit() = filter { SearchPeek.fits(q, it.title, it.subtitle) }
        return SpotifyPeek(tracks.fit(), albums.fit(), artists.filter { SearchPeek.fits(q, it.title) })
    }

    companion object {
        fun of(o: org.json.JSONObject): SpotifyPeek {
            fun sub(k: String) = Items.of(o.optJSONObject(k)?.optJSONArray("items"))
            return SpotifyPeek(sub("tracks"), sub("albums"), sub("artists"))
        }
    }
}

/** Spotify's songs, album and artist of the preview. */
@Composable
private fun PeekSpotify(m: BrowseModel, a: BrowseActions, s: SearchState, answer: Peeked<SpotifyPeek>?, shape: SearchPeek.Shape, head: Boolean) {
    val liked by m.checks.collectAsState()
    val got = answer?.value ?: return
    LaunchedEffect(got) { if (got.tracks.isNotEmpty() || got.albums.isNotEmpty() || got.artists.isNotEmpty()) SearchTrace.previewed(Source.SPOTIFY) }
    LaunchedEffect(got) { m.liked.check(got.tracks.take(shape.songs).map { it.id }) }
    val rows = SearchPeek.order(answer.q, got.tracks, got.albums, got.artists, shape) { it.title }
    if (rows.isEmpty()) return
    val song = stringResource(R.string.search_kind_song)
    val album = stringResource(R.string.search_kind_album)
    val artist = stringResource(R.string.artist)
    Column {
        if (head) SourceHead(Source.SPOTIFY)
        rows.forEach { r ->
            when {
                r.isTrack -> PeekSong(r, r.id in liked) { s.keep(s.text); a.playUris(got.tracks.map { it.uri }, got.tracks.indexOf(r)) }
                r.isArtist -> PeekRow(r.copy(subtitle = ""), artist) { s.keep(s.text); m.openItem(r, a) }
                else -> PeekRow(r, if (r.type == "album") album else song) { s.keep(s.text); m.openItem(r, a) }
            }
        }
    }
}

/**
 * YouTube Music's songs. A tap plays, the answer's others after it, as a row of the results does ([YtmTaps]; search
 * speed plan R6: it sent the search, so a song took two taps).
 */
@Composable
private fun PeekYtm(m: BrowseModel, a: BrowseActions, s: SearchState, answer: Peeked<YtmSearch>?, shape: SearchPeek.Shape) {
    val got = answer?.value
    val songs = remember(got) { got?.let(::ytmRows).orEmpty() }
    LaunchedEffect(got) { if (songs.isNotEmpty()) SearchTrace.previewed(Source.YTM) }
    val taps = remember(answer?.q) { YtmTaps(m, a) }
    if (songs.isEmpty()) return
    Column {
        songs.take(shape.songs).forEachIndexed { i, y ->
            PeekSong(ytmRow(y), false) { s.keep(s.text); taps.play(songs, i) }
            YtmTapNote(taps, y.id)
        }
    }
}
