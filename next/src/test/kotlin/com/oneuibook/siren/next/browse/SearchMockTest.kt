package com.oneuibook.siren.next.browse

import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.SpotifyOpenMap
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.BottomBar
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmSearch
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executor

/**
 * Design exploration only (user 12-22 "검색 ui 일신 및 반응성 개선"): today's search page next to three directions for a
 * new one, on a phone and on the 폴드 울트라 main screen. Today's page is the app's own ([BrowseHost] with made-up
 * answers: Spotify's real answer for "Vaundy" kept with the tests); the directions are test-only compositions of the
 * app's own parts (page frame, song rows' sizes, chips, rails, cards, source marks, bottom bar). Nothing here is wired.
 * Pictures in build/outputs/ui-screens/search_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchMockTest {
    @Before fun pace() = Frames.pace()

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-420dpi")
    @Test fun phone() = shots("phone", 411f, 891f)

    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-420dpi")
    @Test fun foldUltraInner() = shots("fold", 707f, 823f)

    private fun shots(device: String, w: Float, h: Float) {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        Images.fetch = ::cover
        Images.dir = null
        Images.local = { key, _ -> android.graphics.BitmapFactory.decodeByteArray(cover(key), 0, cover(key).size) }
        val f = Fixtures("search_mock")
        f.prefs.edit().putString("search_history", listOf("Vaundy", "Vaundy 踊り子", "요루시카", "King Gnu 白日", "aiko", "米津玄師 Lemon").joinToString("\n")).commit()
        val m = f.model
        m.app.setTheme("dark")
        val answer = SpotifyOpenMap.search(JSONObject(javaClass.classLoader!!.getResource("spotify-open/searchDesktop.json").readText()),
            setOf("track", "artist", "album", "playlist", "show", "episode", "audiobook"), 8, 0)
        for (q in listOf("Vau", "Vaundy")) f.ok(SearchState.PATH + SpotifyBrowse.enc(q), answer.toString())
        val tracks = answer.getJSONObject("tracks").getJSONArray("items")
        // (the empty page's genre tiles are Spotify searches: each gets a song, so each has its cover)
        ExploreRows.GENRE_QUERY.forEachIndexed { i, q ->
            f.ok("/search?type=track&limit=10&q=" + SpotifyBrowse.enc(q), JSONObject().put("tracks", JSONObject().put("items", JSONArray().put(tracks.getJSONObject(i % tracks.length())))).toString())
        }
        val data = Mock(
            Items.of(tracks), Items.of(answer.getJSONObject("artists").getJSONArray("items")),
            Items.of(answer.getJSONObject("albums").getJSONArray("items")), Items.of(answer.getJSONObject("playlists").getJSONArray("items")))
        // this device's songs (id, title, artist, album, album id, duration, added, track, album artist)
        val rows = { MatrixCursor(LocalLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "踊り子", 10L, 229_000L, 300L, 1, "Vaundy"))
            addRow(arrayOf<Any?>(2L, "怪獣の花唄", "Vaundy", "strobo", 11L, 225_000L, 200L, 4, "Vaundy"))
            addRow(arrayOf<Any?>(3L, "Tokyo Flash", "Vaundy", "strobo", 11L, 223_000L, 100L, 2, "Vaundy"))
        } }
        LocalLibrary(f.ctx, Executor { it.run() }, f.prefs, rows = rows, permitted = { true }).also { it.load(); m.local = it }
        // YouTube Music's answer (songs, then videos; made up from the same songs)
        val ytSongs = data.songs.take(8).mapIndexed { i, t ->
            YtmItem(YtmKind.SONG, "yt$i", t.title, "Vaundy • ${t.albumName} • 3:${20 + i}", "Vaundy", t.albumName, "al$i", "UCv", "https://lh3.googleusercontent.com/yt$i=w120-h120",
                (200 + i) * 1000L, "MUSIC_VIDEO_TYPE_ATV")
        }
        val ytVideos = listOf("踊り子 / Vaundy：MUSIC VIDEO" to "MUSIC_VIDEO_TYPE_OMV", "怪獣の花唄 / Vaundy：MUSIC VIDEO" to "MUSIC_VIDEO_TYPE_OMV",
            "Vaundy - 踊り子 / THE FIRST TAKE" to "MUSIC_VIDEO_TYPE_UGC", "Vaundy 怪獣の花唄 LIVE at 日本武道館" to "MUSIC_VIDEO_TYPE_UGC").mapIndexed { i, (t, type) ->
            YtmItem(YtmKind.VIDEO, "vid$i", t, "Vaundy • 조회수 ${12 - i * 2}천만회 • 4:0$i", "Vaundy", thumb = "https://i.ytimg.com/vi/vid$i/hq720.jpg", durationMs = (240 + i) * 1000L, videoType = type)
        }
        val yt = YtmSearch(null, ytSongs, ytVideos,
            listOf(YtmItem(YtmKind.ARTIST, "UCv", "Vaundy", "구독자 280만명", thumb = "https://lh3.googleusercontent.com/ab6761610000artistv")),
            data.albums.take(5).mapIndexed { i, al -> YtmItem(YtmKind.ALBUM, "MPRE$i", al.title, "앨범 • Vaundy • 202${i % 5}", "Vaundy", thumb = "https://lh3.googleusercontent.com/album$i") })
        for (q in listOf("Vau", "Vaundy")) SearchPeek.ytm.put(q, yt)

        m.pickSource(Source.SPOTIFY)
        m.search.pick(SearchScope.ALL)
        m.select(Tab.SEARCH)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var shown by mutableStateOf(Shot(0, St.EMPTY))
        act.setContent { Screen(app, m, w, h, shown, data) }
        Frames.run(900); Frames.work(20)

        val d = act.resources.displayMetrics.density
        fun draw(): Bitmap = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
        fun snap(name: String) {
            // (the list makes its new rows when it is laid out, which here happens when the window is drawn: a first
            // draw so the rows exist and start loading, then time for their answers and pictures, then the picture)
            repeat(3) { Frames.run(500); draw(); Frames.work(12) }
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "search_${device}_$name.png").outputStream().use { draw().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

        // ---- today's page
        snap("now_empty")
        shown = Shot(0, St.TYPING); m.search.type("Vau"); snap("now_typing")
        shown = Shot(0, St.RESULTS); m.search.submit("Vaundy"); snap("now_results_all")
        m.search.pick(SearchScope.SPOTIFY); snap("now_results_spotify")
        m.search.pick(SearchScope.YTM); snap("now_results_ytm")
        m.search.pick(SearchScope.ALL)

        // ---- the directions
        for (dir in 1..3) {
            m.search.type("")
            shown = Shot(dir, St.EMPTY); snap("d${dir}_empty")
            m.search.type("Vau")
            shown = Shot(dir, St.TYPING); snap("d${dir}_typing")
            m.search.submit("Vaundy")
            shown = Shot(dir, St.RESULTS); snap("d${dir}_results")
        }
    }

    companion object {
        private fun sha1(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
        private val made = HashMap<String, ByteArray>()

        /**
         * A picture for [url]: the real one when it was put in SEARCH_MOCK_COVERS (named by the address's SHA-1), else a
         * drawn one: an artist's (Spotify's artist pictures start ab676161) a head on a ground, a video's wide.
         */
        fun cover(url: String): ByteArray = synchronized(made) { made.getOrPut(url) {
            System.getenv("SEARCH_MOCK_COVERS")?.let { File(it, sha1(url)) }?.takeIf { it.isFile }?.let { return@getOrPut it.readBytes() }
            val wide = "ytimg" in url
            val w = if (wide) 480 else 320
            val h = if (wide) 270 else 320
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val k = url.hashCode() and 0x7fffffff
            val hue = (k % 360).toFloat()
            fun hsv(dh: Float, s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf((hue + dh + 360f) % 360f, s, v))
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), hsv(0f, 0.5f, 0.82f), hsv(48f + k / 360 % 90, 0.7f, 0.3f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null
            if ("ab676161" in url || "artist" in url) {
                p.color = hsv(20f, 0.18f, 0.95f)
                c.drawCircle(w / 2f, h * 0.4f, h * 0.19f, p)
                c.drawOval(w * 0.14f, h * 0.66f, w * 0.86f, h * 1.4f, p)
            } else when (k / 7 % 4) {
                0 -> { p.color = hsv(-30f, 0.25f, 0.97f); p.alpha = 210; c.drawCircle(w * 0.64f, h * 0.4f, h * 0.27f, p) }
                1 -> { p.color = hsv(150f, 0.45f, 0.95f); p.alpha = 190; for (i in 0 until 4) c.drawRect(0f, h * (0.2f + i * 0.17f), w.toFloat(), h * (0.26f + i * 0.17f), p) }
                2 -> { p.color = hsv(90f, 0.3f, 1f); p.alpha = 220; p.style = Paint.Style.STROKE; p.strokeWidth = h * 0.07f; c.drawCircle(w * 0.5f, h * 0.5f, h * 0.27f, p) }
                else -> { p.color = hsv(200f, 0.35f, 0.98f); p.alpha = 200; c.save(); c.rotate(-32f, w / 2f, h / 2f); c.drawRect(-w.toFloat(), h * 0.38f, w * 2f, h * 0.6f, p); c.restore() }
            }
            ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        } }
    }
}

