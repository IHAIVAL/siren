package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import org.json.JSONArray
import java.util.Calendar
import kotlin.math.max

/** Explore's cards and its shelves' titles, dp and sp, as the place has them that shows the page. */
class ExploreFit(val card: Float, val title: Float)

/** Said by the PC, whose page is only a part of its window; null, as on the phone: the cards are by the window's width and the titles small. */
val LocalExploreFit = staticCompositionLocalOf<ExploreFit?> { null }

/**
 * Explore: many shelves of small covers on one page (user 12-01: rows, cover cards), numbered while the set is trimmed;
 * "새로 추천" draws new picks. Covers are sized for the window (user 12-02 "탐색은 앨범 크기가 작아지네").
 */
object ExploreRows {
    /** Search filters per genre: fresh tracks in the genre (albums are always readable, unlike others' playlists). */
    val GENRE_QUERY = listOf("year:2025-2026", "genre:\"k-pop\" year:2024-2026", "genre:pop year:2024-2026",
        "genre:\"hip hop\" year:2024-2026", "genre:r&b year:2024-2026", "genre:\"j-pop\" year:2024-2026", "genre:rock year:2024-2026",
        "genre:indie year:2024-2026", "genre:jazz", "genre:classical", "genre:\"k-ballad\"", "genre:edm year:2024-2026")
    val ERAS = listOf(1980, 1990, 2000, 2010)
    /** Phone cover size (user 12-01 "탐색 너무 작다": about two and a half across). */
    const val SHELF_DP = 136
    const val GAP_DP = 6

    /** Cover size: four across a wide window between its margins, else [SHELF_DP]. */
    fun shelfDp(windowW: Float): Float = max(SHELF_DP.toFloat(), (windowW - PAGE_MARGIN * 2 - 3 * (GAP_DP + 4)) / 4f)

    /** The same for the page that is drawn: what [LocalExploreFit] says, where something does. */
    @Composable
    internal fun cardDp(windowW: Float): Dp = (LocalExploreFit.current?.card ?: shelfDp(windowW)).dp

    /** A genre's shelf: the records of the songs found. */
    internal fun records(songs: JSONArray?): List<BrowseItem> = Items.albumsOf(songs, 10)

