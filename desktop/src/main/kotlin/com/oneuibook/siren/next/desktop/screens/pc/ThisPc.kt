package com.oneuibook.siren.next.desktop.screens.pc

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.desktop.design.CoverCard
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.LocalShelves
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.browse.TableFrame
import com.oneuibook.siren.next.browse.count
import com.oneuibook.siren.next.browse.localDoes
import com.oneuibook.siren.next.browse.rememberLocalTable
import com.oneuibook.siren.next.browse.rememberTable
import com.oneuibook.siren.next.browse.rememberTableTop
import com.oneuibook.siren.next.browse.songs
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.PcLibrary
import com.oneuibook.siren.next.desktop.design.Chevron
import com.oneuibook.siren.next.desktop.design.Chip
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PageTitle
import com.oneuibook.siren.next.desktop.design.ScrollPage
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.Tabs
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.grid
import com.oneuibook.siren.next.desktop.design.hit
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.soft
import com.oneuibook.siren.next.desktop.screens.settings.TAG_SERVER
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.net.NetMusic
import com.oneuibook.siren.next.net.NetServer
import com.oneuibook.siren.next.settings.NEW
import com.oneuibook.siren.next.settings.statusText
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.menuAnchor
import java.text.Collator

/** The page of this PC's own music, which only a PC has. */
internal object ThisPc {
    const val KIND = "pc:music"
    fun route(app: PcApp) = Route.Listing(app.getString(R.string.pc_music), KIND)
}

internal const val TAG_FOLDER = "pc_music_folder"

private enum class Part { ALBUMS, ARTISTS, SONGS, FOLDERS }
private enum class Sorted(val name_: Int) { ADDED(R.string.pc_sort_added), NAME(R.string.pc_sort_name), ARTIST(R.string.pc_sort_artist) }

/**
 * The songs in the user's folders and on their music servers: those themselves in plain sight with the buttons that add one, then
 * what was found in them as albums, artists, songs or folder by folder; with a server also only this PC's or only the servers'.
 */
