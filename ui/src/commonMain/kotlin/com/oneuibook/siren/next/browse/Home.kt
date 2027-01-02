package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.look.glass
import androidx.compose.foundation.border
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import androidx.compose.ui.platform.testTag
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.state.Source
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Which rows Spotify's home shows and in which order (Settings > Content, N10): "home_" + id, on by default; every row but
 * the recap pill can be moved ("home_order_all"; until 3.19 only the user's five sections, [USER_ROWS], "home_order").
 */
class HomePrefs(private val prefs: SharedPreferences) {
    companion object {
        /** Every row Settings > Content can hide, in the home's order (old HOME_ROWS). */
        val ROWS = listOf("recap", "recent", "preview", "made", "again", "today", "newforyou", "playlists", "foryou", "liked", "savedalbums", "artists",
            "artistrecords", "newalbums", "charts")
        /** The five sections that alone could be moved until 3.19, in their first order (old HOME_DEFAULT). */
        val USER_ROWS = listOf("recent", "foryou", "artists", "playlists", "charts")
        /** The rows that have a place on home, in their first order: as home stood before all of them could be moved. */
        val FIRST = listOf("recent", "preview", "made", "again", "today", "newforyou", "foryou", "artists", "liked", "savedalbums", "playlists",
            "artistrecords", "newalbums", "charts")
        const val ORDER = "home_order_all"
        const val OLD_ORDER = "home_order"
        const val PICKS = "home_picked"
        private val PICKED = setOf("made", "again", "today", "newforyou", "foryou", "artists", "artistrecords", "charts")
        /** What says whether the row [id] shows. */
        fun key(id: String) = "home_$id"
    }

    fun on(id: String) = prefs.getBoolean(key(id), true)
    /** Whether home shows it: [on], and no row picked for the user while those are off ([picked]). */
    fun shows(id: String) = on(id) && (picked || id !in PICKED)
    /** The rows made of what the user heard, all at once (docs/FULL_SPEC_PLAN.md C3, 24.3). */
    var picked: Boolean
        get() = prefs.getBoolean(PICKS, true)
        set(v) = prefs.edit().putBoolean(PICKS, v).apply()
    fun cap(id: String, n: Int) = HomeCount.of(prefs, key(id)).cap(n)
    fun set(id: String, on: Boolean) = prefs.edit().putBoolean(key(id), on).apply()

    /** Every row that has a place, shown or not. Without an order of all of them: the first one, the five's places filled in the order set for them before. */
    fun order(): List<String> {
        prefs.getString(ORDER, null)?.let { return wholeOrder(it.split(','), FIRST) }
        val five = prefs.getString(OLD_ORDER, null)?.split(",")?.takeIf { it.size == USER_ROWS.size && it.toSet() == USER_ROWS.toSet() } ?: USER_ROWS
        val next = five.iterator()
        // (the preview feed's card came later: it follows the recent row, wherever that stands)
        return wholeOrder((FIRST - "preview").map { if (it in USER_ROWS) next.next() else it }, FIRST)
    }
    fun setOrder(o: List<String>) = prefs.edit().putString(ORDER, o.joinToString(",")).apply()
    fun resetOrder() = prefs.edit().remove(ORDER).remove(OLD_ORDER).apply()
}

/** One row of home or explore: its title, whether it holds songs, and how it fills (empty or failing: hidden). */
class Shelf(val key: String, val title: String, val tracks: Boolean, val load: (salt: Int) -> Pair<String?, List<BrowseItem>>)

/** Home's rows, built with every row the API can give (user 12-01, numbered while trimmed with the user). */
object HomeRows {
    private const val TOP_ARTISTS = "/me/top/artists?limit=20&time_range=medium_term"
    private const val FOLLOWING = "/me/following?type=artist&limit=50"
    const val RECENT = "/me/player/recently-played?limit=50"
    const val RECENT_PREFIX = "/me/player/recently-played"
    /** The most songs in the heard row (15 columns of three). */
    const val HEARD_MAX = 45

    /** Spotify's "today's picks": saved albums and long-time favourites, a new handful each day. */
    fun today(s: com.oneuibook.siren.next.spotify.SpotifyBrowse, max: Int = 12): List<BrowseItem> =
        todayPool { s.page(it) }.shuffled(java.util.Random(LocalDate.now().toEpochDay())).take(max)

    /** What they are picked from. */
    fun todayPool(page: (String) -> JSONArray): List<BrowseItem> = Items.distinctByName(Items.of(page("/me/albums?limit=50")) +
        Items.albumsOf(page("/me/top/tracks?limit=50&time_range=long_term"), 50))

    /** The lists that name the user's artists, and the key each one's items stand under. */
    val MY_ARTISTS = listOf(TOP_ARTISTS to null, "/me/top/artists?limit=50&time_range=long_term" to null, "/me/top/artists?limit=50&time_range=short_term" to null, FOLLOWING to "artists")

    /** "New music for you": the latest releases of the artists listened to and followed. */
    fun newForYou(s: com.oneuibook.siren.next.spotify.SpotifyBrowse): List<BrowseItem> {
        val ids = HashSet<String>()
        val ar = ArrayList<JSONObject>()
        for (a in listOf(s.page(TOP_ARTISTS), s.page(FOLLOWING, "artists")))
            for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (ar.size < 8 && ids.add(o.optString("id"))) ar += o }
        val rel = JSONArray()
        ar.flatMap { o -> val a = s.page("/artists/${o.optString("id")}/albums?include_groups=album,single&limit=3"); (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
            .sortedByDescending { it.optString("release_date") }.forEach { rel.put(it) }
        return Items.distinctByName(Items.of(rel))
    }

    /** The records of the k-th most played artist (Spotify's "for fans of" rows); the title names them. */
    fun artistRecords(s: com.oneuibook.siren.next.spotify.SpotifyBrowse, k: Int): Pair<String?, List<BrowseItem>> {
        val a = s.page(TOP_ARTISTS).optJSONObject(k) ?: return null to emptyList()
        val id = a.optString("id").ifEmpty { return null to emptyList() }
        return a.optString("name") to Items.distinctByName(Items.of(s.page("/artists/$id/albums?include_groups=album,single&limit=20")))
    }

    /** The songs heard lately, most (four weeks, six months) and over the years, each once, in that order (user 12-01). */
    fun heard(s: com.oneuibook.siren.next.spotify.SpotifyBrowse, app: List<BrowseItem> = emptyList(), max: Int = HEARD_MAX): List<BrowseItem> {
        val out = LinkedHashMap<String, BrowseItem>()
        var lost: Throwable? = null
        // (0.0.15 home-recent R2: what the app played first, no request)
        app.forEach { if (out.size < max) out.putIfAbsent(it.id, it) }
        for (p in listOf(RECENT, "/me/top/tracks?limit=20&time_range=short_term", "/me/top/tracks?limit=20&time_range=medium_term",
            "/me/top/tracks?limit=50&time_range=long_term")) {
            runCatching { Items.tracksOf(s.page(p), 50) }.onFailure { lost = it }.getOrDefault(emptyList()).forEach { if (out.size < max) out.putIfAbsent(it.id, it) }
        }
        // (nothing at all because nobody answered is no empty list)
        if (out.isEmpty()) lost?.let { throw it }
        return out.values.toList()
    }

    /**
     * Places the recent songs were played from, newest first, each once: the playlist or artist of the play (looked up for
     * its name and picture), the liked songs, or the song's album when the play has none or it can't be read (Spotify's
     * own playlists for apps in development mode). [seen]: places the app saw start, ahead of Spotify's history; among
     * them on-device albums and artists ([local] makes their tiles, null: gone; 0.0.17 recent-local L3–L4) and shared
     * playlists ([shared], 2.11.1), mixed in by
     * when they played. Apple Music's places are for Apple's home and are left out. The unified home also takes YouTube
     * Music's ([ytm]) and, signed out of Spotify ([spotify] false), none of Spotify's.
     */
    fun recentPlaces(s: com.oneuibook.siren.next.spotify.SpotifyBrowse, plays: JSONArray, seen: List<SeenPlace>, max: Int, likedTitle: String,
                     local: (SeenPlace) -> BrowseItem? = { null }, shared: (SeenPlace) -> BrowseItem? = { null },
                     ytm: (SeenPlace) -> BrowseItem? = { null }, spotify: Boolean = true): List<BrowseItem> {
        val out = ArrayList<BrowseItem>()
        val done = HashSet<String>()
        val liked = BrowseItem("liked", "liked", "liked", likedTitle)
        // (API diet A7) a place's name and picture come from the lists already here (my playlists, my most played and
        // followed artists) before Spotify is asked; a playlist is asked at the address its page uses
        fun known(type: String, id: String): BrowseItem? {
            val lists = if (type == "playlist") listOf(SpotifyBrowse.MY_PLAYLISTS to null) else MY_ARTISTS
            for ((path, key) in lists) {
                val a = runCatching { s.fromSaved { s.page(path, key) } }.getOrNull() ?: continue
                for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("id") == id) return Items.item(o) }
            }
            return null
        }
        // (an album is in none of those lists: asked at its page's address at once)
        fun look(type: String, id: String): BrowseItem? = (if (type == "album") null else known(type, id)) ?: runCatching {
            Items.item(s.get(if (type == "playlist") "/playlists/$id" else "/${type}s/$id"))
        }.getOrNull()
        for (e in seen) {
            if (out.size >= max) break
            val isLiked = e.uri == "liked" || e.uri.endsWith(":collection")
            if (!done.add(if (isLiked) "liked" else e.uri)) continue
            val x = if (BrowseModel.isYtmPlace(e.uri)) ytm(e) ?: continue
                else if (BrowseModel.isLocalPlace(e.uri)) local(e) ?: continue
                else if (BrowseModel.isSharedPlace(e.uri)) shared(e) ?: continue
                else if (!spotify) continue
                else if (isLiked) liked else {
                val p = e.uri.split(":")
                if (p.size < 3) continue
                // (the app saw it start: its name and picture were kept then; a playlist's are Spotify's own (2.11.3, user
                // "웹 플리를 가져오나 커버 실종": a mix kept the player's English name and the playing song's cover, and its
                // page showed them), asked at the address its page uses, the kept ones only when that fails; an album's too
                // (3.7.1, user 12-21 "앨범 이미지 잘못나옴": a single's tile kept the autoplay song's cover; /albums/{id} is
                // kept 7 days and shared with the album page, so this mends tiles kept wrong by an earlier build)
                (if (p[1] != "playlist" && p[1] != "album" && e.title.isNotEmpty() && e.image != null) known(p[1], p[2]) ?: BrowseItem(p[1], p[2], e.uri, e.title, image = e.image) else null)
                    ?: look(p[1], p[2])?.takeIf { it.title.isNotEmpty() } ?: BrowseItem(p[1], p[2], e.uri, e.title, image = e.image)
            }
            if (x.title.isNotEmpty()) out += x
        }
        for (i in 0 until plays.length()) {
            if (out.size >= max) break
            val it = plays.optJSONObject(i) ?: continue
            val tr = it.optJSONObject("track") ?: continue
            val ctx = it.optJSONObject("context")
            val type = ctx?.optString("type") ?: ""
            val uri = ctx?.optString("uri") ?: ""
            var x: BrowseItem? = null
            if (type == "collection" || uri.endsWith(":collection")) {
                if (!done.add("liked")) continue
                x = liked
            } else if ((type == "playlist" || type == "artist") && uri.split(":").size >= 3) {
                if (uri in done) continue
                x = look(type, uri.substringAfterLast(':'))
                if (x != null) done += uri
            }
            if (x == null) {
                val al = tr.optJSONObject("album") ?: continue
                val key = "spotify:album:" + al.optString("id")
                if (!done.add(key) || (uri.isNotEmpty() && uri != key && uri in done)) continue
                x = Items.item(al)
            }
            if (x != null && x.title.isNotEmpty()) out += x
        }
        return out
    }
}

