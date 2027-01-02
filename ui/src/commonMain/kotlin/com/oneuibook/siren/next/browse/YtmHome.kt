package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAges
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFeed
import com.oneuibook.siren.next.ytm.YtmFeeds
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKeep
import com.oneuibook.siren.next.ytm.YtmLink
import com.oneuibook.siren.next.ytm.YtmShelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/*
 * The Home and Explore tabs when the source is YouTube Music (user 12-12 "유튜브 뮤직 메인 소스"): YouTube Music's own
 * home feed (its mood chips over it; quick picks as song columns; mixes, albums and playlists as cover rows) and its
 * explore page (moods & genres as tiles, new releases, music videos, the charts), in the parts the Spotify home and
 * explore already draw (SectionTitle + Rail of CoverCards / TrackColumns; explore's numbered small cards). A song plays
 * from YouTube Music ([BrowseActions.playYtm], the shelf's songs after it); an album, playlist or artist opens its page
 * (BrowseModel.openItem on [Ytm.item]); a mood, genre or chip opens its shelves here ([Listing]). Signed out it is YouTube Music's public page;
 * signed in, the account's.
 */
object YtmHome {
    /** [Route.Listing] kinds of a YouTube Music feed page: "ytmfeed:" + browse id + "|" + params. */
    const val KIND = "ytmfeed:"

    fun kind(l: YtmLink): String = KIND + l.browseId + "|" + l.params
    fun linkOf(kind: String, title: String): YtmLink {
        val rest = kind.removePrefix(KIND)
        return YtmLink(title, rest.substringBefore('|'), rest.substringAfter('|', ""))
    }

    /** The first page a tab has in YouTube Music; null: the tab is not YouTube Music's own (library: the YTM mode's). */
    fun root(tab: Tab): String? = when (tab) {
        Tab.HOME -> "home"
        Tab.EXPLORE -> "explore"
        else -> null
    }

    /** The app's one catalogue (signed in when the YouTube Music mode has an account, docs/YTM_MODE.md). */
    private val catalog get() = Ytm.catalog
    /** Whose feeds are kept: "" signed out, else the account's name (kept feeds never cross accounts). */
    internal fun account(): String = if (YtmAuth.signedIn) "in:" + YtmAuth.account.value?.name.orEmpty() else ""

    @Composable
    fun Root(m: BrowseModel, a: BrowseActions, tab: Tab, padding: PaddingValues) {
        when (root(tab)) {
            "home" -> Home(m, a, padding)
            "explore" -> Explore(m, a, padding)
        }
    }

    // ---- home

    @Composable
    private fun Home(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
        val win = rememberWin()
        val railSq = rememberRailDp()
        var again by remember { mutableIntStateOf(0) }
        val moods = rememberHomeMoods()
        val st = rememberHome(moods, again)
        val sift = remember(moods.picked) { HomeSift() }
        val base = st.feed
        var tail by remember(base) { mutableStateOf<YtmFeed?>(null) }
        val shown = base?.let { b -> tail?.let { b.plus(it) } ?: b }
        PageFrame(stringResource(R.string.tab_home), padding, avatar = { AccountButton(m) }, onSearch = { m.select(Tab.SEARCH) }, onRefresh = { YtmAges.clear(); again++ }) {
            if (moods.chips.isNotEmpty()) item(key = "chips") {
                LazyRow(Modifier.testTag(TAG_YTM_CHIPS).padding(top = 6.dp, bottom = 2.dp), contentPadding = PaddingValues(horizontal = PAGE_MARGIN.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Chip(stringResource(R.string.ytm_home_all), moods.picked == null) { moods.picked = null } }
                    items(moods.chips, key = { it.params }) { c -> Chip(c.title, moods.on(c)) { moods.tap(c) } }
                }
            }
            previewPart(m).forEach { p -> item(key = p.key) { p.draw!!(0) } }
            if (shown == null || shown.shelves.isEmpty() && st.failed) {
                item(key = "state") { if (st.failed) LoadFailed(Loaded.Failed(0, "")) { again++ } else Spinner(160) }
                return@PageFrame
            }
            if (shown.shelves.isEmpty()) { item(key = "empty") { YtmNothingCard(YtmNothing.ofFeed(shown, ytmLost()), m, a) { YtmAges.clear(); again++ } }; return@PageFrame }
            val sq = railSq
            val keys = shown.shelves.mapIndexed { i, s -> "s$i:${s.title}" }
            shown.shelves.forEachIndexed { i, s ->
                item(key = keys[i]) { InHomeRow(m, HomeRowAt(sift, keys[i], keys.take(i), whole = false, most = null)) { ShelfRow(m, a, s, i + 1, sq) } }
            }
            val cont = shown.continuation
            if (cont.isNotEmpty()) item(key = "more:$cont") {
                // (the feed's next page when its end comes into view, as YouTube Music's own home scrolls on)
                PageEffect(cont) {
                    val next = withContext(Dispatchers.IO) { runCatching { YtmFeeds.more(catalog, cont) }.getOrNull() } ?: return@PageEffect
                    whenLanded { tail = tail?.plus(next) ?: next }
                }
                Spinner(80)
            }
        }
    }

