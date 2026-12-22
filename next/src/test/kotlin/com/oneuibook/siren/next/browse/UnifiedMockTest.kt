package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.look.Blur
import com.oneuibook.siren.next.look.Glass
import com.oneuibook.siren.next.look.GlassMock
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.BottomBar
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ui.rememberBarFold
import com.oneuibook.siren.next.ytm.Ytm
import dev.chrisbanes.haze.HazeState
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
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * Design exploration only (12-23, docs/UNIFIED_MODE_PLAN.md U4–U5 and its question 9): the 통합 mode's screens before
 * they are coded, drawn with the app's own parts (PageFrame, the home's tiles, rails and song columns, the library's
 * rows, the account popup, the bottom bar) around made-up lists of the three sources. The pages themselves are this
 * file's; they stand where the app's pages do through [UnifiedMock]. Never part of the app. Shots are picked with the
 * UNIFIED_MOCK environment value (names, comma apart); pictures in build/outputs/ui-screens/unified_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UnifiedMockTest {
    @Before fun pace() = Frames.pace()

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-xhdpi")
    @Test fun phone() = shots("phone", 411f, 891f, 411f, 891f)

    /** The phone's page drawn whole, top to end (the window made tall; the cards keep the phone's sizes). */
    @Config(sdk = [35], qualifiers = "ko-w411dp-h4900dp-night-xhdpi")
    @Test fun phoneWhole() = shots("phone_whole", 411f, 4900f, 411f, 891f)

    /**
     * How many requests Spotify gets for a home, counted on the app's own home page ([HomePage]) with the rows a 통합
     * home would ask Spotify for switched on and the others off (Settings > 콘텐츠's switches), every row in view:
     * first with nothing kept, then opened again. Written to build/outputs/ui-screens/unified_cost.txt.
     */
    @Config(sdk = [35], qualifiers = "ko-w411dp-h4900dp-night-xhdpi")
    @Test fun cost() {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        Images.fetch = ::cover
        Images.dir = null
        val out = StringBuilder()
        // the rows of today's Spotify home: Settings' switches (HomePrefs.on) and the user rows of HomePrefs.USER_ROWS
        val shelves = listOf("today", "newforyou", "liked", "savedalbums", "artistrecords", "newalbums")
        val user = listOf("recent", "foryou", "artists", "playlists", "charts")
        val homes = listOf(
            "today's Spotify home, every row (= 나's Spotify rows)" to (shelves + user).toSet(),
            "가: recent, playlists, today's picks" to setOf("recent", "playlists", "today"),
            "가 with 'new music for you' in place of today's picks" to setOf("recent", "playlists", "newforyou"),
            "recent and playlists only" to setOf("recent", "playlists"),
        )
        for ((i, home) in homes.withIndex()) {
            val f = Fixtures("unified_cost_$i")
            spotifyLibrary(f)
            val m = f.model
            m.app.setTheme("dark")
            for (k in shelves + user) m.homePrefs.set(k, k in home.second)
            m.select(Tab.HOME)
            fun open(): List<String> {
                val before = f.sent.size
                val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
                act.setContent { Screen(app, m, 411f, 4900f, 411f, 891f, music = false, bar = false, back = HazeState()) }
                repeat(4) { Frames.run(900); Frames.work(20) }
                act.finish()
                return f.sent.drop(before)
            }
            val cold = open()
            val again = open()
            out.append("== ${home.first}\n  first open, nothing kept: ${cold.size} requests\n")
            cold.groupingBy { it.substringBefore('?').replace(Regex("/(artists|albums|playlists)/[^/]+"), "/$1/{id}") }.eachCount().forEach { (k, n) -> out.append("    $n  $k\n") }
            out.append("  opened again: ${again.size} requests\n")
        }
        File("build/outputs/ui-screens").apply { mkdirs() }.resolve("unified_cost.txt").writeText(out.toString())
    }

    /** 폴드 울트라, unfolded: the pages over the whole inner screen. */
    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-xhdpi")
    @Test fun fold() = shots("fold", 707f, 823f, 707f, 823f)

    /** 폴드 울트라, unfolded, the player open beside the pages: the pages' half. */
    @Config(sdk = [35], qualifiers = "ko-w347dp-h823dp-night-xhdpi")
    @Test fun foldHalf() = shots("fold_half", 347f, 823f, 707f, 823f)

    /** The tablet on its side: the pages' two thirds. */
    @Config(sdk = [35], qualifiers = "ko-w933dp-h876dp-night-mdpi")
    @Test fun tablet() = shots("tablet", 933f, 876f, 1400f, 876f)

    /**
     * One picture: the [tab]'s first page ([page] picks the alternative), or a list opened from it ([list]), with the
     * account popup open or not.
     */
    class Shot(val name: String, val tab: Tab = Tab.HOME, val page: String = "ga", val list: String? = null, val popup: Boolean = false,
               val unified: Boolean = true, val avatar: Int = 0, val marks: Boolean = false, val dark: Boolean = true, val scroll: Float = 0f)

    private fun shots(device: String, w: Float, h: Float, winW: Float, winH: Float) {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        Images.fetch = ::cover
        Images.dir = null
        val f = Fixtures("unified_mock_$device")
        library(f)
        val m = f.model
        m.app.setAccent("album")
        Wrapped.today = { java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.JUNE, 5) } }

        val coverBytes = cover(track.artUrl!!)
        val coverBmp = BitmapFactory.decodeByteArray(coverBytes, 0, coverBytes.size)
        val dir = File(app.cacheDir, "unified_$device").apply { deleteRecursively(); mkdirs() }
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { coverBytes }
        app.store.update { it.copy(track = track, playback = Playback(playing = false, positionMs = 84_000, durationMs = track.durationMs),
            palette = CoverPalette.pick(CoverPalette.corners(coverBmp))) }
        app.lyrics = com.oneuibook.siren.next.lyrics.LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> null })
        app.art.follow(app.store.value)
        m.coverAccent = app.store.value.palette.corners.firstOrNull() ?: 0
        val until = System.currentTimeMillis() + 10_000
        while (app.art.ready.value[track.id] == null && System.currentTimeMillis() < until) Thread.sleep(20)

        UnifiedMock.ytm = Profile("manhattan", "https://i.scdn.co/image/me_y")
        UnifiedMock.localSongs = 1204
        UnifiedMock.roots = setOf(Tab.HOME, Tab.EXPLORE, Tab.LIBRARY)
        UnifiedMock.listing = { mm, _, r, p -> UPages.Listing(mm, r, p) }

        val want = System.getenv("UNIFIED_MOCK")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        val whole = h > winH + 1f
        val out = File("build/outputs/ui-screens").apply { mkdirs() }
        for (st in LIST.filter { want == null || it.name in want }) {
            m.app.setTheme(if (st.dark) "dark" else "light")
            m.select(st.tab)
            while (m.stack().isNotEmpty()) m.back()
            UnifiedMock.on = st.unified
            UnifiedMock.avatar = st.avatar
            UPages.marks = st.marks
            UnifiedMock.root = if (!st.unified) null else { mm, aa, tab, p -> UPages.Root(mm, aa, tab, st.page, p) }
            if (st.list != null) m.open(Route.Listing(UPages.titleOf(st.list), UnifiedMock.KIND + st.list))
            m.accountOpen = st.popup
            val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            val back = HazeState()
            GlassMock.back = back
            GlassMock.image = null
            var bar by mutableStateOf(false)
            act.setContent { Screen(app, m, w, h, winW, winH, music = !whole, bar = bar && !whole, back = back) }
            Frames.run(900); Frames.work(20)
            val d = act.resources.displayMetrics.density
            val pw = (w * d).toInt(); val ph = (h * d).toInt()
            fun draw(): Bitmap = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
            fun settle() = repeat(3) { Frames.run(400); draw(); Frames.work(10) }
            // the pages alone (the popup shut), then their blurred copy for the bar's glass
            m.accountOpen = false
            settle()
            GlassMock.image = blurred(draw(), Glass.MIN_BLUR * d).asImageBitmap()
            bar = true
            m.accountOpen = st.popup
            settle()
            File(out, "unified_${device}_${st.name}.png").outputStream().use { draw().compress(Bitmap.CompressFormat.PNG, 100, it) }
            GlassMock.back = null; GlassMock.image = null
            m.accountOpen = false
            act.finish()
        }
        UnifiedMock.on = false; UnifiedMock.root = null; UnifiedMock.listing = null; UnifiedMock.roots = emptySet()
    }

    companion object {
        val LIST = listOf(
            // the account popup and the pages' account button
            Shot("popup", popup = true),
            Shot("popup_today", popup = true, unified = false),
            Shot("avatar_pair", avatar = 1),
            // home: 가 (the short one) and 나 (every row), and 가 with a mark on every song and card
            Shot("home_ga"),
            Shot("home_na", page = "na"),
            Shot("home_ga_marks", marks = true),
            Shot("home_ga_light", dark = false),
            // the library and its lists
            Shot("library", Tab.LIBRARY),
            Shot("liked", Tab.LIBRARY, list = "liked"),
            Shot("playlists", Tab.LIBRARY, list = "playlists"),
            Shot("albums", Tab.LIBRARY, list = "albums"),
            Shot("artists", Tab.LIBRARY, list = "artists"),
            // explore
            Shot("explore", Tab.EXPLORE),
        )

        val track = Track(TrackId("spotify:track:mania1"), "Stay Frosty Royal Milk Tea", "Fall Out Boy", "MANIA", 171_000, artUrl = "https://i.scdn.co/image/mania")

        /** [src] blurred as RenderEffect's blur of [radius] px does it, with the glass's colour lift (the bottom bar rig's). */
        fun blurred(src: Bitmap, radius: Float): Bitmap {
            val w = src.width; val h = src.height
            val px = IntArray(w * h)
            src.getPixels(px, 0, w, 0, 0, w, h)
            val sigma = 0.57735f * radius + 0.5f
            val r = ((kotlin.math.sqrt(4f * sigma * sigma + 1f) - 1f) / 2f).roundToInt().coerceAtLeast(1)
            Blur.box3(px, w, h, r)
            for (i in px.indices) {
                val c = px[i]
                val rr = (c shr 16 and 255).toFloat(); val g = (c shr 8 and 255).toFloat(); val b = (c and 255).toFloat()
                val lum = 0.213f * rr + 0.715f * g + 0.072f * b
                fun ch(v: Float) = (lum + (v - lum) * Glass.SATURATION + Glass.LIFT).roundToInt().coerceIn(0, 255)
                px[i] = (0xFF shl 24) or (ch(rr) shl 16) or (ch(g) shl 8) or ch(b)
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
        }

        private val made = HashMap<String, ByteArray>()

        /** The covers kept from the user's screenshots (UNIFIED_MOCK_COVERS/<name>.png), else a drawn one. */
        fun cover(url: String): ByteArray = synchronized(made) { made.getOrPut(url) {
            val name = url.substringAfterLast('/')
            System.getenv("UNIFIED_MOCK_COVERS")?.let { File(it, "$name.png") }?.takeIf { it.isFile }?.let { return@getOrPut it.readBytes() }
            val b = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val k = name.hashCode() and 0x7fffffff
            val hue = (k % 360).toFloat()
            fun hsv(dh: Float, s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf((hue + dh + 360f) % 360f, s, v))
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 320f, 320f, hsv(0f, 0.45f, 0.78f), hsv(50f, 0.65f, 0.28f), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 320f, 320f, p)
            p.shader = null
            when (k / 360 % 3) {
                0 -> { p.color = hsv(-30f, 0.22f, 0.96f); p.alpha = 205; c.drawCircle(205f, 128f, 86f, p) }
                1 -> { p.color = hsv(150f, 0.35f, 0.95f); p.alpha = 190; for (i in 0..3) c.drawRect(40f + i * 64f, 70f + i * 22f, 84f + i * 64f, 290f, p) }
                else -> { p.color = hsv(200f, 0.3f, 0.98f); p.alpha = 185; c.drawRect(60f, 60f, 200f, 200f, p); p.color = hsv(20f, 0.5f, 0.2f); p.alpha = 150; c.drawRect(130f, 130f, 270f, 270f, p) }
            }
            ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        } }

        /** A Spotify library answering every path the home reads (the bottom bar rig's, with places played from). */
        fun spotifyLibrary(f: Fixtures) {
            fun al(id: String, name: String, artist: String, date: String = "2024-05-01") = Fixtures.album(id, name, artist, date = date)
            fun tr(id: String, name: String, artist: String, album: JSONObject) = Fixtures.track(id, name, artist).put("album", album)
            val recentAlbums = listOf(al("mania", "MANIA", "Fall Out Boy"), al("mp3", "mp3", "いよわ"), al("time", "タイムパラドックス", "Vaundy"),
                al("guap", "GUAP Radio", "GUAP"), al("saverock", "Save Rock And Roll", "Fall Out Boy"), al("bokura", "replica", "Vaundy"),
                al("jojo", "JOJO's Bizarre Adventure", "Various Artists"), al("loom", "LOOM", "Imagine Dragons"))
            val tracks = recentAlbums.mapIndexed { i, a -> tr("t$i", "Song $i", a.getJSONArray("artists").getJSONObject(0).optString("name"), a) }
            f.ok("/me", """{"id":"me","display_name":"맨하탄","product":"premium","images":[{"url":"https://i.scdn.co/image/me_s","width":160}]}""")
            // the last plays: two from playlists of mine, one from the liked songs, one from an artist, the rest from their albums
            val ctx = listOf(JSONObject().put("type", "playlist").put("uri", "spotify:playlist:jojo"), JSONObject().put("type", "collection").put("uri", "spotify:user:me:collection"),
                JSONObject().put("type", "artist").put("uri", "spotify:artist:a4"), JSONObject().put("type", "playlist").put("uri", "spotify:playlist:guap"))
            f.ok("/me/player/recently-played?limit=50", JSONObject().put("items", JSONArray(tracks.mapIndexed { i, t -> JSONObject().put("track", t).put("context", ctx.getOrNull(i) ?: JSONObject.NULL) })).toString())
            for (r in listOf("short_term", "medium_term", "long_term")) for (n in listOf(20, 50)) f.ok("/me/top/tracks?limit=$n&time_range=$r", Fixtures.page(*tracks.toTypedArray()))
            val artists = listOf(Fixtures.artist("a1", "Imagine Dragons"), Fixtures.artist("a2", "Kenshi Yonezu"), Fixtures.artist("a3", "Fall Out Boy"), Fixtures.artist("a4", "Vaundy"),
                Fixtures.artist("a5", "ヨルシカ"), Fixtures.artist("a6", "いよわ"), Fixtures.artist("a7", "yama"), Fixtures.artist("a8", "米津玄師"), Fixtures.artist("a9", "GUAP"))
            for (r in listOf("short_term", "medium_term", "long_term")) for (n in listOf(15, 20, 50)) f.ok("/me/top/artists?limit=$n&time_range=$r", Fixtures.page(*artists.toTypedArray()))
            f.ok("/me/following?type=artist&limit=50", JSONObject().put("artists", JSONObject(Fixtures.page(*artists.toTypedArray()))).toString())
            f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("jojo", "JOJO's Bizarre Adventure", "Spotify"), Fixtures.playlist("guap", "GUAP Radio", "Spotify"),
                Fixtures.playlist("drive", "드라이브"), Fixtures.playlist("workout", "Workout")))
            val saved = listOf(al("tobu", "飛ぶ時 / 飛ぼうよ", "Vaundy, yama"), al("strobo", "strobo", "Vaundy"), al("plazma", "LOST CORNER", "Kenshi Yonezu"))
            f.ok("/me/albums?limit=50", Fixtures.saved(*saved.toTypedArray(), key = "album"))
            f.ok("/me/tracks?limit=50", Fixtures.saved(*tracks.toTypedArray()))
            f.ok("/me/tracks?limit=20", Fixtures.saved(*tracks.toTypedArray()))
            for (a in artists) for (q in listOf("limit=3", "limit=5", "limit=10", "limit=20")) {
                val id = a.optString("id")
                f.ok("/artists/$id/albums?include_groups=album,single&$q", Fixtures.page(al("n$id", "New of ${a.optString("name")}", a.optString("name"), "2026-11-20")))
            }
        }

        /** Spotify's side of the made-up library: only what the account button and the bar read. */
        fun library(f: Fixtures) {
            f.ok("/me", """{"id":"me","display_name":"맨하탄","product":"premium","images":[{"url":"https://i.scdn.co/image/me_s","width":160}]}""")
            f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("jojo", "JOJO's Bizarre Adventure", "Spotify")))
            f.ok("/me/player/recently-played?limit=50", JSONObject().put("items", JSONArray()).toString())
        }
    }
}