private enum class St { EMPTY, TYPING, RESULTS }
private data class Shot(val dir: Int, val st: St)
private class Mock(val songs: List<BrowseItem>, val artists: List<BrowseItem>, val albums: List<BrowseItem>, val playlists: List<BrowseItem>)

private val SP = Source.SPOTIFY
private val YT = Source.YTM
private val DEV = Source.LOCAL
/** Where each song of the answer is found (made up): the first on all three, and so on. */
private val SONG_SRC = listOf(listOf(SP, YT, DEV), listOf(SP, YT), listOf(SP, YT, DEV), listOf(SP, YT, DEV), listOf(SP, YT), listOf(YT), listOf(SP, YT), listOf(SP))
private const val KEYS_DP = 292f
private val SUGGEST = listOf("Vaundy", "Vaundy 踊り子", "Vaundy 怪獣の花唄")
private val KINDS = listOf("노래", "앨범", "아티스트", "플레이리스트", "동영상")
private val RECENT = listOf("Vaundy", "Vaundy 踊り子", "요루시카", "King Gnu 白日", "aiko", "米津玄師 Lemon")

private object NoActions : BrowseActions {
    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
    override fun playUris(uris: List<String>, index: Int) {}
    override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {}
    override fun openPlayer() {}
    override fun login() {}
}