    /** Home's mood chips and the one picked ([picked]; null: all of home). The one picked is there again when home is come back to. */
    internal class HomeMoods(kept: MutableState<YtmLink?>) {
        var picked by kept
        /** Home's chips as its unfiltered page last had them (a chip's own page has none). */
        internal var all by mutableStateOf(YtmKeep.memory(homeKey(null))?.chips.orEmpty())
        /** (the one picked alone, until the others are known: there is a way back to all of home from it) */
        val chips: List<YtmLink> get() = all.ifEmpty { listOfNotNull(picked) }
        fun on(c: YtmLink) = c.params == picked?.params
        fun tap(c: YtmLink) { picked = if (on(c)) null else c }
    }

    private val LINK = listSaver<YtmLink?, String>({ l -> l?.let { listOf(it.title, it.browseId, it.params) }.orEmpty() }, { if (it.isEmpty()) null else YtmLink(it[0], it[1], it[2]) })

    @Composable
    internal fun rememberHomeMoods(): HomeMoods {
        YtmKeep.use(LocalContext.current.cacheDir)
        val picked = rememberSaveable(stateSaver = LINK) { mutableStateOf<YtmLink?>(null) }
        val moods = remember { HomeMoods(picked) }
        LaunchedEffect(moods) {
            if (moods.all.isEmpty()) withContext(Dispatchers.IO) { YtmKeep.saved(homeKey(null)) }?.let { if (moods.all.isEmpty()) moods.all = it.chips }
        }
        return moods
    }

    /** Home, or what it has for the mood picked in [moods]. */
    @Composable
    internal fun rememberHome(moods: HomeMoods, again: Int): FeedState {
        val picked = moods.picked
        val st = rememberFeed(homeKey(picked), again) { YtmFeeds.home(catalog, picked) }
        LaunchedEffect(st.feed) { st.feed?.let { if (picked == null && it.chips.isNotEmpty()) moods.all = it.chips } }
        return st
    }

    private fun homeKey(mood: YtmLink?) = "home|${mood?.params.orEmpty()}|${account()}"

    /** A home shelf: songs in card columns (quick picks), anything else as a row of covers (artists round); all albums and playlists: it folds at the edge ([RailWidth]). */
    @Composable
    internal fun ShelfRow(m: BrowseModel, a: BrowseActions, s: YtmShelf, number: Int, size: Dp, mark: Source? = null, liked: Set<String> = emptySet()) {
        val items = homeCards(m, if (s.rows) s.playable else s.items) { Ytm.item(it) }.orEmpty()
        if (items.isEmpty() && LocalHomeRow.current != null) return
        Column {
            SectionTitle(s.title, number, mark = mark)
            if (s.rows) {
                val songs = items
                TrackColumns(songs.map(Ytm::item), { "ytm:" + it.id in liked }) { i -> a.playYtm(songs, i) }
            } else {
                val cards = items.map(Ytm::item)
                Rail(cards, size, key = { it.uri }, scaled = RailWidth.holdsCovers(cards)) { i, it ->
                    CoverCard(it, size) { tap(m, a, s, items[i]) }
                }
            }
        }
    }