/** The 통합 pages, made of the app's parts. */
private object UPages {
    /** true: every song and card of the mixed rows wears its sources' marks (the picture against the recommended rule). */
    var marks by mutableStateOf(false)

    private const val IMG = "https://i.scdn.co/image/"
    private val S = Source.SPOTIFY
    private val Y = Source.YTM
    private val L = Source.LOCAL
    /** Whose a made-up item is (the app will know from its merged lists). */
    private val src = HashMap<String, List<Source>>()

    private fun item(type: String, id: String, title: String, sub: String, img: String?, vararg from: Source, count: Int = -1): BrowseItem {
        val uri = when (from.firstOrNull()) { Y -> "ytm:$id"; L -> "local:$id"; else -> "spotify:${if (type == "track") "track" else type}:$id" }
        src[uri] = from.toList()
        return BrowseItem(type, id, uri, title, sub, img?.let { IMG + it }, count = count)
    }
    private fun song(id: String, title: String, artist: String, img: String, vararg from: Source) =
        item(when (from.first()) { Y -> Ytm.TYPE_SONG; L -> LocalLibrary.TYPE_TRACK; else -> "track" }, id, title, artist, img, *from)
    private fun album(id: String, title: String, artist: String, img: String, vararg from: Source) =
        item(when (from.first()) { Y -> Ytm.TYPE_ALBUM; L -> LocalLibrary.TYPE_ALBUM; else -> "album" }, id, title, artist, img, *from)
    private fun playlist(id: String, title: String, sub: String, img: String, vararg from: Source, count: Int = -1) =
        item(when (from.firstOrNull()) { Y -> Ytm.TYPE_PLAYLIST; else -> "playlist" }, id, title, sub, img, *from, count = count)
    private fun artist(id: String, name: String, img: String, vararg from: Source) =
        item(when (from.first()) { Y -> Ytm.TYPE_ARTIST; L -> LocalLibrary.TYPE_ARTIST; else -> "artist" }, id, name, "", img, *from)
    private fun of(it: BrowseItem): List<Source> = src[it.uri].orEmpty()

