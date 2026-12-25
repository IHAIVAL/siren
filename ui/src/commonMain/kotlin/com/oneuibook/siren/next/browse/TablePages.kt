package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind

/*
 * The pages whose songs stand in a table where there is room for one (docs/PC_REBUILD_PLAN.md §3.4, stage R2): the same
 * songs, buttons and menus as the phone's pages, which hand them over here ([tabled]).
 */

/** The page with [cover]'s colours over its top. */
@Composable
private fun InCoverColours(cover: String?, content: @Composable () -> Unit) {
    val wash = rememberWash(AlbumHead.coverColours(cover), LocalLook.current.dark)
    CompositionLocalProvider(LocalWash provides wash, content = content)
}

/** An album's, a playlist's, a show's page. */
@Composable
internal fun DetailTable(m: BrowseModel, a: BrowseActions, item: BrowseItem, padding: PaddingValues, got: Loaded<List<BrowseItem>>, tracks: List<BrowseItem>, liked: Set<String>,
                         album: Boolean, artist: String, clip: Clip?, notes: AppleMotion.Notes?, onNotes: () -> Unit, does: TableDoes, buttons: List<HeadButton>,
                         /** Stands under the songs that are here when there are more ([total] in all), which [more] reads. */
                         goesOn: (@Composable (@Composable () -> Unit) -> Unit)?, total: Int, more: () -> Unit, retry: () -> Unit) {
    val cover = item.bigImage ?: item.image ?: tracks.firstNotNullOfOrNull { it.image }
    val shows = DetailLoad.isShow(item)
    val t = rememberTrackTable(remember(tracks, album) { TableSong.of(tracks) { i, it -> if (album && it.trackNumber > 0) it.trackNumber else i + 1 } })
    // (put in another order or looked through, the rest of the list is read too, as a library list's)
    androidx.compose.runtime.LaunchedEffect(t.own, tracks.size) { if (!t.own && goesOn != null) more() }
    val first = tracks.firstOrNull { it.artistName == artist && it.artistUri.isNotEmpty() }
    val onArtist: (() -> Unit)? = when {
        !album -> null
        Ytm.isYtm(item) -> item.artistUri.ifEmpty { null }?.let { id -> { m.openYtm(YtmItem(YtmKind.ARTIST, id, artist)) } }
        else -> first?.let { s -> { m.open(Route.Artist(BrowseItem("artist", s.artistUri.substringAfterLast(':'), s.artistUri, artist))) } }
    }
    val kind = stringResource(when { album -> R.string.search_kind_album; item.type == "audiobook" -> R.string.lib_audiobooks; shows -> R.string.lib_shows; else -> R.string.search_kind_playlist })
    val meta = if (album) AlbumHead.meta(tracks.firstOrNull()?.genres?.firstOrNull(), item.releaseDate.ifEmpty { tracks.firstOrNull()?.releaseDate.orEmpty() }) else ""
    val length = if (goesOn == null) songsLine(tracks, shows) else if (total > 0) stringResource(if (shows) R.string.n_episodes else R.string.n_tracks, total) else ""
    val facts = listOf(meta, length).filter { it.isNotEmpty() }.joinToString(" · ")
    val albumOf = artist.ifEmpty { item.subtitle }.takeIf { album }
    val side = TableCols.side(pageW())
    InCoverColours(cover) { TablePage(m, a, item.title, padding, t, does, { it.item.id in liked }, albumOf = albumOf,
        before = { if (album) places(m, a, item.copy(subtitle = artist.ifEmpty { item.subtitle }, artistName = artist.ifEmpty { item.artistName }), tracks, got is Loaded.Loading || goesOn != null) },
        after = {
            when (got) {
                Loaded.Loading -> item(key = "wait") { Skeleton.TableRows(DETAIL_STANDINS, side, covers = !album) }
                is Loaded.Failed -> item(key = "failed") { LoadFailed(got) { retry() } }
                is Loaded.Ok -> if (goesOn != null) item { Column { goesOn { Skeleton.TableRows(3, side, covers = !album) } } }
                    else if (tracks.isEmpty()) item(key = "empty") { Caption(stringResource(R.string.empty)) }
            }
        }) {
        DeskHead(t, does, kind, item.title, facts, artist.takeIf { album }.orEmpty().ifEmpty { item.subtitle }, onArtist, buttons, notes?.lead?.replace('\n', ' ').orEmpty(), onNotes) { HeadCover(cover, clip) }
    } }
}

