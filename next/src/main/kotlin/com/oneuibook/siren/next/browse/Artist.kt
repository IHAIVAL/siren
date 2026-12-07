package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * An artist's popular songs and releases; from Spotify's web player (PORT_PLAN P6, old Pages.loadArtistTracks) the real top
 * songs, "Fans also like" and "About" in one profile answer ([overview]).
 */
object ArtistLoad {
    private val SPOTIFY_ID = Regex("[A-Za-z0-9]{22}")

    /** Siren's web-player path for the artist's real top songs, related artists and About (null: not a Spotify id). */
    fun overviewPath(id: String): String? = if (SPOTIFY_ID.matches(id)) "/artists/$id/overview" else null

    /**
     * The answers the artist's page reads (its own, the web player's profile, top songs, releases): pinned for "my"
     * artists (ARTIST_PAGE_PLAN K5).
     */
    fun paths(id: String): List<String> = listOfNotNull("/artists/$id", overviewPath(id), "/artists/$id/top-tracks?market=from_token") +
        KINDS.map { kindPath(id, it) } + (0 until MAX_RELEASES step PAGE).map { allPath(id, it) }

    /** The kinds of releases asked one by one of the developer API (A3), its most for a development app (10) each. */
    private val KINDS = listOf("album", "single", "compilation")

    /** A page of all the artist's releases, every kind in one list, newest first (A1: the web player's own list). */
    private const val PAGE = 50

    /** The most releases read for one artist (A1: 4 pages; past these the "Show all" page has what was read). */
    const val MAX_RELEASES = 200

    fun allPath(id: String, offset: Int) = "/artists/$id/albums?include_groups=album,single,compilation&limit=$PAGE&offset=$offset"

    fun kindPath(id: String, kind: String) = "/artists/$id/albums?include_groups=$kind&limit=10"

    /** What the last artist page read of the releases (the self-test's line). */
    @Volatile var last: String = "none yet"

    /** The artist id of one of [paths] (null: not an artist's answer). */
    fun artistOf(path: String): String? = if (path.startsWith("/artists/")) path.removePrefix("/artists/").substringBefore('/').substringBefore('?').takeIf { it.isNotEmpty() && it.all(Char::isLetterOrDigit) } else null

    /** The web player's profile answer ({tracks, artists, about}), waiting for its page; null when there is none. */
    fun overview(s: SpotifyBrowse, it: BrowseItem): JSONObject? = overviewPath(it.id)?.let { p -> s.web(p, true) }

    /** 0 album, 1 single/EP, 2 appears on, 3 compilation (old classifyBucket). */
    fun bucket(it: BrowseItem): Int = when (it.albumType) { "single" -> 1; "appears_on" -> 2; "compilation" -> 3; else -> 0 }

