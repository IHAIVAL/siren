package com.oneuibook.siren.next.desktop.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseMode
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.FROM_FEED
import com.oneuibook.siren.next.browse.FROM_SPOTIFY
import com.oneuibook.siren.next.browse.FeedPicks
import com.oneuibook.siren.next.browse.HOME_ARTISTS
import com.oneuibook.siren.next.browse.HomeRows
import com.oneuibook.siren.next.browse.HomeTitlePill
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.Keeps
import com.oneuibook.siren.next.browse.LibraryRow
import com.oneuibook.siren.next.browse.Loaded
import com.oneuibook.siren.next.browse.LocalPages
import com.oneuibook.siren.next.browse.MixRow
import com.oneuibook.siren.next.browse.RECENT_HOME
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.SirenMix
import com.oneuibook.siren.next.browse.SpotifyHome
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedHome
import com.oneuibook.siren.next.browse.UnifiedLibrary
import com.oneuibook.siren.next.browse.UnifiedPages
import com.oneuibook.siren.next.browse.UnifiedPicks
import com.oneuibook.siren.next.browse.UnifiedRow
import com.oneuibook.siren.next.browse.WaitNotice
import com.oneuibook.siren.next.browse.YtmHome
import com.oneuibook.siren.next.browse.YtmNothing
import com.oneuibook.siren.next.browse.ytmLost
import com.oneuibook.siren.next.browse.homeShelves
import com.oneuibook.siren.next.browse.homeSpecs
import com.oneuibook.siren.next.browse.quick
import com.oneuibook.siren.next.browse.rememberLoaded
import com.oneuibook.siren.next.browse.rememberLocalRead
import com.oneuibook.siren.next.browse.rememberRecent
import com.oneuibook.siren.next.browse.rememberRow
import com.oneuibook.siren.next.browse.rememberSpotifyHome
import com.oneuibook.siren.next.browse.rest
import com.oneuibook.siren.next.browse.songs
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.CardBones
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PageTitle
import com.oneuibook.siren.next.desktop.design.ScrollPage
import com.oneuibook.siren.next.desktop.design.Shelf
import com.oneuibook.siren.next.desktop.design.ShelfHead
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.WordButton
import com.oneuibook.siren.next.desktop.design.WordLink
import com.oneuibook.siren.next.desktop.screens.NothingOf
import com.oneuibook.siren.next.desktop.screens.SignInAgain
import com.oneuibook.siren.next.desktop.screens.askSpotify
import com.oneuibook.siren.next.desktop.screens.lapsed
import com.oneuibook.siren.next.desktop.screens.library.open
import com.oneuibook.siren.next.desktop.screens.library.playOf
import com.oneuibook.siren.next.desktop.screens.pc.AddMusic
import com.oneuibook.siren.next.desktop.screens.pc.ThisPc
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAges
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFeed
import com.oneuibook.siren.next.ytm.YtmFeeds
import com.oneuibook.siren.next.ytm.YtmLink
import com.oneuibook.siren.next.ytm.YtmShelf
import com.oneuibook.siren.next.ytm.shelves
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Home of the sources the pages show: the places gone to lately in tiles, then shelves (docs/PC_FOUNDATION_PLAN.md 4.6). What is in them is the phone's own ([UnifiedHome], [HomeRows], [YtmHome]). */
@Composable
internal fun HomeScreen(app: PcApp, a: BrowseActions, w: Float) {
    val mode = app.browse.mode
    val u = remember(app, a, w, mode) { HomeUse(app, a, w - 2 * Sizes.EDGE, mode == BrowseMode.UNIFIED) }
    when (mode) {
        BrowseMode.UNIFIED -> u.Every()
        BrowseMode.SPOTIFY -> u.OfSpotify()
        BrowseMode.YTM -> u.OfYtm()
        BrowseMode.LOCAL -> u.OfThisPc()
    }
}

/** The page's name, and at its right the season's recap and the way to every recent place. */
private fun LazyListScope.head(u: HomeUse, recent: Boolean, pill: Boolean = true) = item(key = "title") {
    val m = u.app.browse
    PageTitle(stringResource(R.string.tab_home)) {
        if (pill) HomeTitlePill(m)
        if (recent) WordLink(stringResource(R.string.home_recent), Modifier.padding(start = 10.dp)) { m.open(Route.Recent) }
    }
}

