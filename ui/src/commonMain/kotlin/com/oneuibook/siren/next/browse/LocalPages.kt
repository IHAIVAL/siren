package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import java.util.Calendar
import kotlin.math.min

/**
 * 내 기기 음악's pages (old Pages.localHome, LocalListPage, LocalGroupsPage, localSearch and the local halves of the
 * library and explore pages): the songs MediaStore lists, their albums and artists. Shown in place of Spotify's pages
 * while the account popup's source is [com.oneuibook.siren.next.state.Source.LOCAL].
 */
object LocalPages {
    /** [Route.Listing] kinds of the on-device lists. */
    const val KIND = "local:"
    const val SONGS = "local:songs"
    const val ALBUMS = "local:albums"
    const val ARTISTS = "local:artists"

    const val TAG_HOME = "local_home"
    const val TAG_LIST = "local_list"

    /** The first page a tab has in this source; null: the tab is the same for every source (search, recap, settings). */
    fun root(tab: Tab): String? = when (tab) {
        Tab.HOME -> "home"
        Tab.EXPLORE -> "explore"
        Tab.LIBRARY -> "library"
        Tab.SONGS -> SONGS
        Tab.ALBUMS -> ALBUMS
        Tab.ARTISTS -> ARTISTS
        else -> null
    }

    @Composable
    fun Root(m: BrowseModel, a: BrowseActions, tab: Tab, padding: PaddingValues) {
        when (val r = root(tab)) {
            "home" -> Home(m, a, padding)
            "explore" -> Explore(m, a, padding)
            "library" -> Library(m, a, padding)
            null -> {}
            else -> Listing(m, a, Route.Listing(stringResource(titleOf(r)), r), padding, root = true)
        }
    }

    private fun titleOf(kind: String) = when (kind) { ALBUMS -> R.string.lib_albums; ARTISTS -> R.string.lib_artists; else -> R.string.all_songs }

    /** Every song, or the albums or the artists as rows (old LocalListPage with no group / LocalGroupsPage). */
    @Composable
    fun Listing(m: BrowseModel, a: BrowseActions, r: Route.Listing, padding: PaddingValues, root: Boolean) {
        if (r.kind == SONGS) { LocalListPage(m, a, null, padding, root, r.title); return }
        if (r.kind == LocalShelves.FOLDERS) { LocalShelves.Folders(m, a, r, padding); return }
        if (LocalShelves.isOne(r.kind)) { LocalListPage(m, a, null, padding, root, r.title, r.kind); return }
        val lib = m.local ?: return
        val st by lib.state.collectAsState()
        PageEffect(Unit) { if (!st.loaded) lib.load() }
        val album = r.kind == ALBUMS
        val show = showing(m)
        val groups = remember(st.songs, album, show) { groups(st.songs, album, show) }
        PageFrame(r.title, padding, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null) {
            if (blocked(m, st, a)) return@PageFrame
            showChips(m, show)
            itemsIndexed(groups, key = { _, it -> it.uri }) { _, it -> EntityRow(it, round = !album) { m.openItem(it, a) } }
        }
    }

    /** The albums (or artists) as items, the one with the newest song first (old localGroups). */
    fun groups(songs: List<LocalSong>, album: Boolean, show: String = LocalLibrary.SHOW_ALL): List<BrowseItem> {
        val all = show == LocalLibrary.SHOW_ALL
        // (an album is there with all its songs, but for a server's whose every song is on the phone too)
        return LocalLibrary.group(if (all && album) songs else LocalLibrary.shown(songs, show), album)
            .filter { (_, l) -> !all || l.any { !it.twin } }.map { (k, l) -> LocalLibrary.groupItem(k, l, album) }
    }

    /** Whether the user has a music server (the lists then offer to show its songs only). */
    @Composable
    fun hasNet(): Boolean {
        val net = com.oneuibook.siren.next.settings.netMusic() ?: return false
        val st by net.status.collectAsState()
        return remember(st) { net.sources.list().isNotEmpty() }
    }

    /** Which songs the lists show now: the filter's choice, all of them without a server. */
    @Composable
    fun showing(m: BrowseModel): String = if (hasNet()) m.localShow else LocalLibrary.SHOW_ALL

    const val TAG_SHOW = "local_show"