    // ---- the made-up library

    private val recent by lazy { listOf(
        album("loom", "LOOM", "Imagine Dragons", "loom", S),
        playlist("drive", "드라이브", "공용", "pl_drive"),
        BrowseItem("liked", "liked", "liked", "좋아요 표시한 곡"),
        playlist("supermix", "나의 슈퍼믹스", "YouTube Music", "pl_supermix", Y),
        album("mania", "MANIA", "Fall Out Boy", "mania", S),
        album("mp3", "mp3", "いよわ", "mp3", L),
        artist("vaundy", "Vaundy", "bokura", S),
        playlist("jojo", "JOJO's Bizarre Adventure", "Spotify", "jojo", S),
    ) }
    private val heard by lazy { listOf(
        song("h1", "Stay Frosty Royal Milk Tea", "Fall Out Boy", "mania", S, Y),
        song("h2", "一千光年", "いよわ", "mp3", L, Y),
        song("h3", "タイムパラドックス", "Vaundy", "time", S, Y),
        song("h4", "Wake Up", "Imagine Dragons", "loom", S),
        song("h5", "きゅうくらりん", "いよわ", "kyu", Y),
        song("h6", "Plazma", "Kenshi Yonezu", "plazma", S, Y),
        song("h7", "The Phoenix", "Fall Out Boy", "saverock", S, L),
        song("h8", "Great Days", "Karen Aoki, Daisuke Hasegawa", "jojo", L),
        song("h9", "怪獣の花唄", "Vaundy", "strobo", S, Y),
    ) }
    /** On a card there is room for one short line: a shared playlist says just 공용. */
    private val playlistCards by lazy { playlists.map { if (it.subtitle.startsWith("공용")) it.copy(subtitle = "공용") else it } }
    private val playlists by lazy { listOf(
        // (a shared playlist is the app's own: no service's mark, the word 공용 and what it holds, as its page says today)
        playlist("drive", "드라이브", "공용 · Spotify 12 · YouTube Music 5", "pl_drive"),
        playlist("vocalo", "보카로", "공용 · YouTube Music 20 · 내 기기 음악 4", "pl_vocalo"),
        playlist("jojo", "JOJO's Bizarre Adventure", "Spotify", "jojo", S, count = 24),
        playlist("supermix", "나의 슈퍼믹스", "YouTube Music", "pl_supermix", Y, count = 50),
        playlist("guap", "GUAP Radio", "Spotify", "guap", S, count = 50),
        playlist("workout", "Workout", "맨하탄", "pl_workout", S, count = 31),
        playlist("ylikes", "좋아요 표시한 음악", "YouTube Music", "pl_ylikes", Y, count = 212),
        playlist("dawn", "새벽", "맨하탄", "pl_dawn", S, count = 12),
        playlist("sagyou", "作業用 ボカロ", "manhattan", "pl_sagyou", Y, count = 40),
    ) }
    private val quick by lazy { listOf(
        song("q1", "晴る", "ヨルシカ", "haru", Y), song("q2", "Pale Blue", "米津玄師", "pale", Y), song("q3", "Centuries", "Fall Out Boy", "cent", Y),
        song("q4", "踊り子", "Vaundy", "odoriko", Y), song("q5", "Believer", "Imagine Dragons", "believer", Y), song("q6", "熱異常", "いよわ", "netsu", Y),
    ) }
    private val today by lazy { listOf(
        album("tobu", "飛ぶ時 / 飛ぼうよ", "Vaundy, yama", "tobu", S), album("strobo", "strobo", "Vaundy", "strobo", S), album("lost", "LOST CORNER", "Kenshi Yonezu", "plazma", S),
        album("replica", "replica", "Vaundy", "bokura", S), album("saverock", "Save Rock And Roll", "Fall Out Boy", "saverock", S), album("time", "タイムパラドックス", "Vaundy", "time", S),
    ) }
    private val news by lazy { listOf(
        album("n1", "Take Me to the Beach", "Imagine Dragons", "loom", S), album("n2", "Plazma", "Kenshi Yonezu", "plazma", S),
        album("n3", "So Much (For) Stardust", "Fall Out Boy", "stardust", S), album("n4", "ホムンクルス", "Vaundy", "homun", S), album("n5", "風を食む", "ヨルシカ", "kaze", S),
    ) }
    private val device by lazy { listOf(
        album("d1", "mp3", "いよわ", "mp3", L), album("d2", "ねむるピンクノイズ", "いよわ", "nemuru", L), album("d3", "JOJO OST", "Various Artists", "jojo", L),
        album("d4", "Save Rock And Roll", "Fall Out Boy", "saverock", L), album("d5", "わたしのヘリテージ", "いよわ", "heritage", L),
    ) }
    private val mixes by lazy { listOf(
        playlist("m1", "나의 슈퍼믹스", "YouTube Music", "pl_supermix", Y), playlist("m2", "나의 믹스 1", "Vaundy, ヨルシカ 외", "mix1", Y),
        playlist("m3", "나의 믹스 2", "Fall Out Boy 외", "mix2", Y), playlist("m4", "디스커버 믹스", "YouTube Music", "mix3", Y), playlist("m5", "새 음악 믹스", "YouTube Music", "mix4", Y),
    ) }
    private val albums by lazy { listOf(
        album("a_jojo", "JOJO OST", "Various Artists", "jojo", L), album("a_loom", "LOOM", "Imagine Dragons", "loom", S), album("a_lost", "LOST CORNER", "Kenshi Yonezu", "plazma", S, Y),
        album("a_mania", "MANIA", "Fall Out Boy", "mania", S), album("a_mp3", "mp3", "いよわ", "mp3", Y, L), album("a_replica", "replica", "Vaundy", "bokura", S),
        album("a_save", "Save Rock And Roll", "Fall Out Boy", "saverock", S, L), album("a_strobo", "strobo", "Vaundy", "strobo", S, Y),
        album("a_nemuru", "ねむるピンクノイズ", "いよわ", "nemuru", L), album("a_time", "タイムパラドックス", "Vaundy", "time", S), album("a_tobu", "飛ぶ時 / 飛ぼうよ", "Vaundy, yama", "tobu", S),
    ) }
    private val artists by lazy { listOf(
        artist("r1", "Fall Out Boy", "saverock", S, Y, L), artist("r2", "Imagine Dragons", "loom", S), artist("r3", "Kenshi Yonezu", "plazma", S, Y),
        artist("r4", "Vaundy", "bokura", S, Y), artist("r5", "yama", "tobu", S), artist("r6", "いよわ", "mp3", Y, L), artist("r7", "ヨルシカ", "time", Y),
    ) }
    private val liked by lazy { listOf(
        song("l1", "Stay Frosty Royal Milk Tea", "Fall Out Boy", "mania", S, Y), song("l2", "きゅうくらりん", "いよわ", "kyu", Y), song("l3", "タイムパラドックス", "Vaundy", "time", S, Y),
        song("l4", "一千光年", "いよわ", "mp3", Y, L), song("l5", "Wake Up", "Imagine Dragons", "loom", S), song("l6", "Great Days", "Karen Aoki, Daisuke Hasegawa", "jojo", L),
        song("l7", "The Phoenix", "Fall Out Boy", "saverock", S, L), song("l8", "Plazma", "Kenshi Yonezu", "plazma", S, Y), song("l9", "晴る", "ヨルシカ", "haru", Y),
        song("l10", "怪獣の花唄", "Vaundy", "strobo", S, Y), song("l11", "Centuries", "Fall Out Boy", "cent", S), song("l12", "熱異常", "いよわ", "netsu", Y),
    ) }

