package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.UnifiedLibrary.Kind
import com.oneuibook.siren.next.core.ffi.Item
import com.oneuibook.siren.next.core.ffi.libraryArtistBySong
import com.oneuibook.siren.next.core.ffi.libraryMaybeAlbum
import com.oneuibook.siren.next.core.ffi.librarySameTracks
import com.oneuibook.siren.next.core.wire
import com.oneuibook.siren.next.keep.ArtistKeep
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * An album or artist on each of the sources (docs/UNIFIED_MODE_PLAN.md U6). What the lists already read say costs nothing
 * ([known]); a service that none of them told about is asked only when the user wants that one ([find]), and what it said
 * is kept: an artist's ids with the artist's record ([ArtistKeep]), an album's for as long as the app runs.
 */
class UnifiedPlaces(private val m: BrowseModel, private val keep: ArtistKeep) {
    companion object {
        const val TAG = "unified_places"

        fun isAlbum(it: BrowseItem) = DetailLoad.isAlbum(it) || it.type == Ytm.TYPE_ALBUM || it.type == LocalLibrary.TYPE_ALBUM
        fun isArtist(it: BrowseItem) = it.isArtist || it.type == LocalLibrary.TYPE_ARTIST

        /** One album's places, under each of their uris. */
        private val found = HashMap<String, Map<Source, BrowseItem>>()
        /** Asked and not there: a uri and the source it isn't on. */
        private val none = HashSet<Pair<String, Source>>()

        /** Forget what was found (tests). */
        fun clear() = synchronized(found) { found.clear(); none.clear() }

        private const val SONGS_TRIED = 2
        private const val ALBUMS_READ = 2
    }

    private fun kind(it: BrowseItem) = if (isAlbum(it)) Kind.ALBUMS else Kind.ARTISTS

    /** [item] where it is on the other sources, as far as that is known; reads the device's library: off the main thread. */
    fun known(item: BrowseItem): Map<Source, BrowseItem> {
        val here = UnifiedLibrary.sourceOf(item)
        val out = LinkedHashMap<Source, BrowseItem>()
        val local = LocalPages.groups(m.local?.songs.orEmpty(), isAlbum(item))
        synchronized(found) { found[item.uri] }?.let(out::putAll)
        if (isArtist(item)) for ((p, id) in keep.places(item.id)) {
            val s = Source.ofPrefix(p) ?: continue
            when (s) {
                Source.LOCAL -> local.firstOrNull { it.id == id }
                Source.SPOTIFY -> BrowseItem("artist", id, "spotify:artist:$id", nameOf(id, item), "", keep.get(id)?.spotUrl?.ifEmpty { null })
                Source.YTM -> Ytm.item(YtmItem(YtmKind.ARTIST, id, nameOf(id, item), thumb = keep.get(id)?.spotUrl.orEmpty()))
            }?.let { out[s] = it }
        }
        val listed = m.shown.list(kind(item)).rows.orEmpty().flatMap { it.all }.filter { UnifiedLibrary.sourceOf(it) != Source.LOCAL }
        val others = (listed + local).filter { UnifiedLibrary.sourceOf(it).let { s -> s != here && s !in out } }
        same(item, others).forEach { out.getOrPut(UnifiedLibrary.sourceOf(it)) { it } }
        return out - here
    }

    private fun nameOf(id: String, item: BrowseItem) = keep.get(id)?.name.orEmpty().ifEmpty { item.title }

    private fun same(item: BrowseItem, others: List<BrowseItem>): List<BrowseItem> {
        if (others.isEmpty()) return emptyList()
        val all = listOf(item) + others
        return UnifiedLibrary.groups(all, kind(item)).firstOrNull { 0 in it }.orEmpty().filter { it != 0 }.map { all[it] }
    }

    fun missing(item: BrowseItem, on: Source): Boolean = synchronized(found) { item.uri to on in none }