    /** 전체 · 이 기기 · 네트워크 (plan 10): over the lists of every song, album and artist, once there is a server. */
    fun LazyListScope.showChips(m: BrowseModel, show: String) = item(key = "show") {
        if (hasNet()) LazyRow(Modifier.testTag(TAG_SHOW), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((k, label) in listOf(LocalLibrary.SHOW_ALL to R.string.net_show_all, LocalLibrary.SHOW_PHONE to R.string.net_show_phone, LocalLibrary.SHOW_NET to R.string.net_show_net))
                item(key = k) { Chip(stringResource(label), k == show) { m.localShow = k } }
        }
    }

    /**
     * What an album's moving cover and words are asked for by ([com.oneuibook.siren.next.SirenApp.followAlbumPage]): its uri;
     * the names of one of the phone's, whose keys change when the phone numbers its files anew.
     */
    fun pageUri(it: BrowseItem, artist: String): String =
        if (it.type == LocalLibrary.TYPE_ALBUM) com.oneuibook.siren.next.art.MotionStore.localAlbum(artist, it.title) else it.uri

    /** The greeting for [hour] of the day (old localHome: morning from 5, afternoon from 12, evening from 18). */
    fun greeting(hour: Int): Int = if (hour in 5..11) R.string.greet_morning else if (hour in 12..17) R.string.greet_afternoon else R.string.greet_evening

    /**
     * Home (old localHome): the greeting, the ten albums added last as posters, the albums (40: the full lists are in the
     * library, thousands of cards made the home screen hang), the songs in columns (30; a tap plays from every song),
     * the artists (40).
     */
    @Composable
    private fun Home(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
        val lib = m.local ?: return
        val st by lib.state.collectAsState()
        PageEffect(Unit) { if (!st.loaded) lib.load() }
        val win = rememberWin()
        val railSq = rememberRailDp()
        val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
        // (without what the user keeps off home; its rows are whole lists of the phone's, which lose nothing to each other)
        val hidden = m.homeHides.all
        fun kept(l: List<BrowseItem>) = if (hidden.isEmpty()) l else l.filterNot { x -> hidden.any { it.takes(x) } }
        val albums = remember(st.songs, hidden) { kept(groups(st.songs, true)) }
        val artists = remember(st.songs, hidden) { kept(groups(st.songs, false)) }
        val songs = remember(st.songs, hidden) { kept(LocalLibrary.shown(st.songs).map(LocalLibrary::item)) }
        val one = remember { HomeRowAt(HomeSift(), "device", emptyList(), whole = true, most = null) }
        PageFrame(stringResource(R.string.tab_home), padding, avatar = { AccountButton(m) }, onSearch = { m.select(Tab.SEARCH) }, onRefresh = { lib.reload() }) {
            if (blocked(m, st, a)) return@PageFrame
            item(key = "greet") { SectionTitle(stringResource(greeting(hour)), modifier = Modifier.testTag(TAG_HOME)) }
            item(key = "posters") {
                val w = posterW(win)
                InHomeRow(m, one) { Rail(albums.take(10), w.dp, key = { it.uri }) { _, it -> PosterCard(it, w.dp, win.cover, stringResource(R.string.recently_added)) { m.openItem(it, a) } } }
            }
            item(key = "albumsHead") { SectionTitle(stringResource(R.string.lib_albums)) }
            item(key = "albums") {
                val sq = railSq
                // (2.5.1 A-4, Cider fold since 2.8.x: the cards fold in at the right edge, see [Rail])
                InHomeRow(m, one) { Rail(albums.take(40), sq, key = { it.uri }, scaled = true) { _, it -> SquareCard(it, sq) { m.openItem(it, a) } } }
            }
            item(key = "songsHead") { SectionTitle(stringResource(R.string.all_songs)) }
            item(key = "songs") { InHomeRow(m, one) { TrackColumns(songs.take(30), { false }) { i -> a.playLocal(songs.map { it.id }, i) } } }
            item(key = "artistsHead") { SectionTitle(stringResource(R.string.lib_artists)) }
            item(key = "artists") {
                val sq = railSq
                InHomeRow(m, one) { Rail(artists.take(40), sq, key = { it.uri }) { _, it -> ArtistCard(it, sq) { m.openItem(it, a) } } }
            }
        }
    }

    /** A poster's width, dp (old Widgets.posterW: about two and a half in view on a phone). */
    fun posterW(win: Win): Float {
        val ratio = if (win.cover) 0.42f else if (win.desktop) 0.27f else 0.46f
        val cap = if (win.desktop) 200f else 240f
        return min(win.h * 0.40f / 1.33f, min(cap, min(win.w, 760f) * ratio))
    }