/** The pages pane as the shell builds it: the page under the bottom bar, the bar over the keyboard while it is up. */
@Composable
private fun Screen(app: SirenApp, m: BrowseModel, w: Float, h: Float, shot: Shot, data: Mock) {
    val ctx = LocalContext.current
    val accentKey by m.app.accentKey.collectAsState()
    val look = Look(true, m.app.accent(ctx, true, accentKey, m.coverAccent))
    val tablet = Classic.tabletDock(w, h)
    val keys = if (shot.st == St.TYPING) KEYS_DP else 0f
    val foot = maxOf(24f, keys)
    val places by m.nav.places.collectAsState()
    val barH = Dock.chrome(Dock.geometry(w, h, foot, tablet, places.size + 1, 0f, 0f, w), h)
    Box(Modifier.fillMaxSize().background(look.bg)) {
        CompositionLocalProvider(LocalWin provides Win(w, h), LocalPageW provides w) {
            Box(Modifier.fillMaxSize().padding(top = 30.dp)) {
                if (shot.dir == 0) BrowseHost(m, NoActions, Modifier.fillMaxSize(), PaddingValues(bottom = barH.dp))
                else CompositionLocalProvider(LocalLook provides look) { Direction(shot, data, PaddingValues(bottom = barH.dp), w >= 600f) }
            }
        }
        BottomBar(app, m, w, h, false, foot, tablet, {}, Modifier.fillMaxSize())
        if (keys > 0f) Keyboard(keys)
    }
}

/** Where the keyboard stands (not drawn by the test's window): its ground and key rows, without letters. */
@Composable
private fun Keyboard(hDp: Float) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(hDp.dp).background(Color(0xFF17181B)).padding(horizontal = 5.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            listOf(10, 10, 9, 7, 5).forEachIndexed { r, n ->
                Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = if (r == 2) 18.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(n) { i -> Box(Modifier.weight(if (r == 4 && i == 2) 4f else 1f).fillMaxSize().background(Color(0xFF2B2D31), RoundedCornerShape(7.dp))) }
                }
            }
        }
        BasicText("키보드 자리", Modifier.align(Alignment.BottomCenter).padding(bottom = (hDp / 2 - 9).dp),
            style = TextStyle(fontSize = 13.sp, color = Color(0x99FFFFFF), fontWeight = FontWeight.Medium))
    }
}

// ---- the directions ---------------------------------------------------------------------------------------------------

