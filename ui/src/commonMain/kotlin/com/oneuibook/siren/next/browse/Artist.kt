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
import androidx.compose.runtime.computedStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import kotlinx.coroutines.flow.first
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

    /**
     * Top songs; where Spotify no longer gives them to apps in development mode, the artist's songs found by search. Throws
     * when neither was answered: no songs then is not the artist's having none.
     */
    fun top(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> {
        // (a fresh web-player profile has the real ones: nothing sent)
        overviewPath(it.id)?.let { p -> Items.tracksOf(s.web(p, false)?.optJSONArray("tracks"), 10) }?.takeIf { l -> l.isNotEmpty() }?.let { l -> return l }
        val a = runCatching { s.get("/artists/${it.id}/top-tracks?market=from_token").optJSONArray("tracks") }
        val l = Items.tracksOf(a.getOrNull(), 10)
        if (l.isNotEmpty()) return l
        val found = runCatching { s.page(SpotifyBrowse.searchPath("track", "artist:\"${it.title}\""), "tracks") }
        if (a.isFailure) found.getOrThrow()
        return Items.tracksOf(found.getOrNull(), 10).filter { t -> t.subtitle.contains(it.title, ignoreCase = true) }
    }

    /**
     * Albums, singles and compilations, newest first, each once (appears-on is left out, as the old rails). 0.0.17 b67
     * ("앨범 또 왜 안뜨냐"): asked one kind at a time, the web player answered each with the newest 10 of any kind, and
     * an artist with many new singles had no albums. A1: the web player's whole list, read page by page (up to
     * [MAX_RELEASES]) and split by kind on the page; A3: when the web player cannot answer, the developer API one kind
     * at a time, 10 each, as before. Throws when none of it was answered.
     */
    fun releases(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> {
        all(s, it.id)?.let { l ->
            val r = Items.newestFirst(Items.distinctByName(l))
            note(r, "web", l.size)
            return r
        }
        val out = ArrayList<BrowseItem>()
        val kinds = KINDS.map { g -> g to runCatching { Items.of(s.page(kindPath(it.id, g))) } }
        if (kinds.all { (_, r) -> r.isFailure }) kinds.last().second.getOrThrow()
        for ((g, l) in kinds) l.getOrNull()?.forEach { r -> out += if (r.albumType.isEmpty()) r.copy(albumType = g) else r }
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
    // (YTM mode, docs/YTM_MODE.md: a YouTube Music artist is this same page, read from YouTube Music in one answer —
    // its songs, albums and singles, "fans also like" and description — then its all-songs list behind it)
    val ytm = com.oneuibook.siren.next.ytm.Ytm.isYtm(item)
    var again by remember(item.id) { mutableIntStateOf(0) }
    val yp = if (ytm) rememberYtmPage(item, again) else null
    val ypage = (yp as? Loaded.Ok)?.value
    val ytmMore = if (ytm) rememberYtmMore(ypage?.moreSongs.orEmpty()) else emptyList()
    val info = yp?.map { it.head } ?: rememberLoaded(m.spotify, "artist:" + item.id to again) { Items.item(m.spotify.get("/artists/${item.id}")) ?: item }
    val artist = (info as? Loaded.Ok)?.value ?: item
    val top = yp?.map { it.songs } ?: rememberLoaded(m.spotify, "top:" + item.id to again) { ArtistLoad.top(m.spotify, item) }
    val rel = yp?.map { it.releases } ?: rememberLoaded(m.spotify, "rel:" + item.id to again) { ArtistLoad.releases(m.spotify, item) }
    // (old: the search's songs show first, the web player's real ones replace them with "Fans also like" and "About")
    val ov = yp?.map { p -> JSONObject().also { o -> YtmPages.aboutJson(p.about, p.heard)?.let { o.put("about", it) } } }
        ?: rememberLoaded(m.spotify, "ov:" + item.id to again) { ArtistLoad.overview(m.spotify, item) }
    val ovJ = (ov as? Loaded.Ok)?.value
    val topL = (if (ytm) ytmMore else Items.tracksOf(ovJ?.optJSONArray("tracks"), 10)).ifEmpty { (top as? Loaded.Ok)?.value.orEmpty() }
    if (topL.isNotEmpty() && !ytm) PageEffect(topL) { m.liked.check(topL.map { it.id }) }
    var allTop by rememberSaveable(item.id) { mutableStateOf(false) }
    var filter by rememberSaveable(item.id) { mutableIntStateOf(0) }
    // (following is Spotify's; a YouTube Music artist's is its channel's subscribe button, signed in only: 12-12 item 3,
    // upstream Prism B1A2)
    val follow = if (ytm) rememberSubscribe(m, item.uri, ypage) else rememberFollow(m, item.id)
    fun play(i: Int, shuffle: Boolean = false) {
        if (ytm) {
            val songs = topL.map { com.oneuibook.siren.next.ytm.Ytm.ytmItem(it) }
            if (songs.isEmpty()) return
            if (shuffle) a.playYtm(songs.shuffled(), 0, item.uri, artist.title) else a.playYtm(songs, i, item.uri, artist.title)
            return
        }
        val uris = topL.map { it.uri }
        if (shuffle) { if (uris.isNotEmpty()) a.playUris(uris.shuffled(), 0) }
        else a.playContext(item.uri, uris.getOrNull(i), uris, i)
    }
    // (ARTIST_PAGE_PLAN K1/A5) the kept record draws the head at once; brought up to date once the songs are in (L2)
    val keep = remember { com.oneuibook.siren.next.keep.ArtistKeep.of(ctx) }
    val apple = com.oneuibook.siren.next.settings.Looks.appleArtist
    var rec by remember(item.id) { mutableStateOf(keep.get(item.id)) }
    val spotImage = artist.bigImage ?: artist.image
    // (2.0.0 b68 item 17 R4) Apple's round photo and logo asked as wide as this screen draws them
    val px = ArtistArt.Px.of(LocalDensity.current.density)
    val settled = top !is Loaded.Loading && rel !is Loaded.Loading && ov !is Loaded.Loading
    PageEffect(item.id) { withContext(Dispatchers.IO) { keep.opened(item.id) } }
    // (2.0.0 b68 item 17 R1) Apple is asked as soon as any of the artist's titles are known — the playing song's and its
    // record's (R5), the ones kept from an earlier visit, or the first of Spotify's lists to come — instead of after all
    // three lists. Until the lists and the artist's own name are in, Apple's "not this artist" is not kept (fewer titles
    // or a name from elsewhere could say it wrongly): the record stays due and is asked again with everything.
    val known = topL.map { it.title } + (rel as? Loaded.Ok)?.value.orEmpty().map { it.title }
    val knownNow by rememberUpdatedState(known)
    val allIn by rememberUpdatedState(settled && info !is Loaded.Loading)
    val nameNow by rememberUpdatedState(artist.title)
    val openedAt = remember(item.id) { android.os.SystemClock.elapsedRealtime() }
    PageEffect(item.id, apple, spotImage) {
        fun appleDue(r: com.oneuibook.siren.next.keep.ArtistKeep.Rec?) =
            apple && (keep.due(r) || (r?.found == true && keep.file(item.id, com.oneuibook.siren.next.keep.ArtistKeep.HERO) == null))
        val spotNew = spotImage != null && rec?.spotUrl != spotImage
        if (!spotNew && !appleDue(rec)) return@PageEffect
        val (country, before) = if (ytm) "" to com.oneuibook.siren.next.keep.ArtistFetch.hints(item.id) else withContext(Dispatchers.IO) {
            runCatching { m.spotify.fromSaved { m.spotify.get("/me") }.optString("country") }.getOrNull().orEmpty() to
                (com.oneuibook.siren.next.keep.ArtistFetch.hints(item.id) +
                    runCatching { com.oneuibook.siren.next.keep.ArtistAhead.keptTitles(m.spotify, item.id) }.getOrDefault(emptyList()))
        }
        suspend fun fetch(final: Boolean) {
            val titles = (before + knownNow).distinct()
            val name = nameNow
            val got = withContext(Dispatchers.IO) {
                com.oneuibook.siren.next.keep.ArtistFetch.refresh(keep, item.id, name, titles, spotImage, country, apple && titles.isNotEmpty(),
                    px = px, final = final, who = "page", waited = android.os.SystemClock.elapsedRealtime() - openedAt) { r ->
                    // (2.0.0 b68 item 17 R2) each stage drawn as it is kept
                    launch { whenLanded { rec = r } }
                }
            }
            whenLanded { rec = got ?: rec }
        }
        // (Spotify's photo and its colours need no titles: drawn while the first titles are awaited)
        if (spotNew && apple && before.isEmpty() && knownNow.isEmpty()) fetch(false)
        snapshotFlow { !apple || before.isNotEmpty() || knownNow.isNotEmpty() || allIn }.first { it }
        val final = allIn
        fetch(final)
        if (!final && appleDue(rec)) {
            snapshotFlow { allIn }.first { it }
            fetch(true)
        }
    }
    val shown = remember(rec, apple) { ArtistLook.shown(keep, rec, apple) }
    val look = if (shown != null) ArtistLook.of(base, shown.bg, shown.key, shown.text1) else base.solid()
    PageColour(m, if (shown != null) look.bg else null)
    val state = rememberLazyListState()
    val dens = LocalDensity.current
    val lead = coverLead()
    val past by remember(lead) { computedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > with(dens) { (280.dp + lead).toPx() } } }
    val move = LocalSplitMove.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
    // (12-2) the arrangement goes by the page's own width, and by the one it is going to while the split moves
    val wideLayout = artistPageW(LocalPageHead.current.let { maxWidth - it.start - it.end }.value, move) >= ARTIST_WIDE_MIN
    CompositionLocalProvider(LocalLook provides look, LocalWash provides null) {
    PageFrame(artist.title, padding, onBack = { m.back() }, state = state, fullBleed = true, backdrop = if (shown != null) ArtistLook.backdrop(look.bg) else null) {
        item(key = "hero") {
            ArtistHero(artist.title, spotImage, shown, follow, past, onPlay = { play(0) }, onShuffle = { play(0, true) },
                scrolled = { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else 0f })
        }
        places(m, a, item.copy(title = artist.title), topL, top is Loaded.Loading, centred = true)
        val releases = (rel as? Loaded.Ok)?.value
        // (what did not come says so in its place and can be asked for again; neither came: said once for the page)
        val noSongs = (top as? Loaded.Failed)?.takeIf { topL.isEmpty() }
        val noReleases = rel as? Loaded.Failed
        if (noSongs != null && noReleases != null) item(key = "failed") { LoadFailed(if (noReleases.code == 429) noReleases else noSongs) { again++ } }
        else if (wideLayout) {
            // (12-2) the newest release and the popular songs side by side under the head, Apple's own arrangement
            if (topL.isEmpty() && releases == null) { if (top is Loaded.Loading || rel is Loaded.Loading) item(key = "wideTop") { Skeleton.TrackRows(5) } }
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
            if (noSongs != null && rel !is Loaded.Loading) item(key = "topFailed") { Column { SectionTitle(ctx.getString(R.string.popular_songs)); LoadFailed(noSongs) { again++ } } }
            if (noReleases != null && top !is Loaded.Loading) item(key = "relFailed") { Column { SectionTitle(ctx.getString(R.string.discography)); LoadFailed(noReleases) { again++ } } }
        } else {
        if (top !is Loaded.Ok || topL.isNotEmpty()) item(key = "topHead") { SectionTitle(ctx.getString(R.string.popular_songs)) }
        when (if (topL.isNotEmpty()) Loaded.Ok(topL, true) else top) {
            Loaded.Loading -> item { Skeleton.TrackRows(5) }
            is Loaded.Failed -> noSongs?.let { f -> item(key = "topFailed") { LoadFailed(f) { again++ } } }
            is Loaded.Ok -> {
                val shown = if (allTop) topL else topL.take(5)
                shown.forEachIndexed { i, t -> item(key = "t$i") { TrackRow(t, t.id in liked, { play(i) }) } }
                if (!allTop && topL.size > 5) item { ShowAll(ctx.getString(R.string.show_all)) { allTop = true } }
            }
        }
        }
        val related = ypage?.related ?: Items.of(ovJ?.optJSONArray("artists")).filter { it.isArtist }
        if (related.isNotEmpty()) item(key = "related") {
            val size = rememberRailDp()
            Column {
                SectionTitle(ctx.getString(R.string.artist_related))
                Rail(related, size, 10, key = { it.uri }) { _, r -> ArtistCard(r, size) { m.openItem(r, a) } }
            }
        }
        ovJ?.optJSONObject("about")?.takeIf { it.length() > 0 }?.let { about -> item(key = "about") { ArtistAbout(about) } }
        // (12-2: the wide arrangement has the releases in rails of their own above, with no chip row)
        if (!wideLayout && (noSongs == null || noReleases == null)) item(key = "discog") {
            when {
                rel is Loaded.Loading -> Skeleton.ReleaseRail(rememberRailDp())
                noReleases != null -> Column { SectionTitle(ctx.getString(R.string.discography)); LoadFailed(noReleases) { again++ } }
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
 * title and song count; at the right the popular songs in cards of three rows, so ten songs are all there and no
 * "Show all" line is needed. (user 12-07 22:22 KST, Apple Music's recording, "동작 개선") the newest release and the
 * cards are one row swiped sideways together, each stopping at the page margin; at rest the cover is as tall as the
 * first card and the cards follow it a gap away (item 28), the next one [POPULAR_PEEK] dp at the edge. (user 12-27 "이런
 * 화면은 인기곡 타일 두개씩 띄워도 되잖아") Two cards beside each other where the page has the room ([popularAcross]). Siren's own rows and buttons: Apple's ＋
 * on the release and its music-video shelf are not here (no such action on this page, and no video list in Siren's data).
 */
@Composable
private fun ArtistWideTop(latest: BrowseItem?, top: List<BrowseItem>, liked: (BrowseItem) -> Boolean,
                          open: (BrowseItem) -> Unit, play: (Int) -> Unit) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val leftW = maxWidth * 0.45f
        // (2.0.0 b68 item 28, user "최신발매랑 인기곡 위아래 폭은 맞춰야지. 간격도 좀 더 붙여") the newest release's cover as
        // tall as the songs' card beside it, top and bottom edges level, and the card [POPULAR_GAP] after it, as the
        // cards are after each other; the cards take the width left (the next one's [POPULAR_PEEK] dp at the edge)
        val dens = LocalDensity.current
        var cardH by remember { mutableStateOf(0.dp) }
        val side = (if (cardH > 0.dp) cardH else 240.dp).coerceAtMost(leftW - POPULAR_GAP.dp).coerceAtLeast(120.dp)
        // (as the page's arrangement: by the width it is going to while the player opens beside it, so it changes once)
        val move = LocalSplitMove.current
        val pageW by remember(move, maxWidth) { derivedStateOf { artistPageW(maxWidth.value, move) } }
        val across = popularAcross(pageW, side.value, top.size)
        val cardW = popularCardW(maxWidth.value, side.value, across).dp
        val state = rememberLazyListState()
        val snap = rememberSnapFlingBehavior(state, SnapPosition.Start)
        RowsFollow(cardW to side) { LazyRow(state = state, contentPadding = PaddingValues(start = PAGE_MARGIN.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(POPULAR_GAP.dp), flingBehavior = snap,
            verticalAlignment = Alignment.Top, modifier = Modifier.testTag(TAG_ARTIST_TOP_PAGES).keysRail().mouseRail(state, snap)) {
            item(key = "latest") {
                Column(Modifier.width(side)) {
                    RowTitle(ctx.getString(R.string.artist_latest), Modifier.testTag(TAG_ARTIST_LATEST_HEAD))
                    if (latest != null) LatestRelease(latest, side) { open(latest) }
                }
            }
            itemsIndexed(top.take(10).chunked(3), key = { ci, _ -> "songs$ci" }) { ci, group ->
                Column(Modifier.width(cardW)) {
                    // the title over the first card only; the others keep its height, so every card's rows line up
                    if (ci == 0) RowTitle(ctx.getString(R.string.popular_songs), Modifier.testTag(TAG_ARTIST_TOP_HEAD))
                    else Box(Modifier.alpha(0f)) { RowTitle(ctx.getString(R.string.popular_songs)) }
                    val shape = RoundedCornerShape(22.dp)
                    Column(Modifier.fillMaxWidth()
                        .then(if (ci == 0) Modifier.testTag(TAG_ARTIST_TOP_CARD).onSizeChanged { cardH = with(dens) { it.height.toDp() } } else Modifier)
                        .background(look.card, shape)
                        .border(0.6.dp, if (look.dark) Color(0x18FFFFFF) else Color(0x0E000000), shape).padding(vertical = 4.dp)) {
                        group.forEachIndexed { r, t ->
                            if (r > 0) RowSeparator()
                            TrackRow(t, liked(t), { play(ci * 3 + r) })
                        }
                    }
                }
            }
        } }
    }
}

/** A [SectionTitle] inside the wide page's sideways row: its item already sits at the page margin. */
@Composable
private fun RowTitle(text: String, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    BasicText(text, modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 28.dp, bottom = 14.dp),
        style = Type.section.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** How much of the next card of songs shows at the edge of its side of the page, and the gap between cards (12-2). */
private const val POPULAR_PEEK = 28
private const val POPULAR_GAP = 12

/** The narrowest a card of songs is when two stand side by side: a song's row as wide as on a 360dp phone (12-27). */
internal const val POPULAR_TWO_MIN = 360f

/**
 * How many cards of songs stand side by side on a page [pageDp] wide after a cover [sideDp] wide: two where each keeps
 * [POPULAR_TWO_MIN], else one; one as well when the [songs] fill one card only. The cover counts as at least the 240dp it
 * has before the card beside it is measured, so the first frame has the same number as the next.
 */
internal fun popularAcross(pageDp: Float, sideDp: Float, songs: Int): Int =
    if (songs > 3 && popularCardW(pageDp, sideDp.coerceAtLeast(240f), 2) >= POPULAR_TWO_MIN) 2 else 1

/** How wide each of [across] cards is, with the next one's [POPULAR_PEEK] at the page's edge. */
internal fun popularCardW(pageDp: Float, sideDp: Float, across: Int): Float =
    ((pageDp - PAGE_MARGIN - sideDp - POPULAR_GAP * (across + 1) - POPULAR_PEEK) / across).coerceAtLeast(200f)

/** The newest release (12-2): a large cover, the date, the title and the song count; tapped, the album opens. */
@Composable
private fun LatestRelease(it: BrowseItem, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val look = LocalLook.current
    val ctx = LocalContext.current
    Column(Modifier.width(size).pressable(Press.ROW, onClick).testTag(TAG_ARTIST_LATEST)) {
        Art(it.bigImage ?: it.image, Modifier.size(size).testTag(TAG_ARTIST_LATEST_ART), RoundedCornerShape(20.dp), rim = true)
        if (it.releaseDate.isNotEmpty()) BasicText(releaseDateText(it.releaseDate), Modifier.padding(top = 10.dp),
            style = Type.cardSub.copy(color = look.text2), maxLines = 1)
        BasicText(it.title, Modifier.padding(top = 2.dp), style = Type.cardTitle.copy(color = look.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (it.count > 0) BasicText(ctx.getString(R.string.n_tracks, it.count), Modifier.padding(top = 2.dp),
            style = Type.cardSub.copy(color = look.text2), maxLines = 1)
    }
}

/** A release date as the phone writes dates ("2025-01-01" → 1 Jan 2025); a year or a month alone stays the year. */
internal fun releaseDateText(d: String): String = if (d.length < 10) d.take(4) else runCatching {
    java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
        .format(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(d)!!)
}.getOrDefault(d.take(4))

/**
 * (12-2) One kind of release as a rail of its newest ten; when they do not all fit across the page, a ">" by the title
 * opens the whole list of that kind in a grid (user 12-07 22:21 KST "앨범 분류 옆에 확장버튼을 넣어", Apple's own
 * "Singles & EPs >"; it replaces the "Show all" line under the rail).
 */
@Composable
private fun ReleaseRail(title: String, l: List<BrowseItem>, onAll: () -> Unit, onItem: (BrowseItem) -> Unit) {
    val size = rememberRailDp()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val more = !railFits(l.size, size.value, maxWidth.value)
        Column {
            MoreTitle(title, if (more) onAll else null)
            Rail(l.take(10), size, 10, key = { it.uri }, scaled = RailWidth.holdsCovers(l)) { _, r -> ReleaseCard(r, size) { onItem(r) } }
        }
    }
}

/** A [Rail] of [n] cards [cardDp] wide fits across [widthDp] whole (its start margin, the cards and the gaps between). */
internal fun railFits(n: Int, cardDp: Float, widthDp: Float): Boolean =
    n <= 10 && PAGE_MARGIN + n * cardDp + (n - 1).coerceAtLeast(0) * RAIL_GAP <= widthDp

/** The gap between a [Rail]'s cards at the gap the release rails ask (10, plus the rail's own 4). */
private const val RAIL_GAP = 14f

/**
 * A section title as [SectionTitle], with a ">" right after the text when [onMore] is there: the title and the mark
 * together are the button (Apple's "Albums >").
 */
@Composable
internal fun MoreTitle(text: String, onMore: (() -> Unit)?, modifier: Modifier = Modifier, number: Int = 0, tag: String = TAG_ARTIST_MORE) {
    if (onMore == null) { SectionTitle(text, number, modifier = modifier); return }
    val look = LocalLook.current
    val ctx = LocalContext.current
    Row(modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 28.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.pressable(Press.ROW, onMore).testTag(tag)
            .semantics(mergeDescendants = true) { contentDescription = text + ", " + ctx.getString(R.string.show_all) },
            verticalAlignment = Alignment.CenterVertically) {
            // (a home section's number before it, in the faint colour, as [SectionTitle])
            if (number > 0) BasicText("$number  ", style = Type.section.copy(color = look.text3), maxLines = 1)
            BasicText(text, style = Type.section.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(BIcon.CHEVRON, look.text, Modifier.padding(start = 2.dp).size(22.dp), size = 17f)
        }
    }
}

internal const val TAG_ARTIST_MORE = "artist_more"
internal const val TAG_ARTIST_LATEST = "artist_latest"
internal const val TAG_ARTIST_LATEST_ART = "artist_latest_art"
internal const val TAG_ARTIST_TOP_CARD = "artist_top_card"
internal const val TAG_ARTIST_LATEST_HEAD = "artist_latest_head"
internal const val TAG_ARTIST_TOP_HEAD = "artist_top_head"
internal const val TAG_ARTIST_TOP_PAGES = "artist_top_pages"

/**
 * "About" from the web player's profile (old Pages.showArtistExtras): monthly listeners, followers · world rank, the
 * biography (Spotify's HTML as plain text, four lines until tapped) and up to five cities, on a card.
 */
@Composable
internal fun ArtistAbout(about: JSONObject) {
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
    val heard = if (monthly > 0) ctx.getString(R.string.artist_monthly, nf.format(monthly)) else about.optString("heard")
    if (heard.isEmpty() && line.isEmpty() && bio.isEmpty() && (cities == null || cities.length() == 0)) return
    var open by remember(about) { mutableStateOf(false) }
    Column {
        SectionTitle(ctx.getString(R.string.artist_about))
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().background(look.card, RoundedCornerShape(26.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp)) {
            if (heard.isNotEmpty()) BasicText(heard,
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
        val size = rememberRailDp()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            MoreTitle(ctx.getString(R.string.discography) + "  " + all.size,
                if (railFits(l.size, size.value, maxWidth.value)) null else ({ m.open(Route.Releases(all, filter)) }))
        }
        val labels = listOf(R.string.discog_all to all.size, R.string.albums to counts[0], R.string.singles_eps to counts[1], R.string.compilations to counts[3])
        LazyRow(contentPadding = PaddingValues(horizontal = PAGE_MARGIN.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            labels.forEachIndexed { i, (res, n) -> if (i == 0 || n > 0) item { Chip(ctx.getString(res), i == filter) { pick(i) } } }
        }
        // (the newest ten of the kind chosen; the ">" by the title opens them all, user 12-07 "확장버튼")
        Rail(l.take(10), size, 10, key = { it.uri }, scaled = RailWidth.holdsCovers(l)) { _, it -> ReleaseCard(it, size) { m.openItem(it, a) } }
    }
}

/** Cover with the title and year under it (old squareCard with labelRelease). */
@Composable
fun ReleaseCard(it: BrowseItem, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val look = LocalLook.current
    // (in a folding rail the words keep the full card's layout and are cut at its edge, as [SquareCard]'s)
    val fold = LocalRailCard.current
    val tile = rememberTile(it, 20.dp)
    Column(Modifier.width(size).pressable(Press.ROW, tile.tap(onClick)).then(if (fold != null) Modifier.clipToBounds() else Modifier)) {
        Art(it.image, Modifier.size(size).tile(tile), RoundedCornerShape(20.dp), rim = true)
        BasicText(it.title, Modifier.keepRailText(fold).fillMaxWidth().padding(top = 8.dp), style = Type.cardTitle.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(it.releaseDate.take(4), Modifier.keepRailText(fold).padding(top = 2.dp), style = Type.cardSub.copy(color = look.text2), maxLines = 1)
    }
}

class Follow(val on: Boolean, @androidx.annotation.StringRes val label: Int = R.string.follow,
             @androidx.annotation.StringRes val labelOn: Int = R.string.following, val toggle: () -> Unit)

/**
 * A YouTube Music artist's subscribe button (12-12 item 3, upstream Prism B1A2): null while the page is read, when it
 * has none, or signed out. It turns at once and turns back if YouTube Music refuses.
 */
@Composable
internal fun rememberSubscribe(m: BrowseModel, key: String, page: YtmPages.Page?): Follow? {
    val known = page?.subscribed
    var on by remember(key, known) { mutableStateOf(known == true) }
    var busy by remember(key) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (page == null || known == null || page.channelId.isEmpty() || !com.oneuibook.siren.next.ytm.Ytm.catalog.signedIn) return null
    return Follow(on, R.string.ytm_subscribe, R.string.ytm_subscribed) {
        if (!busy) {
            busy = true
            val want = !on
            on = want
            scope.launch {
                val ok = withContext(Dispatchers.IO) { runCatching { YtmPages.subscribe(key, page, want) }.isSuccess }
                if (!ok) on = !want
                m.menu.say(if (!ok) R.string.action_failed else if (want) R.string.ytm_subscribed_toast else R.string.ytm_unsubscribed_toast)
                busy = false
            }
        }
    }
}

/** Whether the user follows the artist (from the kept list of followed artists, C2), and the switch. */
@Composable
internal fun rememberFollow(m: BrowseModel, id: String): Follow {
    var on by remember(id) { mutableStateOf(false) }
    var busy by remember(id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val s = m.spotify
    PageEffect(id) {
        val got = withContext(Dispatchers.IO) {
            // (API_MIN_PLAN C2: from the kept list of followed artists, not asked on every artist page)
            runCatching { SavedLists.artistFollowed(s, id) }.getOrDefault(false)
        }
        whenLanded { on = got }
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