    /** Library (old LibraryPage in local mode): the recap, every song, the albums, the artists, then how many songs. */
    @Composable
    private fun Library(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
        val lib = m.local ?: return
        val st by lib.state.collectAsState()
        PageEffect(Unit) { if (!st.loaded) lib.load() }
        val ctx = LocalContext.current
        fun open(kind: String) = m.open(Route.Listing(ctx.getString(titleOf(kind)), kind))
        PageFrame(stringResource(R.string.tab_library), padding, avatar = { AccountButton(m) }) {
            item(key = "rows") {
                Group(null) {
                    GroupRow(stringResource(R.string.recap_local), BIcon.RECAP, onClick = { m.open(Route.Recap(true)) })
                    SharedRow(m)
                    GroupRow(stringResource(R.string.all_songs), BIcon.NOTE, onClick = { open(SONGS) })
                    GroupRow(stringResource(R.string.lib_albums), BIcon.ALBUM, onClick = { open(ALBUMS) })
                    GroupRow(stringResource(R.string.lib_artists), BIcon.ARTIST, onClick = { open(ARTISTS) })
                }
            }
            item(key = "scan") { ScanLine() }
            if (blocked(m, st, a)) return@PageFrame
            item(key = "count") { Caption(stringResource(R.string.n_tracks, remember(st.songs) { LocalLibrary.shown(st.songs).size })) }
            // (the servers' songs show without it; the phone's own do not)
            if (!st.permitted) item(key = "local_perm") { MessageCard(BIcon.NOTE, stringResource(R.string.local_permission), stringResource(R.string.allow), a::askLocalPermission) }
        }
    }

    /**
     * Explore: five songs and a row of albums picked at random, again with the chip. (The old local explore page drew
     * them as its hero and grid; here they are Next's rows.)
     */
    @Composable
    internal fun Explore(m: BrowseModel, a: BrowseActions, padding: PaddingValues, head: ExploreHead? = null) {
        val lib = m.local ?: return
        val st by lib.state.collectAsState()
        PageEffect(Unit) { if (!st.loaded) lib.load() }
        val win = rememberWin()
        val railSq = rememberRailDp()
        var salt by rememberSaveable { mutableIntStateOf(0) }
        val songs = remember(st.songs, salt) { LocalLibrary.shown(st.songs).shuffled().take(5).map(LocalLibrary::item) }
        val albums = remember(st.songs, salt) { groups(st.songs, true).shuffled().take(12) }
        PageFrame(stringResource(R.string.tab_explore), padding, avatar = { AccountButton(m) }) {
            if (head != null) item(key = "head") { head(if (songs.isNotEmpty()) ({ salt++ }) else null) }
            if (blocked(m, st, a)) return@PageFrame
            if (head == null) item(key = "refresh") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp), horizontalArrangement = Arrangement.End) {
                    RefreshChip { salt++ }
                }
            }
            item(key = "songsHead") { SectionTitle(stringResource(R.string.exp_fresh_tracks), 1) }
            item(key = "songs") { val checks by m.checks.collectAsState(); TrackCard(songs, checks) { i -> a.playLocal(songs.map { it.id }, i) } }
            item(key = "albumsHead") { SectionTitle(stringResource(R.string.exp_discover_albums), 2) }
            item(key = "albums") {
                val sq = railSq
                Rail(albums, sq, key = { it.uri }) { _, it -> SquareCard(it, sq) { m.openItem(it, a) } }
            }
        }
    }

    /**
     * Nothing to list yet (old localBlocked): the card asking for the permission, the wait while the files are read, or
     * the note that none were found. True when one of them was put. A music server's songs show whatever became of the
     * phone's own.
     */
    fun LazyListScope.blocked(m: BrowseModel, st: LocalLibrary.State, a: BrowseActions): Boolean {
        when {
            st.songs.any { it.server != null } -> return false
            !st.permitted -> item(key = "local_perm") {
                MessageCard(BIcon.NOTE, stringResource(R.string.local_permission), stringResource(R.string.allow), a::askLocalPermission)
            }
            !st.loaded -> item(key = "local_wait") { Skeleton.TrackRows(DETAIL_STANDINS) }
            st.songs.isEmpty() -> item(key = "local_none") {
                MessageCard(BIcon.NOTE, stringResource(R.string.local_empty), stringResource(R.string.net_add_folder)) { m.open(Route.Settings("net")) }
            }
            else -> return false
        }
        return true
    }

    /** What the servers' scans are doing, while one runs: "거실 PC: 태그 읽는 중… 300곡 중 120". */
    @Composable
    fun ScanLine() {
        val net = com.oneuibook.siren.next.settings.netMusic() ?: return
        val st by net.status.collectAsState()
        for (s in remember(st) { net.sources.list() }) st[s.id]?.takeIf { it.scanning }?.let {
            Caption(s.label() + ": " + com.oneuibook.siren.next.settings.statusText(it).orEmpty())
        }
    }
}