    /**
     * Asks [on] for [item], whose [songs] tell it from another of its name; null: it isn't there. Off the main thread;
     * throws what the service said when it can't be asked.
     */
    fun find(item: BrowseItem, songs: List<BrowseItem>, on: Source): BrowseItem? {
        if (on == Source.LOCAL) return known(item)[on]
        val got = if (isAlbum(item)) album(item, songs, on) else artist(item, songs, on)
        if (got != null) join(item, got) else if (songs.isNotEmpty()) synchronized(found) { none += item.uri to on }
        return got
    }

    private fun join(a: BrowseItem, b: BrowseItem) {
        val both = listOf(a, b).associateBy(UnifiedLibrary::sourceOf)
        if (isArtist(a)) return keep.join(both.map { (s, it) -> s.prefix to it.id }.toMap(), both.map { (s, it) -> s.prefix to it.title }.toMap())
        synchronized(found) {
            val all = found[a.uri].orEmpty() + found[b.uri].orEmpty() + both
            for (it in all.values) found[it.uri] = all
        }
    }

    private fun album(item: BrowseItem, songs: List<BrowseItem>, on: Source): BrowseItem? {
        val want = UnifiedLibrary.wire(item)
        val rows = search(on, YtmKind.ALBUM, "${item.title} ${want.artist}")
        same(item, rows).firstOrNull()?.let { return it }
        if (songs.isEmpty()) return null
        val ours = songs.map(UnifiedLibrary::wire)
        return libraryMaybeAlbum(want, rows.map(UnifiedLibrary::wire)).take(ALBUMS_READ).map { rows[it.toInt()] }.firstOrNull {
            val theirs = if (on == Source.YTM) YtmPages.load(it).songs else DetailLoad.album(m.spotify, it)
            librarySameTracks(ours, theirs.map(UnifiedLibrary::wire))
        }
    }

    private fun artist(item: BrowseItem, songs: List<BrowseItem>, on: Source): BrowseItem? {
        // (a song of this artist's alone: one made with others may stand under any of them)
        val alone = songs.filter { UnifiedLibrary.wire(it).artist == item.title.wire() }
        for (t in alone.ifEmpty { songs }.take(SONGS_TRIED)) {
            val rows = search(on, YtmKind.SONG, "${t.title} ${item.title}").filter { it.artistUri.isNotEmpty() }
            val i = libraryArtistBySong(item.title.wire(), UnifiedLibrary.wire(t), rows.map(::byFirst)) ?: continue
            return artistOf(rows[i.toInt()], on)
        }
        if (songs.isNotEmpty()) return null
        // (none of its songs is known, its page didn't load: the one artist of the name, if there is only one)
        return same(item, search(on, YtmKind.ARTIST, item.title)).singleOrNull()
    }

    /** A song as its first artist's, the one it has the id of. */
    private fun byFirst(it: BrowseItem): Item = UnifiedLibrary.wire(it).let { w -> if (it.artistName.isEmpty()) w else w.copy(artist = it.artistName.wire()) }

    private fun artistOf(song: BrowseItem, on: Source): BrowseItem = if (on == Source.YTM) Ytm.item(YtmItem(YtmKind.ARTIST, song.artistUri, song.artistName))
        else BrowseItem("artist", song.artistUri.substringAfterLast(':'), song.artistUri, song.artistName)

    private fun search(on: Source, kind: YtmKind, q: String): List<BrowseItem> {
        if (on == Source.YTM) return YtmPages.catalog().searchList(q, when (kind) {
            YtmKind.ALBUM -> YtmCatalog.PARAMS_ALBUMS
            YtmKind.ARTIST -> YtmCatalog.PARAMS_ARTISTS
            else -> YtmCatalog.PARAMS_SONGS
        }).filter { it.kind == kind }.map(Ytm::item)
        val type = when (kind) { YtmKind.ALBUM -> "album"; YtmKind.ARTIST -> "artist"; else -> "track" }
        return Items.of(m.spotify.page("/search?type=$type&limit=10&q=${SpotifyBrowse.enc(q)}", type + "s"))
    }
}