    /**
     * The home feed for the unified home: the one this home keeps, asked again when [again] changes, but not sooner than
     * [YtmAges.AGAIN_MS] after the last time unless [askAgain] was called.
     */
    @Composable
    internal fun rememberHomeFeed(again: Int): YtmFeed? = rememberHomeFeedState(again).feed
    @Composable
    internal fun rememberHomeFeedState(again: Int): FeedState = rememberFeed(homeKey(null), again, YtmAges.AGAIN_MS, minds = false) { fuller(YtmFeeds.home(catalog, null)) }

    /** [f] with the pages after it, [MORE_PAGES] at most, until it has something for each of the unified home's rows. */
    private fun fuller(f: YtmFeed): YtmFeed {
        var all = f
        repeat(MORE_PAGES) {
            if (all.continuation.isEmpty() || FeedPicks.of(all).full) return all
            all = all.plus(runCatching { YtmFeeds.more(catalog, all.continuation) }.getOrNull() ?: return all)
        }
        return all
    }

    /** The home feed as it was kept, asked for only when there is none yet (a worker thread): the preview feed takes its mixes from it. */
    internal fun homeFeedNow(): YtmFeed? = YtmKeep.saved(homeKey(null))?.takeUnless(noShelves)
        ?: homeKey(null).let { key -> runCatching { fuller(YtmFeeds.home(catalog, null)) }.getOrNull()?.also { keep(key, it, noShelves) } }

    /** Explore's first page for the unified home and explore: asked for every six hours, across starts of the app too. */
    @Composable
    internal fun rememberNewMusic(again: Int): FeedState = rememberFeed("new|${account()}", again, NEW_AGAIN_MS, minds = false, kept = true) { YtmFeeds.fresh(catalog) }

    /** Every mood and genre for the unified explore: asked for once a day, as above. */
    @Composable
    internal fun rememberMoods(again: Int): FeedState = rememberFeed("moods|${account()}", again, MOODS_AGAIN_MS, minds = false, kept = true, empty = YtmFeed::isEmpty) { YtmFeeds.moods(catalog) }

    internal fun askAgain() { YtmAges.clear(); pulledAt = System.currentTimeMillis() }

    // ---- explore

    @Composable
    internal fun Explore(m: BrowseModel, a: BrowseActions, padding: PaddingValues, head: ExploreHead? = null) {
        val win = rememberWin()
        val ctx = LocalContext.current
        var again by remember { mutableIntStateOf(0) }
        val st = rememberFeed("explore|${account()}", again, empty = YtmFeed::isEmpty) { YtmFeeds.explore(catalog) }
        PageFrame(stringResource(R.string.tab_explore), padding, avatar = { AccountButton(m) }, onRefresh = { YtmAges.clear(); again++ }) {
            if (head != null) item(key = "head") { head(null) }
            val f = st.feed
            if (f == null) {
                item(key = "state") { if (st.failed) LoadFailed(Loaded.Failed(0, "")) { again++ } else Spinner(160) }
                return@PageFrame
            }
            if (f.isEmpty) { item(key = "empty") { YtmNothingCard(YtmNothing.ofFeed(f, ytmLost()), m, a) { YtmAges.clear(); again++ } }; return@PageFrame }
            val size = ExploreRows.shelfDp(win.w).dp
            var n = 0
            // moods & genres: their own groups when YouTube Music answers them, else home's mood chips
            val groups = f.groups.ifEmpty { if (f.chips.isNotEmpty()) listOf(ctx.getString(R.string.ytm_moods) to f.chips) else emptyList() }
            groups.forEachIndexed { gi, (title, links) ->
                val num = ++n
                item(key = "g$gi:$title") {
                    Column(Modifier.testTag(TAG_YTM_MOODS)) {
                        ExploreTitle(title.ifEmpty { ctx.getString(R.string.ytm_moods) }, num)
                        MoodTiles(m, links, size)
                    }
                }
            }
            f.shelves.forEachIndexed { i, s ->
                val num = ++n
                item(key = "s$i:${s.title}") {
                    Column {
                        ExploreTitle(s.title, num)
                        val cards = s.items.map(Ytm::item)
                        Rail(cards, size, ExploreRows.GAP_DP, key = { it.uri }) { k, it ->
                            if (!s.items[k].playable && !com.oneuibook.siren.next.settings.Looks.titlesBelow) CoverCard(it, size) { tap(m, a, s, s.items[k]) }
                            else SmallCard(it, size, false) { tap(m, a, s, s.items[k]) }
                        }
                    }
                }
            }
        }
    }