@Composable
private fun Direction(shot: Shot, d: Mock, padding: PaddingValues, wide: Boolean) {
    when (shot.dir) {
        1 -> PageFrame("검색", padding) { one(shot.st, d, wide) }
        2 -> PageFrame("검색", padding, avatar = { SourceDots() }) { two(shot.st, d, wide) }
        else -> PageFrame("검색", padding) { three(shot.st, d, wide) }
    }
}

// ---- shared pieces

/** The services a row is found on, their marks overlapping. */
@Composable
private fun Marks(src: List<Source>, size: Dp = 15.dp) {
    val step = size - 4.dp
    Box(Modifier.size(size + step * (src.size - 1), size)) {
        src.forEachIndexed { i, s -> SourceBadge(s, Modifier.offset(x = step * i).size(size)) }
    }
}

/** A row's second line: the marks, then the words. */
@Composable
private fun SubLine(src: List<Source>, text: String) {
    val look = LocalLook.current
    Row(Modifier.padding(top = 3.5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (src.isNotEmpty()) { Marks(src); Spacer(Modifier.width(6.dp)) }
        BasicText(text, style = Type.rowSub.copy(color = look.text2), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The lists' song row ([TrackRow]'s sizes) with the services' marks before its line. */
@Composable
private fun SongRow(it: BrowseItem, src: List<Source>, line: String, liked: Boolean = false, modifier: Modifier = Modifier, art: Dp = 46.dp, round: Boolean = false, more: Boolean = true) {
    val look = LocalLook.current
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = if (more) 10.dp else 20.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(it.image, Modifier.size(art), if (round) CircleShape else RoundedCornerShape(if (art > 50.dp) 15.dp else 13.dp), px = 160, glyph = if (round) BIcon.ARTIST else BIcon.NOTE)
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 6.dp)) {
            BasicText(it.title, style = (if (art > 50.dp) Type.rowTitle.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold) else Type.rowTitle).copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            SubLine(src, line)
        }
        if (liked) Icon(BIcon.CHECK, look.accent, Modifier.size(24.dp), size = 16f)
        if (more) Icon(BIcon.MORE, look.text2, Modifier.size(40.dp), size = 18f)
    }
}

/** A suggested term's row (the search page's own, [SearchPeekList]). */
@Composable
private fun TermRow(t: String, icon: BIcon = BIcon.SEARCH, close: Boolean = false) {
    val look = LocalLook.current
    Column {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 20.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, look.text2, Modifier.size(20.dp), size = 17f)
            BasicText(t, Modifier.weight(1f).padding(start = 14.dp), style = TextStyle(fontSize = 16.sp, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (close) Icon(BIcon.CLOSE, look.text3, Modifier.size(20.dp), size = 13f)
        }
        RowSeparator(56.dp, 14.dp)
    }
}

@Composable
private fun KindChips(start: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, top = 10.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        start()
        KINDS.forEach { k -> Chip(k, false) {} }
    }
}

@Composable
private fun Sources() {
    SegmentedPicker(listOf("전체", "내 기기 음악", "Spotify", "YouTube Music"), 0,
        Modifier.padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, top = 6.dp, bottom = 2.dp).fillMaxWidth()) {}
}

private fun songLine(it: BrowseItem, kind: Boolean) = if (kind) "노래 · " + it.subtitle else it.subtitle

