package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.local.SongShelf
import com.oneuibook.siren.next.state.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * The phone's music by genre and by folder (3.16.0, docs/UNIFIED_GAPS_PLAN.md 1 item 3 and 3.3): two rows of 통합 모드's
 * explore, the library's list of folders, and a list of one's songs ([LocalListPage]).
 */
internal object LocalShelves {
    const val FOLDERS = LocalPages.KIND + "folders"
    private const val FOLDER = LocalPages.KIND + "folder|"
    private const val GENRE = LocalPages.KIND + "genre|"
    const val TAG_GENRES = "local_genres"
    const val TAG_FOLDERS = "local_folders"
    private const val ROW = 20

    /** One genre or folder: its [name], the [kind] its list opens as, its songs, newest first; [path]: where a folder is. */
    class Shelf(val name: String, val kind: String, val songs: List<LocalSong>, val path: String = "")

    fun isOne(kind: String) = kind.startsWith(FOLDER) || kind.startsWith(GENRE)

    private fun genreKey(name: String) = GENRE + name.trim().lowercase(Locale.ROOT)

    /** The genres of [songs], the one with the most of them first; one written "J-Pop" and "J-POP" is one. */
    fun genres(songs: List<LocalSong>, by: Map<String, SongShelf>): List<Shelf> =
        LocalLibrary.shown(songs).filter { by[it.trackId.value]?.genre?.isNotBlank() == true }.groupBy { genreKey(by.getValue(it.trackId.value).genre) }
            .map { (k, l) -> Shelf(by.getValue(l.first().trackId.value).genre.trim(), k, l) }.sortedByDescending { it.songs.size }

    /** The folders with songs in them (not in one inside it), by name. */
    fun folders(songs: List<LocalSong>, by: Map<String, SongShelf>): List<Shelf> {
        val col = java.text.Collator.getInstance()
        return LocalLibrary.shown(songs).filter { by[it.trackId.value]?.folder?.isNotEmpty() == true }.groupBy { by.getValue(it.trackId.value).folder }
            .map { (p, l) -> Shelf(p.substringAfterLast('/'), FOLDER + p, l, p) }.sortedWith { x, y -> col.compare(x.name, y.name) }
    }

    /** Those of [songs] in the genre or folder [kind]. */
    fun songs(songs: List<LocalSong>, by: Map<String, SongShelf>, kind: String): List<LocalSong> = songs.filter {
        val s = by[it.trackId.value] ?: return@filter false
        if (kind.startsWith(FOLDER)) s.folder == kind.removePrefix(FOLDER) else genreKey(s.genre) == kind
    }

    /** Every song's genre and folder; null: being read. */
    @Composable
    fun remembered(lib: LocalLibrary): Map<String, SongShelf>? {
        val st by lib.state.collectAsState()
        var v by remember { mutableStateOf(lib.shelvesNow()) }
        LaunchedEffect(st.songs) { if (st.loaded) v = withContext(Dispatchers.IO) { lib.shelves() } }
        return v
    }

    /** The library's list of folders: each one's name, where it is and how many songs, with the cover of the one added last. */
    @Composable
    fun Folders(m: BrowseModel, a: BrowseActions, r: Route.Listing, padding: PaddingValues) {
        val lib = m.local ?: return
        val st by lib.state.collectAsState()
        LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
        val by = remembered(lib)
        val all = remember(st.songs, by) { by?.let { folders(st.songs, it) } }
        val ctx = LocalContext.current
        PageFrame(r.title, padding, onBack = { m.back() }) {
            if (with(LocalPages) { blocked(m, st, a) }) return@PageFrame
            if (all == null) { item(key = "wait") { Skeleton.EntityRows(DETAIL_STANDINS) }; return@PageFrame }
            items(all, key = { it.kind }) { s -> EntityRow(card(s, s.path + " · " + ctx.getString(R.string.n_tracks, s.songs.size)), round = false) { open(m, s) } }
        }
    }

    private fun open(m: BrowseModel, s: Shelf) = m.open(Route.Listing(s.name, s.kind))

    private fun card(s: Shelf, line: String) = BrowseItem("lshelf", s.kind, s.kind, s.name, line, s.songs.first().art.ifEmpty { null })

    /** Explore's row of the phone's genres. */
    @Composable
    fun GenresRow(m: BrowseModel, title: Int, number: Int, genres: List<Shelf>, size: Dp) = Column(Modifier.testTag(TAG_GENRES)) {
        SectionTitle(stringResource(title), number, mark = Source.LOCAL)
        Rail(genres.take(ROW), size, key = { it.kind }) { i, s ->
            val (c1, c2) = YtmHome.tileColors(0L, i)
            GradientTile(s.name + "\n" + stringResource(R.string.n_tracks, s.songs.size), c1, c2, size) { open(m, s) }
        }
    }

    /** Explore's row of the phone's folders, the ones with the newest songs first. */
    @Composable
    fun FoldersRow(m: BrowseModel, title: Int, number: Int, folders: List<Shelf>, size: Dp) = Column(Modifier.testTag(TAG_FOLDERS)) {
        SectionTitle(stringResource(title), number, mark = Source.LOCAL)
        val newest = remember(folders) { folders.sortedByDescending { f -> f.songs.maxOf { it.added } }.take(ROW) }
        Rail(newest, size, key = { it.kind }) { _, s -> CoverCard(card(s, stringResource(R.string.n_tracks, s.songs.size)), size, null, null) { open(m, s) } }
    }
}