    /** Moods or genres as tiles; a tap opens what YouTube Music has for one. */
    @Composable
    internal fun MoodTiles(m: BrowseModel, links: List<YtmLink>, size: Dp) = Rail(links, size, ExploreRows.GAP_DP, key = { it.browseId + it.params }) { i, l ->
        val (c1, c2) = tileColors(l.color, i)
        GradientTile(l.title, c1, c2, size) { m.open(Route.Listing(l.title, kind(l))) }
    }

    /** A mood or genre tile's two colours: YouTube Music's stripe colour and a darker one, else the charts' tile colours. */
    internal fun tileColors(argb: Long, i: Int): Pair<Color, Color> {
        if (argb != 0L) {
            val c = Color((argb or 0xFF000000L).toInt())
            return c to Color(c.red * 0.45f, c.green * 0.45f, c.blue * 0.45f)
        }
        val p = listOf(Color(0xFF32D74B) to Color(0xFF8BE36A), Color(0xFF5E3BEE) to Color(0xFF2E2A8F), Color(0xFFFF375F) to Color(0xFFFF8A65),
            Color(0xFF0A84FF) to Color(0xFF64D2FF), Color(0xFFFF9F0A) to Color(0xFFFFD60A))
        return p[i % p.size]
    }

    // ---- a mood, genre or chip's page

    @Composable
    fun Listing(m: BrowseModel, a: BrowseActions, r: Route.Listing, padding: PaddingValues) {
        val win = rememberWin()
        val railSq = rememberRailDp()
        val link = remember(r) { linkOf(r.kind, r.title) }
        var again by remember { mutableIntStateOf(0) }
        val st = rememberFeed("page|${r.kind}|${account()}", again) {
            if (link.browseId == YtmFeeds.CHARTS) YtmFeeds.charts(catalog, link.params.ifEmpty { YtmFeeds.country() }) else YtmFeeds.page(catalog, link)
        }
        PageFrame(r.title, padding, onBack = { m.back() }) {
            val f = st.feed
            if (f == null) {
                item(key = "state") { if (st.failed) LoadFailed(Loaded.Failed(0, "")) { again++ } else Spinner(160) }
                return@PageFrame
            }
            if (f.shelves.isEmpty()) { item(key = "empty") { YtmNothingCard(YtmNothing.ofFeed(f, ytmLost()), m, a) { YtmAges.clear(); again++ } }; return@PageFrame }
            val sq = railSq
            f.shelves.forEachIndexed { i, s -> item(key = "s$i:${s.title}") { ShelfRow(m, a, s, 0, sq) } }
        }
    }

    // ---- items

    /** A tapped card: a song or video plays with the shelf's songs after it; an album, playlist or artist opens its page. */
    internal fun tap(m: BrowseModel, a: BrowseActions, s: YtmShelf, it: YtmItem) {
        if (it.playable) {
            val songs = s.playable
            a.playYtm(songs, songs.indexOfFirst { x -> x.id == it.id }.coerceAtLeast(0))
        } else m.openItem(Ytm.item(it), a)
    }

    // ---- loading

