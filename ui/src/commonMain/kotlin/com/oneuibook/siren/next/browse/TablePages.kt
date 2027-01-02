package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.platform.LocalContext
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
                         album: Boolean, artist: String, by: AlbumBy, clip: Clip?, notes: AppleMotion.Notes?, onNotes: () -> Unit, does: TableDoes, buttons: List<HeadButton>,
                         /** Stands under the songs that are here when there are more ([total] in all), which [more] reads. */
                         goesOn: (@Composable (@Composable () -> Unit) -> Unit)?, total: Int, more: () -> Unit, empty: @Composable () -> Unit,
                         /** The user's own playlist's songs, as they are known while they are edited; [again]: that could not be saved, and is tried again. */
                         songs: List<TableSong>? = null, again: (() -> Unit)? = null, retry: () -> Unit) {
    val cover = DetailLoad.cover(item, tracks)
    val shows = DetailLoad.isShow(item)
    val discs = remember(tracks) { Discs(tracks.map { it.discNumber }) }
    val names = if (album) tracks.map { it.discNumber }.distinct().associateWith { discName(it) } else emptyMap()
    val t = rememberTrackTable(songs ?: remember(tracks, names) {
        TableSong.of(tracks, { i, it -> if (album && it.trackNumber > 0) it.trackNumber else i + 1 }) { i, it -> if (discs.starts(i)) names[it.discNumber] else null }
    })
    // (put in another order or looked through, the rest of the list is read too, as a library list's)
    androidx.compose.runtime.LaunchedEffect(t.own, tracks.size) { if (!t.own && goesOn != null) more() }
    val onArtist: (() -> Unit)? = if (!album || by.artists.isEmpty()) null else ({ m.goArtist(by.artists, Ytm.isYtm(item), item.title, by.line, cover) })
    val kind = stringResource(when { album -> R.string.search_kind_album; item.type == "audiobook" -> R.string.lib_audiobooks; shows -> R.string.lib_shows; else -> R.string.search_kind_playlist })
    val meta = if (album) AlbumHead.meta(tracks.firstOrNull()?.genres?.firstOrNull(), item.releaseDate.ifEmpty { tracks.firstOrNull()?.releaseDate.orEmpty() }) else ""
    val length = if (goesOn == null) songsLine(tracks, shows) else if (total > 0) stringResource(if (shows) R.string.n_episodes else R.string.n_tracks, total) else ""
    val facts = listOf(meta, length).filter { it.isNotEmpty() }.joinToString(" · ")
    val albumOf = by.line.takeIf { album }
    val side = TableCols.side(pageW())
    InCoverColours(cover) { TablePage(m, a, item.title, padding, t, does, { it.item.id in liked }, albumOf = albumOf,
        before = {
            if (again != null) item(key = "again") { Box(Modifier.padding(horizontal = (TableCols.edge(pageW()) - 20.dp).coerceAtLeast(0.dp))) { LeadRow(BIcon.REPEAT, stringResource(R.string.spl_again), SpotifyEdit.TAG_AGAIN, again) } }
            if (album) places(m, a, item.copy(subtitle = artist.ifEmpty { item.subtitle }, artistName = artist.ifEmpty { item.artistName }), tracks, got is Loaded.Loading || goesOn != null)
        },
        after = {
            when (got) {
                Loaded.Loading -> item(key = "wait") { Skeleton.TableRows(DETAIL_STANDINS, side, covers = !album) }
                is Loaded.Failed -> item(key = "failed") { LoadFailed(got) { retry() } }
                is Loaded.Ok -> if (goesOn != null) item { Column { goesOn { Skeleton.TableRows(3, side, covers = !album) } } }
                    else if (tracks.isEmpty()) item(key = "empty") { empty() }
            }
        }) {
        DeskHead(t, does, kind, item.title, facts, albumOf ?: item.subtitle, onArtist, buttons, notes?.lead?.replace('\n', ' ').orEmpty(), onNotes) { HeadCover(cover, clip) }
    } }
}