/** A place the app saw start playing ({uri, name, picture}), kept across launches (old RecentSeen). */
data class SeenPlace(val uri: String, val title: String, val image: String?)

@Composable
fun HomePage(m: BrowseModel, a: BrowseActions, padding: PaddingValues, refresh: Int) = HomePage(m, a, padding, refresh, rememberHomeList())

@Composable
internal fun HomePage(m: BrowseModel, a: BrowseActions, padding: PaddingValues, refresh: Int, list: HomeList) {
    val ctx = LocalContext.current
    PageEffect(Unit) { m.loadProfile() }
    val loggedIn = m.loggedIn()
    val rows = rememberSpotifyRows(m, a, refresh)
    // (speed plan S3: every row's kept answers read into memory off the main thread, so rows scrolled to draw at once)
    PageEffect(refresh) {
        if (!m.loggedIn()) return@PageEffect
        val specs = homeSpecs(m, ctx)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            for (sp in specs) if (sp is Shelf) runCatching { m.spotify.fromSaved { sp.load(0) } }
        }
    }
    PageFrame(stringResource(R.string.tab_home), padding, avatar = { AccountButton(m) }, onSearch = { m.select(Tab.SEARCH) }, state = list.state, onRefresh = m::pullRefresh, refreshBusy = m::refreshBusy,
        titleExtra = { HomeTitlePill(m) }) {
        if (!loggedIn) {
            item { SpotifyCard(m, a, R.string.connect_message) }
            return@PageFrame
        }
        item(key = "wait") { WaitNotice(m) }
        list.show(this, m, homeItems(m.homePrefs.order().filter(m.homePrefs::shows), rows), HomePrefs::key) { it }
    }
}