    /** Top songs; where Spotify no longer gives them to apps in development mode, the artist's songs found by search. */
    fun top(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> {
        // (a fresh web-player profile has the real ones: nothing sent)
        overviewPath(it.id)?.let { p -> Items.tracksOf(s.web(p, false)?.optJSONArray("tracks"), 10) }?.takeIf { l -> l.isNotEmpty() }?.let { l -> return l }
        val a = runCatching { s.get("/artists/${it.id}/top-tracks?market=from_token").optJSONArray("tracks") }.getOrNull()
        val l = Items.tracksOf(a, 10)
        if (l.isNotEmpty()) return l
        return Items.tracksOf(s.search("track", "artist:\"${it.title}\""), 10).filter { t -> t.subtitle.contains(it.title, ignoreCase = true) }
    }

    /**
     * Albums, singles and compilations, newest first, each once (appears-on is left out, as the old rails). 0.0.17 b67
     * ("앨범 또 왜 안뜨냐"): asked one kind at a time, the web player answered each with the newest 10 of any kind, and
     * an artist with many new singles had no albums. A1: the web player's whole list, read page by page (up to
     * [MAX_RELEASES]) and split by kind on the page; A3: when the web player cannot answer, the developer API one kind
     * at a time, 10 each, as before.
     */
    fun releases(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> {
        all(s, it.id)?.let { l ->
            val r = Items.newestFirst(Items.distinctByName(l))
            note(r, "web", l.size)
            return r
        }
        val out = ArrayList<BrowseItem>()
        for (g in KINDS) {
            runCatching { Items.of(s.page(kindPath(it.id, g))) }.getOrNull()
                ?.forEach { r -> out += if (r.albumType.isEmpty()) r.copy(albumType = g) else r }
        }
        val r = Items.newestFirst(Items.distinctByName(out))
        note(r, "api", out.size)
        return r
    }

    /**
     * Every release from the web player's list ([SpotifyBrowse.web]: kept while fresh, never the developer API), page
     * by page to its total; null when not even the first page could be read.
     */
    fun all(s: SpotifyBrowse, id: String): List<BrowseItem>? {
        if (!SPOTIFY_ID.matches(id)) return null
        val out = ArrayList<BrowseItem>()
        var offset = 0
        while (offset < MAX_RELEASES) {
            val o = s.web(allPath(id, offset), true) ?: break
            val items = o.optJSONArray("items") ?: break
            Items.of(items).forEach { r -> out += if (r.albumType.isEmpty()) r.copy(albumType = "album") else r }
            offset += PAGE
            if (items.length() < PAGE || offset >= o.optInt("total", 0)) return out
        }
        return if (offset == 0) null else out
    }

    private fun note(l: List<BrowseItem>, from: String, read: Int) {
        val c = IntArray(4).also { n -> l.forEach { n[bucket(it)]++ } }
        last = "all $read (albums ${c[0]}, singles/EPs ${c[1]}, compilations ${c[3]}), from $from"
    }
}

/** The wide arrangement of the artist page (G12 12-2) from this page width on; narrower pages keep the one column. */
const val ARTIST_WIDE_MIN = com.oneuibook.siren.next.layout.WindowKind.WIDE_MIN_W

/**
 * The width the page's arrangement goes by (12-2 rule 1): the page's own width, not the window's, so half a split
 * screen counts as narrow; while the player opens beside it the page is still at its full width but is going to the
 * narrower one ([SplitMove]), and the arrangement takes that one at once instead of jumping when the page is resized.
 */
fun artistPageW(pageDp: Float, move: SplitMove?): Float =
    if (move != null && move.k().coerceIn(0f, 1f) > 0.02f) minOf(pageDp, move.toW) else pageDp

@Composable
fun ArtistPage(m: BrowseModel, a: BrowseActions, item: BrowseItem, padding: PaddingValues) {
    val base = LocalLook.current
    val ctx = LocalContext.current
    val liked by m.checks.collectAsState()
    val info = rememberLoaded(m.spotify, "artist:" + item.id) { Items.item(m.spotify.get("/artists/${item.id}")) ?: item }
    val artist = (info as? Loaded.Ok)?.value ?: item
    val top = rememberLoaded(m.spotify, "top:" + item.id) { ArtistLoad.top(m.spotify, item) }
    val rel = rememberLoaded(m.spotify, "rel:" + item.id) { ArtistLoad.releases(m.spotify, item) }
    // (old: the search's songs show first, the web player's real ones replace them with "Fans also like" and "About")
    val ov = rememberLoaded(m.spotify, "ov:" + item.id) { ArtistLoad.overview(m.spotify, item) }
    val ovJ = (ov as? Loaded.Ok)?.value
    val topL = Items.tracksOf(ovJ?.optJSONArray("tracks"), 10).ifEmpty { (top as? Loaded.Ok)?.value.orEmpty() }
    if (topL.isNotEmpty()) LaunchedEffect(topL) { m.liked.check(topL.map { it.id }) }
    var allTop by rememberSaveable(item.id) { mutableStateOf(false) }
    var filter by rememberSaveable(item.id) { mutableIntStateOf(0) }
    val follow = rememberFollow(m, item.id)
    fun play(i: Int, shuffle: Boolean = false) {
        val uris = topL.map { it.uri }
        if (shuffle) { if (uris.isNotEmpty()) a.playUris(uris.shuffled(), 0) }
        else a.playContext(item.uri, uris.getOrNull(i), uris, i)
    }
    // (ARTIST_PAGE_PLAN K1/A5) the kept record draws the head at once; brought up to date once the songs are in (L2)
    val keep = remember { com.oneuibook.siren.next.keep.ArtistKeep.of(ctx) }
    val apple = com.oneuibook.siren.next.settings.Looks.appleArtist
    var rec by remember(item.id) { mutableStateOf(keep.get(item.id)) }
    val spotImage = artist.bigImage ?: artist.image
    val settled = top !is Loaded.Loading && rel !is Loaded.Loading && ov !is Loaded.Loading
    LaunchedEffect(item.id) { withContext(Dispatchers.IO) { keep.opened(item.id) } }
    LaunchedEffect(item.id, apple, settled, spotImage) {
        val r = rec
        val spotNew = spotImage != null && r?.spotUrl != spotImage
        if (!settled && r != null) return@LaunchedEffect
        if (!spotNew && !(apple && (keep.due(r) || (r?.found == true && keep.file(item.id, com.oneuibook.siren.next.keep.ArtistKeep.HERO) == null)))) return@LaunchedEffect
        val titles = if (settled) topL.map { it.title } + (rel as? Loaded.Ok)?.value.orEmpty().map { it.title } else emptyList()
        rec = withContext(Dispatchers.IO) {
            val country = runCatching { m.spotify.fromSaved { m.spotify.get("/me") }.optString("country") }.getOrNull().orEmpty()
            com.oneuibook.siren.next.keep.ArtistFetch.refresh(keep, item.id, artist.title, titles, spotImage, country, apple && settled)
        } ?: rec
    }
    val shown = remember(rec, apple) { ArtistLook.shown(keep, rec, apple) }
    val look = if (shown != null) ArtistLook.of(base, shown.bg, shown.key, shown.text1) else base
    val state = rememberLazyListState()
    val dens = LocalDensity.current
    val past by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > with(dens) { 280.dp.toPx() } } }
    val move = LocalSplitMove.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
    // (12-2) the arrangement goes by the page's own width, and by the one it is going to while the split moves
    val wideLayout = artistPageW(maxWidth.value, move) >= ARTIST_WIDE_MIN
    CompositionLocalProvider(LocalLook provides look, LocalWash provides null) {
    PageFrame(artist.title, padding, onBack = { m.back() }, state = state, fullBleed = true, backdrop = if (shown != null) ArtistLook.backdrop(look.bg) else null) {
        item(key = "hero") {
            ArtistHero(artist.title, spotImage, shown, follow, past, onPlay = { play(0) }, onShuffle = { play(0, true) })
        }
        val releases = (rel as? Loaded.Ok)?.value
        if (wideLayout) {
            // (12-2) the newest release and the popular songs side by side under the head, Apple's own arrangement
            if (topL.isEmpty() && releases == null) item(key = "wideTop") { Spinner(120) }
            else item(key = "wideTop") {
                ArtistWideTop(releases?.firstOrNull(), topL, { t -> t.id in liked }, { r -> m.openItem(r, a) }, { i -> play(i) })
            }
            for ((label, bucket, which) in listOf(Triple(R.string.albums, 0, 1), Triple(R.string.singles_eps, 1, 2), Triple(R.string.compilations, 3, 3))) {
                val l = releases.orEmpty().filter { ArtistLoad.bucket(it) == bucket }
                if (l.isEmpty()) continue
                item(key = "rel$bucket") {
                    ReleaseRail(ctx.getString(label), l, { m.open(Route.Releases(releases.orEmpty(), which)) }) { r -> m.openItem(r, a) }
                }
            }
        } else {
        if (top !is Loaded.Ok || topL.isNotEmpty()) item(key = "topHead") { SectionTitle(ctx.getString(R.string.popular_songs)) }
        when (if (topL.isNotEmpty()) Loaded.Ok(topL, true) else top) {
            Loaded.Loading -> item { Spinner(120) }
            is Loaded.Failed -> {}
            is Loaded.Ok -> {
                val shown = if (allTop) topL else topL.take(5)
                shown.forEachIndexed { i, t -> item(key = "t$i") { TrackRow(t, t.id in liked, { play(i) }) } }
                if (!allTop && topL.size > 5) item { ShowAll(ctx.getString(R.string.show_all)) { allTop = true } }
            }
        }
        }
        val related = Items.of(ovJ?.optJSONArray("artists")).filter { it.isArtist }
        if (related.isNotEmpty()) item(key = "related") {
            val size = rememberWin().squareDp.dp
            Column {
                SectionTitle(ctx.getString(R.string.artist_related))
                Rail(related, size, 10, key = { it.uri }) { _, r -> ArtistCard(r, size) { m.openItem(r, a) } }
            }
        }
        ovJ?.optJSONObject("about")?.takeIf { it.length() > 0 }?.let { about -> item(key = "about") { ArtistAbout(about) } }
        // (12-2: the wide arrangement has the releases in rails of their own above, with no chip row)
        if (!wideLayout) item(key = "discog") {
            when {
                rel is Loaded.Loading -> Spinner(64)
                releases.isNullOrEmpty() -> {}
                else -> Discography(m, a, releases, filter) { filter = it }
            }
        }
    }
    }
    }
}