/** Nothing to show yet: the ways to have some music here. */
@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.welcome(u: HomeUse, vararg ways: Source) = item(key = "welcome") {
    val app = u.app
    Column(Modifier.padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp, top = 8.dp)) {
        Note(stringResource(if (Source.SPOTIFY in ways) askSpotify(app, R.string.pc_welcome) else R.string.pc_welcome), Modifier.widthIn(max = 460.dp))
        FlowRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((i, s) in ways.withIndex()) when (s) {
                Source.LOCAL -> AddMusic(app, main = i == 0)
                Source.SPOTIFY -> WordButton(stringResource(R.string.connect_spotify), main = i == 0) { u.a.signIn(s) }
                Source.YTM -> WordButton(stringResource(R.string.ytm_signin), main = i == 0) { u.a.signIn(s) }
            }
        }
    }
}

/** The recent places, read again once a song has played and half an hour has passed. null: being read. */
@Composable
private fun recents(m: BrowseModel, all: Boolean): List<BrowseItem>? {
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (withContext(Dispatchers.IO) { m.historyDue() }) again++ }
    val files = rememberLocalRead(m)
    return when (val got = rememberRecent(m, "recent" to (m.refresh to (m.seenVersion to (again to files))), RECENT_HOME, all)) {
        is Loaded.Ok -> got.value
        is Loaded.Failed -> emptyList()
        Loaded.Loading -> null
    }
}

