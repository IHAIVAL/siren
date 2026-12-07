package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
        listOf("album" to 20, "single" to 30, "compilation" to 10).map { (g, n) -> "/artists/$id/albums?include_groups=$g&limit=${minOf(n, 10)}" }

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

    /** Albums, singles and compilations, newest first, each once (appears-on is left out, as the old rails). */
    fun releases(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> {
        val out = ArrayList<BrowseItem>()
        for ((g, n) in listOf("album" to 20, "single" to 30, "compilation" to 10)) {
            runCatching { Items.of(s.page("/artists/${it.id}/albums?include_groups=$g&limit=${minOf(n, 10)}")) }.getOrNull()
                ?.forEach { r -> out += if (r.albumType.isEmpty()) r.copy(albumType = g) else r }
        }
        return Items.newestFirst(Items.distinctByName(out))
    }
}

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
    CompositionLocalProvider(LocalLook provides look, LocalWash provides null) {
    PageFrame(artist.title, padding, onBack = { m.back() }, state = state, fullBleed = true, backdrop = if (shown != null) ArtistLook.backdrop(look.bg) else null) {
        item(key = "hero") {
            ArtistHero(artist.title, spotImage, shown, follow, past, onPlay = { play(0) }, onShuffle = { play(0, true) })
        }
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
        val related = Items.of(ovJ?.optJSONArray("artists")).filter { it.isArtist }
        if (related.isNotEmpty()) item(key = "related") {
            val size = rememberWin().squareDp.dp
            Column {
                SectionTitle(ctx.getString(R.string.artist_related))
                Rail(related, size, 10, key = { it.uri }) { _, r -> ArtistCard(r, size) { m.openItem(r, a) } }
            }
        }
        ovJ?.optJSONObject("about")?.takeIf { it.length() > 0 }?.let { about -> item(key = "about") { ArtistAbout(about) } }
        item(key = "discog") {
            val all = (rel as? Loaded.Ok)?.value
            when {
                rel is Loaded.Loading -> Spinner(64)
                all.isNullOrEmpty() -> {}
                else -> Discography(m, a, all, filter) { filter = it }
            }
        }
    }
    }
}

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

/** Whether the user follows the artist (2026 /me/library first, the older /me/following after), and the switch. */
@Composable
internal fun rememberFollow(m: BrowseModel, id: String): Follow {
    var on by remember(id) { mutableStateOf(false) }
    var busy by remember(id) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val s = m.spotify
    LaunchedEffect(id) {
        on = withContext(Dispatchers.IO) {
            runCatching { s.get("/me/library/contains?uris=" + SpotifyBrowse.enc("spotify:artist:$id")).optJSONArray("items")!!.optBoolean(0) }
                .recoverCatching { s.get("/me/following/contains?type=artist&ids=$id").optJSONArray("items")!!.optBoolean(0) }.getOrDefault(false)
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