/**
 * (G12 12-2) The row under the head on a wide page: at the left the newest release as one large cover with its date,
 * title and song count; at the right the popular songs in cards of three rows ([PopularPages]), paged
 * sideways, so ten songs are all there and no "Show all" line is needed. Siren's own rows and buttons: Apple's ＋ on
 * the release and its music-video shelf are not here (no such action on this page, and no video list in Siren's data).
 */
@Composable
private fun ArtistWideTop(latest: BrowseItem?, top: List<BrowseItem>, liked: (BrowseItem) -> Boolean,
                          open: (BrowseItem) -> Unit, play: (Int) -> Unit) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(0.45f)) {
            SectionTitle(ctx.getString(R.string.artist_latest), modifier = Modifier.testTag(TAG_ARTIST_LATEST_HEAD))
            if (latest != null) LatestRelease(latest) { open(latest) }
        }
        Column(Modifier.weight(0.55f)) {
            SectionTitle(ctx.getString(R.string.popular_songs), modifier = Modifier.testTag(TAG_ARTIST_TOP_HEAD))
            if (top.isNotEmpty()) PopularPages(top.take(10), liked, play)
        }
    }
}

/**
 * (12-2) The popular songs beside the newest release: the ten of them in cards of three rows ([TrackRow] as everywhere
 * else, the liked ✓ and tap to play), paged sideways and snapping; the card is [POPULAR_PEEK] dp narrower than its
 * side of the page, so the next card shows at the edge and no "Show all" line is needed.
 */