/** Every source's: the rows, and the order, that the user set for the unified home. */
@Composable
private fun HomeUse.Every() {
    val m = app.browse
    val home = m.unifiedHome
    val account by YtmAuth.account.collectAsState()
    val profile by m.profile.collectAsState()
    val files = m.local?.state?.collectAsState()?.value
    val spotify = m.loggedIn()
    LaunchedEffect(spotify) {
        if (spotify) m.loadProfile()
        m.local?.let { if (!it.state.value.loaded) it.load() }
    }
    val songs = files?.songs.orEmpty()
    val device = songs.isNotEmpty()
    // (미리듣기 has its place in the left menu here, and no card)
    val rows = home.rows { when (it) { Source.SPOTIFY -> spotify; Source.YTM -> account != null; Source.LOCAL -> device } } - UnifiedRow.PREVIEW
    val feed = if (account != null && rows.any { it in FROM_FEED }) YtmHome.rememberHomeFeed(m.refresh) else null
    val put = remember(feed) { FeedPicks.of(feed) }
    // (what the rows of several sources were read for)
    val who = "${if (spotify) profile?.id.orEmpty() else "-"}|${account?.name ?: "-"}"
    val picks = home.picks
    val mixes = if (UnifiedRow.AGAIN in rows) rememberRow(m, home.mixesKept, who, listOf(m.refresh, files?.loaded, UnifiedPicks.day())) { picks.mixes(app) } else null
    val theirs = if (spotify && rows.any { it in FROM_SPOTIFY }) rememberSpotifyHome(m, who) else SpotifyHome.NONE
    val explore = if (account != null && UnifiedRow.NEW_MUSIC in rows) YtmHome.rememberNewMusic(m.refresh).feed else null
    val fresh = if (UnifiedRow.NEW_MUSIC in rows) rememberRow(m, home.newKept, who, listOf(m.refresh, explore)) { picks.newMusic(explore) } else null
    val likely = if (UnifiedRow.LIKELY in rows) rememberRow(m, home.artistsKept, who, listOf(m.refresh, put, feed == null)) { picks.artists(app, put, it && (account == null || feed != null)) } else null
    var mine by remember { mutableStateOf(false) }
    if (UnifiedRow.RANKINGS in rows) LaunchedEffect(m.refresh) { mine = withContext(Dispatchers.IO) { RecapStore.recent(app, 1).isNotEmpty() } }
    val some = spotify || account != null || device
    val first = rows.firstOrNull() == UnifiedRow.RECENT
    ScrollPage {
        head(this@Every, some && first)
        if (!some && files?.loaded != false) { welcome(this@Every, Source.LOCAL, Source.SPOTIFY, Source.YTM); return@ScrollPage }
        if (lapsed(app)) item(key = "lapsed") { SignInAgain(a, Modifier.padding(bottom = 14.dp)) }
        if (spotify) item(key = "wait") { WaitNotice(m) }
        for (r in rows) when (r) {
            UnifiedRow.RECENT -> item(key = r.id) {
                val l = recents(m, all = true)
                if (first) Tiles(l) else if (l?.isEmpty() != true) Column { ShelfHead(stringResource(r.title), Modifier.padding(horizontal = Sizes.EDGE.dp)) { m.open(Route.Recent) }; Tiles(l) }
            }
            UnifiedRow.PREVIEW -> {}
            UnifiedRow.HEARD -> item(key = r.id) {
                val got = rememberRow(m, home.heardKept, who, listOf(m.refresh, m.heardAllVersion, files?.loaded)) { home.heard(app, it) }
                Mixed(stringResource(r.title), got, UnifiedHome.HEARD_URI)
            }
            UnifiedRow.LIKED -> item(key = r.id) {
                val version = m.playlists?.version?.collectAsState()?.value
                var got by remember { mutableStateOf<List<LibraryRow>?>(null) }
                LaunchedEffect(version) { got = withContext(Dispatchers.IO) { home.liked() } }
                Mixed(stringResource(r.title), got, UnifiedPages.SONGS_URI)
            }
            UnifiedRow.PLAYLISTS -> item(key = r.id) {
                val version = m.playlists?.version?.collectAsState()?.value
                val line = stringResource(R.string.nav_shared)
                Cards(stringResource(r.title), rememberRow(m, home.playlistsKept, who, listOf(m.refresh, version, m.made)) { home.playlists(line, it) }) { Keeps.open(app, Keeps.PLAYLISTS) }
            }
            UnifiedRow.MIXES -> if (put.mixes.isNotEmpty() || theirs.made.isNotEmpty())
                item(key = r.id) { Mixes(stringResource(r.title), emptyList(), remember(put, theirs) { picks.mixesOf(put, theirs) }) }
            UnifiedRow.AGAIN -> if (mixes?.isEmpty() != true || theirs.again.isNotEmpty())
                item(key = r.id) { Mixes(stringResource(r.title), mixes, remember(theirs) { listOf(theirs.again) }) }
            UnifiedRow.MOODS -> feed?.chips?.takeIf { it.isNotEmpty() }?.let { l -> item(key = r.id) { WordsRow(stringResource(r.title), l.map { it.title to { m.open(Route.Listing(it.title, YtmHome.kind(it))) } }) } }
            UnifiedRow.LISTS -> picks.lists(put, theirs).takeIf { it.isNotEmpty() }?.let { l -> item(key = r.id) { Cards(stringResource(r.title), l) } }
            UnifiedRow.NEW_MUSIC -> if (fresh?.isNotEmpty() == true) item(key = r.id) { Cards(stringResource(r.title), fresh) }
            UnifiedRow.LIKELY -> if (likely?.isNotEmpty() == true) item(key = r.id) { Cards(stringResource(r.title), likely) }
            UnifiedRow.RANKINGS -> item(key = r.id) { Rankings(stringResource(r.title), mine) }
            UnifiedRow.QUICK -> feed?.quick()?.let { s -> item(key = r.id) { YtmShelfOf(s) } }
            UnifiedRow.YTM_REST -> feed?.rest(put, rows).orEmpty().forEachIndexed { i, s -> item(key = "${r.id}$i:${s.title}") { YtmShelfOf(s) } }
            UnifiedRow.TODAY -> item(key = r.id) {
                Cards(stringResource(r.title), rememberRow(m, home.todayKept, who, listOf(m.refresh, files?.loaded, UnifiedPicks.day())) {
                    picks.today(it, songs, if (UnifiedRow.ADDED in rows) LocalPages.groups(songs, true).take(UnifiedHome.ADDED_MAX).mapTo(HashSet()) { x -> x.uri } else emptySet())
                })
            }
            UnifiedRow.NEW_FOR_YOU -> ofSpotify(this@Every, "newforyou")
            UnifiedRow.SAVED_ALBUMS -> ofSpotify(this@Every, "savedalbums")
            UnifiedRow.ARTIST_RECORDS -> ofSpotify(this@Every, "artistrecords")
            UnifiedRow.NEW_ALBUMS -> ofSpotify(this@Every, "newalbums")
            UnifiedRow.ARTISTS -> item(key = r.id) { OfApi(com.oneuibook.siren.next.browse.Shelf(HOME_ARTISTS, stringResource(r.title), false) { null to Items.of(m.spotify.page(HOME_ARTISTS)) }) }
            UnifiedRow.CHARTS -> item(key = r.id) { Charts() }
            UnifiedRow.ADDED -> item(key = r.id) { Files(stringResource(r.title), songs, byName = false) }
            UnifiedRow.DEVICE_ALBUMS -> item(key = r.id) { Files(stringResource(r.title), songs, byName = true) }
        }
    }
}