    fun specs(m: BrowseModel, ctx: android.content.Context): List<Shelf> {
        val s = m.spotify
        val recent = HomeRows.RECENT
        val topArtists = "/me/top/artists?limit=50&time_range=medium_term"
        val following = "/me/following?type=artist&limit=50"
        fun rng(salt: Int) = java.util.Random(System.nanoTime() xor ((salt + 1).toLong() * -0x61c8864680b583ebL))
        val l = ArrayList<Shelf>()
        l += Shelf("e_recent_tracks", ctx.getString(R.string.exp_recent_tracks), true) { null to Items.tracksOf(s.page(recent), 30) }
        l += Shelf("e_recent_albums", ctx.getString(R.string.exp_recent_albums), false) { null to Items.albumsOf(s.page(recent), 30) }
        l += Shelf("e_top_4w", ctx.getString(R.string.exp_top_4w), true) { null to Items.tracksOf(s.page("/me/top/tracks?limit=20&time_range=short_term"), 50) }
        l += Shelf("e_top_6m", ctx.getString(R.string.exp_top_6m), true) { null to Items.tracksOf(s.page("/me/top/tracks?limit=50&time_range=medium_term"), 50) }
        l += Shelf("e_top_all", ctx.getString(R.string.exp_top_all), true) { null to Items.tracksOf(s.page("/me/top/tracks?limit=50&time_range=long_term"), 50) }
        l += Shelf("e_top_artists", ctx.getString(R.string.exp_top_artists), false) { null to Items.of(s.page(topArtists)) }
        l += Shelf("e_because", ctx.getString(R.string.exp_because, "…"), false) { salt ->
            var ar = s.page(topArtists)
            if (ar.length() == 0) ar = s.page(following, "artists")
            if (ar.length() == 0) return@Shelf null to emptyList()
            val fav = ar.optJSONObject(if (salt == 0) 0 else rng(salt).nextInt(minOf(ar.length(), 10)))
            val id = fav?.optString("id").orEmpty().ifEmpty { return@Shelf null to emptyList() }
            ctx.getString(R.string.exp_because, fav!!.optString("name")) to
                Items.distinctByName(Items.of(s.page("/artists/$id/albums?include_groups=album,single&limit=10")))
        }
        l += Shelf("e_genre", ctx.getString(R.string.exp_your_genre, "…"), false) { salt ->
            val genres = LinkedHashSet<String>()
            Items.of(s.page(topArtists)).forEach { genres += it.genres }
            if (genres.isEmpty()) return@Shelf null to emptyList()
            val g = genres.elementAt(if (salt == 0) 0 else rng(salt).nextInt(genres.size))
            ctx.getString(R.string.exp_your_genre, g) to Items.albumsOf(s.search("track", "genre:\"$g\"", salt), 20)
        }
        l += Shelf("e_followed_new", ctx.getString(R.string.exp_followed_new), false) { salt ->
            val f = s.page(following, "artists")
            val ar = (0 until f.length()).mapNotNull { f.optJSONObject(it) }.shuffled(rng(salt)).take(5)
            val rel = JSONArray()
            ar.flatMap { o -> val a = s.page("/artists/${o.optString("id")}/albums?include_groups=album,single&limit=5"); (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
                .sortedByDescending { it.optString("release_date") }.forEach { rel.put(it) }
            null to Items.distinctByName(Items.of(rel))
        }
        l += Shelf("e_followed", ctx.getString(R.string.exp_followed), false) { null to Items.of(s.page(following, "artists")) }
        l += Shelf("e_saved_albums", ctx.getString(R.string.exp_saved_albums), false) { null to Items.of(s.page("/me/albums?limit=50")) }
        l += Shelf("e_liked", ctx.getString(R.string.lib_liked), true) { null to Items.tracksOf(s.page("/me/tracks?limit=50"), 50) }
        l += Shelf("e_new_albums", ctx.getString(R.string.exp_new_albums), false) { salt -> null to Items.distinctByName(Items.of(s.search("album", "tag:new", salt))) }
        val year = Calendar.getInstance().get(Calendar.YEAR)
        l += Shelf("e_year", ctx.getString(R.string.exp_this_year, year), true) { salt -> null to Items.tracksOf(s.search("track", "year:$year", salt), 10) }
        val names = ctx.resources.getStringArray(R.array.genres)
        for (i in 1 until minOf(names.size, GENRE_QUERY.size)) {
            val q = GENRE_QUERY[i]
            l += Shelf("e_g$i", names[i], false) { salt -> null to records(s.search("track", q, salt)).also { m.genreCovers.learn(i, it) } }
        }
        for (era in ERAS) l += Shelf("e_era$era", ctx.getString(R.string.exp_era, era), true) { salt ->
            null to Items.tracksOf(s.search("track", "year:$era-${era + 9}", salt), 10)
        }
        return l
    }
}

/** What the unified explore puts over a source's page; it is given that page's "새로 추천" (null: it has none). */
typealias ExploreHead = @Composable (again: (() -> Unit)?) -> Unit

@Composable
fun ExplorePage(m: BrowseModel, a: BrowseActions, padding: PaddingValues, refresh: Int, head: ExploreHead? = null) {
    val ctx = LocalContext.current
    val size = ExploreRows.cardDp(rememberWin().w)
    val profile by m.profile.collectAsState()
    val liked by m.checks.collectAsState()
    var salt by rememberSaveable { mutableIntStateOf(0) }
    PageFrame(stringResource(R.string.tab_explore), padding, avatar = { AccountButton(m) }) {
        if (head != null) item(key = "head") { head(if (m.loggedIn()) ({ salt++ }) else null) }
        if (!m.loggedIn()) {
            item { SpotifyCard(m, a, R.string.connect_message) }
            return@PageFrame
        }
        if (head == null) item(key = "refresh") {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp), horizontalArrangement = Arrangement.End) {
                RefreshChip { salt++ }
            }
        }
        ExploreRows.specs(m, ctx).forEachIndexed { i, s ->
            item(key = s.key) { ExploreShelf(m, a, s, i + 1, size, refresh, salt, liked) }
        }
    }
}