    fun titleOf(list: String) = when (list) { "liked" -> "좋아요 표시한 곡"; "playlists" -> "플레이리스트"; "albums" -> "앨범"; else -> "아티스트" }

    // ---- pages

    @Composable
    fun Root(m: BrowseModel, a: BrowseActions, tab: Tab, page: String, padding: PaddingValues) {
        LaunchedEffect(Unit) { m.loadProfile() }
        when (tab) {
            Tab.HOME -> Home(m, page == "na", padding)
            Tab.LIBRARY -> Library(m, padding)
            Tab.EXPLORE -> Explore(m, padding)
            else -> {}
        }
    }

    /** A row of cover cards; a card of a mixed row wears its service's mark at its corner, as the search page's cards do. */
    @Composable
    private fun Cards(l: List<BrowseItem>, size: Dp, marked: Boolean, scaled: Boolean = false) {
        Rail(l, size, key = { it.uri }, scaled = scaled) { _, it ->
            Box {
                CoverCard(it, size) {}
                if (marked && !it.isArtist && of(it).isNotEmpty()) Box(Modifier.size(size)) { SourceMarks(of(it), 20.dp, Modifier.align(Alignment.TopEnd).padding(7.dp)) }
            }
        }
    }

    /**
     * Home. 가: six rows, the mixed ones first (places played, songs heard, playlists), then one row a source.
     * 나: every row the three homes have now, mixed where a row can be.
     */
    @Composable
    private fun Home(m: BrowseModel, all: Boolean, padding: PaddingValues) {
        val sq = rememberRailDp()
        PageFrame("홈", padding, avatar = { AccountButton(m) }) {
            var n = 0
            fun title(text: String, vararg from: Source) { val k = ++n; item(key = "t$k") { SectionTitle(text, k, marks = from.toList()) } }
            run { val k = ++n; item(key = "recent") { Column {
                MoreTitle("최근 재생", {}, number = k)
                RecentTileGrid(recent, mark = { of(it).firstOrNull() }) {}
            } } }
            if (all) { title("오늘의 추천", S); item(key = "today") { Cards(today, sq, false, scaled = true) } }
            if (all) { title("회원님을 위한 최신 음악", S); item(key = "news") { Cards(news, sq, false, scaled = true) } }
            if (all) { title("플레이리스트"); item(key = "pls") { Cards(playlistCards, sq, true, scaled = true) } }
            title("최근·많이 들은 곡"); item(key = "heard") { TrackColumns(heard, { it.id in setOf("h1", "h3", "h5") }, marks = { if (marks) of(it) else emptyList() }) {} }
            if (!all) { title("플레이리스트"); item(key = "pls") { Cards(playlistCards, sq, true, scaled = true) } }
            title("빠른 선곡", Y); item(key = "quick") { TrackColumns(quick, { false }) {} }
            if (all) { title("나의 믹스", Y); item(key = "mixes") { Cards(mixes, sq, false) } }
            if (!all) { title("오늘의 추천", S); item(key = "today") { Cards(today, sq, false, scaled = true) } }
            if (all) {
                title("좋아요 표시한 곡"); item(key = "liked") { TrackColumns(liked.take(9), { true }, marks = { if (marks) of(it) else emptyList() }) {} }
                title("저장한 앨범"); item(key = "albums") { Cards(albums, sq, true, scaled = true) }
                title("자주 듣는 아티스트"); item(key = "artists") { Rail(artists, sq, key = { it.uri }) { _, it -> ArtistCard(it, sq) {} } }
                title("Vaundy의 음반", S); item(key = "rec0") { Cards(listOf(today[1], today[3], today[5], today[0], news[3]), sq, false) }
                title("Fall Out Boy의 음반", S); item(key = "rec1") { Cards(listOf(recent[4] as BrowseItem, today[4], news[2]), sq, false) }
                title("새로 나온 앨범", S); item(key = "newalbums") { Cards(news.reversed(), sq, false) }
                title("추천 뮤직비디오", Y); item(key = "mv") { Cards(quick.take(5).map { it.copy(type = Ytm.TYPE_PLAYLIST) }, sq, false) }
            }
            title("최근 추가한 음악", L); item(key = "device") { Cards(device, sq, false) }
            if (all) {
                title("내 기기 앨범", L); item(key = "dalbums") { Cards(device.reversed(), sq, false) }
                title("나의 차트", S)
                item(key = "charts") {
                    val cols = listOf(Color(0xFF32D74B) to Color(0xFF8BE36A), Color(0xFF5E3BEE) to Color(0xFF2E2A8F), Color(0xFFFF375F) to Color(0xFFFF8A65))
                    Rail(listOf("최근 4주", "최근 6개월", "전체 기간"), sq) { i, label -> GradientTile(label, cols[i].first, cols[i].second, sq) {} }
                }
            }
        }
    }