/**
 * On an album's or artist's page while every source is one: the services as chips, the page's own chosen, another opening
 * the same album or artist there in this page's place; and on a service's artist page the device's songs of the artist as
 * one row. [songs]: the page's, [loading]: they are still to come. [centred]: under a head that is.
 */
internal fun LazyListScope.places(m: BrowseModel, a: BrowseActions, item: BrowseItem, songs: List<BrowseItem>, loading: Boolean = false, centred: Boolean = false,
                                  lean: Alignment.Horizontal = if (centred) Alignment.CenterHorizontally else Alignment.Start, modifier: Modifier = Modifier) {
    if (m.unified && (UnifiedPlaces.isAlbum(item) || UnifiedPlaces.isArtist(item))) item(key = "places") { Places(m, a, item, songs, loading, lean, modifier) }
}

@Composable
private fun Places(m: BrowseModel, a: BrowseActions, item: BrowseItem, songs: List<BrowseItem>, loading: Boolean, lean: Alignment.Horizontal, modifier: Modifier) {
    val ctx = LocalContext.current
    val places = remember(m) { UnifiedPlaces(m, ArtistKeep.of(ctx)) }
    val library = m.local?.state?.collectAsState()?.value
    PageEffect(Unit) { if (library?.loaded == false) m.local?.load() }
    var known by remember(item.uri) { mutableStateOf(emptyMap<Source, BrowseItem>()) }
    LaunchedEffect(item, library?.songs) { known = withContext(Dispatchers.Default) { places.known(item) } }
    var asked by remember(item.uri) { mutableStateOf<Source?>(null) }
    var missing by remember(item.uri) { mutableStateOf(Source.entries.filterTo(HashSet<Source>()) { places.missing(item, it) }.toSet()) }
    val itemNow by rememberUpdatedState(item)
    val songsNow by rememberUpdatedState(songs)
    val ready by rememberUpdatedState(songs.isNotEmpty() || !loading)
    val scope = rememberCoroutineScope()
    val here = UnifiedLibrary.sourceOf(item)
    val artist = UnifiedPlaces.isArtist(item)
    val on = UnifiedLibrary.order(m).filter {
        it == here || when (it) {
            // (a service's artist page has the device's songs in a row of their own)
            Source.LOCAL -> !artist && it in known
            Source.SPOTIFY -> m.loggedIn()
            Source.YTM -> true
        }
    }
    val names = Source.entries.associateWith {
        stringResource(when (it) { Source.SPOTIFY -> R.string.nav_source_spotify; Source.YTM -> R.string.nav_source_ytm; Source.LOCAL -> R.string.nav_source_local })
    }
    fun go(to: Source) {
        if (to == here || asked != null) return
        known[to]?.let { m.swap(item, it); return }
        asked = to
        scope.launch {
            // (its songs are what it is told by)
            snapshotFlow { ready }.first { it }
            val r = withContext(Dispatchers.IO) { runCatching { places.find(itemNow, songsNow, to) } }
            asked = null
            val there = r.getOrNull()
            when {
                there != null -> m.swap(item, there)
                r.isSuccess -> { missing = missing + to; m.menu.say(R.string.place_none, names.getValue(to)) }
                else -> m.menu.say(R.string.place_failed, names.getValue(to))
            }
        }
    }
    Column(modifier) {
        if (on.size > 1) LazyRow(Modifier.fillMaxWidth().testTag(UnifiedPlaces.TAG), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, lean)) {
            items(on, key = { it.prefix }) { s ->
                Box(Modifier.alpha(if (s in missing) 0.45f else 1f)) {
                    Chip(if (s == asked) stringResource(R.string.place_looking) else names.getValue(s), s == here) { go(s) }
                }
            }
        }
        known[Source.LOCAL]?.takeIf { artist }?.let { l ->
            EntityRow(l.copy(title = stringResource(R.string.source_local)), false, listOf(Source.LOCAL)) { m.openItem(l, a) }
        }
    }
}