@Composable
internal fun ThisPcScreen(app: PcApp, a: BrowseActions, w: Float) {
    val m = app.browse
    val st by app.folders.state.collectAsState()
    val scan by app.folders.scan.collectAsState()
    val status by app.net.status.collectAsState()
    val servers = remember(status) { app.net.sources.list() }
    LaunchedEffect(Unit) { if (!st.loaded) app.folders.load(); app.net.check() }
    var part by rememberSaveable { mutableStateOf(Part.ALBUMS) }
    var sorted by rememberSaveable { mutableStateOf(Sorted.ADDED) }
    val room = w - 2 * Sizes.EDGE
    /** There is a folder or a server to have music from. */
    val some = scan.folders.isNotEmpty() || servers.isNotEmpty()
    val show = LocalPages.showing(m)
    val songs = remember(st.songs, show) { LocalLibrary.shown(st.songs, show) }
    val albums = remember(st.songs, show) { LocalPages.groups(st.songs, true, show) }
    val shown = remember(songs, albums, part, sorted) {
        val l = if (part == Part.ALBUMS) albums else if (part == Part.ARTISTS) LocalPages.groups(st.songs, false, show) else emptyList()
        val col = Collator.getInstance()
        when (sorted) { Sorted.ADDED -> l; Sorted.NAME -> l.sortedWith { x, y -> col.compare(x.title, y.title) }; Sorted.ARTIST -> l.sortedWith { x, y -> col.compare(x.subtitle, y.subtitle) } }
    }
    val by = if (part == Part.FOLDERS) LocalShelves.remembered(app.folders) else null
    // (a folder is there with all its songs, but a song that is here and on a server is one song in the other lists)
    val shelves = remember(songs, by) { by?.let { LocalShelves.folders(if (show == LocalLibrary.SHOW_ALL) st.songs else songs, it) }.orEmpty() }

    val head: LazyListScope.() -> Unit = {
        item(key = "title") {
            val facts = listOfNotNull(stringResource(R.string.pc_n_folders, scan.folders.size).takeIf { scan.folders.size > 1 }, stringResource(R.string.pc_n_albums, albums.size).takeIf { albums.isNotEmpty() },
                stringResource(R.string.n_tracks, songs.size).takeIf { songs.isNotEmpty() })
            PageTitle(stringResource(R.string.pc_music), facts.joinToString(" · ")) {
                // (with neither yet, both stand in the empty place under it)
                if (!some) return@PageTitle
                WordButton(stringResource(R.string.pc_folder_add), icon = BIcon.PLUS, main = true) { app.addFolder() }
                WordButton(stringResource(R.string.net_add), Modifier.padding(start = 8.dp), BIcon.PLUS) { app.shell.server = NEW }
                WordButton(stringResource(R.string.pc_read_again), Modifier.padding(start = 8.dp), enabled = scan.unread == null && servers.none { status[it.id]?.scanning == true }) {
                    if (scan.folders.isNotEmpty()) app.folders.reload()
                    for (s in servers) app.net.scan(s.id)
                }
            }
        }
        item(key = "folders") { Folders(app, scan, servers, status) }
        if (st.songs.isNotEmpty()) item(key = "parts") {
            Row(Modifier.fillMaxWidth().padding(start = (Sizes.EDGE - 6).dp, end = (Sizes.EDGE - 8).dp, top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Tabs(listOf(Part.ALBUMS to stringResource(R.string.lib_albums), Part.ARTISTS to stringResource(R.string.lib_artists), Part.SONGS to stringResource(R.string.songs), Part.FOLDERS to stringResource(R.string.lib_folders)), part) { part = it }
                Spacer(Modifier.weight(1f))
                if (part == Part.ALBUMS || part == Part.ARTISTS) Sort(sorted, part == Part.ALBUMS) { sorted = it }
            }
        }
        if (st.songs.isNotEmpty() && servers.isNotEmpty()) item(key = "where") {
            Row(Modifier.padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp, bottom = 16.dp).testTag(LocalPages.TAG_SHOW), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((k, name) in listOf(LocalLibrary.SHOW_ALL to R.string.net_show_all, LocalLibrary.SHOW_PHONE to R.string.net_show_phone, LocalLibrary.SHOW_NET to R.string.net_show_net)) Chip(stringResource(name), k == show) { m.localShow = k }
            }
        }
    }
    val none: LazyListScope.() -> Unit = {
        if (!some) item(key = "none") {
            Column(Modifier.padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp, top = 20.dp)) {
                Note(stringResource(R.string.pc_music_none), Modifier.widthIn(max = 520.dp))
                FlowRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { AddMusic(app) }
            }
        }
        // (what a server says of itself stands beside its name)
        else if (songs.isEmpty() && st.loaded && scan.unread == null) {
            val words = if (st.songs.isNotEmpty()) R.string.empty else if (servers.isEmpty()) R.string.pc_none_found else null
            if (words != null) item(key = "none") { Note(stringResource(words), Modifier.padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp, top = 20.dp)) }
        }
    }

    if (part == Part.SONGS && songs.isNotEmpty()) {
        val list = rememberLazyListState()
        val checks by m.checks.collectAsState()
        val tracks = remember(st.songs, show) { LocalLibrary.shown(st.songs, show) }
        val items = remember(tracks) { tracks.map(LocalLibrary::item) }
        val does = localDoes(a, tracks, null)
        val t = rememberLocalTable(m, items)
        val table = rememberTable(m, a, t, does, { it.item.id in checks }, list)
        TableFrame(rememberTableTop(table, stringResource(R.string.pc_music)), list, 0.dp, WASH) { t.count(this) { head(); songs(table) } }
        return
    }
    val list = rememberLazyListState()
    ScrollPage(list, WASH) {
        head()
        when (part) {
            Part.FOLDERS -> grid("folders", shelves, room, key = { it.kind }) { s, size ->
                CoverCard(s.name, stringResource(R.string.n_tracks, s.songs.size), s.songs.first().art.ifEmpty { null }, size, play = { a.playLocal(s.songs.map { it.trackId.value }, 0, s.kind, s.name) }) { m.open(Route.Listing(s.name, s.kind)) }
            }
            else -> grid(part.name, shown, room, key = { it.uri }) { x, size -> LocalCard(app, a, x, size, part == Part.ARTISTS) }
        }
        none()
    }
}