    /** The library's first page: the same rows as a source's, each list now every source's; Spotify's own kinds apart. */
    @Composable
    private fun Library(m: BrowseModel, padding: PaddingValues) {
        val look = LocalLook.current
        fun open(list: String) = m.open(Route.Listing(titleOf(list), UnifiedMock.KIND + list))
        PageFrame("보관함", padding, avatar = { AccountButton(m) }) {
            item(key = "rows") {
                Group(null) {
                    GroupRow("리캡", BIcon.RECAP, onClick = {})
                    GroupRow("좋아요 표시한 곡", BIcon.HEART, onClick = { open("liked") })
                    GroupRow("플레이리스트", BIcon.QUEUE, onClick = { open("playlists") })
                    GroupRow("앨범", BIcon.ALBUM, onClick = { open("albums") })
                    GroupRow("아티스트", BIcon.ARTIST, onClick = { open("artists") })
                    GroupRow("최근 재생", BIcon.CLOCK, onClick = {})
                }
            }
            item(key = "spotify") {
                Group("Spotify") {
                    GroupRow("팟캐스트", BIcon.HEADPHONES, onClick = {})
                    GroupRow("저장한 에피소드", BIcon.WAVE, onClick = {})
                    GroupRow("오디오북", BIcon.LYRICS, onClick = {})
                }
            }
            item(key = "savedHead") { SectionTitle("최근 저장한 곡") }
            item(key = "saved") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(look.card, RoundedCornerShape(26.dp))) {
                    liked.take(6).forEach { TrackRow(it, true, {}, marks = of(it)) }
                }
            }
        }
    }

    /** One list of the library: the sources' chips, then the merged rows, the same song or record once with every mark. */
    @Composable
    fun Listing(m: BrowseModel, r: Route.Listing, padding: PaddingValues) {
        val kind = r.kind.removePrefix(UnifiedMock.KIND)
        val chips = if (kind == "playlists") listOf("전체", "공용", "Spotify", "YouTube Music") else listOf("전체", "Spotify", "YouTube Music", "내 기기")
        PageFrame(r.title, padding, onBack = { m.back() }) {
            item(key = "chips") {
                LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(chips) { i, c -> Chip(c, i == 0) {} }
                }
            }
            when (kind) {
                "liked" -> {
                    item(key = "buttons") {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp)) {
                            PillButton(BIcon.PLAY_SMALL, "재생", true, Modifier.weight(1f).height(48.dp)) {}
                            Spacer(Modifier.width(12.dp))
                            PillButton(BIcon.SHUFFLE, "셔플", false, Modifier.weight(1f).height(48.dp)) {}
                        }
                    }
                    itemsIndexed(liked, key = { _, it -> it.uri }) { _, it -> TrackRow(it, true, {}, marks = of(it)) }
                }
                "playlists" -> itemsIndexed(playlists, key = { _, it -> it.uri }) { _, it -> EntityRow(it, marks = of(it)) {} }
                "albums" -> itemsIndexed(albums, key = { _, it -> it.uri }) { _, it -> EntityRow(it, marks = of(it)) {} }
                else -> itemsIndexed(artists, key = { _, it -> it.uri }) { _, it -> EntityRow(it, round = true, marks = of(it)) {} }
            }
        }
    }

    /** Explore: one source's page at a time, the sources as chips over it (the last one chosen kept). */
    @Composable
    private fun Explore(m: BrowseModel, padding: PaddingValues) {
        val win = rememberWin()
        PageFrame("탐색", padding, avatar = { AccountButton(m) }) {
            item(key = "chips") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip("Spotify", true) {}; Chip("YouTube Music", false) {}; Chip("내 기기", false) {}
                    }
                    // a narrow pane (폴드 울트라 split) has no room for the words: the same button, picture only
                    if (LocalPageW.current >= 400f) RefreshChip {}
                    else Box(Modifier.size(30.dp).background(LocalLook.current.chip, SquircleShape), contentAlignment = Alignment.Center) {
                        Icon(BIcon.REPEAT, LocalLook.current.accent, Modifier.size(16.dp), size = 14f)
                    }
                }
            }
            val size = ExploreRows.shelfDp(win.w).dp
            val shelves = listOf("최근 들은 곡" to heard.filter { S in of(it) }, "최근 들은 앨범" to today, "4주간 많이 들은 곡" to liked.filter { S in of(it) },
                "자주 듣는 아티스트" to artists.filter { S in of(it) }, "Vaundy 팬이라면" to listOf(today[1], today[3], today[5], today[0], news[3]), "팔로우한 아티스트의 새 음악" to news,
                "새로 나온 앨범" to news.reversed())
            shelves.forEachIndexed { i, (t, l) ->
                item(key = "s$i") {
                    Column {
                        ExploreTitle(t, i + 1)
                        Rail(l, size, ExploreRows.GAP_DP, key = { it.uri }) { _, it -> SmallCard(it, size, false) {} }
                    }
                }
            }
        }
    }
}