@Composable
internal fun RefreshChip(onClick: () -> Unit) {
    val look = LocalLook.current
    Row(Modifier.height(30.dp).pressable(Press.BUTTON, onClick).background(look.chip, SquircleShape).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(BIcon.REPEAT, look.accent, Modifier.size(16.dp), size = 14f)
        BasicText(stringResource(R.string.exp_refresh), Modifier.padding(start = 5.dp), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
    }
}

/** One explore shelf: small bold title with its number, then cover cards with one-line titles under them. */
@Composable
private fun ExploreShelf(m: BrowseModel, a: BrowseActions, s: Shelf, number: Int, size: Dp, refresh: Int, salt: Int, liked: Set<String>) {
    val got = rememberLoaded(m.spotify, s.key to (refresh to salt)) { s.load(salt) }
    if (got is Loaded.Failed && (got.code != 429 || got.reason == "budget")) return
    val (title, items) = (got as? Loaded.Ok)?.value ?: (null to null)
    if (items != null && items.isEmpty()) return
    if (s.tracks && items != null) PageEffect(items) { if (s.key == "e_liked") m.liked.learn(items.map { it.id }) else m.liked.check(items.map { it.id }) }
    Column {
        ExploreTitle(title ?: s.title, number)
        if (items == null) Rail(List(8) { it }, size, ExploreRows.GAP_DP) { _, _ -> SmallCard(null, size, false, null) }
        else Rail(items, size, ExploreRows.GAP_DP, key = { it.uri }) { i, it ->
            // (Settings > 화면 > 제목을 아트 아래에 off, old ShelfMotion: the album and playlist shelves show their titles on
            // the covers, flat and the same size; song shelves keep their cards)
            if (!s.tracks && !com.oneuibook.siren.next.settings.Looks.titlesBelow) CoverCard(it, size) { m.openItem(it, a) }
            else SmallCard(it, size, s.tracks && it.id in liked, if (s.tracks) ({ a.playUris(items.map { x -> x.uri }, i) }) else ({ m.openItem(it, a) }))
        }
    }
}

/** An explore shelf's small bold title led by its number (also YouTube Music's explore, [YtmHome]). */
@Composable
internal fun ExploreTitle(title: String, number: Int) {
    val look = LocalLook.current
    val head: AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(color = look.text2)) { append("$number  ") }
        append(title)
    }
    BasicText(head, Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 7.dp),
        style = TextStyle(fontSize = (LocalExploreFit.current?.title ?: 15f).sp, fontWeight = FontWeight.Bold, color = look.text, letterSpacing = (-0.01).em), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Explore's card: cover (round for artists), one-line title, one-line second line (old shelfCard). */
@Composable
internal fun SmallCard(it: BrowseItem?, size: Dp, liked: Boolean, onClick: (() -> Unit)?) {
    val look = LocalLook.current
    val circle = it?.isArtist == true
    val menu = LocalItemMenu.current
    val tile = rememberTile(it, 10.dp, circle)
    Column(Modifier.width(size).pressable(Press.BUTTON, tile.tap(onClick), onLong = if (it?.isTrack == true && menu != null) ({ menu(it) }) else null)) {
        if (it == null) androidx.compose.foundation.layout.Box(Modifier.size(size).background(look.chip, RoundedCornerShape(10.dp)))
        else Art(it.image, Modifier.size(size).tile(tile), if (circle) CircleShape else RoundedCornerShape(10.dp), glyph = if (circle) BIcon.ARTIST else BIcon.NOTE)
        val align = if (circle) TextAlign.Center else TextAlign.Start
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(it?.title ?: " ", Modifier.weight(1f), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = look.text, textAlign = align),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (liked) Icon(BIcon.CHECK, look.accent, Modifier.size(14.dp))
        }
        BasicText(if (it == null || circle) " " else it.subtitle.ifEmpty { " " }, Modifier.fillMaxWidth(),
            style = TextStyle(fontSize = 12.sp, color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
