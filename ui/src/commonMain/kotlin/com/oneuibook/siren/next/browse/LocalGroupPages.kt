package com.oneuibook.siren.next.browse

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.keep.ArtistKeep
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.SongInfoLoad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * An album's and an artist's page of the phone's own music (3.16.0, UNIFIED_GAPS_PLAN 1 item 6 and 2.4): the heads the
 * services' pages have, over the songs as the old LocalListPage listed them. The album's words and moving cover are looked
 * for by its names, as a Spotify album's are; the artist's photo and words are the same artist's on YouTube Music.
 */

/** The songs of [group] in the library as it stands, in [sort]. */
@Composable
private fun rememberTracks(m: BrowseModel, st: LocalLibrary.State, group: BrowseItem, sort: String): List<LocalSong> {
    val lib = m.local
    val net = com.oneuibook.siren.next.settings.netMusic()
    PageEffect(Unit) { if (!st.loaded) lib?.load(); net?.check() }
    return remember(st.songs, group.uri, sort) { LocalLibrary.sorted(st.songs.filter { it.albumKey == group.uri || it.artistKey == group.uri && !it.twin }, sort) }
}

/** The device has nothing of [group]: why (its songs still read, not allowed, gone). */
@Composable
private fun NoSongs(m: BrowseModel, a: BrowseActions, st: LocalLibrary.State, group: BrowseItem, padding: PaddingValues) =
    PageFrame(group.title, padding, onBack = { m.back() }) { with(LocalPages) { blocked(m, st, a) } }

/**
 * An album of the phone's: the head of every album's page, the sorts as chips with its cover changed or put back, the
 * songs; in track order each one's number is before its cover, and a heading before each disc.
 */
@Composable
internal fun LocalAlbumPage(m: BrowseModel, a: BrowseActions, group: BrowseItem, padding: PaddingValues) {
    val st by (m.local ?: return).state.collectAsState()
    val checks by m.checks.collectAsState()
    val sort = rememberLocalSort(m, ALBUM_SORT)
    val table = tabled()
    val tracks = rememberTracks(m, st, group, if (table) ALBUM_SORT.first else sort.value)
    if (tracks.isEmpty()) { NoSongs(m, a, st, group, padding); return }
    // (named by its first song, whatever the songs are sorted by; opened from a song's menu it comes with its name alone)
    val item = remember(st.songs, group.uri) { LocalLibrary.groupItem(group.uri, st.songs.filter { it.albumKey == group.uri }, true) }
    val items = remember(tracks) { tracks.map(LocalLibrary::item) }
    val play = localPlay(a, tracks, item)
    val clip = albumClip(item)
    val notes = albumNotes(item)
    val meta = albumLine(m.local, tracks)
    var whole by remember { mutableStateOf(false) }
    val first = tracks.first()
    val numbers = sort.value == "track"
    // (several discs, merged "Disc 1 / Disc 2" albums or disc tags: a heading before each)
    val discs = remember(tracks) { Discs(tracks.map { it.disc }) }
    val onArtist: (() -> Unit)? = if (first.artist.isEmpty()) null else ({ m.open(Route.Detail(LocalLibrary.groupItem(first.artistKey, listOf(first), false))) })
    if (table) {
        var menu by remember { mutableStateOf(false) }
        val covers = albumCovers(m, item, tracks)
        val ctx = LocalContext.current
        val give = givable(ctx, items)
        LocalAlbumTable(m, a, item, padding, tracks, items, checks, meta, clip, notes, { whole = true }, onArtist) { menu = true }
        if (menu) OverBars(m, "local_album") {
            MenuSheet("local_album:" + item.uri, item.title, item.subtitle, item.image, buildList {
                add(MenuEntry(stringResource(R.string.play_next), BIcon.PLAYLIST_GO) { m.menu.enqueueAll(a, items, true) })
                add(MenuEntry(stringResource(R.string.add_to_queue), BIcon.LIST) { m.menu.enqueueAll(a, items, false) })
                if (m.playlists != null) add(MenuEntry(stringResource(R.string.upl_add_all), BIcon.PLUS) { m.menu.sharing = SharePick(items, item.title, item.image) })
                if (notes != null) add(MenuEntry(stringResource(R.string.album_notes_source), BIcon.INFO) { whole = true })
                if (give.isNotEmpty()) add(giveEntry(ctx, m.menu, give, item.title, item.image))
                for ((label, does) in covers) add(MenuEntry(stringResource(label), BIcon.ALBUM, run = does))
            }) { menu = false }
        }
    } else CoverPageFrame(m, AlbumHead.Words(item.title, item.subtitle, meta, item.bigImage ?: item.image, { play(null, false) }, { play(null, true) }, clip = clip,
        notes = notes, onNotes = { whole = true },
        onArtist = onArtist),
        padding, {}, tag = LocalPages.TAG_LIST) { form ->
        places(m, a, item, items, lean = form.lean, modifier = form.item)
        item(key = "sorts") { AlbumChips(m, item, tracks, sort) }
        itemsIndexed(items, key = { _, it -> it.id }) { i, it ->
            Column {
                val t = tracks[i]
                if (numbers && discs.starts(i)) DiscHead(t.disc, i == 0)
                TrackRow(it, it.id in checks, { play(i, false) }, lead = if (numbers) (if (t.trackNo > 0) t.trackNo.toString() else "–") else null, cols = songCols(form, album = false))
            }
        }
        item(key = "count") { Box(form.item) { Caption(stringResource(R.string.n_tracks, tracks.size) + " · " + stringResource(R.string.n_minutes, tracks.sumOf { it.durationMs } / 60000)) } }
    }
    if (whole && notes != null) AlbumNotesView.Whole(m, item.uri, item.title, item.image, notes) { whole = false }
}