/** Spotify's own, in the order the user gave its rows. */
@Composable
private fun HomeUse.OfSpotify() {
    val m = app.browse
    val on = m.loggedIn()
    LaunchedEffect(on) { if (on) m.loadProfile() }
    // (미리듣기 has its place in the left menu here, and no card)
    val specs = remember(on, m.refresh) { homeSpecs(m, app) - "preview" }
    // (every row's kept answers read into memory first, so rows scrolled to are drawn at once)
    LaunchedEffect(specs) {
        if (on) withContext(Dispatchers.IO) { for (s in specs) if (s is com.oneuibook.siren.next.browse.Shelf) runCatching { m.spotify.fromSaved { s.load(0) } } }
    }
    val prefs = m.homePrefs
    val first = prefs.order().first() == "recent" && prefs.on("recent")
    // (the two rows of mixes, as the phone's Spotify home has them)
    val profile by m.profile.collectAsState()
    val who = "spotify:" + profile?.id.orEmpty()
    val theirs = if (on && MixRow.entries.any { prefs.on(it.id) }) rememberSpotifyHome(m, who) else SpotifyHome.NONE
    val mixes = if (on && prefs.on(MixRow.AGAIN.id)) rememberRow(m, m.unifiedHome.mixesKept, who, listOf(m.refresh, UnifiedPicks.day())) { m.unifiedHome.picks.mixes(app, Source.SPOTIFY) } else null
    ScrollPage {
        head(this@OfSpotify, on && first)
        if (!on) { welcome(this@OfSpotify, Source.SPOTIFY); return@ScrollPage }
        item(key = "wait") { WaitNotice(m) }
        for (s in specs) {
            if (s is com.oneuibook.siren.next.browse.Shelf) { item(key = s.key) { OfApi(s) }; continue }
            if (s is MixRow) {
                val (own, others) = if (s == MixRow.MADE) emptyList<SirenMix>() to theirs.made else mixes to theirs.again
                if (own?.isEmpty() != true || others.isNotEmpty()) item(key = s.id) { Mixes(stringResource(s.title), own, remember(others) { listOf(others) }) }
                continue
            }
            item(key = "u:$s") {
                when (s) {
                    "recent" -> recents(m, all = false).let { l ->
                        if (first) Tiles(l) else if (l?.isEmpty() != true) Column { ShelfHead(stringResource(R.string.home_recent), Modifier.padding(horizontal = Sizes.EDGE.dp)) { m.open(Route.Recent) }; Tiles(l) }
                    }
                    "foryou" -> OfApi(com.oneuibook.siren.next.browse.Shelf("heard:${m.heardVersion}", stringResource(R.string.home_heard), true) { null to HomeRows.heard(m.spotify, m.heardByApp()) })
                    "artists" -> OfApi(com.oneuibook.siren.next.browse.Shelf(HOME_ARTISTS, stringResource(R.string.home_artists), false) { null to Items.of(m.spotify.page(HOME_ARTISTS)) })
                    "playlists" -> OfApi(com.oneuibook.siren.next.browse.Shelf(SpotifyBrowse.MY_PLAYLISTS, stringResource(R.string.home_playlists), false) { null to Items.of(m.spotify.page(SpotifyBrowse.MY_PLAYLISTS)) }, m.made) { Keeps.open(app, Keeps.PLAYLISTS) }
                    "charts" -> Charts()
                }
            }
        }
    }
}

