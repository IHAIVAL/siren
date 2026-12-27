package com.oneuibook.siren.next.desktop.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.Chip
import com.oneuibook.siren.next.browse.Keeps
import com.oneuibook.siren.next.browse.KeptItem
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedPages
import com.oneuibook.siren.next.browse.YtmNothing
import com.oneuibook.siren.next.browse.failedText
import com.oneuibook.siren.next.browse.newPlaylist
import com.oneuibook.siren.next.browse.rememberKept
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.CardBones
import com.oneuibook.siren.next.desktop.design.CoverCard
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PageTitle
import com.oneuibook.siren.next.desktop.design.ScrollPage
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Tabs
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.grid
import com.oneuibook.siren.next.desktop.screens.NothingOf
import com.oneuibook.siren.next.desktop.screens.SignInAgain
import com.oneuibook.siren.next.desktop.screens.askSpotify
import com.oneuibook.siren.next.desktop.screens.lapsed
import com.oneuibook.siren.next.desktop.screens.pc.AddMusic
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.state.Source

/** The user's playlists, albums and artists as covers: one page whose tabs are the three, of the sources the pages show ([mode]). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryScreen(app: PcApp, a: BrowseActions, kind: String, mode: BrowseMode, w: Float) {
    val m = app.browse
    val list = rememberLazyListState()
    val kept = rememberKept(m, kind, mode, { list })
    var chip by rememberSaveable(kind) { mutableStateOf("") }
    val rows = remember(kept.rows, chip) { kept.rows?.filter { it.of(chip) } }
    val own by app.folders.state.collectAsState()
    val room = w - 2 * Sizes.EDGE
    ScrollPage(list) {
        item(key = "title") {
            PageTitle(stringResource(R.string.tab_library)) {
                if (kind == Keeps.PLAYLISTS) WordButton(stringResource(R.string.upl_create), icon = BIcon.PLUS, main = true) { newPlaylist(app.browse) }
            }
        }
        item(key = "kinds") {
            val more = Keeps.more(app, mode)
            Tabs(listOf(Keeps.PLAYLISTS to stringResource(R.string.lib_playlists), Keeps.ALBUMS to stringResource(R.string.lib_albums), Keeps.ARTISTS to stringResource(R.string.lib_artists)) + more.map { it.kind to it.title }, kind,
                Modifier.padding(start = (Sizes.EDGE - 6).dp)) { k -> if (k != kind) m.show(Tab.LIBRARY, listOf(more.firstOrNull { it.kind == k } ?: Keeps.route(app, k))) }
        }
        if (mode == BrowseMode.UNIFIED && lapsed(app)) item(key = "lapsed") { SignInAgain(a, Modifier.padding(top = 12.dp)) }
        if (mode == BrowseMode.UNIFIED) item(key = "sources") {
            val all = listOfNotNull("" to R.string.search_all, (UnifiedPages.SHARED to R.string.nav_shared).takeIf { kind == Keeps.PLAYLISTS }, Source.SPOTIFY.prefix to R.string.nav_source_spotify,
                Source.YTM.prefix to R.string.nav_source_ytm, (Source.LOCAL.prefix to R.string.pc_music).takeIf { kind != Keeps.PLAYLISTS })
            Row(Modifier.padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { for ((k, name) in all) Chip(stringResource(name), k == chip) { chip = k } }
        }
        item(key = "gap") { Spacer(Modifier.height(18.dp)) }
        grid(kind, rows.orEmpty(), room, key = { it.item.uri }) { x, size -> KeptCard(app, a, x, size, kind == Keeps.ARTISTS) }
        val failed = kept.failed
        item(key = "end") {
            val sides = Modifier.padding(horizontal = Sizes.EDGE.dp)
            when {
                kept.signIn != null -> Column(sides) {
                    val ytm = kept.signIn == Source.YTM
                    Note(stringResource(if (ytm) R.string.ytm_library_signin else askSpotify(app, R.string.lib_signin)))
                    WordButton(stringResource(if (ytm) R.string.ytm_signin else R.string.connect_spotify), Modifier.padding(top = 14.dp), main = true) { a.signIn(kept.signIn) }
                }
                kept.over -> NothingOf(YtmNothing.LOST, m, a, sides) { kept.again() }
                failed != null || kept.lost -> Column(sides) {
                    Note(if (failed != null) failedText(app, failed) else stringResource(R.string.ytm_library_failed))
                    if (failed?.code != 429) WordButton(stringResource(R.string.retry), Modifier.padding(top = 14.dp)) { kept.again() }
                }
                kept.loading -> if (rows.isNullOrEmpty()) CardBones(room, kind == Keeps.ARTISTS)
                // (of this PC's own there is nothing at all, whatever kind is asked for)
                rows != null && rows.isEmpty() && mode == BrowseMode.LOCAL && kind != Keeps.PLAYLISTS && own.songs.isEmpty() -> Column(sides) {
                    Note(stringResource(R.string.local_empty))
                    FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { AddMusic(app) }
                }
                rows != null && rows.isEmpty() -> Note(stringResource(R.string.empty), sides)
            }
        }
    }
}

/** One of them; its ▶ opens nothing and plays it. */
@Composable
private fun KeptCard(app: PcApp, a: BrowseActions, x: KeptItem, size: Float, artist: Boolean) {
    val m = app.browse
    CoverCard(x.item.title, if (artist) "" else x.line, x.item.image, size, round = artist, marks = x.marks, menu = { m.menu.open(x.item) }, play = if (artist) null else playOf(app, a, x.item)) { m.openItem(x.item, a) }
}

/** ▶ on a card: what plays the whole of [x] as it stands, where that needs no page of it. */
internal fun playOf(app: PcApp, a: BrowseActions, x: BrowseItem): (() -> Unit)? = when {
    LocalLibrary.isLocal(x) && x.type != LocalLibrary.TYPE_TRACK -> ({
        app.folders.tracksFor(x.uri).sortedBy(LocalLibrary::order).let { l -> a.playLocal(l.map { it.trackId.value }, 0, x.uri, x.title) }
    })
    x.uri.startsWith(UnifiedPlaylists.URI_PREFIX) -> ({ a.playShared(x.uri.removePrefix(UnifiedPlaylists.URI_PREFIX), 0, false) })
    x.uri.startsWith("spotify:album:") || x.uri.startsWith("spotify:playlist:") -> ({ a.playContext(x.uri, null, emptyList(), 0) })
    else -> null
}