/** An album or an artist of this PC's: its ▶ plays its songs. */
@Composable
internal fun LocalCard(app: PcApp, a: BrowseActions, x: BrowseItem, size: Float, artist: Boolean) {
    val m = app.browse
    val line = listOf(x.subtitle.takeIf { !artist }.orEmpty(), if (x.count > 0) stringResource(R.string.n_tracks, x.count) else "").filter { it.isNotEmpty() }.joinToString(" · ")
    CoverCard(x.title, line, x.image, size, round = artist, menu = { m.menu.open(x) }, play = {
        val l = app.folders.tracksFor(x.uri).sortedBy(LocalLibrary::order)
        if (l.isNotEmpty()) a.playLocal(l.map { it.trackId.value }, 0, x.uri, x.title)
    }) { m.openItem(x, a) }
}

/** Each folder with its ✕ and what is going on in them; each server with how it is, a press on it opens its window. */
@Composable
private fun Folders(app: PcApp, scan: PcLibrary.Scan, servers: List<NetServer>, status: Map<String, NetMusic.Status>) {
    val look = LocalLook.current
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = Sizes.EDGE.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        for (f in scan.folders) Row(Modifier.height(28.dp).testTag(TAG_FOLDER).background(look.soft, SquircleShape).padding(start = 10.dp, end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.STORAGE, look.text2, Modifier.size(14.dp))
            Words(f, ink(12.5f, look.text), Modifier.padding(start = 6.dp, end = 2.dp).widthIn(max = 320.dp))
            IconButton(BIcon.CLOSE, stringResource(R.string.pc_folder_out), ink = look.text2, size = 9, box = 22) { app.folders.useFolders(scan.folders - f) }
        }
        for (s in servers) Row(Modifier.height(28.dp).testTag(TAG_SERVER).hit({ app.shell.server = s.id }, mark = Mark.BUTTON).background(look.soft, SquircleShape).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.GLOBE, look.text2, Modifier.size(14.dp))
            Words(s.label(), ink(12.5f, look.text), Modifier.padding(start = 6.dp).widthIn(max = 240.dp))
            statusText(status[s.id])?.let { Words(it, ink(12.5f, look.text2), Modifier.padding(start = 8.dp).widthIn(max = 280.dp)) }
        }
        val unread = scan.unread
        Words(if (unread == null) stringResource(R.string.pc_drop) else if (unread > 0) stringResource(R.string.pc_reading, unread) else stringResource(R.string.pc_looking), ink(Sizes.SMALL, look.text2), Modifier.padding(start = if (scan.folders.isEmpty()) 0.dp else 4.dp))
    }
}

/** How the covers stand: a menu under its name. */
@Composable
private fun Sort(now: Sorted, albums: Boolean, pick: (Sorted) -> Unit) {
    val look = LocalLook.current
    val menus = LocalMenus.current ?: return
    val all = Sorted.entries.filter { albums || it != Sorted.ARTIST }
    val names = all.map { stringResource(it.name_) }
    val at = if (now in all) now else Sorted.ADDED
    Row(Modifier.height(Sizes.CONTROL.dp).menuAnchor(SORT).hit({ menus.pop(all.mapIndexed { i, s -> MenuEntry(names[i], checked = s == at, checkable = true) { pick(s) } }, anchor = menus.anchor(SORT)) }, mark = Mark.TABLE).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(stringResource(at.name_), ink(12.5f, look.text2))
        Chevron(look.text2, Modifier.padding(start = 4.dp))
    }
}

private const val SORT = "pc_sort"
private const val WASH = 280