/** The songs of a shared playlist as its table and its rows have them ([rows]: [SharedPages.asHere]; [gone]: can't be played now). */
internal fun sharedSongs(rows: List<UnifiedPlaylists.Entry>, gone: Set<Int>): List<TableSong> {
    val keys = SharedPages.keysOf(rows)
    return rows.mapIndexed { i, e -> TableSong(lazy(LazyThreadSafetyMode.NONE) { e.toItem() }, (i + 1).toString(), keys[i], marks = listOf(SharedPages.badgeOf(e)), gone = i in gone) }
}

/** What the page of the shared playlist [p] does with its songs, whether they are a table or the phone's rows. */
@Composable
internal fun sharedDoes(m: BrowseModel, a: BrowseActions, p: UnifiedPlaylists.Playlist, pls: UnifiedPlaylists, play: (Int, Boolean) -> Unit, onRow: (Int) -> Unit): TableDoes {
    val ctx = LocalContext.current
    val uri = UnifiedPlaylists.URI_PREFIX + p.id
    fun list(order: List<Int>) = order.map { p.tracks[it] }
    return TableDoes(
        play = { order, i -> if (order == null) play(i ?: 0, false) else a.playSongs(list(order), i ?: 0, uri, p.name, false) },
        shuffle = { order -> if (order == null) play((Math.random() * p.tracks.size).toInt(), true) else a.playSongs(list(order), (Math.random() * order.size).toInt(), uri, p.name, true) },
        menu = onRow,
        takeOut = { l ->
            val keys = SharedPages.keysOf(p.tracks)
            val picked = l.mapTo(HashSet()) { keys[it] }
            fun out() {
                // (it may be another list by the time of the answer: another of the user's devices changed it)
                val now = SharedPages.keysOf(pls.get(p.id)?.tracks.orEmpty())
                val at = now.indices.filter { now[it] in picked }
                m.menu.say(if (at.isNotEmpty() && pls.removeTracks(p.id, at)) R.string.pl_removed else R.string.action_failed)
            }
            // (said before: a song out of a playlist of the app's stays in the one on Spotify, a like taken back is taken back there too)
            val there = ctx.getString(if (!p.liked) R.string.upl_out_note else if (m.sync?.enabled() == true) R.string.upl_out_note_liked else R.string.upl_out_note_likes)
            if (l.size == 1) out()
            else m.menu.ask(ItemMenu.Ask(ctx.getString(R.string.upl_out_ask, l.size), there + " · " + p.name, p.coverArt().ifEmpty { null },
                ctx.getString(R.string.pl_remove_track), ctx.getString(R.string.cancel), BIcon.CLOSE) { if (it) out() })
        },
        move = { l, to -> pls.moveTracks(p.id, l, to) },
    )
}

/** One of the user's shared playlists: its rows are drawn to another place, Delete takes them out. */
@Composable
internal fun SharedTable(m: BrowseModel, a: BrowseActions, p: UnifiedPlaylists.Playlist, songs: List<TableSong>, padding: PaddingValues, liked: Set<String>, does: TableDoes, facts: String,
                         onMenu: () -> Unit) {
    val t = rememberTrackTable(songs)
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
    val discs = remember(tracks) { Discs(tracks.map { it.disc }) }
    val names = tracks.map { it.disc }.distinct().associateWith { discName(it) }
    val t = rememberTrackTable(remember(items, discs) {
        items.mapIndexed { i, it -> TableSong(it, tracks[i].trackNo.let { n -> if (n > 0) n.toString() else "–" }, it.id, over = if (discs.starts(i)) names[tracks[i].disc] else null) }
    })
    val does = localDoes(a, tracks, item)
    val net = com.oneuibook.siren.next.settings.netMusic()
    InCoverColours(item.bigImage ?: item.image) {
        TablePage(m, a, item.title, padding, t, does, { it.item.id in liked }, albumOf = item.subtitle,
            before = { places(m, a, item, items); keep(net, tracks.mapNotNull { it.server }) }) {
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