/** The [discs] of an album's songs, in its order: with several, each is headed ([DiscHead]). */
internal class Discs(private val discs: List<Int>) {
    private val several = discs.distinct().size > 1
    fun starts(i: Int) = several && (i == 0 || discs[i - 1] != discs[i])
}

@Composable
internal fun discName(disc: Int) = if (disc > 0) stringResource(R.string.disc_n, disc) else stringResource(R.string.disc_other)

/** The heading of a disc, over its first song; [pad]: how far in the page's rows start. */
@Composable
internal fun DiscHead(disc: Int, first: Boolean, pad: Float = TRACK_PAD) = BasicText(discName(disc),
    Modifier.fillMaxWidth().padding(start = pad.dp, top = if (first) 6.dp else 18.dp, end = pad.dp, bottom = 6.dp),
    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = LocalLook.current.text2))

@Composable
private fun app(): SirenApp? = LocalContext.current.applicationContext as? SirenApp

/** The album's moving cover: the user's own first, else Apple's, asked for by its names. */
@Composable
private fun albumClip(item: BrowseItem): Clip? {
    val app = app() ?: return null
    val page = LocalPages.pageUri(item, item.subtitle)
    if (item.subtitle.isNotBlank() && item.title.isNotBlank()) PageEffect(page) { app.followAlbumPage(page, item.subtitle, item.title, true) }
    val pages by app.motion.pages.collectAsState()
    val changes by app.myMotion.changes.collectAsState()
    val mine = remember(changes, page) { app.myMotion.albumClip(item.subtitle, item.title)?.takeIf { it.onCover } }
    return mine ?: pages[MotionStore.pageKey(page)]
}

/** Apple Music's words of the album, asked for with [albumClip]. */
@Composable
private fun albumNotes(item: BrowseItem): AppleMotion.Notes? {
    val ready by (app() ?: return null).notes.ready.collectAsState()
    return ready[MotionStore.pageKey(LocalPages.pageUri(item, item.subtitle))]
}

/** "J-Pop · 2023 · FLAC · 412.0 MB", what of it the files say. */
@Composable
private fun albumLine(lib: LocalLibrary?, tracks: List<LocalSong>): String {
    val ids = remember(tracks) { tracks.mapTo(HashSet()) { it.trackId } }
    val line by produceState("", ids) {
        val files = withContext(Dispatchers.IO) { tracks.mapNotNull { runCatching { lib?.fileOf(it) }.getOrNull() } }
        val bytes = files.sumOf { it.bytes }
        value = (listOf(AlbumHead.meta(files.firstOrNull { it.genre.isNotBlank() }?.genre, files.maxOfOrNull { it.year }?.toString().orEmpty())) +
            files.map { it.format }.distinct() + (if (bytes > 0) SongInfoLoad.size(bytes) else "")).filter { it.isNotEmpty() }.joinToString(" · ")
    }
    return line
}

/** The album's chips: a server's songs kept on the phone, the sorts, its cover changed or put back. */
@Composable
private fun AlbumChips(m: BrowseModel, item: BrowseItem, tracks: List<LocalSong>, sort: MutableState<String>) {
    val covers = albumCovers(m, item, tracks)
    val ctx = LocalContext.current
    val give = givable(ctx, remember(tracks) { tracks.map(LocalLibrary::item) })
    LocalChips(ALBUM_SORT, sort, tracks.mapNotNull { it.server }) {
        if (give.isNotEmpty()) item { giveEntry(ctx, m.menu, give, item.title, item.image).let { Chip(it.title, false, it.run) } }
        for ((label, does) in covers) item { Chip(stringResource(label), false, does) }
    }
}