/**
 * Every song of the device's ([group] null): play and shuffle, the sorts as chips, the rows (old LocalListPage). An album
 * and an artist have pages of their own ([LocalAlbumPage], [LocalArtistPage]).
 */
@Composable
fun LocalListPage(m: BrowseModel, a: BrowseActions, group: BrowseItem?, padding: PaddingValues, root: Boolean = false, title: String = group?.title.orEmpty(),
                  /** The songs of one genre or folder ([LocalShelves]) instead of every song. */
                  shelf: String? = null) {
    if (group != null) { if (LocalLibrary.isAlbumKey(group.uri)) LocalAlbumPage(m, a, group, padding) else LocalArtistPage(m, a, group, padding); return }
    val lib = m.local ?: return
    val st by lib.state.collectAsState()
    val checks by m.checks.collectAsState()
    val net = com.oneuibook.siren.next.settings.netMusic()
    PageEffect(Unit) { if (!st.loaded) lib.load(); net?.check() }
    val sort = rememberLocalSort(m, LIST_SORT)
    // (a table sorts by its columns' names)
    val table = tabled()
    val order = if (table) LIST_SORT.first else sort.value
    val show = LocalPages.showing(m)
    val shelves = if (shelf == null) null else LocalShelves.remembered(lib)
    val tracks = remember(st.songs, order, show, shelves) {
        LocalLibrary.sorted(LocalLibrary.shown(if (shelf == null) st.songs else LocalShelves.songs(st.songs, shelves.orEmpty(), shelf), show), order)
    }
    val items = remember(tracks) { tracks.map(LocalLibrary::item) }
    if (table) {
        ListTable(m, a, title, stringResource(R.string.source_local), BIcon.NOTE, padding, rememberLocalTable(m, items), localDoes(a, tracks, null, title.takeIf { shelf != null }), { it.item.id in checks },
            before = { if (st.songs.isNotEmpty()) with(LocalPages) { showChips(m, show) } },
            after = {
                if (with(LocalPages) { blocked(m, st, a) }) return@ListTable
                if (shelf != null && shelves == null) item(key = "wait") { Skeleton.TableRows(DETAIL_STANDINS, TableCols.side(pageW())) }
                else if (items.isEmpty()) item(key = "empty") { Caption(stringResource(R.string.empty)) }
            })
        return
    }
    val play = localPlay(a, tracks, null, title.takeIf { shelf != null })
    PageFrame(title, padding, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null) {
        if (with(LocalPages) { blocked(m, st, a) }) return@PageFrame
        if (shelf != null && shelves == null) { item(key = "wait") { Skeleton.TrackRows(DETAIL_STANDINS) }; return@PageFrame }
        with(LocalPages) { showChips(m, show) }
        item(key = "buttons") {
            Row(Modifier.fillMaxWidth().splitWidth(LocalSplitMove.current).testTag(LocalPages.TAG_LIST).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
                PillButton(BIcon.PLAY_SMALL, stringResource(R.string.play), true, Modifier.weight(1f).height(48.dp)) { play(null, false) }
                Spacer(Modifier.width(12.dp))
                PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(48.dp)) { play(null, true) }
            }
        }
        item(key = "sorts") { LocalChips(LIST_SORT, sort, emptyList()) }
        itemsIndexed(items, key = { _, it -> it.id }) { i, it -> TrackRow(it, it.id in checks, { play(i, false) }) }
    }
}

/** The sorts of a list, and where the one picked is kept. */
internal class LocalSort(val key: String, val first: String, val options: List<Pair<String, Int>>)

internal val LIST_SORT = LocalSort("lsort_list", "added", listOf("added" to R.string.sort_added, "title" to R.string.sort_title, "artist" to R.string.sort_artist, "duration" to R.string.sort_duration))
internal val ALBUM_SORT = LocalSort("lsort_album", "track", listOf("track" to R.string.sort_track, "title" to R.string.sort_title, "added" to R.string.sort_added, "duration" to R.string.sort_duration))