/** YouTube Music's home as it sends it, its moods over it; the next part of it is read when its end comes into sight. */
@Composable
private fun HomeUse.OfYtm() {
    var again by remember { mutableIntStateOf(0) }
    val account by YtmAuth.account.collectAsState()
    val moods = YtmHome.rememberHomeMoods()
    val st = YtmHome.rememberHome(moods, again)
    val base = st.feed
    var tail by remember(base) { mutableStateOf<YtmFeed?>(null) }
    val shown = base?.let { b -> tail?.let { b.plus(it) } ?: b }
    ScrollPage {
        head(this@OfYtm, recent = false, pill = false)
        if (moods.chips.isNotEmpty()) item(key = "chips") {
            WordsRow(null, listOf<Pair<String, () -> Unit>>(stringResource(R.string.ytm_home_all) to { moods.picked = null }) + moods.chips.map { c -> c.title to { moods.tap(c) } },
                on = if (moods.picked == null) 0 else 1 + moods.chips.indexOfFirst(moods::on))
        }
        val sides = Modifier.padding(start = Sizes.EDGE.dp, end = Sizes.EDGE.dp, top = 14.dp)
        when {
            shown == null && !st.failed -> item(key = "bones") { Column(Modifier.padding(top = 26.dp)) { CardBones(room) } }
            shown == null || shown.shelves.isEmpty() -> item(key = "none") {
                if (shown == null || st.failed) Column(sides) {
                    Note(stringResource(R.string.ytm_library_failed))
                    WordButton(stringResource(R.string.retry), Modifier.padding(top = 14.dp)) { again++ }
                } else NothingOf(YtmNothing.ofFeed(shown, ytmLost()), app.browse, a, sides) { YtmAges.clear(); again++ }
            }
            else -> {
                if (account == null) item(key = "signin") {
                    Row(sides, verticalAlignment = Alignment.CenterVertically) {
                        Note(stringResource(R.string.ytm_library_signin), Modifier.weight(1f, fill = false).padding(end = 12.dp))
                        WordButton(stringResource(R.string.ytm_signin)) { a.signIn(Source.YTM) }
                    }
                }
                shown.shelves.forEachIndexed { i, s -> item(key = "s$i:${s.title}") { YtmShelfOf(s) } }
                val more = shown.continuation
                if (more.isNotEmpty()) item(key = "more:$more") {
                    LaunchedEffect(more) {
                        val next = withContext(Dispatchers.IO) { runCatching { YtmFeeds.more(Ytm.catalog, more) }.getOrNull() } ?: return@LaunchedEffect
                        tail = tail?.plus(next) ?: next
                    }
                    Column(Modifier.padding(top = 26.dp)) { CardBones(room, rows = 1) }
                }
            }
        }
    }
}

/** This PC's own. */
@Composable
private fun HomeUse.OfThisPc() {
    val m = app.browse
    val lib = m.local ?: return
    val st by lib.state.collectAsState()
    LaunchedEffect(Unit) { if (!st.loaded) lib.load() }
    val artists = remember(st.songs) { LocalPages.groups(st.songs, false).take(40) }
    val songs = remember(st.songs) { LocalLibrary.shown(st.songs).map(LocalLibrary::item) }
    val here = recents(m, all = true)?.filter { LocalLibrary.isLocal(it) || it.uri.startsWith(UnifiedPlaylists.URI_PREFIX) }
    ScrollPage {
        head(this@OfThisPc, recent = !here.isNullOrEmpty())
        if (st.loaded && st.songs.isEmpty()) { welcome(this@OfThisPc, Source.LOCAL); return@ScrollPage }
        item(key = "recent") { Tiles(here) }
        item(key = "added") { Files(stringResource(R.string.home_device_added), st.songs, byName = false) { m.show(Tab.LIBRARY, listOf(ThisPc.route(app))) } }
        item(key = "songs") { Songs(stringResource(R.string.all_songs), songs.take(36).takeIf { st.loaded }) { i -> a.playLocal(songs.map { it.id }, i) } }
        item(key = "artists") { Cards(stringResource(R.string.lib_artists), artists.takeIf { st.loaded }) }
    }
}

/** A row that Spotify answers, read when it comes near; one that has nothing, or fails, is not there. */
@Composable
private fun HomeUse.OfApi(s: com.oneuibook.siren.next.browse.Shelf, made: Int = 0, all: (() -> Unit)? = null) {
    val m = app.browse
    val got = rememberLoaded(m.spotify, s.key to (m.refresh to made)) { s.load(0) }
    // (one that Spotify asks to wait for keeps its place, and fills when the wait ends)
    if (got is Loaded.Failed && !(got.code == 429 && got.reason != "budget")) return
    val (title, items) = (got as? Loaded.Ok)?.value ?: (null to null)
    if (!s.tracks) { Cards(title ?: s.title, items, all); return }
    if (items != null) LaunchedEffect(items) { if (s.key == "liked") m.liked.learn(items.map { it.id }) else m.liked.check(items.map { it.id }) }
    Songs(title ?: s.title, items, all) { i -> a.playUris(items!!.map { it.uri }, i) }
}