/** What can be done with the album's cover: changed, and put back once it was. */
@Composable
private fun albumCovers(m: BrowseModel, item: BrowseItem, tracks: List<LocalSong>): List<Pair<Int, () -> Unit>> {
    val lib = m.local ?: return emptyList()
    val app = app()
    val first = tracks.first()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) lib.setCover(item.uri, uri.toString()) }
    return buildList {
        // (3.6.0 item 3: one way to an album's cover, "커버 편집" as the player's ⋮ opens it; an old "커버 변경" cover still
        // shows, and "원래 커버로" takes both off)
        add(R.string.cover_set to {
            if (app != null) app.myMotionAsk = MyMotionAsk(null, first.artist, first.albumGroup ?: first.album, first.art.ifEmpty { null }, item.uri)
            else runCatching { pick.launch(arrayOf("image/*")) }
        })
        // (the songs' picture key changes with the cover, so this is read again when it does)
        if (first.art.startsWith("file://")) add(R.string.cover_reset to {
            lib.clearCover(item.uri)
            if (app != null) m.ui.launch(Dispatchers.IO) { app.myMotion.unbindAlbum(first.artist, first.albumGroup ?: first.album, item.uri) }
        })
    }
}

/**
 * An artist of the phone's: the photo, listeners and words of the same artist on YouTube Music (an album's cover until
 * they come, or without them) over the songs here.
 */
@Composable
internal fun LocalArtistPage(m: BrowseModel, a: BrowseActions, group: BrowseItem, padding: PaddingValues) {
    val st by (m.local ?: return).state.collectAsState()
    val checks by m.checks.collectAsState()
    val sort = rememberLocalSort(m, LIST_SORT)
    val table = tabled()
    val tracks = rememberTracks(m, st, group, if (table) LIST_SORT.first else sort.value)
    if (tracks.isEmpty()) { NoSongs(m, a, st, group, padding); return }
    val item = remember(st.songs, group.uri) { LocalLibrary.groupItem(group.uri, st.songs.filter { it.artistKey == group.uri && !it.twin }, false) }
    val items = remember(tracks) { tracks.map(LocalLibrary::item) }
    val play = localPlay(a, tracks, item)
    val there = rememberOnYtm(m, item, items)
    val about = remember(there) { there?.let { YtmPages.aboutJson(it.about, it.heard) } }
    val state = rememberLazyListState()
    val edge = (280.dp + coverLead()).let { with(LocalDensity.current) { it.toPx() } }
    val past by remember(state, edge) { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > edge } }
    @Composable fun hero(play: () -> Unit, shuffle: () -> Unit) = ArtistHero(item.title, there?.head?.let { it.bigImage ?: it.image } ?: item.bigImage, null, null, past, play, shuffle,
        scrolled = { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else 0f })
    if (table) {
        val t = rememberLocalTable(m, items)
        val does = localDoes(a, tracks, item)
        val net = com.oneuibook.siren.next.settings.netMusic()
        TablePage(m, a, item.title, padding, t, does, { it.item.id in checks }, list = state, washed = false,
            before = { places(m, a, item, items, centred = true); item(key = "find") { FindRow(t, net, tracks.mapNotNull { it.server }) } },
            after = { if (about != null) item(key = "about") { ArtistAbout(about) } }) { hero({ t.playAll(does) }, { t.shuffle(does) }) }
        return
    }
    PageFrame(item.title, padding, onBack = { m.back() }, state = state, fullBleed = true) {
        item(key = "hero") { hero({ play(null, false) }, { play(null, true) }) }
        places(m, a, item, items, centred = true)
        item(key = "sorts") { Box(Modifier.testTag(LocalPages.TAG_LIST)) { LocalChips(LIST_SORT, sort, tracks.mapNotNull { it.server }) } }
        itemsIndexed(items, key = { _, it -> it.id }) { i, it -> TrackRow(it, it.id in checks, { play(i, false) }) }
        if (about != null) item(key = "about") { ArtistAbout(about) }
    }
}

/**
 * The page of [artist], of whom the phone has [songs], on YouTube Music: found once by those songs (as the page's chips
 * find it) unless Settings keep YouTube Music out of the phone's songs ([Looks.infoYtm]); null: not there, or not yet.
 */
@Composable
private fun rememberOnYtm(m: BrowseModel, artist: BrowseItem, songs: List<BrowseItem>): YtmPages.Page? {
    val ctx = LocalContext.current
    val places = remember(m) { UnifiedPlaces(m, ArtistKeep.of(ctx)) }
    val on = Looks.infoYtm && artist.title.isNotBlank()
    var there by remember(artist.uri) { mutableStateOf<BrowseItem?>(null) }
    PageEffect(artist.uri, on) {
        val got = if (!on) null else withContext(Dispatchers.IO) {
            runCatching { places.known(artist)[Source.YTM] ?: if (places.missing(artist, Source.YTM)) null else places.find(artist, songs, Source.YTM) }.getOrNull()
        }
        whenLanded { there = got }
    }
    return there?.let { (rememberYtmPage(it) as? Loaded.Ok)?.value }
}
