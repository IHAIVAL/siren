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
import androidx.compose.runtime.collectAsState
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

/** An artist's popular songs and releases (official API; the web player's overview comes with the web fallback). */
object ArtistLoad {
    /** 0 album, 1 single/EP, 2 appears on, 3 compilation (old classifyBucket). */
    fun bucket(it: BrowseItem): Int = when (it.albumType) { "single" -> 1; "appears_on" -> 2; "compilation" -> 3; else -> 0 }

    /** Top songs; where Spotify no longer gives them to apps in development mode, the artist's songs found by search. */
    fun top(s: SpotifyBrowse, it: BrowseItem): List<BrowseItem> {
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
    val look = LocalLook.current
    val ctx = LocalContext.current
    val liked by m.liked.ids.collectAsState()
    val info = rememberLoaded(m.spotify, "artist:" + item.id) { Items.item(m.spotify.get("/artists/${item.id}")) ?: item }
    val artist = (info as? Loaded.Ok)?.value ?: item
    val top = rememberLoaded(m.spotify, "top:" + item.id) { ArtistLoad.top(m.spotify, item) }
    val rel = rememberLoaded(m.spotify, "rel:" + item.id) { ArtistLoad.releases(m.spotify, item) }
    val topL = (top as? Loaded.Ok)?.value.orEmpty()
    if (topL.isNotEmpty()) LaunchedEffect(topL) { m.liked.check(topL.map { it.id }) }
    var allTop by rememberSaveable(item.id) { mutableStateOf(false) }
    var filter by rememberSaveable(item.id) { mutableIntStateOf(0) }
    val follow = rememberFollow(m, item.id)
    fun play(i: Int, shuffle: Boolean = false) {
        val uris = topL.map { it.uri }
        if (shuffle) { if (uris.isNotEmpty()) a.playUris(uris.shuffled(), 0) }
        else a.playContext(item.uri, uris.getOrNull(i), uris, i)
    }
    PageFrame(artist.title, padding, onBack = { m.back() }, fullBleed = true) {
        item(key = "hero") {
            val move = LocalSplitMove.current
            BoxWithConstraints(Modifier.fillMaxWidth().splitWidth(move)) {
                val h = min(maxWidth * 0.92f, 480.dp)
                Box(Modifier.fillMaxWidth().height(h)) {
                    Art(artist.bigImage ?: artist.image, Modifier.matchParentSize(), RectangleShape, px = 640, glyph = BIcon.ARTIST)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x73000000)))))
                    BasicText(artist.title, Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 22.dp, end = 110.dp),
                        style = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = Color.White), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 20.dp).size(56.dp).shadow(6.dp, CircleShape)
                        .pressable(Press.ICON, { play(0) }).background(look.accent, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(BIcon.PLAY_SMALL, Color.White, Modifier.size(24.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().splitWidth(move).padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                PillButton(BIcon.SHUFFLE, stringResource(R.string.shuffle), false, Modifier.weight(1f).height(44.dp)) { play(0, true) }
                Spacer(Modifier.width(10.dp))
                PillButton(BIcon.HEART, stringResource(if (follow.on) R.string.following else R.string.follow), false, Modifier.weight(1f).height(44.dp)) { follow.toggle() }
            }
        }
        if (top !is Loaded.Ok || topL.isNotEmpty()) item(key = "topHead") { SectionTitle(ctx.getString(R.string.popular_songs)) }
        when (top) {
            Loaded.Loading -> item { Spinner(120) }
            is Loaded.Failed -> {}
            is Loaded.Ok -> {
                val shown = if (allTop) topL else topL.take(5)
                shown.forEachIndexed { i, t -> item(key = "t$i") { TrackRow(t, t.id in liked, { play(i) }) } }
                if (!allTop && topL.size > 5) item { ShowAll(ctx.getString(R.string.show_all)) { allTop = true } }
            }
        }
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
