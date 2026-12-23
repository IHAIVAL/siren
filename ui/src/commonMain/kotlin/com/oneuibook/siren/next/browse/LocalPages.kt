package com.oneuibook.siren.next.browse

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
        val lib = m.local ?: return
        val st by lib.state.collectAsState()
        LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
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
        LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
        val win = rememberWin()
        val railSq = rememberRailDp()
        val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
        val albums = remember(st.songs) { groups(st.songs, true) }
        val artists = remember(st.songs) { groups(st.songs, false) }
        val songs = remember(st.songs) { LocalLibrary.shown(st.songs).map(LocalLibrary::item) }
        PageFrame(stringResource(R.string.tab_home), padding, avatar = { AccountButton(m) }, onRefresh = { lib.reload() }) {
            if (blocked(m, st, a)) return@PageFrame
            item(key = "greet") { SectionTitle(stringResource(greeting(hour)), modifier = Modifier.testTag(TAG_HOME)) }
            item(key = "posters") {
                val w = posterW(win)
                Rail(albums.take(10), w.dp, key = { it.uri }) { _, it -> PosterCard(it, w.dp, win.cover, stringResource(R.string.recently_added)) { m.openItem(it, a) } }
            }
            item(key = "albumsHead") { SectionTitle(stringResource(R.string.lib_albums)) }
            item(key = "albums") {
                val sq = railSq
                // (2.5.1 A-4, Cider fold since 2.8.x: the local albums row is one of the three rows whose cards fold in at the right edge)
                Rail(albums.take(40), sq, key = { it.uri }, scaled = true) { _, it -> SquareCard(it, sq) { m.openItem(it, a) } }
            }
            item(key = "songsHead") { SectionTitle(stringResource(R.string.all_songs)) }
            item(key = "songs") { TrackColumns(songs.take(30), { false }) { i -> a.playLocal(songs.map { it.id }, i) } }
            item(key = "artistsHead") { SectionTitle(stringResource(R.string.lib_artists)) }
            item(key = "artists") {
                val sq = railSq
                Rail(artists.take(40), sq, key = { it.uri }) { _, it -> ArtistCard(it, sq) { m.openItem(it, a) } }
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
        LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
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
        LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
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
            st.songs.any { it.net != null } -> return false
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
 * An album's or an artist's songs, or every song ([group] null): play and shuffle, the sorts as chips (and, for an
 * album, its cover changed or put back), the rows; an album in track order shows each song's number before its cover
 * and a heading before each disc (old LocalListPage).
 */
@Composable
fun LocalListPage(m: BrowseModel, a: BrowseActions, group: BrowseItem?, padding: PaddingValues, root: Boolean = false, title: String = group?.title.orEmpty()) {
    val lib = m.local ?: return
    val st by lib.state.collectAsState()
    val checks by m.checks.collectAsState()
    val net = com.oneuibook.siren.next.settings.netMusic()
    LaunchedEffect(Unit) { if (!st.loaded) lib.load(); net?.check() }
    val album = group != null && LocalLibrary.isAlbumKey(group.uri)
    val sortKey = if (album) "lsort_album" else "lsort_list"
    var sort by remember(sortKey) { mutableStateOf(m.prefs.getString(sortKey, null) ?: if (album) "track" else "added") }
    val show = if (group == null) LocalPages.showing(m) else LocalLibrary.SHOW_ALL
    val tracks = remember(st.songs, group?.uri, sort, show) {
        LocalLibrary.sorted(if (group == null) LocalLibrary.shown(st.songs, show)
            else st.songs.filter { it.albumKey == group.uri || it.artistKey == group.uri && !it.twin }, sort)
    }
    val items = remember(tracks) { tracks.map(LocalLibrary::item) }
    val ids = remember(items) { items.map { it.id } }
    fun play(i: Int, shuffle: Boolean = false) { if (ids.isNotEmpty()) a.playLocal(ids, i, group?.uri, group?.title, shuffle) }
    val numbers = album && sort == "track"
    // (several discs, merged "Disc 1 / Disc 2" albums or disc tags: a heading before each)
    val discHeads = numbers && remember(tracks) { tracks.map { it.disc }.distinct().size > 1 }
    val app = LocalContext.current.applicationContext as? com.oneuibook.siren.next.SirenApp
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && group != null) lib.setCover(group.uri, uri.toString())
    }
    PageFrame(title, padding, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null) {
        if (with(LocalPages) { blocked(m, st, a) }) return@PageFrame
        if (group == null) with(LocalPages) { showChips(m, show) } else places(m, a, group, items)
        item(key = "buttons") {
            Row(Modifier.fillMaxWidth().splitWidth(LocalSplitMove.current).testTag(LocalPages.TAG_LIST).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
                PillButton(BIcon.PLAY_SMALL, stringResource(R.string.play), true, Modifier.weight(1f).height(48.dp)) {
                    // (from the first song that can play: a server's songs may be away)
                    play(app?.let { x -> tracks.indexOfFirst(x.local.playable) }?.coerceAtLeast(0) ?: 0)
                }
                Spacer(Modifier.width(12.dp))
                // (old: shuffle on and a song at random first)
                PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(48.dp)) { play((Math.random() * ids.size).toInt(), true) }
            }
        }
        item(key = "sorts") {
            val opts = if (album) listOf("track" to R.string.sort_track, "title" to R.string.sort_title, "added" to R.string.sort_added, "duration" to R.string.sort_duration)
                else listOf("added" to R.string.sort_added, "title" to R.string.sort_title, "artist" to R.string.sort_artist, "duration" to R.string.sort_duration)
            LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (group != null && net != null && tracks.any { it.net != null }) item { KeepChip(net, tracks.mapNotNull { it.net }) }
                items(opts.size) { i ->
                    val (key, label) = opts[i]
                    Chip(stringResource(label), key == sort) { m.prefs.edit().putString(sortKey, key).apply(); sort = key }
                }
                if (album && group != null) {
                    // (3.6.0 item 3: one way to an album's cover, "커버 편집" as the player's ⋮ opens it; an old "커버 변경"
                    // cover still shows, and "원래 커버로" takes both off)
                    val first = tracks.firstOrNull()
                    val my = app?.takeIf { first != null }
                    item {
                        Chip(stringResource(R.string.cover_set), false) {
                            if (my != null && first != null) my.myMotionAsk = MyMotionAsk(null, first.artist, first.albumGroup ?: first.album, first.art.ifEmpty { null }, group.uri)
                            else runCatching { pick.launch(arrayOf("image/*")) }
                        }
                    }
                    // (the songs' picture key changes with the cover, so this is read again when it does)
                    if (first?.art?.startsWith("file://") == true) item {
                        Chip(stringResource(R.string.cover_reset), false) {
                            lib.clearCover(group.uri)
                            my?.let { x -> scope.launch(Dispatchers.IO) { x.myMotion.unbindAlbum(first.artist, first.albumGroup ?: first.album, group.uri) } }
                        }
                    }
                }
            }
        }
        itemsIndexed(items, key = { _, it -> it.id }) { i, it ->
            Column {
                val t = tracks[i]
                if (discHeads && (i == 0 || tracks[i - 1].disc != t.disc)) BasicText(
                    if (t.disc > 0) stringResource(R.string.disc_n, t.disc) else stringResource(R.string.disc_other),
                    Modifier.fillMaxWidth().padding(start = 20.dp, top = if (i == 0) 6.dp else 18.dp, end = 20.dp, bottom = 6.dp),
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = LocalLook.current.text2))
                TrackRow(it, it.id in checks, { play(i) }, lead = if (numbers) (if (t.trackNo > 0) t.trackNo.toString() else "–") else null)
            }
        }
    }
}

/** "기기에 저장" for the songs [nets] of an album or artist: how far it is while they come, the check once all are here; a tap on either takes them off. */
@Composable
private fun KeepChip(net: com.oneuibook.siren.next.net.NetMusic, nets: List<String>) {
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
    Box(Modifier.size(w, w * (if (cover) 1.08f else 1.30f)).pressable(Press.BUTTON, tile.tap(onClick)).tile(tile).semantics { contentDescription = it.title }) {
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