/**
 * What each row of Spotify's home ([HomePrefs.FIRST]) is made of now, for home and for its picture in the settings, which
 * reads the rows switched off too ([all]). Nothing for one that has no place now (signed out, or no mixes in it).
 */
@Composable
internal fun rememberSpotifyRows(m: BrowseModel, a: BrowseActions, refresh: Int, all: Boolean = false): (String) -> List<HomePart> {
    // (b105 item 7: the rails' cards for the page's width, smaller in the split's half page)
    val sq = rememberRailDp()
    val ctx = LocalContext.current
    val profile by m.profile.collectAsState()
    val liked by m.checks.collectAsState()
    val prefs = m.homePrefs
    // (the two rows of mixes are asked for here and not in their rows: one with nothing in it takes no number. What came is
    // read where the rows are listed: an answer composes the rows, not the page)
    val who = "spotify:" + profile?.id.orEmpty()
    val loggedIn = m.loggedIn()
    val theirs = if (loggedIn && (all || MixRow.entries.any { prefs.on(it.id) })) rememberSpotifyHomeState(m, who) else null
    val mixes = if (loggedIn && (all || prefs.on(MixRow.AGAIN.id))) rememberRowState(m, m.unifiedHome.mixesKept, who, listOf(refresh, UnifiedPicks.day())) { m.unifiedHome.picks.mixes(ctx, Source.SPOTIFY) } else null
    fun mixRow(r: MixRow): List<HomePart> {
        val made = theirs?.value ?: SpotifyHome.NONE
        val (own, spotifys) = if (r == MixRow.MADE) emptyList<SirenMix>() to made.made else mixes?.value to made.again
        if (own?.isEmpty() == true && spotifys.isEmpty()) return emptyList()
        return listOf(HomePart(r.id) { n -> MixesRow(m, a, r.title, n, own, remember(spotifys) { listOf(spotifys) }, sq, marks = false) })
    }
    return { id ->
        if (!loggedIn) emptyList() else when (id) {
            "made" -> mixRow(MixRow.MADE)
            "again" -> mixRow(MixRow.AGAIN)
            "recent" -> listOf(HomePart("u:$id") { n -> RecentGrid(m, n, refresh) })
            "preview" -> previewPart(m)
            "foryou" -> listOf(HomePart("u:$id") { n -> HeardRow(m, a, n, refresh, liked) })
            "artists" -> listOf(HomePart("u:$id") { n -> ApiRail(m, a, n, stringResource(R.string.home_artists), "/me/top/artists?limit=15&time_range=medium_term", sq, refresh, scale = false) })
            "playlists" -> listOf(HomePart("u:$id") { n -> ApiRail(m, a, n, stringResource(R.string.home_playlists), "/me/playlists?limit=50", sq, refresh + m.made, scale = true) })
            "charts" -> listOf(HomePart("u:$id") { n -> Charts(m, n, sq) })
            else -> homeShelves(m.spotify, ctx, id, prefs::cap).map { s -> HomePart(s.key) { n -> ShelfRow(m, a, s, n, sq, refresh, liked) } }
        }
    }
}