@Composable
private fun RecentHead(title: String) {
    val look = LocalLook.current
    Row(verticalAlignment = Alignment.Bottom) {
        BasicText(title, Modifier.weight(1f).padding(start = 22.dp, top = 22.dp, end = 8.dp, bottom = 10.dp), style = Type.section.copy(color = look.text))
        BasicText("지우기", Modifier.padding(start = 16.dp, top = 18.dp, end = 22.dp, bottom = 12.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
    }
}

private val GENRES = listOf("K-Pop" to (0xFF5E5CE6 to 0xFFBF5AF2), "팝" to (0xFF30B0C7 to 0xFF32D74B), "힙합" to (0xFFFF9F0A to 0xFFFFD60A), "R&B" to (0xFF0A84FF to 0xFF64D2FF),
    "J-Pop" to (0xFFBF5AF2 to 0xFFFF375F), "록" to (0xFF8E8E93 to 0xFF3A3A3C), "인디" to (0xFF34C759 to 0xFF30D158), "재즈" to (0xFFAC8E68 to 0xFF5E4B3C))

// ---- direction 1: today's frame, tidied (sources on top, kinds under them, sections and rails)

private fun LazyListScope.one(st: St, d: Mock, wide: Boolean) {
    item(key = "src") { Sources() }
    when (st) {
        St.EMPTY -> {
            item(key = "recent") {
                RecentHead("최근 검색")
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = PAGE_MARGIN.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { RECENT.forEach { Chip(it, false) {} } }
            }
            item(key = "genres") {
                SectionTitle("장르 둘러보기")
                val cols = if (wide) 3 else 2
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    GENRES.chunked(cols).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (n, c) -> GenreBox(n, c, Modifier.weight(1f).height(96.dp), d.songs[GENRES.indexOfFirst { it.first == n } % d.songs.size].image) }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        St.TYPING -> {
            item(key = "sug") { Column(Modifier.padding(top = 6.dp)) { (listOf("Vau") + SUGGEST.take(2)).forEach { TermRow(it) } } }
            item(key = "rows") {
                Column {
                    SongRow(d.artists[0], listOf(SP, YT), "아티스트", round = true, more = false)
                    d.songs.take(3).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i], songLine(t, true), liked = i == 0) }
                    SongRow(d.albums[0], listOf(SP, YT), "앨범 · " + d.albums[0].subtitle, more = false)
                }
            }
        }
        St.RESULTS -> {
            item(key = "kinds") { KindChips() }
            item(key = "top") {
                SectionTitle("상위 결과")
                TopCard(d.artists[0], listOf(SP, YT), Modifier.padding(horizontal = PAGE_MARGIN.dp).then(if (wide) Modifier.width(420.dp) else Modifier.fillMaxWidth()))
            }
            item(key = "songs") {
                SectionTitle("노래")
                if (wide) Row {
                    Column(Modifier.weight(1f)) { d.songs.take(3).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i], t.subtitle, liked = i == 0) } }
                    Column(Modifier.weight(1f)) { d.songs.drop(3).take(3).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i + 3], t.subtitle) } }
                } else d.songs.take(5).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i], t.subtitle, liked = i == 0) }
                ShowAll("노래 모두 보기") {}
            }
            item(key = "artists") { MockRail("아티스트", d.artists) }
            item(key = "albums") { MockRail("앨범", d.albums) }
            item(key = "playlists") { MockRail("플레이리스트", d.playlists) }
        }
    }
}

@Composable
private fun GenreBox(label: String, c: Pair<Long, Long>, modifier: Modifier, art: String?) {
    val shape = RoundedCornerShape(12.dp)
    Box(modifier.background(Brush.linearGradient(listOf(Color(c.first), Color(c.second))), shape).clip(shape)) {
        if (art != null) Art(art, Modifier.align(Alignment.BottomEnd).offset(x = 10.dp, y = 8.dp).size(72.dp).rotate(25f), RoundedCornerShape(6.dp), px = 160)
        BasicText(label, Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 12.dp), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White))
    }
}

@Composable
private fun MockRail(title: String, l: List<BrowseItem>) {
    SectionTitle(title)
    Rail(l, 120.dp, 10, key = { it.uri }) { _, it -> if (it.isArtist) ArtistCard(it, 120.dp) {} else SquareCard(it, 120.dp) {} }
}

/** The top result as a card: its picture, what it is, where it is found, and a play button. */
@Composable
private fun TopCard(it: BrowseItem, src: List<Source>, modifier: Modifier) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(22.dp)
    Row(modifier.background(look.card, shape).border(0.7.dp, look.cardRim, shape).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(it.image, Modifier.size(68.dp), CircleShape, px = 320, glyph = BIcon.ARTIST)
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 8.dp)) {
            BasicText(it.title, style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            SubLine(src, "아티스트")
        }
        Box(Modifier.size(46.dp).background(look.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(BIcon.PLAY, Color.White, Modifier.size(46.dp), size = 20f) }
    }
}

// ---- direction 2: the top result leads (a large card in the song's colours; the sources as marks beside the title)

/** The sources as a small track of marks at the title's right end (all, then each service). */
@Composable
private fun SourceDots() {
    val look = LocalLook.current
    Row(Modifier.background(look.chip, SquircleShape).border(0.8.dp, Color(0x29FFFFFF), SquircleShape).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText("전체", Modifier.background(look.accent.copy(alpha = 0.26f), SquircleShape).padding(horizontal = 13.dp, vertical = 8.dp),
            style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = look.accent))
        listOf(DEV, SP, YT).forEach { s -> Box(Modifier.size(42.dp, 34.dp), contentAlignment = Alignment.Center) { SourceBadge(s, Modifier.size(22.dp)) } }
    }
}