private fun LazyListScope.ofSpotify(u: HomeUse, id: String) { for (s in homeShelves(u.app.browse.spotify, u.app, id)) item(key = s.key) { u.OfApi(s) } }

/** Songs of any source; one plays them all from there, each from the source its row leads with. */
@Composable
private fun HomeUse.Mixed(title: String, rows: List<LibraryRow>?, uri: String) {
    val m = app.browse
    if (rows != null) LaunchedEffect(rows) { m.liked.check(rows.flatMap { it.all }.filter { UnifiedLibrary.sourceOf(it) == Source.SPOTIFY }.map { it.id }) }
    Songs(title, rows?.map { it.item }) { i ->
        val l = rows!!.map { UnifiedPlaylists.Entry.fromItem(it.item) }
        if (l.none { it == null }) a.playSongs(l.filterNotNull(), i, uri, title, false)
    }
}

/** A shelf of YouTube Music's: songs as rows, anything else as covers. */
@Composable
private fun HomeUse.YtmShelfOf(s: YtmShelf) {
    val m = app.browse
    if (s.rows) { val songs = s.playable; Songs(s.title, remember(s) { songs.map(Ytm::item) }) { i -> a.playYtm(songs, i) }; return }
    if (s.items.isEmpty()) return
    Shelf(s.title, s.items, room) { x, size ->
        val it = Ytm.item(x)
        val go = { YtmHome.tap(m, a, s, x) }
        ItemCard(it, size, play = if (x.playable) go else playOf(app, a, it), open = go)
    }
}

/** This PC's albums, the ones added last first or by name. */
@Composable
private fun HomeUse.Files(title: String, songs: List<LocalSong>, byName: Boolean, all: (() -> Unit)? = null) {
    var albums by remember { mutableStateOf<List<BrowseItem>?>(null) }
    LaunchedEffect(songs) {
        albums = withContext(Dispatchers.Default) {
            val l = LocalPages.groups(songs, true)
            if (!byName) l.take(UnifiedHome.ADDED_MAX) else { val by = java.text.Collator.getInstance(); l.sortedWith { x, y -> by.compare(x.title, y.title) }.take(40) }
        }
    }
    Cards(title, albums, all)
}

/** What the user played most, over three spans. */
@Composable
private fun HomeUse.Charts() {
    val m = app.browse
    val l = listOf(Triple("short_term", R.string.chart_short, Color(0xFF32D74B) to Color(0xFF8BE36A)), Triple("medium_term", R.string.chart_medium, Color(0xFF5E3BEE) to Color(0xFF2E2A8F)),
        Triple("long_term", R.string.chart_long, Color(0xFFFF375F) to Color(0xFFFF8A65)))
    Colours(stringResource(R.string.home_charts), l.map { (span, name, c) -> stringResource(name).let { n -> Coloured(n, c.first, c.second) { m.open(Route.Listing(n, "top:$span")) } } })
}

/** What the user played most ([mine]: there is some), and the countries' charts. */
@Composable
private fun HomeUse.Rankings(title: String, mine: Boolean) {
    val m = app.browse
    @Composable fun own(name: Int, period: Int, from: Long, to: Long) = Coloured(stringResource(name), Color(from), Color(to)) { m.open(Route.Recap(local = true, all = true, period = period)) }
    @Composable fun land(name: Int, code: String, from: Long, to: Long): Coloured {
        val n = stringResource(name).replace('\n', ' ')
        return Coloured(n, Color(from), Color(to)) { m.open(Route.Listing(n, YtmHome.kind(YtmLink(n, YtmFeeds.CHARTS, code)))) }
    }
    val lands = listOf(land(R.string.chart_korea, "KR", 0xFFFF375F, 0xFFFF8A65), land(R.string.chart_japan, "JP", 0xFF32ADE6, 0xFF1D4E89), land(R.string.chart_world, YtmFeeds.WORLD, 0xFF32D74B, 0xFF12703A))
    Colours(title, if (!mine) lands else listOf(own(R.string.chart_mine_month, 0, 0xFF7B5CFF, 0xFF3A2A8F)) + lands + own(R.string.chart_mine_year, 1, 0xFFFF9F0A, 0xFF9A4B12))
}