/** One of the user's shared playlists: its rows are drawn to another place, Delete takes them out. */
@Composable
internal fun SharedTable(m: BrowseModel, a: BrowseActions, p: UnifiedPlaylists.Playlist, padding: PaddingValues, liked: Set<String>, gone: Set<Int>, facts: String,
                         play: (Int, Boolean) -> Unit, onRow: (Int) -> Unit, onMenu: () -> Unit) {
    val pls = m.playlists ?: return
    val songs = remember(p, gone) {
        val seen = HashSet<String>()
        p.tracks.mapIndexed { i, e -> TableSong(e.toItem(), (i + 1).toString(), if (e.rid.isNotEmpty() && seen.add(e.rid)) e.rid else "$i:${e.uri}", marks = listOf(SharedPages.badgeOf(e)), gone = i in gone) }
    }
    val t = rememberTrackTable(songs)
    val count = stringResource(R.string.upl_pick_count)
    val remove = stringResource(R.string.pl_remove_track)
    val cancel = stringResource(R.string.cancel)
    val uri = UnifiedPlaylists.URI_PREFIX + p.id
    fun list(order: List<Int>) = order.map { p.tracks[it] }
    val does = TableDoes(
        play = { order, i -> if (order == null) play(i ?: 0, false) else a.playSongs(list(order), i ?: 0, uri, p.name, false) },
        shuffle = { order -> if (order == null) play((Math.random() * p.tracks.size).toInt(), true) else a.playSongs(list(order), (Math.random() * order.size).toInt(), uri, p.name, true) },
        menu = onRow,
        takeOut = { l ->
            fun out() { if (pls.removeTracks(p.id, l)) m.menu.say(R.string.pl_removed) else m.menu.say(R.string.action_failed) }
            if (l.size == 1) out() else m.menu.ask(ItemMenu.Ask(count.format(l.size), p.name, p.coverArt().ifEmpty { null }, remove, cancel, BIcon.CLOSE) { if (it) out() })
        },
        move = { l, to -> pls.moveTracks(p.id, l, to) },
    )
    val cover = p.coverArt().ifEmpty { null }
    InCoverColours(cover) {
        TablePage(m, a, p.name, padding, t, does, { it.item.id in liked },
            after = { if (p.tracks.isEmpty()) item(key = "empty") { Caption(stringResource(R.string.upl_empty)) } }) {
            Row(Modifier.testTag(SharedPages.TAG_DETAIL)) {
                DeskHead(t, does, stringResource(R.string.upl_title), p.name, listOf(facts, lengthLine(songs.map { it.item })).filter { it.isNotEmpty() }.joinToString(" · "),
                    buttons = listOf(HeadButton(BIcon.PLUS, stringResource(R.string.upl_pick_open), SharedPages.TAG_ADD_SONGS) { m.pickSongsFor(p) },
                        HeadButton(BIcon.MORE, stringResource(R.string.a11y_more), TAG_DESK_MORE, press = onMenu))) { if (cover != null) HeadCover(cover) else HeadTile(BIcon.LIST) }
            }
        }
    }
}

/** A list without a cover or a maker: the likes, every song of the device, what was played last. [whole]: all of it is read, and its length known. */
@Composable
internal fun ListTable(m: BrowseModel, a: BrowseActions, title: String, kind: String, icon: BIcon, padding: PaddingValues, t: TrackTable, does: TableDoes, liked: (TableSong) -> Boolean,
                       whole: Boolean = true, list: LazyListState = rememberLazyListState(), before: LazyListScope.() -> Unit = {}, after: LazyListScope.() -> Unit = {}) =
    TablePage(m, a, title, padding, t, does, liked, list = list, before = before, after = after) {
        DeskHead(t, does, kind, title, if (whole) songsLine(t.songs.map { it.item }) else "") { HeadTile(icon) }
    }

// ---- the phone's own songs

/** The orders the phone's pages keep in the settings, as the table's columns have them. */
internal object LocalSorts {
    fun of(sort: String): TableSort = when (sort) { "title" -> TableSort.TITLE; "artist" -> TableSort.ARTIST; "duration" -> TableSort.LENGTH; else -> TableSort.OWN }
    fun name(s: TableSort): String? = when (s) { TableSort.OWN, TableSort.ADDED -> "added"; TableSort.TITLE -> "title"; TableSort.ARTIST -> "artist"; TableSort.LENGTH -> "duration"; TableSort.ALBUM -> null }
}