/**
 * While Spotify asks the app to wait (429), one line over the rows saying for how long (0.0.12 feedback B/D: the rows
 * stood as grey cards without a word); the rows ask again by themselves when it ends. Where the web player could answer
 * my own lists but is not signed in, its sign-in is offered with it.
 */
@Composable
internal fun WaitNotice(m: BrowseModel) {
    val ctx = LocalContext.current
    var wait by remember { mutableStateOf(0L) }
    var webOff by remember { mutableStateOf(false) }
    PageEffect(Unit) {
        while (true) {
            wait = m.spotify.browseWaitMs()
            // (the web player's sign-in cookie is read off the main thread, not while the page is drawn)
            webOff = wait > 0L && m.prefs.getBoolean(com.oneuibook.siren.next.spotify.SpotifyOpen.PREF, true) &&
                !kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { com.oneuibook.siren.next.spotify.SpotifyOpen.signedIn() }.getOrDefault(true)
                }
            kotlinx.coroutines.delay(1000)
        }
    }
    if (wait <= 0L) return
    Column(Modifier.fillMaxWidth().testTag(TAG_WAIT)) {
        Caption(failedText(ctx, Loaded.Failed(429, "", wait)))
        if (webOff) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            PillButton(BIcon.PROFILE, stringResource(R.string.open_signin), false, Modifier.height(44.dp)) {
                val act = ctx as? android.app.Activity ?: return@PillButton
                com.oneuibook.siren.next.spotify.SpotifyOpen.signIn(act) { webOff = false; m.pullRefresh() }
            }
        }
    }
}

internal const val TAG_WAIT = "home_wait"

/** Spotify's home's two rows of mixes, as the unified home's ([UnifiedRow.MIXES], [UnifiedRow.AGAIN]; docs/HOME_MIXES_PLAN.md). */
internal enum class MixRow(val id: String, val title: Int) { MADE("made", R.string.home_mixes), AGAIN("again", R.string.home_again) }

/** The rows home shows, in the user's order: the mixes are [MixRow]s, the ones of one list [Shelf]s, the others their ids (old homeSpecs). */
internal fun homeSpecs(m: BrowseModel, ctx: android.content.Context): List<Any> = m.homePrefs.order().filter(m.homePrefs::shows).flatMap { id ->
    MixRow.entries.firstOrNull { it.id == id }?.let(::listOf) ?: homeShelves(m.spotify, ctx, id, m.homePrefs::cap).ifEmpty { listOf(id) }
}

