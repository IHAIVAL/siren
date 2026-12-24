package com.oneuibook.siren.next.desktop.screens.pc

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import com.oneuibook.siren.next.local.LocalLibrary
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
 * The songs in the user's folders: the folders themselves in plain sight with the button that adds one, then what was found in them
 * as albums, artists, songs or folder by folder.
 */
@Composable
internal fun ThisPcScreen(app: PcApp, a: BrowseActions, w: Float) {
    val m = app.browse
    val st by app.folders.state.collectAsState()
    val scan by app.folders.scan.collectAsState()
    LaunchedEffect(Unit) { if (!st.loaded) app.folders.load() }
    var part by rememberSaveable { mutableStateOf(Part.ALBUMS) }
    var sorted by rememberSaveable { mutableStateOf(Sorted.ADDED) }
    val room = w - 2 * Sizes.EDGE
    val songs = st.songs
    val albums = remember(songs) { LocalPages.groups(songs, true) }
    val shown = remember(songs, albums, part, sorted) {
        val l = if (part == Part.ALBUMS) albums else if (part == Part.ARTISTS) LocalPages.groups(songs, false) else emptyList()
        val col = Collator.getInstance()
        when (sorted) { Sorted.ADDED -> l; Sorted.NAME -> l.sortedWith { x, y -> col.compare(x.title, y.title) }; Sorted.ARTIST -> l.sortedWith { x, y -> col.compare(x.subtitle, y.subtitle) } }
    }
    val by = if (part == Part.FOLDERS) LocalShelves.remembered(app.folders) else null
    val shelves = remember(songs, by) { by?.let { LocalShelves.folders(songs, it) }.orEmpty() }

    val head: LazyListScope.() -> Unit = {
        item(key = "title") {
            val facts = listOfNotNull(stringResource(R.string.pc_n_folders, scan.folders.size).takeIf { scan.folders.isNotEmpty() }, stringResource(R.string.pc_n_albums, albums.size).takeIf { albums.isNotEmpty() },
                stringResource(R.string.n_tracks, songs.size).takeIf { songs.isNotEmpty() })
            PageTitle(stringResource(R.string.pc_music), facts.joinToString(" · ")) {
                WordButton(stringResource(R.string.pc_folder_add), icon = BIcon.PLUS, main = true) { app.addFolder() }
                if (scan.folders.isNotEmpty()) WordButton(stringResource(R.string.pc_read_again), Modifier.padding(start = 8.dp), enabled = scan.unread == null) { app.folders.reload() }
            }
        }
        item(key = "folders") { Folders(app, scan) }
        if (songs.isNotEmpty()) item(key = "parts") {
            Row(Modifier.fillMaxWidth().padding(start = (Sizes.EDGE - 6).dp, end = (Sizes.EDGE - 8).dp, top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Tabs(listOf(Part.ALBUMS to stringResource(R.string.lib_albums), Part.ARTISTS to stringResource(R.string.lib_artists), Part.SONGS to stringResource(R.string.songs), Part.FOLDERS to stringResource(R.string.lib_folders)), part) { part = it }
                Spacer(Modifier.weight(1f))
                if (part == Part.ALBUMS || part == Part.ARTISTS) Sort(sorted, part == Part.ALBUMS) { sorted = it }
            }
        }
    }
    val none: LazyListScope.() -> Unit = {
        if (songs.isEmpty() && st.loaded && scan.unread == null) item(key = "none") {
            Note(stringResource(if (scan.folders.isEmpty()) R.string.pc_folders_note else R.string.pc_none_found), Modifier.padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp, top = 20.dp))
        }
    }

    if (part == Part.SONGS && songs.isNotEmpty()) {
        val list = rememberLazyListState()
        val checks by m.checks.collectAsState()
        val tracks = remember(songs) { LocalLibrary.shown(songs) }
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

/** Each folder with its ✕, and what is going on in them. */
@Composable
private fun Folders(app: PcApp, scan: PcLibrary.Scan) {
    val look = LocalLook.current
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = Sizes.EDGE.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        for (f in scan.folders) Row(Modifier.height(28.dp).testTag(TAG_FOLDER).background(look.soft, SquircleShape).padding(start = 10.dp, end = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.STORAGE, look.text2, Modifier.size(14.dp))
            Words(f, ink(12.5f, look.text), Modifier.padding(start = 6.dp, end = 2.dp).widthIn(max = 320.dp))
            IconButton(BIcon.CLOSE, stringResource(R.string.pc_folder_out), ink = look.text2, size = 9, box = 22) { app.folders.useFolders(scan.folders - f) }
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