@Composable
private fun Hero(it: BrowseItem, src: List<Source>, modifier: Modifier, buttons: Boolean) {
    val look = LocalLook.current
    val shape = RoundedCornerShape(26.dp)
    Column(modifier.background(look.card, shape).background(Brush.linearGradient(listOf(Color(0x8C7A4BD6), Color(0x4D1F6FB0), Color(0x0017171A))), shape)
        .border(0.7.dp, look.cardRim, shape).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Art(it.image, Modifier.size(if (buttons) 96.dp else 72.dp), CircleShape, px = 320, glyph = BIcon.ARTIST)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                BasicText("상위 결과", style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
                BasicText(it.title, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = if (buttons) 27.sp else 22.sp, fontWeight = FontWeight.Bold, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                SubLine(src, "아티스트")
            }
            if (!buttons) Box(Modifier.size(46.dp).background(look.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(BIcon.PLAY, Color.White, Modifier.size(46.dp), size = 20f) }
        }
        if (buttons) Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(BIcon.PLAY, "재생", true, Modifier.weight(1f).height(46.dp)) {}
            PillButton(BIcon.SHUFFLE, "셔플", false, Modifier.weight(1f).height(46.dp)) {}
        }
    }
}

/** A suggested term as a chip led by the search mark. */
@Composable
private fun TermChip(t: String) {
    val look = LocalLook.current
    Row(Modifier.background(look.chip, SquircleShape).border(0.8.dp, Color(0x29FFFFFF), SquircleShape).padding(start = 11.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(BIcon.SEARCH, look.text2, Modifier.size(16.dp), size = 14f)
        BasicText(t, Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = look.text))
    }
}

private fun LazyListScope.two(st: St, d: Mock, wide: Boolean) {
    when (st) {
        St.EMPTY -> {
            item(key = "recent") {
                RecentHead("최근 찾은 항목")
                val items = listOf(d.artists[0] to "아티스트", d.songs[0] to "노래 · Vaundy", d.albums[0] to "앨범 · Vaundy", d.artists[1] to "아티스트", d.playlists[0] to "플레이리스트")
                if (wide) Row {
                    Column(Modifier.weight(1f)) { items.take(3).forEach { (it, k) -> SongRow(it, emptyList(), k, round = it.isArtist, more = false) } }
                    Column(Modifier.weight(1f)) { items.drop(3).forEach { (it, k) -> SongRow(it, emptyList(), k, round = it.isArtist, more = false) } }
                } else items.forEach { (it, k) -> SongRow(it, emptyList(), k, round = it.isArtist, more = false) }
            }
            item(key = "genres") {
                SectionTitle("장르 둘러보기")
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = PAGE_MARGIN.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GENRES.forEachIndexed { i, (n, c) -> GenreBox(n, c, Modifier.size(148.dp, 84.dp), null) }
                }
            }
        }
        St.TYPING -> {
            item(key = "sug") {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, top = 6.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { SUGGEST.forEach { TermChip(it) } }
            }
            // (wide: the top result beside the songs, so both stand over the keyboard)
            if (wide) item(key = "hero") {
                Row {
                    Hero(d.artists[0], listOf(SP, YT), Modifier.padding(start = PAGE_MARGIN.dp).width(310.dp), buttons = false)
                    Column(Modifier.weight(1f)) { d.songs.take(3).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i], songLine(t, true), liked = i == 0) } }
                }
            } else {
                item(key = "hero") { Hero(d.artists[0], listOf(SP, YT), Modifier.padding(horizontal = PAGE_MARGIN.dp).fillMaxWidth(), buttons = false) }
                item(key = "rows") { Column(Modifier.padding(top = 6.dp)) { d.songs.take(4).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i], songLine(t, true), liked = i == 0) } } }
            }
        }
        St.RESULTS -> {
            item(key = "kinds") { KindChips() }
            item(key = "hero") {
                if (wide) Row(Modifier.padding(top = 16.dp)) {
                    Hero(d.artists[0], listOf(SP, YT), Modifier.padding(start = PAGE_MARGIN.dp).width(300.dp), buttons = true)
                    Column(Modifier.weight(1f)) { d.songs.take(4).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i], t.subtitle, liked = i == 0) } }
                } else Column(Modifier.padding(top = 16.dp)) {
                    Hero(d.artists[0], listOf(SP, YT), Modifier.padding(horizontal = PAGE_MARGIN.dp).fillMaxWidth(), buttons = true)
                    Spacer(Modifier.height(8.dp))
                    d.songs.take(4).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i], t.subtitle, liked = i == 0) }
                    ShowAll("노래 모두 보기") {}
                }
            }
            item(key = "albums") { MockRail("앨범", d.albums) }
            item(key = "artists") { MockRail("아티스트", d.artists) }
            item(key = "playlists") { MockRail("플레이리스트", d.playlists) }
        }
    }
}