/** What a table of [tracks] does, as the list [group] or one of the name [title] alone. */
@Composable
internal fun localDoes(a: BrowseActions, tracks: List<LocalSong>, group: BrowseItem?, title: String? = group?.title): TableDoes {
    val play = localPlay(a, tracks, group, title)
    fun ids(order: List<Int>) = order.map { tracks[it].trackId.value }
    return TableDoes({ order, i -> if (order == null) play(i, false) else a.playLocal(ids(order), i ?: 0, group?.uri, title) },
        { order -> if (order == null) play(null, true) else a.playLocal(ids(order), (Math.random() * order.size).toInt(), group?.uri, title, true) })
}

/** The table of the phone's songs, in the order that was picked last ([sort]) and that is kept. */
@Composable
internal fun rememberLocalTable(m: BrowseModel, items: List<BrowseItem>): TrackTable {
    val first = remember { LocalSorts.of(m.prefs.getString(LIST_SORT.key, null) ?: LIST_SORT.first) }
    val t = rememberTrackTable(remember(items) { TableSong.of(items) }, first)
    SideEffect { t.onSort = { s, _ -> LocalSorts.name(s)?.let { m.prefs.edit().putString(LIST_SORT.key, it).apply() } } }
    return t
}

/** "기기에 저장" over a table, for the songs of a music server. */
internal fun LazyListScope.keep(net: NetMusic?, nets: List<String>) {
    if (net != null && nets.isNotEmpty()) item(key = "keep") { Row(Modifier.padding(start = TableCols.edge(pageW()), bottom = 10.dp)) { KeepChip(net, nets) } }
}

/** An album of the phone's. */
@Composable
internal fun LocalAlbumTable(m: BrowseModel, a: BrowseActions, item: BrowseItem, padding: PaddingValues, tracks: List<LocalSong>, items: List<BrowseItem>, liked: Set<String>,
                             meta: String, clip: Clip?, notes: AppleMotion.Notes?, onNotes: () -> Unit, onArtist: (() -> Unit)?, onMenu: () -> Unit) {
    val discs = remember(tracks) { tracks.map { it.disc }.distinct().size > 1 }
    val names = tracks.map { it.disc }.distinct().associateWith { if (it > 0) stringResource(R.string.disc_n, it) else stringResource(R.string.disc_other) }
    val t = rememberTrackTable(remember(items, discs) {
        items.mapIndexed { i, it -> TableSong(it, tracks[i].trackNo.let { n -> if (n > 0) n.toString() else "–" }, it.id, over = if (discs && (i == 0 || tracks[i - 1].disc != tracks[i].disc)) names[tracks[i].disc] else null) }
    })
    val does = localDoes(a, tracks, item)
    val net = com.oneuibook.siren.next.settings.netMusic()
    InCoverColours(item.bigImage ?: item.image) {
        TablePage(m, a, item.title, padding, t, does, { it.item.id in liked }, albumOf = item.subtitle,
            before = { places(m, a, item, items); keep(net, tracks.mapNotNull { it.net }) }) {
            Row(Modifier.testTag(LocalPages.TAG_LIST)) {
                DeskHead(t, does, stringResource(R.string.search_kind_album), item.title, listOf(meta, songsLine(items)).filter { it.isNotEmpty() }.joinToString(" · "), item.subtitle, onArtist,
                    listOf(HeadButton(BIcon.MORE, stringResource(R.string.a11y_more), TAG_DESK_MORE, press = onMenu)), notes?.lead?.replace('\n', ' ').orEmpty(), onNotes) { HeadCover(item.bigImage ?: item.image, clip) }
            }
        }
    }
}

/** The row over an artist's table, whose head is the artist's photo: "기기에 저장" and the find field. */
@Composable
internal fun FindRow(t: TrackTable, net: NetMusic?, nets: List<String>) =
    Row(Modifier.fillMaxWidth().padding(horizontal = TableCols.edge(pageW()), vertical = 8.dp).testTag(LocalPages.TAG_LIST), verticalAlignment = Alignment.CenterVertically) {
        if (net != null && nets.isNotEmpty()) KeepChip(net, nets)
        Spacer(Modifier.weight(1f))
        TableFind(t, Modifier.width(200.dp), { !t.folded() })
    }