@Composable
private fun PopularPages(top: List<BrowseItem>, liked: (BrowseItem) -> Boolean, play: (Int) -> Unit) {
    val look = LocalLook.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // the page margin at the start, the gap and the peek at the end: the next card's edge is POPULAR_PEEK dp wide
        val cardW = (maxWidth - PAGE_MARGIN.dp - POPULAR_GAP.dp - POPULAR_PEEK.dp).coerceAtLeast(200.dp)
        val state = rememberLazyListState()
        LazyRow(state = state, contentPadding = PaddingValues(start = PAGE_MARGIN.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(POPULAR_GAP.dp), flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Start),
            modifier = Modifier.testTag(TAG_ARTIST_TOP_PAGES)) {
            itemsIndexed(top.chunked(3)) { ci, group ->
                val shape = RoundedCornerShape(22.dp)
                Column(Modifier.width(cardW).background(look.card, shape)
                    .border(0.6.dp, if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000), shape).padding(vertical = 4.dp)) {
                    group.forEachIndexed { r, t ->
                        if (r > 0) RowSeparator()
                        TrackRow(t, liked(t), { play(ci * 3 + r) })
                    }
                }
            }
        }
    }
}

/** How much of the next card of songs shows at the edge of its side of the page, and the gap between cards (12-2). */
private const val POPULAR_PEEK = 28
private const val POPULAR_GAP = 12