private object NoUnifiedActions : BrowseActions {
    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
    override fun playUris(uris: List<String>, index: Int) {}
    override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {}
    override fun openPlayer() {}
    override fun login() {}
}

/** The pages pane as the shell builds it (AppShell): the page under the bottom bar, the bar's glass over the page. */
@Composable
private fun Screen(app: SirenApp, m: BrowseModel, w: Float, h: Float, winW: Float, winH: Float, music: Boolean, bar: Boolean, back: HazeState) {
    val ctx = LocalContext.current
    val s by app.store.state.collectAsState()
    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val dark = m.app.dark(false).also { theme.length }
    val look = Look(dark, m.app.accent(ctx, dark, accentKey, m.coverAccent))
    val tablet = Classic.tabletDock(winW, winH)
    val foot = 0f
    val places by m.nav.places.collectAsState()
    val barH = Dock.chrome(Dock.geometry(w, h, foot, tablet, places.size + 1, if (music) 1f else 0f, 0f, winW), h)
    val fold = rememberBarFold(false)
    val pill = remember(h, tablet, winW) { Dock.pillPlace(h, foot, tablet, winW, { fold.value }) { 0f } }
    Box(Modifier.fillMaxSize().background(look.bg)) {
        CompositionLocalProvider(LocalWin provides Win(winW, winH), LocalPageW provides w, LocalPillPlace provides pill) {
            BrowseHost(m, NoUnifiedActions, Modifier.fillMaxSize(), PaddingValues(bottom = barH.dp), cover = s.palette.corners.take(3), sheets = false)
        }
        if (bar) BottomBar(app, m, w, h, fold, foot, tablet, {}, Modifier.fillMaxSize(), showMusic = music, windowW = winW, backdrop = back)
    }
}