// ---- direction 3: one list (the rows typed for become the results; one row of filters; no rails)

/** The source as a chip that opens a menu: the marks of what is searched, its name, a mark for the menu. */
@Composable
private fun SourceChip() {
    val look = LocalLook.current
    Row(Modifier.background(look.chip, SquircleShape).border(0.8.dp, Color(0x29FFFFFF), SquircleShape).padding(start = 10.dp, end = 8.dp, top = 6.5.dp, bottom = 6.5.dp), verticalAlignment = Alignment.CenterVertically) {
        Marks(listOf(DEV, SP, YT), 17.dp)
        BasicText("전체", Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = look.text))
        Icon(BIcon.CHEVRON, look.text2, Modifier.padding(start = 2.dp).size(16.dp).rotate(90f), size = 12f)
    }
}

@Composable
private fun SmallHead(t: String) {
    val look = LocalLook.current
    BasicText(t, Modifier.padding(start = 22.dp, top = 18.dp, bottom = 4.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = look.text2))
}

private fun LazyListScope.three(st: St, d: Mock, wide: Boolean) {
    item(key = "filters") {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = PAGE_MARGIN.dp, end = PAGE_MARGIN.dp, top = 4.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SourceChip()
            Box(Modifier.size(1.dp, 22.dp).background(LocalLook.current.separator))
            KINDS.forEach { k -> Chip(k, false) {} }
        }
    }
    when (st) {
        St.EMPTY -> item(key = "recent") {
            RecentHead("최근 검색")
            if (wide) Row {
                Column(Modifier.weight(1f)) { RECENT.take(3).forEach { TermRow(it, BIcon.CLOCK, close = true) } }
                Column(Modifier.weight(1f)) { RECENT.drop(3).forEach { TermRow(it, BIcon.CLOCK, close = true) } }
            } else RECENT.forEach { TermRow(it, BIcon.CLOCK, close = true) }
        }
        St.TYPING -> item(key = "rows") {
            @Composable fun terms() {
                SUGGEST.take(2).forEach { TermRow(it) }
                SongRow(d.artists[0], listOf(SP, YT), "아티스트", art = 58.dp, round = true, more = false)
            }
            @Composable fun songs() = d.songs.take(3).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i], songLine(t, true), liked = i == 0) }
            // (wide: the terms and the top result beside the songs, so both stand over the keyboard)
            if (wide) Row(Modifier.padding(top = 4.dp)) { Column(Modifier.weight(1f)) { terms() }; Column(Modifier.weight(1f)) { songs() } }
            else Column(Modifier.padding(top = 4.dp)) { terms(); songs() }
        }
        St.RESULTS -> item(key = "rows") {
            @Composable fun left() {
                SongRow(d.artists[0], listOf(SP, YT), "아티스트", art = 58.dp, round = true, more = false)
                d.songs.take(if (wide) 7 else 5).forEachIndexed { i, t -> SongRow(t, SONG_SRC[i], songLine(t, true), liked = i == 0) }
            }
            @Composable fun right() {
                SmallHead("앨범")
                d.albums.take(3).forEach { SongRow(it, listOf(SP, YT), "앨범 · " + it.subtitle, more = false) }
                SmallHead("아티스트")
                d.artists.drop(1).take(2).forEach { SongRow(it, listOf(SP, YT), "아티스트", round = true, more = false) }
                SmallHead("플레이리스트")
                d.playlists.take(2).forEach { SongRow(it, listOf(SP), "플레이리스트 · " + it.subtitle, more = false) }
            }
            if (wide) Row(Modifier.padding(top = 4.dp)) { Column(Modifier.weight(1f)) { left() }; Column(Modifier.weight(1f)) { right() } }
            else Column(Modifier.padding(top = 4.dp)) { left(); right() }
        }
    }
}