/** The newest release (12-2): a large cover, the date, the title and the song count; tapped, the album opens. */
@Composable
private fun LatestRelease(it: BrowseItem, onClick: () -> Unit) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = PAGE_MARGIN.dp)) {
        val size = min(maxWidth, 240.dp)
        Column(Modifier.width(size).pressable(Press.ROW, onClick).testTag(TAG_ARTIST_LATEST)) {
            Art(it.bigImage ?: it.image, Modifier.size(size), RoundedCornerShape(20.dp), rim = true)
            if (it.releaseDate.isNotEmpty()) BasicText(releaseDateText(it.releaseDate), Modifier.padding(top = 10.dp),
                style = Type.cardSub.copy(color = look.text2), maxLines = 1)
            BasicText(it.title, Modifier.padding(top = 2.dp), style = Type.cardTitle.copy(color = look.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (it.count > 0) BasicText(ctx.getString(R.string.n_tracks, it.count), Modifier.padding(top = 2.dp),
                style = Type.cardSub.copy(color = look.text2), maxLines = 1)
        }
    }
}

/** A release date as the phone writes dates ("2025-01-01" → 1 Jan 2025); a year or a month alone stays the year. */
internal fun releaseDateText(d: String): String = if (d.length < 10) d.take(4) else runCatching {
    java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
        .format(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(d)!!)
}.getOrDefault(d.take(4))

/** (12-2) One kind of release as a rail, with "Show all" to the full list when there are more than the rail shows. */
@Composable
private fun ReleaseRail(title: String, l: List<BrowseItem>, onAll: () -> Unit, onItem: (BrowseItem) -> Unit) {
    val ctx = LocalContext.current
    val size = rememberWin().squareDp.dp
    Column {
        SectionTitle(title)
        Rail(l.take(10), size, 10, key = { it.uri }) { _, r -> ReleaseCard(r, size) { onItem(r) } }
        if (l.size > 10) ShowAll(ctx.getString(R.string.show_all) + "  " + l.size, onAll)
    }
}

internal const val TAG_ARTIST_LATEST = "artist_latest"
internal const val TAG_ARTIST_LATEST_HEAD = "artist_latest_head"
internal const val TAG_ARTIST_TOP_HEAD = "artist_top_head"
internal const val TAG_ARTIST_TOP_PAGES = "artist_top_pages"

/**
 * "About" from the web player's profile (old Pages.showArtistExtras): monthly listeners, followers · world rank, the
 * biography (Spotify's HTML as plain text, four lines until tapped) and up to five cities, on a card.
 */
@Composable
private fun ArtistAbout(about: JSONObject) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    val nf = remember { java.text.NumberFormat.getIntegerInstance() }
    val monthly = about.optLong("monthly_listeners", 0)
    val line = listOfNotNull(
        about.optLong("followers", 0).takeIf { it > 0 }?.let { ctx.getString(R.string.artist_followers, nf.format(it)) },
        about.optInt("world_rank", 0).takeIf { it > 0 }?.let { ctx.getString(R.string.artist_world_rank, it) },
    ).joinToString(" · ")
    val bio = remember(about) {
        about.optString("biography", "").takeIf { it.isNotEmpty() }?.let { android.text.Html.fromHtml(it, 0).toString().trim() }.orEmpty()
    }
    val cities = about.optJSONArray("top_cities")
    if (monthly <= 0 && line.isEmpty() && bio.isEmpty() && (cities == null || cities.length() == 0)) return
    var open by remember(about) { mutableStateOf(false) }
    Column {
        SectionTitle(ctx.getString(R.string.artist_about))
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().background(look.card, RoundedCornerShape(26.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp)) {
            if (monthly > 0) BasicText(ctx.getString(R.string.artist_monthly, nf.format(monthly)),
                style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = look.text))
            if (line.isNotEmpty()) BasicText(line, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 13.sp, color = look.text2))
            if (bio.isNotEmpty()) BasicText(bio, Modifier.padding(top = 12.dp).pressable(Press.ROW, { open = !open }),
                style = TextStyle(fontSize = 14.sp, color = look.text, lineHeight = 14.sp * 1.15f * 1.2f),
                maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
            if (cities != null && cities.length() > 0) {
                BasicText(ctx.getString(R.string.artist_cities), Modifier.padding(top = 14.dp),
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.text))
                for (i in 0 until minOf(5, cities.length())) {
                    val c = cities.optJSONObject(i) ?: continue
                    val where = c.optString("city") + (c.optString("country").let { if (it.isEmpty()) "" else ", $it" })
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(where, Modifier.weight(1f), style = TextStyle(fontSize = 13.5.sp, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(ctx.getString(R.string.artist_city_listeners, nf.format(c.optLong("listeners"))),
                            style = TextStyle(fontSize = 13.sp, color = look.text2))
                    }
                }
            }
        }
    }
}