/** What the row [id] of [HomePrefs.ROWS] is made of, [cap]: how many cards where it stops by itself at so many (an artist's records are a row each); empty: not a row of [Shelf]s. */
internal fun homeShelves(s: SpotifyBrowse, ctx: android.content.Context, id: String, cap: (String, Int) -> Int = { _, n -> n }): List<Shelf> = when (id) {
    "today" -> listOf(Shelf(id, ctx.getString(R.string.home_today), false) { null to HomeRows.today(s, cap(id, 12)) })
    "newforyou" -> listOf(Shelf(id, ctx.getString(R.string.home_new_for_you), false) { null to HomeRows.newForYou(s) })
    "liked" -> listOf(Shelf(id, ctx.getString(R.string.lib_liked), true) { null to Items.tracksOf(s.page("/me/tracks?limit=50"), cap(id, 30)) })
    "savedalbums" -> listOf(Shelf(id, ctx.getString(R.string.exp_saved_albums), false) { null to Items.of(s.page("/me/albums?limit=50")) })
    "artistrecords" -> (0..1).map { k ->
        Shelf("artistrecords$k", ctx.getString(R.string.home_artist_records, "…"), false) {
            val (name, items) = HomeRows.artistRecords(s, k)
            name?.let { ctx.getString(R.string.home_artist_records, it) } to items
        }
    }
    "newalbums" -> listOf(Shelf(id, ctx.getString(R.string.exp_new_albums), false) {
        null to Items.distinctByName(Items.of(s.search("album", "tag:new")))
    })
    else -> emptyList()
}

/** A row of covers that loads when it comes near the screen; empty, it is gone. On home one that failed says so ([HomeFailed]); elsewhere it is gone too. */
@Composable
fun ShelfRow(m: BrowseModel, a: BrowseActions, s: Shelf, number: Int, size: androidx.compose.ui.unit.Dp, refresh: Int, liked: Set<String>, salt: Int = 0, scale: Boolean = !s.tracks,
             mark: com.oneuibook.siren.next.state.Source? = null) {
    var tries by remember { mutableStateOf(0) }
    val got = rememberLoaded(m.spotify, s.key to (refresh to (salt to tries))) { s.load(salt) }
    val (title, all) = when (got) {
        is Loaded.Ok -> got.value
        // (API diet A6: a row Spotify asked to wait for keeps its place and fills when the wait ends; feedback 5)
        is Loaded.Failed -> if (got.code == 429 && got.reason != "budget") null to null else {
            if (LocalHomeRow.current != null) HomeFailed(s.title, number, mark, got) { tries++ }
            return
        }
        Loaded.Loading -> null to null
    }
    val items = homeCards(m, all) { it }
    if (items != null && items.isEmpty()) return
    Column {
        // (a picture waits for no name: whose records these are, said as the settings say it)
        SectionTitle(title ?: if (LocalPicture.current && s.key.startsWith("artistrecords")) stringResource(R.string.home_artist_records_rows) else s.title, number, mark = mark)
        if (items == null) Rail(List(6) { it }, size, scaled = scale) { _, _ -> CoverCard(null, size, null) }
        else {
            // (speed plan S0-3: the start-up time to the first home row)
            val fresh = (got as? Loaded.Ok)?.fresh == true
            if (!LocalPicture.current) LaunchedEffect(fresh, refresh) { com.oneuibook.siren.next.ci.Startup.homeRow(fresh); if (fresh) HomeMeter.answered() }
            // (API diet A3: the liked row is the liked list: learned, not asked)
            if (s.tracks) PageEffect(items) { if (s.key == "liked") m.liked.learn(all.orEmpty().map { it.id }) else m.liked.check(items.map { it.id }) }
            // (2.5.1 A-4, Cider fold since 2.8.x: only rows of album and playlist covers move; songs, artists and mixed rows stay flat)
            Rail(items, size, key = { it.uri }, scaled = scale && RailWidth.holdsCovers(items)) { i, it ->
                CoverCard(it, size, if (s.tracks) ({ a.playUris(items.map { x -> x.uri }, i) }) else ({ m.openItem(it, a) }))
            }
        }
    }
}

/** A row of home that could not be read, under its own title: another try beside it. */
@Composable
internal fun HomeFailed(title: String, number: Int, mark: Source?, f: Loaded.Failed, retry: () -> Unit) = Column {
    SectionTitle(title, number, mark = mark)
    FailedLine(null, if (f.code == 429) failedText(LocalContext.current, f) else stringResource(R.string.home_row_failed), TAG_HOME_FAILED, if (f.reason == "budget") null else retry)
}

internal const val TAG_HOME_FAILED = "home_failed"

internal const val HOME_ARTISTS = "/me/top/artists?limit=15&time_range=medium_term"

/** A row read straight from one API list (top artists, the user's playlists). */
@Composable
internal fun ApiRail(m: BrowseModel, a: BrowseActions, number: Int, title: String, path: String, size: androidx.compose.ui.unit.Dp, refresh: Int, scale: Boolean,
                     mark: com.oneuibook.siren.next.state.Source? = null) {
    ShelfRow(m, a, Shelf(path, title, false) { null to Items.of(m.spotify.page(path)) }, number, size, refresh, emptySet(), scale = scale, mark = mark)
}

/**
 * The recent places [max] at most, of Spotify's home or ([all]) of every source's; [plays]: with what Spotify says was
 * played.
 */
private fun recentPlaces(m: BrowseModel, ctx: android.content.Context, max: Int, all: Boolean, plays: Boolean = true): List<BrowseItem> {
    val spotify = !all || m.loggedIn()
    return HomeRows.recentPlaces(m.spotify, if (spotify && plays) m.spotify.page(HomeRows.RECENT) else JSONArray(), m.seen(), max,
        ctx.getString(R.string.lib_liked), m::localPlace, m::sharedPlace, if (all) m::ytmPlace else ({ null }), spotify)
}

