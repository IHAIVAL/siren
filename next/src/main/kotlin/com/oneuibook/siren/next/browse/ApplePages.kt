package com.oneuibook.siren.next.browse

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.apple.AppleKeep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.apple.AppleMusic
import com.oneuibook.siren.next.apple.ApplePlayback
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Apple Music's pages (0.20.0 ApplePages, PORT_PLAN P6): the sign-in card, home (the library's rows, then recently
 * played), a list from the Apple Music API (a playlist's or album's songs, the library's playlists…), and search.
 * Built from Next's parts in their own style. Shown in place of Spotify's pages while the source is
 * [Source.APPLE]; the page ([AppleMusic]) starts when one of them is shown.
 */
object ApplePages {
    /** [Route.Listing] kinds of Apple's lists: "apple:" + collection kind + ":" + its id + "|" + the API path. */
    const val KIND = "apple:"

    private const val SONGS = "/v1/me/library/songs?limit=100"
    private const val PLAYLISTS = "/v1/me/library/playlists?limit=100"
    private const val ALBUMS = "/v1/me/library/albums?limit=100"

    /** A row's thing: a song ([track] set) or a collection to open (kind "playlist" / "album" / "station"). */
    class Entry(val item: BrowseItem, val track: Track?, val kind: String?, val listPath: String?)

    /** Apple resource → row (old entry). Songs play; playlists and albums open their songs; stations play at once. */
    fun entry(o: JSONObject?): Entry? {
        if (o == null) return null
        val a = o.optJSONObject("attributes") ?: return null
        val id = o.optString("id")
        val type = o.optString("type")
        if (type == "library-artists" || type == "artists") {
            // (0.0.17 Apple home H1: a library artist's picture is on its catalog artist, `include=catalog`)
            val cat = o.optJSONObject("relationships")?.optJSONObject("catalog")?.optJSONArray("data")?.optJSONObject(0)?.optJSONObject("attributes")
            val art = ApplePlayback.art(a, 300) ?: ApplePlayback.art(cat, 300)
            val path = if (type == "artists") "/v1/catalog/{{storefrontId}}/artists/$id/albums?limit=100" else "/v1/me/library/artists/$id/albums?limit=100"
            return Entry(BrowseItem("artist", id, "apple:$type:$id", a.optString("name"), image = art, bigImage = art), null, "artist", path)
        }
        val it = BrowseItem(type, id, "apple:$type:$id", a.optString("name"), a.optString("artistName", a.optString("curatorName", "")),
            ApplePlayback.art(a, 160), ApplePlayback.art(a, 600), durationMs = a.optLong("durationInMillis", 0), albumName = a.optString("albumName"))
        val t = ApplePlayback.track(o)
        if (t != null) return Entry(it, t, null, null)
        return when (type) {
            "library-playlists" -> Entry(it, null, "playlist", "/v1/me/library/playlists/$id/tracks?limit=100")
            "playlists" -> Entry(it, null, "playlist", "/v1/catalog/{{storefrontId}}/playlists/$id/tracks?limit=100")
            "library-albums" -> Entry(it, null, "album", "/v1/me/library/albums/$id/tracks?limit=100")
            "albums" -> Entry(it, null, "album", "/v1/catalog/{{storefrontId}}/albums/$id/tracks?limit=100")
            "stations" -> Entry(it, null, "station", null)
            else -> null
        }
    }

    fun entries(arr: JSONArray?): List<Entry> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { entry(arr.optJSONObject(it)) }
    }

    /** The rows of an API answer; recommendations hold their albums / playlists one level down (old fill). */
    fun rowsOf(path: String, o: JSONObject): List<Entry> {
        var arr = o.optJSONArray("data")
        if (path.contains("/recommendations") && arr != null) {
            val flat = JSONArray()
            for (i in 0 until arr.length()) {
                val inner = arr.optJSONObject(i)?.optJSONObject("relationships")?.optJSONObject("contents")?.optJSONArray("data") ?: continue
                for (k in 0 until inner.length()) flat.put(inner.opt(k))
            }
            arr = flat
        }
        return entries(arr)
    }

    /** A list's route kind: what to play as a whole ([coll] kind and id, "-" for none) and the path to read. */
    fun kind(path: String, coll: ApplePlayback.Collection? = null): String = KIND + (coll?.kind ?: "-") + ":" + (coll?.id ?: "-") + "|" + path

    /** [kind]'s path and collection. */
    fun parse(kind: String): Pair<String, ApplePlayback.Collection?> {
        val body = kind.removePrefix(KIND)
        val head = body.substringBefore('|')
        val path = body.substringAfter('|')
        val k = head.substringBefore(':')
        val id = head.substringAfter(':')
        return path to (if (k == "-" || id == "-") null else ApplePlayback.Collection(k, id))
    }

    /** The first page a tab has in this source; null: the tab is the same for every source. */
    fun root(tab: Tab): String? = when (tab) {
        Tab.HOME -> "home"
        // (0.0.17 H2: the library's rows have their own tab now, as Spotify's)
        Tab.LIBRARY -> "library"
        Tab.SONGS -> SONGS
        Tab.PLAYLISTS -> PLAYLISTS
        Tab.ALBUMS -> ALBUMS
        else -> null
    }

    @Composable
    fun Root(m: BrowseModel, a: BrowseActions, tab: Tab, padding: PaddingValues) {
        when (val r = root(tab)) {
            null -> {}
            "home" -> Home(m, a, padding)
            "library" -> Library(m, a, padding)
            else -> Listing(m, a, Route.Listing(stringResource(when (r) { PLAYLISTS -> R.string.lib_playlists; ALBUMS -> R.string.lib_albums; else -> R.string.all_songs }),
                kind(r)), padding, root = true)
        }
    }

    /**
     * The library tab (0.0.17 H2): the rows that stood on the old home (playlists, recently added, all songs, albums, and
     * the artists), then the songs played lately, as Spotify's library has its rows and then the songs saved lately.
     */
    @Composable
    private fun Library(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
        val st by AppleMusic.status.collectAsState()
        LaunchedEffect(Unit) { a.startApple() }
        val ctx = LocalContext.current
        fun open(t: Int, path: String) = m.open(Route.Listing(ctx.getString(t), kind(path)))
        var refresh by remember { mutableIntStateOf(0) }
        val recent = rememberKept(HEARD, st.ready, refresh)
        PageFrame(stringResource(R.string.tab_library), padding, avatar = { AccountButton(m) }, onRefresh = { refresh++ }) {
            // (H3: as home, a kept answer shows while the page comes up)
            val waiting = st.problem == null && (!st.kit || st.restoring)
            if (!(recent?.value != null && waiting) && blocked(st, a)) return@PageFrame
            item(key = "rows") {
                Group(null) {
                    GroupRow(stringResource(R.string.lib_playlists), BIcon.QUEUE, onClick = { open(R.string.lib_playlists, PLAYLISTS) })
                    GroupRow(stringResource(R.string.apple_recent_added), BIcon.CLOCK, onClick = { open(R.string.apple_recent_added, ADDED) })
                    GroupRow(stringResource(R.string.all_songs), BIcon.NOTE, onClick = { open(R.string.all_songs, SONGS) })
                    GroupRow(stringResource(R.string.lib_albums), BIcon.ALBUM, onClick = { open(R.string.lib_albums, ALBUMS) })
                    GroupRow(stringResource(R.string.lib_artists), BIcon.ARTIST, onClick = { open(R.string.lib_artists, ARTISTS) })
                }
            }
            item(key = "recentHead") { SectionTitle(stringResource(R.string.apple_recent_played)) }
            rows(m, a, "recent", HEARD, recent, null, null)
        }
    }

    // ------------------------------------------------------------------ home (0.0.17 H0–H4)

    private const val RECENT = "/v1/me/recent/played?limit=10"
    private const val RECS = "/v1/me/recommendations?limit=10"
    private const val HEARD = "/v1/me/recent/played/tracks?limit=30"
    private const val ADDED = "/v1/me/library/recently-added?limit=10"
    private const val ARTISTS = "/v1/me/library/artists?include=catalog&limit=100"
    private const val HEAVY = "/v1/me/history/heavy-rotation?limit=10"
    private const val CHARTS = "/v1/catalog/{{storefrontId}}/charts?types=songs,albums,playlists&limit=20"

    /** Each home section's address (the ids [homeSections] gives). */
    val HOME_PATHS = linkedMapOf("recent" to RECENT, "recs" to RECS, "playlists" to PLAYLISTS, "heard" to HEARD, "added" to ADDED,
        "albums" to ALBUMS, "artists" to ARTISTS, "heavy" to HEAVY, "charts" to CHARTS)

    /**
     * Apple's home sections in the Spotify home's order (H1), with Settings > Content's switches and the order of the five
     * sections applied by the same names: 최근 재생, the recommendations (Apple's groups; 오늘의 추천 / 새로 나온 추천),
     * 내 플레이리스트, 최근·많이 들은 곡, 최근 추가 (좋아요 표시한 곡: Apple has no liked list), 저장한 앨범, the
     * artists, heavy rotation (○○ 팬을 위한 음반's place) and the charts. Spotify's new albums row has no Apple list.
     */
    fun homeSections(p: HomePrefs): List<String> {
        val order = p.order()
        var u = 0
        val out = ArrayList<String>()
        fun user() {
            val k = order[u++]
            if (p.on(k)) out += when (k) { "recent" -> "recent"; "foryou" -> "heard"; "artists" -> "artists"; "playlists" -> "playlists"; else -> "charts" }
        }
        user()
        if (p.on("today") || p.on("newforyou")) out += "recs"
        user(); user()
        if (p.on("liked")) out += "added"
        if (p.on("savedalbums")) out += "albums"
        user()
        if (p.on("artistrecords")) out += "heavy"
        user()
        return out
    }

    /** A row of the home: Apple's title ([title]) or the app's ([res]), its things, and whether they are songs (card columns). */
    class HomeRow(val key: String, val title: String?, val res: Int, val entries: List<Entry>, val songs: Boolean)

    /** Section [id]'s rows from Apple's answer [o]; none when it holds nothing (the section is hidden). */
    fun homeRows(id: String, o: JSONObject): List<HomeRow> {
        val out = ArrayList<HomeRow>()
        fun one(res: Int, l: List<Entry>, songs: Boolean = false) {
            val keep = if (songs) l.filter { it.track != null } else l
            if (keep.isNotEmpty()) out += HomeRow(id, null, res, keep, songs)
        }
        when (id) {
            "recs" -> {
                // (one row per group Apple gives, under Apple's own title)
                val groups = o.optJSONArray("data")
                for (i in 0 until (groups?.length() ?: 0)) {
                    val g = groups!!.optJSONObject(i) ?: continue
                    val l = entries(g.optJSONObject("relationships")?.optJSONObject("contents")?.optJSONArray("data"))
                    if (l.isEmpty()) continue
                    val t = g.optJSONObject("attributes")?.optJSONObject("title")?.optString("stringForDisplay").orEmpty()
                    out += HomeRow("recs:$i", t.ifEmpty { null }, R.string.apple_for_you, l, false)
                }
            }
            "charts" -> {
                val res = o.optJSONObject("results")
                for (type in listOf("songs", "albums", "playlists")) {
                    val charts = res?.optJSONArray(type) ?: continue
                    for (i in 0 until charts.length()) {
                        val c = charts.optJSONObject(i) ?: continue
                        val l = entries(c.optJSONArray("data")).let { if (type == "songs") it.filter { e -> e.track != null } else it }
                        if (l.isNotEmpty()) out += HomeRow("charts:$type:$i", c.optString("name").ifEmpty { null }, R.string.apple_charts, l, type == "songs")
                    }
                }
            }
            "heard" -> one(R.string.home_heard, entries(o.optJSONArray("data")), songs = true)
            "playlists" -> one(R.string.home_playlists, entries(o.optJSONArray("data")))
            "added" -> one(R.string.apple_recent_added, entries(o.optJSONArray("data")))
            "albums" -> one(R.string.exp_saved_albums, entries(o.optJSONArray("data")))
            "artists" -> one(R.string.apple_my_artists, entries(o.optJSONArray("data")))
            "heavy" -> one(R.string.apple_heavy, entries(o.optJSONArray("data")))
        }
        return out
    }

    /** A recent tile: what it shows, and the Apple thing it opens or plays (null: an on-device album or artist). */
    class Tile(val item: BrowseItem, val entry: Entry?)

    /** "album:<id>" for an Apple thing, so a place seen playing and the same place in Apple's history are one tile. */
    private fun placeKey(e: Entry): String = (e.kind ?: e.item.type) + ":" + e.item.id

    /** An Apple place the app saw start ("apple:album:<id>" / "apple:playlist:<id>", H4) as the thing its tile opens. */
    fun seenEntry(p: SeenPlace): Entry? {
        val parts = p.uri.split(":", limit = 3)
        if (parts.size < 3 || parts[0] != "apple" || p.title.isEmpty()) return null
        val (kind, id) = parts[1] to parts[2]
        val path = when (kind) {
            "album" -> if (id.startsWith("l.")) "/v1/me/library/albums/$id/tracks?limit=100" else "/v1/catalog/{{storefrontId}}/albums/$id/tracks?limit=100"
            "playlist" -> if (id.startsWith("p.")) "/v1/me/library/playlists/$id/tracks?limit=100" else "/v1/catalog/{{storefrontId}}/playlists/$id/tracks?limit=100"
            else -> return null
        }
        return Entry(BrowseItem(kind, id, p.uri, p.title, image = p.image), null, kind, path)
    }

    /**
     * The 최근 재생 tiles (H4, recent-local L3): the places the app saw start first, newest first (Apple's albums and
     * playlists, and on-device albums and artists made by [local], null when gone), then Apple's own history
     * ([history], `/v1/me/recent/played`: albums, playlists, stations), each place once, at most [max].
     */
    fun recentTiles(seen: List<SeenPlace>, history: JSONObject?, local: (SeenPlace) -> BrowseItem?, max: Int = 8): List<Tile> {
        val out = ArrayList<Tile>()
        val done = HashSet<String>()
        for (p in seen) {
            if (out.size >= max) break
            if (BrowseModel.isLocalPlace(p.uri)) {
                val it = local(p) ?: continue
                if (done.add(p.uri)) out += Tile(it, null)
            } else if (BrowseModel.isApplePlace(p.uri)) {
                val e = seenEntry(p) ?: continue
                if (done.add(placeKey(e))) out += Tile(e.item, e)
            }
        }
        for (e in entries(history?.optJSONArray("data"))) {
            if (out.size >= max) break
            if (e.track != null || e.kind == null || e.item.title.isEmpty()) continue
            if (done.add(placeKey(e))) out += Tile(e.item, e)
        }
        return out
    }

    /**
     * Home (H1): the Spotify home's parts (numbered titles, the recent tiles, cover rails, the song card columns) filled
     * from Apple's lists; a section with nothing, or that Apple did not answer, is not shown. What was kept draws at once
     * while the web player comes up (H3); the library's rows are in the library tab now (H2).
     */
    @Composable
    private fun Home(m: BrowseModel, a: BrowseActions, padding: PaddingValues) {
        val st by AppleMusic.status.collectAsState()
        LaunchedEffect(Unit) { a.startApple() }
        val ctx = LocalContext.current
        AppleKeep.use(ctx.cacheDir)
        val win = rememberWin()
        val liked by m.checks.collectAsState()
        var refresh by remember { mutableIntStateOf(0) }
        val secs = remember(m.refresh) { homeSections(m.homePrefs) }
        val got = secs.associateWith { id -> androidx.compose.runtime.key(id) { rememberKept(HOME_PATHS.getValue(id), st.ready, refresh) } }
        val localRead = rememberLocalRead(m)
        val tiles = remember(got["recent"]?.value, m.seenVersion, localRead) { recentTiles(m.seen(), got["recent"]?.value, m::localPlace) }
        val kept = got.values.any { it?.value != null }
        PageFrame(stringResource(R.string.tab_home), padding, avatar = { AccountButton(m) }, onRefresh = { refresh++ }) {
            // (H3: while the page comes up, or a kept sign-in is restored, what was kept shows; signed out it does not)
            val waiting = st.problem == null && (!st.kit || st.restoring)
            if (!(kept && waiting) && blocked(st, a)) return@PageFrame
            var n = 0
            val sq = win.squareDp.dp
            for (id in secs) {
                if (id == "recent") {
                    if (tiles.isEmpty()) continue
                    val num = ++n
                    item(key = "recent") {
                        Column {
                            SectionTitle(stringResource(R.string.home_recent), num)
                            RecentTileGrid(tiles.map { it.item }) { t -> tiles.firstOrNull { it.item === t }?.let { open(m, a, it.entry, t) } }
                        }
                    }
                    continue
                }
                val o = got[id]?.value ?: continue
                for (r in homeRows(id, o)) {
                    val num = ++n
                    item(key = r.key) {
                        Column {
                            SectionTitle(r.title ?: stringResource(r.res), num)
                            val songs = r.entries.mapNotNull { it.track }
                            if (r.songs) TrackColumns(r.entries.map { it.item }, { it.id in liked }) { i ->
                                a.playApple(songs, i, null, contextOf(null, r.title ?: ctx.getString(r.res), songs))
                            } else Rail(r.entries, sq, key = { it.item.uri }) { _, e ->
                                CoverCard(e.item, sq) {
                                    if (e.track != null) a.playApple(songs, songs.indexOf(e.track), null, contextOf(null, r.title ?: ctx.getString(r.res), songs))
                                    else open(m, a, e, e.item)
                                }
                            }
                        }
                    }
                }
            }
            if (n == 0) item(key = "none") {
                // (nothing yet: still asking, or Apple answered nothing anywhere)
                if (got.values.any { it == null } && (st.ready || waiting)) Spinner(160)
                else Caption(stringResource(if (got.values.any { it?.err != null }) R.string.apple_load_failed else R.string.empty))
            }
        }
    }

    /** A tile or card tapped: an on-device place opens its page, a station plays, an album / playlist / artist opens its list. */
    private fun open(m: BrowseModel, a: BrowseActions, e: Entry?, item: BrowseItem) {
        when {
            e == null -> m.openItem(item, a)
            e.kind == "station" -> a.playApple(emptyList(), 0, ApplePlayback.Collection("station", e.item.id), PlayContext(ContextKind.NONE, e.item.title))
            e.listPath != null && e.kind == "artist" -> m.open(Route.Listing(e.item.title, kind(e.listPath)))
            e.listPath != null -> m.open(Route.Listing(e.item.title, kind(e.listPath, ApplePlayback.Collection(e.kind!!, e.item.id))))
        }
    }

    /**
     * H0, the self test's line: each home address's answer as its skeleton (key names and counts, no values), asked again
     * when Apple is signed in, else what was kept, and how many rows each section made. Off the main thread.
     */
    fun selfTest(used: Boolean): Triple<String, String, String> {
        if (!used) return Triple("SKIP", "Apple Music was never used on this phone", "")
        val ready = AppleMusic.status.value.ready
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val sb = StringBuilder("asked now: ").append(ready).append('\n')
        val counts = ArrayList<String>()
        var answered = 0
        for ((id, path) in HOME_PATHS) {
            var o: JSONObject? = null
            var err: String? = null
            if (ready) {
                val latch = java.util.concurrent.CountDownLatch(1)
                main.post { AppleMusic.api(path) { v, e -> o = v; err = e; latch.countDown() } }
                if (!latch.await(20, java.util.concurrent.TimeUnit.SECONDS)) err = "no answer in 20 s"
                o?.let { AppleKeep.put(path, it) }
            } else {
                o = AppleKeep.saved(path)
                if (o == null) err = "nothing kept"
            }
            val v = o
            if (v != null) answered++
            val n = if (id == "recent") recentTiles(emptyList(), v, { null }).size else v?.let { homeRows(id, it) }?.sumOf { it.entries.size } ?: 0
            val rows = if (id == "recent") 0 else v?.let { homeRows(id, it).size } ?: 0
            counts += "$id " + (if (v == null) "-" else if (id == "recent") "$n" else "$rows/$n")
            sb.append(path.substringBefore('?')).append(" → ").append(if (v != null) skeleton(v).take(700) else "error: $err").append('\n')
        }
        val line = "answered $answered/${HOME_PATHS.size}; rows/items: " + counts.joinToString(", ")
        return Triple(if (answered == HOME_PATHS.size) "PASS" else if (answered > 0) "WARN" else "FAIL", line, sb.toString())
    }

    /** [v]'s shape: its keys and array lengths, no values (an array shows its first element's shape). */
    fun skeleton(v: Any?, depth: Int = 0): String = when (v) {
        is JSONObject -> if (depth >= 5) "{…}" else v.keys().asSequence().toList().sorted().joinToString(",", "{", "}") { k ->
            val c = v.opt(k)
            if (c is JSONObject || c is JSONArray) "$k:" + skeleton(c, depth + 1) else k
        }
        is JSONArray -> "[" + v.length() + (if (v.length() > 0 && (v.opt(0) is JSONObject || v.opt(0) is JSONArray)) " " + skeleton(v.opt(0), depth + 1) else "") + "]"
        else -> ""
    }

    /** One list from the Apple Music API (old ListPage): a playlist's or album's songs, the library's playlists, … */
    @Composable
    fun Listing(m: BrowseModel, a: BrowseActions, r: Route.Listing, padding: PaddingValues, root: Boolean) {
        val st by AppleMusic.status.collectAsState()
        LaunchedEffect(Unit) { a.startApple() }
        val (path, coll) = parse(r.kind)
        val got = rememberKept(path, st.ready, 0)
        // (b83 item 8: an Apple album's editor's notes over its songs; the catalog's albums only, a library one has no id there)
        val app = LocalContext.current.applicationContext as? com.oneuibook.siren.next.SirenApp
        val albumUri = coll?.takeIf { it.kind == "album" && it.id.isNotEmpty() && it.id.all { c -> c.isDigit() } }?.let { "apple:album:${it.id}" }
        if (app != null && albumUri != null) LaunchedEffect(albumUri) { app.followAlbumPage(albumUri, "", r.title, false) }
        val notesNow = if (app != null && albumUri != null) app.notes.ready.collectAsState().value[com.oneuibook.siren.next.art.MotionStore.pageKey(albumUri)] else null
        var notesOpen by remember { mutableStateOf(false) }
        PageFrame(r.title, padding, onBack = if (root) null else ({ m.back() }), avatar = if (root) ({ AccountButton(m) }) else null) {
            if (blocked(st, a)) return@PageFrame
            if (notesNow != null) item(key = "album_notes") { AlbumNotesView.Lines(notesNow) { notesOpen = true } }
            rows(m, a, "list", path, got, coll, r.title)
        }
        if (notesOpen && notesNow != null && albumUri != null) AlbumNotesView.Whole(m, albumUri, r.title, null, notesNow) { notesOpen = false }
    }

    /** Search results for the Apple source (old search): songs, then albums and playlists. */
    @Composable
    fun SearchResults(m: BrowseModel, a: BrowseActions, q: String, max: Int = Int.MAX_VALUE) {
        val st by AppleMusic.status.collectAsState()
        LaunchedEffect(Unit) { a.startApple() }
        val got = rememberApi("/v1/catalog/{{storefrontId}}/search?types=songs,albums,playlists&limit=20&term=" + java.net.URLEncoder.encode(q, "UTF-8").replace("+", "%20"), st.ready)
        Column {
            when {
                blockedText(st) != null -> Caption(stringResource(blockedText(st)!!))
                got == null -> Spinner(160)
                // (a failed search said "no results" before: it says it failed, roadmap P1)
                got.value == null && got.err != null -> Caption(stringResource(if (got.err == "timeout") R.string.load_failed else R.string.apple_load_failed))
                else -> {
                    val res = got.value?.optJSONObject("results")
                    // (beside the other sources' results only the first few of each)
                    val songs = entries(res?.optJSONObject("songs")?.optJSONArray("data"))
                    val albums = entries(res?.optJSONObject("albums")?.optJSONArray("data")).take(max)
                    val lists = entries(res?.optJSONObject("playlists")?.optJSONArray("data")).take(max)
                    if (songs.isEmpty() && albums.isEmpty() && lists.isEmpty()) Caption(stringResource(R.string.no_results))
                    if (songs.isNotEmpty()) { SectionTitle(stringResource(R.string.songs)); songs.take(max).forEach { Row(m, a, it, songs, null, null) } }
                    if (albums.isNotEmpty()) { SectionTitle(stringResource(R.string.lib_albums)); albums.forEach { Row(m, a, it, albums, null, null) } }
                    if (lists.isNotEmpty()) { SectionTitle(stringResource(R.string.lib_playlists)); lists.forEach { Row(m, a, it, lists, null, null) } }
                }
            }
        }
    }

    /** An answer of the API: [value] null with [err] when it failed. */
    class Answer(val value: JSONObject?, val err: String?)

    /**
     * [path]'s answer: what was kept first (memory at once, the disk a frame later), then Apple's own once the page is
     * [ready] (signed in), asked again when [refresh] changes; a failed ask leaves what was kept (H3). Null: nothing yet.
     */
    @Composable
    private fun rememberKept(path: String, ready: Boolean, refresh: Int): Answer? {
        AppleKeep.use(LocalContext.current.cacheDir)
        var v by remember(path) { mutableStateOf(AppleKeep.memory(path)?.let { Answer(it, null) }) }
        LaunchedEffect(path) {
            if (v == null) withContext(Dispatchers.IO) { AppleKeep.saved(path) }?.let { if (v == null) v = Answer(it, null) }
        }
        LaunchedEffect(path, ready, refresh) {
            if (!ready) return@LaunchedEffect
            val got = suspendCancellableCoroutine<Answer> { c -> AppleMusic.api(path) { o, err -> if (c.isActive) c.resume(Answer(o, err)) } }
            val o = got.value
            if (o != null) { v = got; withContext(Dispatchers.IO) { AppleKeep.put(path, o) } }
            else if (v?.value == null) v = got
        }
        return v
    }

    /** [path] read once the page is [ready] (signed in); null while loading. */
    @Composable
    private fun rememberApi(path: String, ready: Boolean): Answer? {
        val s by produceState<Answer?>(null, path, ready) {
            if (!ready) return@produceState
            value = suspendCancellableCoroutine { c -> AppleMusic.api(path) { o, err -> if (c.isActive) c.resume(Answer(o, err)) } }
        }
        return s
    }

    private fun LazyListScope.rows(m: BrowseModel, a: BrowseActions, key: String, path: String, got: Answer?, coll: ApplePlayback.Collection?, title: String?) {
        if (got == null) { item(key = "$key:wait") { Spinner(120) }; return }
        val o = got.value
        if (o == null) {
            item(key = "$key:failed") { Caption(stringResource(if (got.err == "timeout") R.string.load_failed else R.string.apple_load_failed)) }
            return
        }
        val l = rowsOf(path, o)
        if (l.isEmpty()) { item(key = "$key:empty") { Caption(stringResource(R.string.empty)) }; return }
        itemsIndexed(l, key = { i, it -> "$key:$i:${it.item.uri}" }) { _, e -> Row(m, a, e, l, coll, title) }
    }

    /** A row: a song plays from itself in the list (as the [coll] when given: the whole playlist / album in Apple's order). */
    @Composable
    private fun Row(m: BrowseModel, a: BrowseActions, e: Entry, l: List<Entry>, coll: ApplePlayback.Collection?, title: String?) {
        val songs = l.mapNotNull { it.track }
        when {
            e.track != null -> TrackRow(e.item, false, {
                a.playApple(songs, songs.indexOf(e.track), coll, contextOf(coll, title, songs))
            })
            else -> EntityRow(e.item, round = false) {
                when {
                    e.kind == "station" -> a.playApple(emptyList(), 0, ApplePlayback.Collection("station", e.item.id), PlayContext(ContextKind.NONE, e.item.title))
                    e.listPath != null -> m.open(Route.Listing(e.item.title, kind(e.listPath, ApplePlayback.Collection(e.kind!!, e.item.id))))
                }
            }
        }
    }

    /** What the player says the songs play from: the album or playlist, or a plain list. */
    fun contextOf(coll: ApplePlayback.Collection?, title: String?, songs: List<Track>): PlayContext = when (coll?.kind) {
        "album" -> PlayContext(ContextKind.ALBUM, title ?: "", songs.firstOrNull()?.artUrl, "apple:album:${coll.id}", songs.size)
        "playlist" -> PlayContext(ContextKind.PLAYLIST, title ?: "", null, "apple:playlist:${coll.id}", songs.size)
        else -> PlayContext(ContextKind.NONE, title ?: "", count = songs.size)
    }

    /** What a page says instead of music while Apple can't show any yet; null: it can. */
    fun blockedText(st: AppleMusic.Status): Int? = when {
        st.problem != null && !st.kit -> R.string.apple_load_failed
        !st.kit -> R.string.apple_loading
        !st.auth && st.restoring -> R.string.apple_restoring
        !st.auth -> R.string.apple_signin_prompt
        else -> null
    }

    /** Fills the page with a message when Apple can't show music yet (old blocked); true if it did. */
    private fun LazyListScope.blocked(st: AppleMusic.Status, a: BrowseActions): Boolean {
        when {
            st.problem != null && !st.kit -> item(key = "apple_failed") {
                MessageCard(BIcon.SOURCE_APPLE, stringResource(R.string.apple_load_failed), stringResource(R.string.apple_signin)) { a.signIn(Source.APPLE) }
            }
            !st.kit -> item(key = "apple_wait") { Column { Caption(stringResource(R.string.apple_loading)); Spinner(160) } }
            !st.auth && st.restoring -> item(key = "apple_restore") { Column { Caption(stringResource(R.string.apple_restoring)); Spinner(160) } }
            !st.auth -> item(key = "apple_signin") {
                Column {
                    MessageCard(BIcon.SOURCE_APPLE, stringResource(R.string.apple_signin_prompt), stringResource(R.string.apple_signin)) { a.signIn(Source.APPLE) }
                    Caption(stringResource(R.string.apple_note))
                }
            }
            else -> return false
        }
        return true
    }
}