/** Releases with chips (all / albums / singles and EPs / compilations) over a rail of covers with titles under them. */
@Composable
private fun Discography(m: BrowseModel, a: BrowseActions, all: List<BrowseItem>, filter: Int, pick: (Int) -> Unit) {
    val ctx = LocalContext.current
    val win = rememberWin()
    val counts = IntArray(4).also { c -> all.forEach { c[ArtistLoad.bucket(it)]++ } }
    val want = when (filter) { 1 -> 0; 2 -> 1; 3 -> 3; else -> -1 }
    val l = if (want < 0) all else all.filter { ArtistLoad.bucket(it) == want }
    Column {
        SectionTitle(ctx.getString(R.string.discography) + "  " + all.size)
        val labels = listOf(R.string.discog_all to all.size, R.string.albums to counts[0], R.string.singles_eps to counts[1], R.string.compilations to counts[3])
        LazyRow(contentPadding = PaddingValues(horizontal = PAGE_MARGIN.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            labels.forEachIndexed { i, (res, n) -> if (i == 0 || n > 0) item { Chip(ctx.getString(res), i == filter) { pick(i) } } }
        }
        val size = win.squareDp.dp
        Rail(l.take(10), size, 10, key = { it.uri }) { _, it -> ReleaseCard(it, size) { m.openItem(it, a) } }
        if (l.size > 10) ShowAll(ctx.getString(R.string.show_all) + "  " + l.size) { m.open(Route.Releases(all, filter)) }
    }
}

/** Cover with the title and year under it (old squareCard with labelRelease). */
@Composable
fun ReleaseCard(it: BrowseItem, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val look = LocalLook.current
    Column(Modifier.width(size).pressable(Press.ROW, onClick)) {
        Art(it.image, Modifier.size(size), RoundedCornerShape(20.dp), rim = true)
        BasicText(it.title, Modifier.fillMaxWidth().padding(top = 8.dp), style = Type.cardTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(it.releaseDate.take(4), Modifier.padding(top = 2.dp), style = Type.cardSub.copy(color = look.text2), maxLines = 1)
    }
}

class Follow(val on: Boolean, val toggle: () -> Unit)

/** Whether the user follows the artist (from the kept list of followed artists, C2), and the switch. */
@Composable
internal fun rememberFollow(m: BrowseModel, id: String): Follow {
    var on by remember(id) { mutableStateOf(false) }
    var busy by remember(id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val s = m.spotify
    LaunchedEffect(id) {
        on = withContext(Dispatchers.IO) {
            // (API_MIN_PLAN C2: from the kept list of followed artists, not asked on every artist page)
            runCatching { SavedLists.artistFollowed(s, id) }.getOrDefault(false)
        }
    }
    return Follow(on) {
        if (busy) return@Follow
        busy = true
        val want = !on
        on = want
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val method = if (want) "PUT" else "DELETE"
                runCatching { s.change(method, "/me/library?uris=" + SpotifyBrowse.enc("spotify:artist:$id")) }
                    .recoverCatching { s.change(method, "/me/following?type=artist&ids=$id") }.isSuccess
            }
            if (!ok) on = !want
            busy = false
        }
    }
}

/** An artist's releases in full: chips, then a grid of covers (old ReleasesPage). */
@Composable
fun ReleasesPage(m: BrowseModel, a: BrowseActions, r: Route.Releases, padding: PaddingValues) {
    val ctx = LocalContext.current
    val win = rememberWin()
    var filter by rememberSaveable { mutableIntStateOf(r.filter) }
    val counts = IntArray(4).also { c -> r.all.forEach { c[ArtistLoad.bucket(it)]++ } }
    val want = when (filter) { 1 -> 0; 2 -> 1; 3 -> 3; else -> -1 }
    val l = if (want < 0) r.all else r.all.filter { ArtistLoad.bucket(it) == want }
    PageFrame(ctx.getString(R.string.discography), padding, onBack = { m.back() }) {
        item {
            val labels = listOf(R.string.discog_all to r.all.size, R.string.albums to counts[0], R.string.singles_eps to counts[1], R.string.compilations to counts[3])
            LazyRow(contentPadding = PaddingValues(horizontal = PAGE_MARGIN.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                labels.forEachIndexed { i, (res, n) -> if (i == 0 || n > 0) item { Chip(ctx.getString(res), i == filter) { filter = i } } }
            }
        }
        item {
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = PAGE_MARGIN.dp)) {
                val cols = maxOf(2, ((maxWidth.value + 12) / (win.squareDp + 12)).toInt())
                val w = (maxWidth - 12.dp * (cols - 1)) / cols
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    l.chunked(cols).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { ReleaseCard(it, w) { m.openItem(it, a) } }
                        }
                    }
                }
            }
        }
    }
}
