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
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.spotify.SpotifyOpenMap
import com.oneuibook.siren.next.spotify.WebAnswers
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
 * The search page (redesign S2) as the app draws it, on every kind of screen: while typing one list, after Enter the
 * top result's card with four songs and the shelves, and the other states (nothing typed, a kind picked, one source,
 * still loading, one that failed, songs picked for a shared playlist). The answers are Spotify's real one for "Vaundy"
 * kept with the tests and made-up ones of the other sources; covers are drawn stand-ins and the keyboard a plain box.
 * Pictures in build/outputs/ui-screens/search_*.png; what stands where is checked.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SearchShotTest {
    @Before fun pace() { Frames.pace(); Frames.fresh() }

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-420dpi")
    @Test fun phone() = shots("phone", 411f, 891f, all = true)

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
    @Test fun coverMock() = shots("cover", 391f, 960f)

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-notnight-420dpi")
    @Test fun phoneLight() = shots("phonelight", 411f, 891f, dark = false)

    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-420dpi")
    @Test fun foldUltraInner() = shots("fold", 707f, 823f)

    /** The 폴드 울트라 main screen's pages beside the player (the split's left pane, half the window). */
    @Config(sdk = [35], qualifiers = "ko-w353dp-h823dp-night-420dpi")
    @Test fun foldUltraSplit() = shots("foldsplit", 353f, 823f, winW = 707f)

    @Config(sdk = [35], qualifiers = "ko-w704dp-h933dp-night-420dpi")
    @Test fun wideFoldInner() = shots("widefold", 704f, 933f)

    @Config(sdk = [35], qualifiers = "ko-w933dp-h704dp-night-420dpi")
    @Test fun wideFoldSide() = shots("widefoldside", 933f, 704f)

    @Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-xhdpi")
    @Test fun tablet() = shots("tablet", 1400f, 876f)

    /** S3, signed in to YouTube Music: "전체" before its answer and after, the whole page (a window as tall as it). */
    @Config(sdk = [35], qualifiers = "ko-w411dp-h2200dp-night-420dpi")
    @Test fun allSourcesPhone() = shots("s3phone", 411f, 2200f, ytmIn = true)

    @Config(sdk = [35], qualifiers = "ko-w707dp-h1700dp-night-420dpi")
    @Test fun allSourcesFold() = shots("s3fold", 707f, 1700f, ytmIn = true)

    /** Songs of the term among the likes (user 12-27): over the card after Enter, over the top result while typing. */
    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-420dpi")
    @Test fun likedPhone() = shots("likedphone", 411f, 891f, liked = true)

    @Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-xhdpi")
    @Test fun likedTablet() = shots("likedtablet", 1400f, 876f, liked = true)

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-420dpi")
    @Test fun genresPhone() = genres("phone", 411f, 891f)

    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-420dpi")
    @Test fun genresFold() = genres("fold", 707f, 823f)

    /** The narrowest tiles (a window tall enough for all of them), and the longest names on them. */
    @Config(sdk = [35], qualifiers = "ko-w353dp-h1000dp-night-420dpi")
    @Test fun genresFoldSplit() = genres("foldsplit", 353f, 1000f, winW = 707f)

    @Config(sdk = [35], qualifiers = "ja-w353dp-h1000dp-night-420dpi")
    @Test fun genresJapanese() = genres("ja", 353f, 1000f, winW = 707f)

    /**
     * The empty page's genre tiles, before explore's genre shelves were ever seen and after (user 12-02 "장르 둘러보기 아트가
     * 없네", 12-23 "여기 이미지 만들지 않았나"): each has another cover at its lower right, and what is behind its name stays
     * the tile's own colour, also where the name is long enough to reach a white cover.
     */
    private fun genres(device: String, w: Float, h: Float, winW: Float = w) {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val names = app.resources.getStringArray(com.oneuibook.siren.next.R.array.genres).drop(1)
        val white = ByteArrayOutputStream().also { Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val real = System.getenv("SEARCH_MOCK_COVERS") != null
        Images.clearMemory()
        Images.fetch = { if (!real && it.endsWith("genre${names.size}")) white else cover(it) }
        Images.dir = null
        val f = Fixtures("search_genres")
        f.prefs.edit().putString("search_history", "loom").commit()
        val m = f.model
        m.app.setTheme("dark")
        m.pickSource(Source.SPOTIFY)
        m.search.pick(SearchScope.SPOTIFY)
        m.select(Tab.SEARCH)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Screen(app, m, w, h, false, winW, true) }
        val d = act.resources.displayMetrics.density
        fun draw(): Bitmap = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
        fun snap(name: String): Bitmap {
            repeat(4) { Frames.run(500); draw(); Frames.work(12) }
            return draw().also { b -> File(File("build/outputs/ui-screens").apply { mkdirs() }, "genres_${device}_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        val before = snap("before")
        val shelves = ExploreRows.specs(m, f.ctx).associateBy { it.key }
        for (i in 1..names.size) {
            f.ok(SpotifyBrowse.searchPath("track", ExploreRows.GENRE_QUERY[i]), JSONObject().put("tracks", JSONObject().put("items", JSONArray().put(Fixtures.track("g$i", "Song $i", "Artist $i", "genre$i")))).toString())
            shelves.getValue("e_g$i").load(0)
        }
        val asked = f.sent.count { "/search" in it }
        assertEquals("what explore asked, and nothing the page did", names.size, asked)
        val after = snap("after")
        assertEquals("the page with its covers asks nothing", asked, f.sent.count { "/search" in it })
        fun off(x: Int, y: Int): Int { val (p, q) = before.getPixel(x, y) to after.getPixel(x, y); return listOf(16, 8, 0).maxOf { kotlin.math.abs((p shr it and 255) - (q shr it and 255)) } }
        val pageW = w * d - 2 * PAGE_MARGIN * d
        val cols = Genres.cols(w)
        val tile = (pageW - (cols - 1) * Genres.GAP * d) / cols
        val shown = nodes(act)
        // (the bottom bar covers the page's foot; a row under the window has no place)
        val seen = names.withIndex().filter { (_, t) -> shown.at(t).bottom.let { it > 0f && it < (h - 100) * d } }
        assertTrue("tiles on the screen: ${seen.map { it.value }}", seen.size >= if (h > 900f || w > 600f) names.size else 8)
        for ((i, t) in seen) {
            val name = shown.at(t)
            val right = PAGE_MARGIN * d + i % cols * (tile + Genres.GAP * d) + tile
            val foot = name.bottom + 12 * d
            assertTrue("$t has a cover", (4..30).any { off((right - it * d).toInt(), (foot - 34 * d).toInt()) > 24 })
            val behind = (name.left.toInt() until name.right.toInt()).maxOf { x -> (name.top.toInt() until name.bottom.toInt()).maxOf { y -> off(x, y) } }
            println("genre tile \"$t\" on $device: ${((right - name.right) / d).toInt()}dp beside the name, its ground off by $behind")
            assertTrue("the name \"$t\" stands on its tile's colour, off by $behind", behind <= 40)
        }
    }

    private fun shots(device: String, w: Float, h: Float, winW: Float = w, dark: Boolean = true, all: Boolean = false, ytmIn: Boolean = false, liked: Boolean = false) {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        Images.fetch = ::cover
        Images.dir = null
        Images.local = { key, _ -> android.graphics.BitmapFactory.decodeByteArray(cover(key), 0, cover(key).size) }
        val f = Fixtures("search_mock")
        f.prefs.edit().putString("search_history", listOf("Vaundy", "Vaundy 踊り子", "요루시카", "King Gnu 白日", "aiko", "米津玄師 Lemon").joinToString("\n")).commit()
        val m = f.model
        m.app.setTheme(if (dark) "dark" else "light")
        val answer = WebAnswers.search(JSONObject(javaClass.classLoader!!.getResource("spotify-open/searchDesktop.json").readText()),
            setOf("track", "artist", "album", "playlist", "show", "episode", "audiobook"), 8, 0)
        for (q in listOf("Vau", "Vaundy")) f.ok(SearchState.PATH + SpotifyBrowse.enc(q), answer.toString())
        val tracks = answer.getJSONObject("tracks").getJSONArray("items")
        val songs = Items.of(tracks)
        if (liked) m.playlists = com.oneuibook.siren.next.playlist.UnifiedPlaylists(File(f.ctx.cacheDir, "search_shot_likes").apply { deleteRecursively(); mkdirs() }, { "Liked" }).also { p ->
            p.importLiked(listOf(songs[4], songs[1], songs[6]).mapNotNull { com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry.fromItem(it) })
        }
        val albums = Items.of(answer.getJSONObject("albums").getJSONArray("items"))
        // this device's songs (id, title, artist, album, album id, duration, added, track, album artist)
        val rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "踊り子", 10L, 229_000L, 300L, 1, "Vaundy"))
            addRow(arrayOf<Any?>(2L, "怪獣の花唄", "Vaundy", "strobo", 11L, 225_000L, 200L, 4, "Vaundy"))
            addRow(arrayOf<Any?>(3L, "Tokyo Flash", "Vaundy", "strobo", 11L, if (ytmIn) 258_000L else 223_000L, 100L, 2, "Vaundy"))
        } }
        PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, rows = rows, permitted = { true }).also { it.load(); m.local = it }
        // YouTube Music's answer (songs, then videos; made up from the same songs)
        val ytSongs = songs.take(8).mapIndexed { i, t ->
            YtmItem(YtmKind.SONG, "yt$i", t.title, "Vaundy • ${t.albumName} • 3:${20 + i}", "Vaundy", t.albumName, "al$i", "UCv", "https://lh3.googleusercontent.com/yt$i=w120-h120",
                (200 + i) * 1000L, "MUSIC_VIDEO_TYPE_ATV")
        }
        val ytVideos = listOf("踊り子 / Vaundy：MUSIC VIDEO" to "MUSIC_VIDEO_TYPE_OMV", "怪獣の花唄 / Vaundy：MUSIC VIDEO" to "MUSIC_VIDEO_TYPE_OMV",
            "Vaundy - 踊り子 / THE FIRST TAKE" to "MUSIC_VIDEO_TYPE_UGC", "Vaundy 怪獣の花唄 LIVE at 日本武道館" to "MUSIC_VIDEO_TYPE_UGC").mapIndexed { i, (t, type) ->
            YtmItem(YtmKind.VIDEO, "vid$i", t, "Vaundy • 조회수 ${12 - i * 2}천만회 • 4:0$i", "Vaundy", thumb = "https://i.ytimg.com/vi/vid$i/hq720.jpg", durationMs = (240 + i) * 1000L, videoType = type)
        }
        val ytArtist = YtmItem(YtmKind.ARTIST, "UCv", "Vaundy", "구독자 280만명", thumb = "https://lh3.googleusercontent.com/ab6761610000artistv")
        val yt = YtmSearch(ytArtist, ytSongs, ytVideos,
            listOf(ytArtist),
            albums.take(5).mapIndexed { i, al -> YtmItem(YtmKind.ALBUM, "MPRE$i", al.title, "앨범 • Vaundy • 202${i % 5}", "Vaundy", thumb = "https://lh3.googleusercontent.com/album$i") })
        for (q in listOf("Vau", "Vaundy")) SearchPeek.ytm.put(q, yt)
        com.oneuibook.siren.next.ytm.YtmAuth.signOut()
        keptSignedIn = false

        m.pickSource(Source.SPOTIFY)
        m.search.pick(SearchScope.ALL)
        m.select(Tab.SEARCH)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var keys by mutableStateOf(false)
        act.setContent { Screen(app, m, w, h, keys, winW, dark) }
        Frames.run(900); Frames.work(20)

        val d = act.resources.displayMetrics.density
        fun draw(): Bitmap = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
        fun snap(name: String) {
            // (the list makes its new rows when it is laid out, which here happens when the window is drawn: a first
            // draw so the rows exist and start loading, then time for their answers and pictures, then the picture)
            repeat(3) { Frames.run(500); draw(); Frames.work(12) }
            AuMock.tick.intValue++; repeat(2) { Frames.run(200); draw(); Frames.work(6) }
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "search_${device}_$name.png").outputStream().use { draw().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

        if (ytmIn) {
            val gate = java.util.concurrent.CountDownLatch(1)
            val own = ytmFor
            ytmFor = { com.oneuibook.siren.next.ytm.YtmCatalog(com.oneuibook.siren.next.spotify.Http { _, _, _, _ -> gate.await(60, java.util.concurrent.TimeUnit.SECONDS); com.oneuibook.siren.next.spotify.HttpResponse(500, "") }, "ko", "KR") }
            try {
                com.oneuibook.siren.next.ytm.YtmAuth.init(f.prefs)
                assertTrue(com.oneuibook.siren.next.ytm.YtmAuth.save("SAPISID=test"))
                keptSignedIn = true
                SearchPeek.ytm.clear()
                m.search.submit("Vaundy"); snap("1_before")
                // (the songs' true lengths, by which the rows of one song are told)
                SearchPeek.ytm.put("Vaundy", YtmSearch(yt.top, yt.songs.zip(songs) { y, t -> y.copy(durationMs = t.durationMs) }, yt.videos, yt.artists, yt.albums))
                m.search.answers.again++; snap("2_after")
                m.search.kind = SearchKind.SONGS; snap("3_songs"); m.search.kind = null
                m.search.choosing = true; snap("4_menu"); m.search.choosing = false
            } finally { gate.countDown(); ytmFor = own; com.oneuibook.siren.next.ytm.YtmAuth.signOut() }
            return
        }
        fun typed(q: String, name: String) { keys = q.isNotEmpty(); m.search.type(q); snap(name) }
        fun sent(q: String, name: String) { keys = false; m.search.submit(q); snap(name) }
        // (the suggested terms come from Google; here they are put in)
        fun suggest() { m.search.answers.terms = listOf("Vau", "Vaundy", "Vaundy 踊り子", "Vaundy 怪獣の花唄") }

        if (liked) {
            m.search.type("Vau"); keys = true; Frames.run(1000); Frames.work(20); suggest(); snap("typing")
            sent("Vaundy", "results")
            val n = nodes(act)
            assertTrue("the liked songs over the card", n.at(songs[4].title).bottom < n.single { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_TOP_CARD }.boundsInRoot.top)
            m.search.kind = SearchKind.SONGS; snap("kind_songs")
            return
        }
        snap("empty")
        checkGenres(act, w, ::draw)
        m.search.type("Vau"); keys = true; Frames.run(1000); Frames.work(20); suggest(); snap("typing")
        checkList(act, w)
        sent("Vaundy", "results")
        checkCard(act, w)
        if (!all) return
        m.search.kind = SearchKind.SONGS; snap("kind_songs")
        m.search.kind = SearchKind.ALBUMS; snap("kind_albums")
        m.search.kind = null
        m.search.choosing = true; snap("menu"); m.search.choosing = false
        m.search.pick(SearchScope.LOCAL); snap("device")
        m.search.pick(SearchScope.YTM); snap("ytm")
        m.search.pick(SearchScope.ALL)
        m.pickSongsFor(com.oneuibook.siren.next.playlist.UnifiedPlaylists.Playlist("upl1", "드라이브", tracks = listOf(com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry(uri = songs[2].uri))))
        sent("Vaundy", "pick"); typed("Vau", "pick_typing")
        m.closeSearch(); m.select(Tab.SEARCH)
        f.answers[SearchState.PATH + SpotifyBrowse.enc("踊り子")] = { com.oneuibook.siren.next.spotify.HttpResponse(500, """{"error":{"status":500}}""") }
        sent("踊り子", "failed")
        val gate = java.util.concurrent.CountDownLatch(1)
        f.answers[SearchState.PATH + SpotifyBrowse.enc("怪獣の花唄")] = { gate.await(20, java.util.concurrent.TimeUnit.SECONDS); com.oneuibook.siren.next.spotify.HttpResponse(200, answer.toString()) }
        m.search.type("")
        sent("怪獣の花唄", "loading")
        gate.countDown()
        typed("", "blank")
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun nodes(act: ComponentActivity) = all(root(act.window.decorView)!!.also { it.measureAndLayoutForTest() }.semanticsOwner.unmergedRootSemanticsNode)
    private fun List<SemanticsNode>.at(t: String) = firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { x -> x.text == t } == true }?.boundsInRoot ?: error("no \"$t\" on the page")

    /** Nothing typed: two genres beside each other on a phone, more where it is wide, in rows down the page (user 12-22 "여기 왜 한줄이지"). */
    private fun checkGenres(act: ComponentActivity, w: Float, draw: () -> Bitmap) {
        val n = nodes(act)
        val rows = listOf("K-POP", "팝", "힙합", "R&B", "J-POP").map { n.at(it) }.groupBy { it.bottom.toInt() / 40 }.values.map { it.size }
        val cols = Genres.cols(w)
        assertEquals("the first row", minOf(5, cols), rows[0])
        assertTrue("and more rows under it", n.count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_GENRES } >= 2)
        // the headings' letters start at one edge (the same screenshot: about 26, 19 and 23dp)
        val b = draw()
        val ink = listOf("검색", "최근 검색어", "장르 둘러보기").map { t ->
            val r = n.at(t)
            val ground = b.getPixel(2, r.center.y.toInt())
            fun far(p: Int) = listOf(16, 8, 0).any { kotlin.math.abs((p shr it and 255) - (ground shr it and 255)) > 90 }
            (r.left.toInt() until r.right.toInt()).first { x -> (r.top.toInt() until r.bottom.toInt()).any { y -> far(b.getPixel(x, y)) } } / act.resources.displayMetrics.density
        }
        println("search headings' left edges: $ink")
        assertTrue("the headings line up: $ink", ink.max() - ink.min() <= 1f)
    }

    /** While typing: the terms, the top result, the songs, one under another; beside each other on a wide page. No card, no shelf. */
    private fun checkList(act: ComponentActivity, w: Float) {
        val n = nodes(act)
        val term = n.at("Vaundy 踊り子")
        val song = n.at("odoriko")
        if (w < 600f) assertTrue("the songs under the terms", song.top > term.bottom) else assertTrue("the songs beside the terms", song.left > term.left + 200)
        assertEquals("no card while typing", 0, n.count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_TOP_CARD })
        assertEquals("no shelf while typing, only the kind's chip", 1, n.count { it.config.getOrNull(SemanticsProperties.Text)?.any { x -> x.text == "플레이리스트" } == true })
    }

    /** After Enter: the card, the songs under it (beside it on a wide page), the first shelf under both. */
    private fun checkCard(act: ComponentActivity, w: Float) {
        val n = nodes(act)
        val card = n.single { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_TOP_CARD }.boundsInRoot
        val song = n.at("踊り子")
        val all = n.at("노래 모두 보기")
        if (w < 600f) assertTrue("the songs under the card", song.top > card.bottom) else assertTrue("the songs beside the card", song.left > card.right && song.top < card.bottom)
        assertTrue("then all the songs' line", all.top > song.bottom)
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

private const val KEYS_DP = 292f

private object NoActions : BrowseActions {
    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
    override fun playUris(uris: List<String>, index: Int) {}
    override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {}
    override fun openPlayer() {}
    override fun login() {}
}

/** The pages pane as the shell builds it: the page under the bottom bar, the bar over the keyboard while it is up. */
@Composable
private fun Screen(app: SirenApp, m: BrowseModel, w: Float, h: Float, keysUp: Boolean, winW: Float = w, dark: Boolean = true) {
    val ctx = LocalContext.current
    val accentKey by m.app.accentKey.collectAsState()
    val look = Look(dark, m.app.accent(ctx, dark, accentKey, m.coverAccent))
    val tablet = Classic.tabletDock(w, h)
    val keys = if (keysUp) KEYS_DP else 0f
    val foot = maxOf(24f, keys)
    val places by m.nav.places.collectAsState()
    val barH = Dock.chrome(Dock.geometry(w, h, foot, tablet, places.size + 1, 0f, 0f, w), h)
    Box(Modifier.fillMaxSize().background(look.bg)) {
        CompositionLocalProvider(LocalWin provides Win(winW, h), LocalPageW provides w) {
            Box(Modifier.fillMaxSize().padding(top = 30.dp)) { BrowseHost(m, NoActions, Modifier.fillMaxSize(), PaddingValues(bottom = barH.dp)) }
        }
        BottomBar(app, m, w, h, com.oneuibook.siren.next.ui.rememberBarFold(false), foot, tablet, {}, Modifier.fillMaxSize())
        if (AuMock.on && m.searching) {
            AuMock.tick.intValue
            Dock.drawn?.pill?.let { p ->
                CompositionLocalProvider(LocalLook provides look) {
                    Box(Modifier.offset(p.l.dp, (p.t - AuMock.ROW).dp).size(p.w.dp, AuMock.ROW.dp)) {
                        Box(Modifier.align(Alignment.Center)) { AuMock.Row() }
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(look.separator))
                    }
                }
            }
        }
        if (keys > 0f) Keyboard(keys, dark)
    }
}

/** Where the keyboard stands (not drawn by the test's window): its ground and key rows, without letters. */
@Composable
private fun Keyboard(hDp: Float, dark: Boolean = true) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(hDp.dp).background(if (dark) Color(0xFF17181B) else Color(0xFFDFE1E6)).padding(horizontal = 5.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            listOf(10, 10, 9, 7, 5).forEachIndexed { r, n ->
                Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = if (r == 2) 18.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(n) { i -> Box(Modifier.weight(if (r == 4 && i == 2) 4f else 1f).fillMaxSize().background(if (dark) Color(0xFF2B2D31) else Color.White, RoundedCornerShape(7.dp))) }
                }
            }
        }
        BasicText("키보드 자리", Modifier.align(Alignment.BottomCenter).padding(bottom = (hDp / 2 - 9).dp),
            style = TextStyle(fontSize = 13.sp, color = if (dark) Color(0x99FFFFFF) else Color(0x99000000), fontWeight = FontWeight.Medium))
    }
}