/** [recentPlaces] as a page shows them. */
@Composable
internal fun rememberRecent(m: BrowseModel, key: Any, max: Int, all: Boolean): Loaded<List<BrowseItem>> {
    val ctx = LocalContext.current
    val full = "$all|" + if (all) m.loggedIn() else ""
    val got = rememberLoaded(m.spotify, key to full) { recentPlaces(m, ctx, max, all) }
    if (!all || got !is Loaded.Failed) return got
    // (Spotify can't say what was played: the places the app saw start are there all the same)
    return rememberLoaded(m.spotify, key to "seen") { recentPlaces(m, ctx, max, all, plays = false) }
}

/** Recently played places in a grid of small tiles: two across a phone page, four on a wide one (user 12-01). */
@Composable
internal fun RecentGrid(m: BrowseModel, number: Int, refresh: Int, /** Every source's places, each with its mark. */ all: Boolean = false) {
    // (0.0.15 home-recent R3: Spotify's history asked again once a song has played and half an hour has passed)
    var again by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    PageEffect(Unit) {
        if (kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { m.historyDue() }) again++
    }
    // (0.0.17 recent-local L3: an on-device place among the seen ones needs the library read to make its tile)
    val localRead = rememberLocalRead(m)
    val max = HomeCount.of(m.prefs, if (all) UnifiedHome.key(UnifiedRow.RECENT) else HomePrefs.key("recent")).cap(RECENT_HOME)
    var tries by remember { mutableStateOf(0) }
    val got = rememberRecent(m, "recent" to (refresh to (m.seenVersion to (again to (localRead to (max to tries))))), max, all)
    if (got is Loaded.Failed && LocalHomeRow.current != null && !got.waiting) { HomeFailed(stringResource(R.string.home_recent), number, null, got) { tries++ }; return }
    val tiles = homeCards(m, (got as? Loaded.Ok)?.value) { it }
    if (got is Loaded.Failed || tiles?.isEmpty() == true) return
    Column {
        // (2.11.1, user 12-15 "최근재생 8개도 꽤 적은거 같은데 모두 보기 창 넣어서": the title with "›" opens them all)
        MoreTitle(stringResource(R.string.home_recent), { m.open(Route.Recent) }, number = number, tag = TAG_RECENT_ALL)
        if (tiles == null) { Skeleton.RecentTiles(RECENT_STANDINS); return@Column }
        val fresh = (got as? Loaded.Ok)?.fresh == true
        if (!LocalPicture.current) LaunchedEffect(fresh, refresh) { com.oneuibook.siren.next.ci.Startup.homeRow(fresh); if (fresh) HomeMeter.answered() }
        RecentTileGrid(tiles, marks = all) { t -> m.openItem(t, null) }
    }
}

/**
 * Whether the on-device library has been read; when a place seen playing is on the phone and the music may be read, it
 * is read now (one MediaStore query, the library's own; 0.0.17 recent-local L3), so the home's tiles can show it.
 */
@Composable
internal fun rememberLocalRead(m: BrowseModel): Boolean {
    val lib = m.local ?: return false
    val st by lib.state.collectAsState()
    PageEffect(st.loaded, m.seenVersion) {
        if (!st.loaded && m.seen().any { BrowseModel.isLocalPlace(it.uri) } && lib.hasPermission()) lib.load()
    }
    return st.loaded
}

/** The recent places' tiles laid out as the home's grid (two across a phone page, four on a wide one); any source's. */
@Composable
internal fun RecentTileGrid(tiles: List<BrowseItem>, /** Each with its source's mark at the picture's corner. */ marks: Boolean = false, open: (BrowseItem) -> Unit) {
    RecentTilesLayout(tiles.size, { i -> tiles[i].uri.ifEmpty { tiles[i].type + tiles[i].id } }) { i, h ->
        val t = tiles[i]
        val from = if (marks) UnifiedLibrary.markOf(t) else null
        val tile = rememberTile(t, RECENT_ROUND)
        if (from == null) RecentTile(t, h, Modifier.testTag(TAG_RECENT), tile, own = true) { open(t) }
        else Box(Modifier.tile(tile)) {
            RecentTile(t, h, Modifier.fillMaxWidth().testTag(TAG_RECENT), tile, own = false) { open(t) }
            SourceBadge(from, Modifier.padding(start = h - 17.dp, top = h - 17.dp).size(15.dp))
        }
    }
}

/**
 * The recently-played grid's own layout (columns by width, moving with the split's way), for [count] tiles drawn by
 * [tile] (index, tile height): the real tiles and their loading stand-ins ([Skeleton.RecentTiles]) are laid alike.
 */