    private const val NEW_AGAIN_MS = 6L * 60 * 60_000
    private const val MOODS_AGAIN_MS = 24L * 60 * 60_000
    private const val MORE_PAGES = 2
    /** An answer without music stands no longer than this: it may be another one next time. */
    private const val EMPTY_MS = 60_000L
    private val noShelves: (YtmFeed) -> Boolean = { it.shelves.isEmpty() }
    /** The feeds whose last answer had no music, in this run alone. */
    private val empties = ConcurrentHashMap<String, YtmFeed>()

    init { YtmAuth.whenGone(empties::clear) }

    /** Keeps [f] for the next visit, unless it has no music, or is a stranger's in place of the account's. */
    private fun keep(key: String, f: YtmFeed, empty: (YtmFeed) -> Boolean) {
        if (empty(f)) { empties[key] = f; return }
        empties.remove(key)
        if (!Ytm.lost) YtmKeep.put(key, f)
    }
    /** The last pull to refresh: what was kept before it is asked for again. */
    @Volatile private var pulledAt = 0L

    /** A feed being read: [feed] what is shown (kept or fresh), [failed] the last reading of it did not come (what was kept may still be shown). */
    internal class FeedState(val feed: YtmFeed?, val failed: Boolean) {
        val loading: Boolean get() = feed == null && !failed
    }

    /**
     * [load] read off the main thread: what was kept first (memory at once, the disk a frame later), then fresh, unless what
     * is kept is no older than [freshMs] ([YtmAges]). [minds]: nor from before a change the user made in the account.
     * [kept]: [freshMs] counts from when it was kept, not only within this run. An answer that is [empty] is shown, but never
     * kept, and asked for again after [EMPTY_MS] (12-27: an empty home stood for hours, across starts of the app).
     */
    @Composable
    internal fun rememberFeed(key: String, again: Int, freshMs: Long = YtmAges.againMs, minds: Boolean = true, kept: Boolean = false,
                              empty: (YtmFeed) -> Boolean = noShelves, load: () -> YtmFeed): FeedState {
        YtmKeep.use(LocalContext.current.cacheDir)
        fun none() = empties[key]?.takeIf { YtmAges.fresh(key, minOf(freshMs, EMPTY_MS)) }
        fun saved() = YtmKeep.saved(key)?.takeUnless(empty)
        var feed by remember(key) { mutableStateOf(none() ?: YtmKeep.memory(key)?.takeUnless(empty)) }
        var failed by remember(key) { mutableStateOf(false) }
        LaunchedEffect(key) {
            if (feed == null) withContext(Dispatchers.IO) { saved() }?.let { if (feed == null) feed = it }
        }
        PageEffect(key, again) {
            (none() ?: (YtmKeep.memory(key) ?: feed)?.takeIf { !empty(it) && !empties.containsKey(key) && YtmAges.fresh(key, freshMs, minds) })?.let { f ->
                if (f !== feed || failed) whenLanded { feed = f; failed = false }
                return@PageEffect
            }
            if (kept && !empties.containsKey(key) && withContext(Dispatchers.IO) { YtmKeep.at(key).let { it > maxOf(pulledAt, System.currentTimeMillis() - freshMs) && saved()?.also { f -> feed = f } != null } }) return@PageEffect
            failed = false
            if (feed?.let(empty) == true) feed = null
            // (kept where it is read: it is there for the next time also if the page was covered meanwhile)
            val got = withContext(Dispatchers.IO) { runCatching { YtmAges.ask(key, { empty(it) || !Ytm.lost }) { load().also { keep(key, it, empty) } } } }
            got.getOrNull()?.let { f -> whenLanded { feed = f } }
            if (got.isFailure && got.exceptionOrNull() is kotlinx.coroutines.CancellationException) throw got.exceptionOrNull()!!
            if (got.isFailure) whenLanded { failed = true }
        }
        return FeedState(feed, failed)
    }
}

const val TAG_YTM_CHIPS = "ytm_home_chips"
const val TAG_YTM_MOODS = "ytm_explore_moods"