@Composable
internal fun rememberLocalSort(m: BrowseModel, of: LocalSort): MutableState<String> {
    val state = remember(of) { mutableStateOf(m.prefs.getString(of.key, null) ?: of.first) }
    LaunchedEffect(state.value) { if (m.prefs.getString(of.key, null) ?: of.first != state.value) m.prefs.edit().putString(of.key, state.value).apply() }
    return state
}

/**
 * Plays [tracks] from one of them (null: from the first that can play, a server's songs may be away; to shuffle, one at
 * random first), as the list [group], or as one of the name [title] alone.
 */
@Composable
internal fun localPlay(a: BrowseActions, tracks: List<LocalSong>, group: BrowseItem?, title: String? = group?.title): (Int?, Boolean) -> Unit {
    val app = LocalContext.current.applicationContext as? com.oneuibook.siren.next.SirenApp
    return { i, shuffle ->
        val from = i ?: if (shuffle) (Math.random() * tracks.size).toInt() else app?.let { x -> tracks.indexOfFirst(x.local.playable) }?.coerceAtLeast(0) ?: 0
        if (tracks.isNotEmpty()) a.playLocal(tracks.map { it.trackId.value }, from, group?.uri, title, shuffle)
    }
}

/** "기기에 저장" for a server's songs [nets], the sorts, then the page's own chips. */
@Composable
internal fun LocalChips(of: LocalSort, sort: MutableState<String>, nets: List<String>, more: LazyListScope.() -> Unit = {}) {
    val net = com.oneuibook.siren.next.settings.netMusic()
    LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (net != null && nets.isNotEmpty()) item { KeepChip(net, nets) }
        items(of.options.size) { i -> val (key, label) = of.options[i]; Chip(stringResource(label), key == sort.value) { sort.value = key } }
        more()
    }
}

/** "기기에 저장" for the songs [nets] of an album or artist: how far it is while they come, the check once all are here; a tap on either takes them off. */
@Composable
internal fun KeepChip(net: com.oneuibook.siren.next.net.NetMusic, nets: List<String>) {
    val st by net.keep.state.collectAsState()
    val (picked, here) = remember(st, nets) { nets.count(net.keep::wanted) to nets.count(net.keep::has) }
    val all = picked == nets.size
    Chip(when {
        !all -> stringResource(R.string.net_keep)
        here == nets.size -> stringResource(R.string.net_kept)
        else -> stringResource(R.string.net_keeping, here, nets.size)
    }, all) { net.keepSongs(nets, !all) }
}

/**
 * A tall card with the picture all over it, a caption pill and the title at its foot over a dark fade (old
 * Widgets.posterCard: home's albums added last). [w] wide; 1.30 as tall, 1.08 on a Fold's cover screen.
 */
@Composable
fun PosterCard(it: BrowseItem, w: Dp, cover: Boolean, caption: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val tile = rememberTile(it, 24.dp)
    Box(Modifier.size(w, w * (if (cover) 1.08f else 1.30f)).pressable(Press.BUTTON, tile.tap(onClick), onLong = cardMenu(it)).tile(tile).semantics { contentDescription = it.title }) {
        Art(it.bigImage ?: it.image, Modifier.matchParentSize(), shape, px = 640)
        // (the fade starts 38 % down: clear, 10 %, 44 %, 75 % black at 0, 36, 72 and 100 % of the rest)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x00000000), 0.38f to Color(0x00000000),
            0.38f + 0.62f * 0.36f to Color(0x1A000000), 0.38f + 0.62f * 0.72f to Color(0x70000000), 1f to Color(0xBF000000)), shape)
            .border(0.85.dp, Color(0x2EFFFFFF), shape))
        Column(Modifier.align(Alignment.BottomStart).padding(start = 15.dp, end = 14.dp, bottom = 15.dp)) {
            Row(Modifier.background(Color(0x40000000), SquircleShape).padding(start = 8.dp, top = 3.5.dp, end = 9.dp, bottom = 3.5.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.CLOCK, Color(0xE6FFFFFF), Modifier.size(13.dp))
                BasicText(caption, Modifier.padding(start = 4.dp), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xEBFFFFFF)), maxLines = 1)
            }
            BasicText(it.title, Modifier.padding(top = 6.dp), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White,
                letterSpacing = (-0.018).em), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