@Composable
internal fun RecentTilesLayout(count: Int, key: (Int) -> Any, tile: @Composable (Int, androidx.compose.ui.unit.Dp) -> Unit) {
    val win = rememberWin()
    run {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = PAGE_MARGIN.dp)) {
            val g = RecentTiles.grid(maxWidth.value, win.w)
            val h = win.recentTileDp
            // (b32 item 2, user 12-06: the tiles were resized on every frame of the player's way up; the page now changes
            // its width once the player is there. b42, user "최근재생이 움직이는 애니메이션이 하단바 올라오고 나서 움직이는데
            // 하단바 움직임에 맞춰서 움직이게": on the way the tiles go from four across to the narrower page's two with
            // the player, the finger's own way, and the rows under them with the grid's height; when the page narrows
            // they are where it has them. They had glided there afterwards, 400 ms, the rows under them jumping.)
            val move = LocalSplitMove.current
            val to = move?.takeIf { maxWidth.value > it.toW - PAGE_MARGIN * 2 + 1f }?.let { RecentTiles.grid(it.toW - PAGE_MARGIN * 2, win.w) }
            androidx.compose.ui.layout.Layout({
                for (i in 0 until count) androidx.compose.runtime.key(key(i)) { tile(i, h.dp) }
            }) { ms, c ->
                val k = if (to != null && move != null) move.k().coerceIn(0f, 1f) else 0f
                val th = h.dp.roundToPx(); val gapY = RecentTiles.GAP.dp.roundToPx()
                val tw = RecentTiles.lerp(g.tile, to?.tile ?: g.tile, k).dp.roundToPx()
                val ps = ms.map { it.measure(androidx.compose.ui.unit.Constraints.fixed(tw, th)) }
                fun rows(cols: Int) = (ps.size + cols - 1) / cols
                fun height(cols: Int) = rows(cols) * th + (rows(cols) - 1).coerceAtLeast(0) * gapY
                val hNow = RecentTiles.lerp(height(g.cols).toFloat(), height(to?.cols ?: g.cols).toFloat(), k)
                layout(c.maxWidth, hNow.toInt()) {
                    ps.forEachIndexed { i, p ->
                        val (x0, y0) = RecentTiles.spot(g, i, th.toFloat(), gapY.toFloat())
                        val (x1, y1) = RecentTiles.spot(to ?: g, i, th.toFloat(), gapY.toFloat())
                        p.place(RecentTiles.lerp(x0.dp.toPx(), x1.dp.toPx(), k).toInt(), RecentTiles.lerp(y0, y1, k).toInt())
                    }
                }
            }
        }
    }
}

internal const val TAG_RECENT = "recent_tile"
private val RECENT_ROUND = 10.dp
internal const val TAG_RECENT_ALL = "recent_all"
/** Home's grid holds this many recent places; its page ([RecentAllPage]) up to [RECENT_ALL]. */
internal const val RECENT_HOME = 8
internal const val RECENT_ALL = 30

/**
 * Home's 최근 재생 in full (2.11.1, user 12-15 "모두 보기 창 넣어서 더 많이 볼수있게"): the same tiles and grid, up to
 * [RECENT_ALL] places (the ones the app saw start, then Spotify's last 50 plays' places), read when the page opens.
 */
@Composable
internal fun RecentAllPage(m: BrowseModel, padding: PaddingValues) {
    val ctx = LocalContext.current
    val localRead = rememberLocalRead(m)
    val all = m.unified
    val got = rememberRecent(m, "recent_all" to (m.seenVersion to localRead), RECENT_ALL, all)
    PageFrame(stringResource(R.string.home_recent), padding, onBack = { m.back() }) {
        item(key = "grid") {
            Box(Modifier.padding(top = 8.dp)) {
                when (got) {
                    Loaded.Loading -> Skeleton.RecentTiles(RECENT_STANDINS)
                    is Loaded.Failed -> LoadFailed(got) {}
                    is Loaded.Ok -> if (got.value.isEmpty()) Caption(ctx.getString(R.string.empty)) else RecentTileGrid(got.value, marks = all) { t -> m.openItem(t, null) }
                }
            }
        }
    }
}
/** How many tiles stand in while the recently-played row loads (its usual count, HomeRows.recentPlaces asks 8). */
internal const val RECENT_STANDINS = 8

/** The recent tiles' grid (two across a phone page, four on a wide one: user 12-01). */
object RecentTiles {
    /** The home tile's plate (2.8.0): a neutral grey over the blur, lighter than the home's wash; no cover colour of its own. */
    fun plate(dark: Boolean): Color = if (dark) Color(0xA6545459) else Color(0xD1FFFFFF)
    /** Its thin rim. */
    fun rim(dark: Boolean): Color = if (dark) Color(0x33FFFFFF) else Color(0x1A000000)

    const val GAP = 8f
    data class Grid(val cols: Int, val tile: Float, val gap: Float)

    private fun cols(avail: Float) = if (avail >= 600f - PAGE_MARGIN * 2) 4 else 2

    fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k

    /** Tile [i]'s place in [g]: x in dp, y in the px of [rowH] and [gapY]. */
    fun spot(g: Grid, i: Int, rowH: Float, gapY: Float): Pair<Float, Float> = (i % g.cols) * (g.tile + g.gap) to (i / g.cols) * (rowH + gapY)

    /**
     * The grid in a page [avail] wide (between its margins) in a window [winW] wide. Where the whole window shows four
     * across and its half (the pages beside the player, 5:5) two, the tiles are as wide in both, so opening the player
     * only moves them (b32 item 2, user: "타일 크기가 바뀜"): the four then spread over the page's width.
     */
    fun grid(avail: Float, winW: Float): Grid {
        val n = cols(avail)
        val half = (winW - com.oneuibook.siren.next.layout.SplitShare.BAND) / 2f - PAGE_MARGIN * 2
        val pair = (half - GAP) / 2f
        val tile = if (n == 4 && cols(half) == 2 && pair * 4 + GAP * 3 <= avail) pair else (avail - GAP * (n - 1)) / n
        return Grid(n, tile, if (n > 1) (avail - n * tile) / (n - 1) else 0f)
    }
}

@Composable
private fun RecentTile(it: BrowseItem, h: androidx.compose.ui.unit.Dp, modifier: Modifier, /** What its page grows out of; [own]: this alone, with nothing standing on it. */ tile: Tile?, own: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(RECENT_ROUND)
    // (2.5.1 A-2, design C: on home the tile is frosted glass; elsewhere as it was. 2.8.0, user 12-12 "최근 재생 너무 눈에 안띈다 /
    // 유리판은 좋은데 거기도 커버빛은 별로야": a lighter plate of its own, a neutral grey over the blur so the cover's colours
    // behind barely tint it, and a thin rim, so it stands off the home's cover-coloured wash)
    val back = LocalCardBack.current
    val face = if (back != null) Modifier.glass(back, shape, RecentTiles.plate(look.dark), look.dark, com.oneuibook.siren.next.look.Glass.MIN_BLUR,
        rawTint = true, shadow = 0f, part = com.oneuibook.siren.next.look.Without.CARD_GLASS).border(0.7.dp, RecentTiles.rim(look.dark), shape)
    // (over the playing cover, which is a blurred picture already, that plate alone)
    else if (look.sheer) Modifier.background(RecentTiles.plate(look.dark), shape).border(0.7.dp, RecentTiles.rim(look.dark), shape)
    else Modifier.background(look.chip, shape)
    Row(modifier.height(h).pressable(Press.BUTTON, tile.tap(onClick), onLong = cardMenu(it)).tile(tile.takeIf { own }).then(face), verticalAlignment = Alignment.CenterVertically) {
        val glyph = when { it.type == "liked" -> BIcon.HEART; it.isArtist -> BIcon.ARTIST; else -> BIcon.NOTE }
        Box(Modifier.size(h).background(Color.Transparent, shape)) {
            Art(it.image, Modifier.size(h), if (it.isArtist) CircleShape else RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp), px = 160, glyph = glyph)
        }
        BasicText(it.title, Modifier.weight(1f).padding(start = 8.dp, end = 6.dp), style = TextStyle(fontSize = Type.cardTitle.fontSize, fontWeight = FontWeight.SemiBold,
            color = look.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The songs heard lately and most, in pages of card columns. */
@Composable
private fun HeardRow(m: BrowseModel, a: BrowseActions, number: Int, refresh: Int, liked: Set<String>) {
    var tries by remember { mutableStateOf(0) }
    val got = rememberLoaded(m.spotify, "heard" to (refresh to (m.heardVersion to tries))) { HomeRows.heard(m.spotify, m.heardByApp(), m.homePrefs.cap("foryou", HomeRows.HEARD_MAX)) }
    if (got is Loaded.Failed && !got.waiting) { HomeFailed(stringResource(R.string.home_heard), number, null, got) { tries++ }; return }
    val l = homeCards(m, (got as? Loaded.Ok)?.value) { it } ?: return
    if (l.isEmpty()) return
    PageEffect(l) { m.liked.check(l.map { it.id }) }
    Column {
        SectionTitle(stringResource(R.string.home_heard), number)
        TrackColumns(l, { it.id in liked }) { i -> a.playUris(l.map { it.uri }, i) }
    }
}

/** Most played over four weeks, six months and all time, as three gradient tiles. */
@Composable
internal fun Charts(m: BrowseModel, number: Int, size: androidx.compose.ui.unit.Dp, mark: com.oneuibook.siren.next.state.Source? = null) {
    val labels = listOf("short_term" to R.string.chart_short, "medium_term" to R.string.chart_medium, "long_term" to R.string.chart_long)
    val cols = listOf(Color(0xFF32D74B) to Color(0xFF8BE36A), Color(0xFF5E3BEE) to Color(0xFF2E2A8F), Color(0xFFFF375F) to Color(0xFFFF8A65))
    Column {
        SectionTitle(stringResource(R.string.home_charts), number, mark = mark)
        Rail(labels, size) { i, (range, res) ->
            val label = stringResource(res)
            GradientTile(label, cols[i].first, cols[i].second, size) { m.open(Route.Listing(label, "top:$range")) }
        }
    }
}
