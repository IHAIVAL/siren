package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.PcMock
import com.oneuibook.siren.next.look.frosted
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.BrowseHost
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.FootPadding
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.LocalPageW
import com.oneuibook.siren.next.browse.LocalPillPlace
import com.oneuibook.siren.next.browse.LocalWin
import com.oneuibook.siren.next.browse.Look
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.Win
import com.oneuibook.siren.next.browse.Wrapped
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.Blur
import com.oneuibook.siren.next.look.Glass
import com.oneuibook.siren.next.look.GlassMock
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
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
 * Design exploration only (12-22, docs/RUST_PC_PLAN.md question 8, "PC 창의 배치 목업"): the app's own screens drawn in
 * PC window sizes, for the user to choose how the PC version's window is laid out. Never part of the app; the pictures
 * go to build/outputs/ui-screens/pc_*.png. Shots are picked with the PC_MOCK environment value (names, comma apart).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PcMockTest {
    @Before fun pace() = Frames.pace()

    @Config(sdk = [35], qualifiers = "ko-w1440dp-h900dp-night-xhdpi")
    @Test fun wide() = shots("wide", 1440f, 900f)

    @Config(sdk = [35], qualifiers = "ko-w960dp-h1000dp-night-xhdpi")
    @Test fun half() = shots("half", 960f, 1000f)

    @Config(sdk = [35], qualifiers = "ko-w420dp-h900dp-night-xhdpi")
    @Test fun narrow() = shots("narrow", 420f, 900f)

    /** The ROG Ally's own screen (1920×1080 at 150 %), the window filling it. */
    @Config(sdk = [35], qualifiers = "ko-w1280dp-h720dp-night-xhdpi")
    @Test fun ally() = shots("ally", 1280f, 720f)

    /** One picture: the window's [layout], and where the player's progress values stand. */
    class Shot(val name: String, val layout: String = "tablet", val open: Float = 1f, val lyrics: Float = 0f, val sheet: Float = 0f,
               val expand: Float = 0f, val share: Float? = null, val tab: Tab = Tab.HOME, val menuOpen: Boolean = true, val dark: Boolean = true,
               /** A window of its own size inside the test's (the mini windows). */
               val w: Float = 0f, val h: Float = 0f)

    private fun shots(device: String, fullW: Float, fullH: Float) {
        val w = fullW; val h = fullH
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        Images.fetch = ::cover
        PcMock.own = "이 PC"
        Images.dir = null
        val f = Fixtures("pc_mock_$device")
        library(f)
        val m = f.model
        m.app.setTheme("dark")
        m.app.setAccent("album")
        Wrapped.today = { java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.JUNE, 5) } }

        val coverBytes = cover(track.artUrl!!)
        val dir = File(app.cacheDir, "pc_$device").apply { deleteRecursively(); mkdirs() }
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { coverBytes }
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> song })
        app.store.update {
            it.copy(track = track, playback = Playback(playing = false, positionMs = 47_400, durationMs = track.durationMs), upNext = next,
                output = OutputDevice.THIS_PHONE)
        }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while ((app.art.ready.value[track.id] == null || app.lyrics.lyrics.value[track.id] !is LyricsFor.Found) && System.currentTimeMillis() < until) Thread.sleep(20)
        app.art.ready.value[track.id]?.let { art -> app.store.update { it.copy(palette = art.palette) } }
        m.coverAccent = app.store.value.palette.corners.firstOrNull() ?: 0

        val want = System.getenv("PC_MOCK")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
        val out = File("build/outputs/ui-screens").apply { mkdirs() }
        val prefs = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        for (st in LIST.filter { want == null || it.name in want }) {
            prefs.edit().apply { if (st.share != null) putFloat("split_share_${w.toInt()}", st.share) else remove("split_share_${w.toInt()}") }.commit()
            m.select(st.tab)
            m.app.setTheme(if (st.dark) "dark" else "light")
            PcMock.startDp = 0f; PcMock.endDp = 0f; PcMock.topDp = 0f; PcMock.noAvatar = false
            app.store.update { it.copy(playback = Playback(playing = true, positionMs = 47_400, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = track.durationMs)) }
            val w = if (st.w > 0f) st.w else w
            val h = if (st.h > 0f) st.h else h
            val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            val motion = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = st.open >= 1f)
            runBlocking { motion.lyrics.snapTo(st.lyrics); motion.sheet.snapTo(st.sheet); motion.expand.snapTo(st.expand) }
            val back = HazeState()
            GlassMock.back = back
            GlassMock.image = null
            var bar by mutableStateOf(false)
            act.setContent { Window(app, m, w, h, st, motion, back, bar) }
            Frames.run(900); Frames.work(20)
            val d = act.resources.displayMetrics.density
            val pw = (w * d).toInt(); val ph = (h * d).toInt()
            val fw = (fullW * d).toInt(); val fh = (fullH * d).toInt()
            fun draw(): Bitmap = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }.let { if (pw == fw && ph == fh) it else Bitmap.createBitmap(it, 0, 0, pw, ph) }
            fun settle() = repeat(3) { Frames.run(400); draw(); Frames.work(10) }
            // the window without its bars, then that picture blurred for the bars' glass
            settle()
            GlassMock.image = blurred(draw(), Glass.MIN_BLUR * d).asImageBitmap()
            bar = true
            settle()
            File(out, "pc_${device}_${st.name}.png").outputStream().use { draw().compress(Bitmap.CompressFormat.PNG, 100, it) }
            GlassMock.back = null; GlassMock.image = null
            act.finish()
        }
    }

    companion object {
        val LIST = listOf(
            // 1: today's tablet rule as it is
            Shot("1_home"),
            Shot("1_lyrics", lyrics = 1f, share = 2f / 3f),
            Shot("1_closed", open = 0f),
            Shot("1_full", expand = 1f),
            Shot("1_full_lyrics", expand = 1f, lyrics = 1f),
            // 2: the menu column at the left, the player beside the pages
            Shot("2_home", "side"),
            Shot("2_home_light", "side", dark = false),
            Shot("2_home_folded", "side", menuOpen = false),
            Shot("2_lyrics", "side", lyrics = 1f, share = 2f / 3f, menuOpen = false),
            Shot("2_lyrics_narrow", "side", lyrics = 1f, menuOpen = false),
            // 3: the menu column, the playback bar along the foot
            // 2, revised: the places and the search along the top, the library as the left column
            Shot("4_home", "lib"),
            Shot("4_home_narrow", "lib", menuOpen = false),
            Shot("4_lyrics", "lib", lyrics = 1f, share = 2f / 3f, menuOpen = false),

            Shot("3_home", "bar"),
            Shot("3_home_folded", "bar", menuOpen = false),
            Shot("3_lyrics", "bar", lyrics = 1f),
            Shot("3_lyrics_folded", "bar", lyrics = 1f, menuOpen = false),
            // the narrow window: the phone's screens
            Shot("n_home", open = 0f),
            Shot("n_player"),
            Shot("n_lyrics", lyrics = 1f),
            // mini windows: the player in a window that small
            Shot("m_card", "mini", w = 320f, h = 470f),
            Shot("m_card_lyrics", "mini", lyrics = 1f, w = 320f, h = 470f),
            Shot("m_bar", "minibar", w = 460f, h = 96f),
        )

        val track = Track(TrackId("spotify:track:loom1"), "Wake Up", "Imagine Dragons", "LOOM", 197_000, artUrl = "https://i.scdn.co/image/loom")
        val next = listOf(
            Track(TrackId("spotify:track:n1"), "Stay Frosty Royal Milk Tea", "Fall Out Boy", "MANIA", 171_000, artUrl = "https://i.scdn.co/image/mania"),
            Track(TrackId("spotify:track:n2"), "タイムパラドックス", "Vaundy", "タイムパラドックス", 213_000, artUrl = "https://i.scdn.co/image/time"),
            Track(TrackId("spotify:track:n3"), "The Phoenix", "Fall Out Boy", "Save Rock And Roll", 245_000, artUrl = "https://i.scdn.co/image/saverock"),
            Track(TrackId("spotify:track:n4"), "一千光年", "いよわ", "mp3", 222_000, artUrl = "https://i.scdn.co/image/mp3"),
        )

        /** Lines written for the mock (not a real song's words), with a Korean line under each. */
        val song = Lyrics(listOf(
            Line(21_000, 25_500, "The city hums before the light", trans = "빛이 오기 전 도시가 낮게 울려"),
            Line(26_000, 30_500, "I count the windows one by one", trans = "창문을 하나씩 세어 봐"),
            Line(31_000, 35_500, "A paper map, a borrowed coat", trans = "종이 지도와 빌린 외투"),
            Line(36_000, 40_500, "Somewhere a kettle starts to sing", trans = "어딘가에서 주전자가 노래를 시작해"),
            Line(41_000, 45_500, "Hold on, the morning is close", trans = "조금만 더, 아침이 가까워"),
            Line(46_000, 50_500, "Open your eyes and let it in", trans = "눈을 뜨고 받아들여"),
            Line(51_000, 55_500, "Every street is a river now", trans = "모든 거리가 이제 강이 되고"),
            Line(56_000, 60_500, "And we are lanterns drifting down", trans = "우리는 떠내려가는 등불"),
            Line(61_000, 65_500, "Say my name when the signal clears", trans = "신호가 잡히면 내 이름을 불러 줘"),
            Line(66_000, 70_500, "I'll be the first one at the door", trans = "내가 제일 먼저 문 앞에 있을게"),
            Line(71_000, 75_500, "Hold on, the morning is close", trans = "조금만 더, 아침이 가까워"),
            Line(76_000, 80_500, "Open your eyes and let it in", trans = "눈을 뜨고 받아들여"),
            Line(81_000, 85_500, "The city hums, and so do we", trans = "도시가 울리고, 우리도 따라 울려"),
        ), synced = true)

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

        /** The covers kept from the user's screenshots (PC_MOCK_COVERS/<name>.png), else a drawn two-tone one. */
        fun cover(url: String): ByteArray = synchronized(made) { made.getOrPut(url) {
            val name = url.substringAfterLast('/')
            System.getenv("PC_MOCK_COVERS")?.let { File(it, "$name.png") }?.takeIf { it.isFile }?.let { return@getOrPut it.readBytes() }
            val b = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val hue = ((url.hashCode() and 0x7fffffff) % 360).toFloat()
            fun hsv(dh: Float, s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf((hue + dh + 360f) % 360f, s, v))
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 320f, 320f, hsv(0f, 0.5f, 0.82f), hsv(60f, 0.7f, 0.3f), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 320f, 320f, p)
            p.shader = null; p.color = hsv(-30f, 0.25f, 0.97f); p.alpha = 210
            c.drawCircle(205f, 128f, 86f, p)
            ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        } }

        /** The user's home as their screenshots have it (the bottom bar rig's library). */
        fun library(f: Fixtures) {
            fun al(id: String, name: String, artist: String, date: String = "2024-05-01") = Fixtures.album(id, name, artist, date = date)
            fun tr(id: String, name: String, artist: String, album: JSONObject) = Fixtures.track(id, name, artist).put("album", album)
            val recentAlbums = listOf(al("loom", "LOOM", "Imagine Dragons"), al("mania", "MANIA", "Fall Out Boy"), al("mp3", "mp3", "いよわ"), al("datte", "だって僕は", "ヨルシカ"),
                al("guap", "GUAP Radio", "GUAP"), al("saverock", "Save Rock And Roll", "Fall Out Boy"), al("bokura", "僕らの事にさせて (Prod. by Vaundy)", "Vaundy"),
                al("jojo", "JOJO's Bizarre Adventure", "Various Artists"))
            val tracks = recentAlbums.mapIndexed { i, a -> tr("t$i", listOf("Wake Up", "Stay Frosty Royal Milk Tea", "一千光年", "だって僕は", "GUAP", "The Phoenix", "僕らの事にさせて", "Great Days")[i],
                a.getJSONArray("artists").getJSONObject(0).optString("name"), a) }
            f.ok("/me", """{"id":"me","display_name":"맨하탄","product":"premium","images":[{"url":"https://i.scdn.co/image/mp3","width":160}]}""")
            f.ok("/me/player/recently-played?limit=50", JSONObject().put("items", JSONArray(tracks.map { JSONObject().put("track", it).put("context", JSONObject.NULL) })).toString())
            for (r in listOf("short_term", "medium_term", "long_term")) for (n in listOf(20, 50)) f.ok("/me/top/tracks?limit=$n&time_range=$r", Fixtures.page(*tracks.toTypedArray()))
            val artists = listOf(Fixtures.artist("a1", "Imagine Dragons"), Fixtures.artist("a2", "Kenshi Yonezu"), Fixtures.artist("a3", "Fall Out Boy"), Fixtures.artist("a4", "Vaundy"))
            for (r in listOf("short_term", "medium_term", "long_term")) for (n in listOf(15, 20, 50)) f.ok("/me/top/artists?limit=$n&time_range=$r", Fixtures.page(*artists.toTypedArray()))
            f.ok("/me/following?type=artist&limit=50", JSONObject().put("artists", JSONObject(Fixtures.page(*artists.toTypedArray()))).toString())
            f.ok("/me/playlists?limit=50", Fixtures.page(*PLAYLISTS.map { (id, name, owner) -> Fixtures.playlist(id, name, owner) }.toTypedArray()))
            val saved = listOf(al("tobu", "飛ぶ時 / 飛ぼうよ", "Vaundy, yama"), al("wasure", "wasurerumaeni", "Vaundy"), al("time", "タイムパラドックス", "Vaundy"),
                al("replica", "replica", "Vaundy"), al("strobo", "strobo", "Vaundy"), al("lost", "LOST CORNER", "Kenshi Yonezu"))
            f.ok("/me/albums?limit=50", Fixtures.saved(*saved.toTypedArray(), key = "album"))
            f.ok("/me/tracks?limit=50", Fixtures.saved(*tracks.toTypedArray()))
            f.ok("/me/tracks?limit=20", Fixtures.saved(*tracks.toTypedArray()))
            val news = mapOf("a1" to al("mercury", "Take Me to the Beach", "Imagine Dragons", "2026-11-20"), "a2" to al("plazma", "Plazma", "Kenshi Yonezu", "2026-11-12"),
                "a3" to al("stardust", "So Much (For) Stardust", "Fall Out Boy", "2026-10-30"), "a4" to al("replica2", "ホムンクルス", "Vaundy", "2026-10-02"))
            for ((id, a) in news) for (q in listOf("limit=3", "limit=5", "limit=10", "limit=20"))
                f.ok("/artists/$id/albums?include_groups=album,single&$q", Fixtures.page(a, al("x$id", a.optString("name") + " (Deluxe)", a.getJSONArray("artists").getJSONObject(0).optString("name"), "2025-01-01")))
            f.answers["/me/library/contains?uris=" + SpotifyBrowse.enc(tracks.joinToString(",") { "spotify:track:" + it.optString("id") })] =
                { com.oneuibook.siren.next.spotify.HttpResponse(200, "[true,false,true,false,false,true,false,false]") }
        }

        val PLAYLISTS = listOf(Triple("jojo", "JOJO's Bizarre Adventure", "Spotify"), Triple("guap", "GUAP Radio", "Spotify"), Triple("datte", "드라이브", "Me"),
            Triple("loom", "Workout", "Me"), Triple("mp3", "보카로", "Me"), Triple("time", "Vaundy 모음", "Me"), Triple("lost", "새벽", "Me"))
    }
}

private object NoPcActions : BrowseActions {
    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
    override fun playUris(uris: List<String>, index: Int) {}
    override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {}
    override fun openPlayer() {}
    override fun login() {}
}

/** The PC window: the app's own parts in [st]'s layout. */
@Composable
private fun Window(app: SirenApp, m: BrowseModel, w: Float, h: Float, st: PcMockTest.Shot, motion: PlayerMotion, back: HazeState, bar: Boolean) {
    val ctx = LocalContext.current
    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val dark = m.app.dark(true).also { theme.length }
    val look = Look(dark, m.app.accent(ctx, dark, accentKey, m.coverAccent))
    val menus = remember { MenuHost() }
    CompositionLocalProvider(LocalMenus provides menus, LocalLook provides look) {
        Box(Modifier.fillMaxSize().background(Color.Black).wrapContentSize(Alignment.TopStart).requiredSize(w.dp, h.dp).clipToBounds().background(look.bg)) {
            when (st.layout) {
                "side" -> Side(app, m, w, h, motion, back, bar, st)
                "bar" -> Bar(app, m, w, h, back, bar, st)
                "lib" -> Lib(app, m, w, h, motion, back, bar, st)
                "mini" -> Mini(app, w, h, motion)
                "minibar" -> MiniBar(app, w, h)
                else -> Tablet(app, m, w, h, motion, back, bar)
            }
        }
    }
}

/** 1: the shell as it is today (AppShell): the pages with the bottom bar, the player beside or over them. */
@Composable
private fun Tablet(app: SirenApp, m: BrowseModel, w: Float, h: Float, motion: PlayerMotion, back: HazeState, bar: Boolean) {
    val d = LocalDensity.current
    // a PC monitor: wider than a tablet, so the window is never taken for a foldable's inner screen
    val win = WindowSpec(w, h, Insets(), 1920f, 1080f, d.density)
    val kind = WindowKind.of(win)
    PlayerScreen(app, win, motion, object : PlayerHost { override fun output() {} }, NoActions) { mod, _ ->
        Pages(app, m, mod, win, kind, motion.open.value >= 1f, back, bar)
    }
}

/** The pages with the bottom bar over their foot (AppShell's Pages, without the gestures). */
@Composable
private fun Pages(app: SirenApp, m: BrowseModel, mod: Modifier, win: WindowSpec, kind: WindowKind, playerOpen: Boolean, back: HazeState, bar: Boolean,
                  menu: Float = 0f, lib: Boolean = false) {
    val s by app.store.state.collectAsState()
    val dens = LocalDensity.current
    BoxWithConstraints(mod) {
        val w = maxWidth.value
        val h = maxHeight.value
        val music = s.track != null && (!kind.split || !playerOpen)
        val tablet = Classic.tabletDock(win.w, win.h)
        val places by m.nav.places.collectAsState()
        val barH = if (menu > 0f) 0f else Dock.chrome(Dock.geometry(w, h, 0f, tablet, places.size + 1, if (music) 1f else 0f, 0f, win.w), h)
        val barFold = rememberBarFold(false)
        val pillPlace = remember(h, tablet, win.w, dens, menu) { if (menu > 0f) null else Dock.pillPlace(h, 0f, tablet, win.w, { barFold.value }) { 0f } }
        CompositionLocalProvider(LocalWin provides Win(win.w, win.h), LocalPillPlace provides pillPlace, LocalPageW provides w - menu) {
            BrowseHost(m, NoPcActions, Modifier.fillMaxSize(), padding = remember(barH) { FootPadding { barH.dp } },
                cover = s.palette.corners.take(3), sheets = false)
        }
        if (bar && lib) { Library(app, m, menu, h, back); TopRow(app, m, menu, w, back) }
        else if (bar && menu > 0f) Menu(app, m, menu, h, back)
        else if (bar) BottomBar(app, m, w, h, barFold, 0f, tablet, {}, Modifier, showMusic = music, windowW = win.w, backdrop = back)
    }
}


/** How wide the menu column stands at the window's left: open with names, or folded to its icons. */
private const val MENU_OPEN = 236f
private const val MENU_FOLDED = 72f
private const val FLOAT = 10f

private fun inkOf(dark: Boolean) = Color(if (dark) 0xFFFCFCFF else 0xFF010102)
private fun ink2Of(dark: Boolean) = Color(if (dark) 0xFF99999E else 0xFF77777A)

/**
 * 2 and 3: the bottom bar's tab pill stood up at the window's left, the same glass, the chosen place under the same
 * accent capsule; under the places the user's playlists. [width] under 100dp: icons and covers only.
 */
@Composable
private fun Menu(app: SirenApp, m: BrowseModel, width: Float, h: Float, back: HazeState, foot: Float = 0f) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val s by app.store.state.collectAsState()
    val places by m.nav.places.collectAsState()
    val glow = if (s.track != null) s.palette.glow.take(2) else null
    val open = width >= 100f
    val ink = inkOf(look.dark); val ink2 = ink2Of(look.dark)
    val shape = RoundedCornerShape(Dock.CARD_R.dp)
    Column(Modifier.offset(FLOAT.dp, FLOAT.dp).requiredSize((width - FLOAT).dp, (h - 2 * FLOAT - foot).dp).frosted(back, shape, look.dark, wash = glow)
        .padding(horizontal = if (open) 10.dp else 8.dp, vertical = 12.dp)) {
        // the search field (the bar's, always there on a PC)
        Row(Modifier.fillMaxWidth().height(40.dp).background(ink.copy(alpha = 0.08f), CircleShape).padding(horizontal = if (open) 12.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
            Icon(BIcon.SEARCH, ink2, Modifier.size(20.dp))
            if (open) {
                BasicText(ctx.getString(R.string.search), Modifier.padding(start = 8.dp).weight(1f), style = TextStyle(fontSize = 14.5.sp, color = ink2))
                BasicText("Ctrl K", style = TextStyle(fontSize = 11.sp, color = ink2.copy(alpha = 0.7f)))
            }
        }
        Spacer(Modifier.height(10.dp))
        for (k in places) {
            val on = NavTabs.tabOf(k) == m.tab
            Row(Modifier.fillMaxWidth().height(44.dp).then(if (on) Modifier.background(look.accent.copy(alpha = if (look.dark) 0.24f else 0.14f), CircleShape) else Modifier)
                .padding(horizontal = if (open) 12.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
                Icon(NavTabs.icon(k, m.source), if (on) look.accent else ink, Modifier.size(24.dp))
                if (open) BasicText(ctx.getString(NavTabs.label(k, m.source)), Modifier.padding(start = 12.dp),
                    style = TextStyle(fontSize = 15.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) look.accent else ink))
            }
            Spacer(Modifier.height(2.dp))
        }
        Spacer(Modifier.height(14.dp))
        if (open) BasicText(ctx.getString(R.string.lib_playlists), Modifier.padding(start = 12.dp, bottom = 6.dp),
            style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = ink2))
        else Box(Modifier.padding(horizontal = 10.dp).fillMaxWidth().height(1.dp).background(look.separator))
        if (!open) Spacer(Modifier.height(8.dp))
        for ((id, name, owner) in PcMockTest.PLAYLISTS) {
            Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = if (open) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
                Art("https://i.scdn.co/image/$id", Modifier.size(36.dp), RoundedCornerShape(9.dp), px = 160, rim = true)
                if (open) Column(Modifier.padding(start = 10.dp)) {
                    BasicText(name, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(if (owner == "Me") "플레이리스트" else "플레이리스트 · $owner", style = TextStyle(fontSize = 11.5.sp, color = ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = if (open) 12.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
            Icon(BIcon.SETTINGS, ink2, Modifier.size(22.dp))
            if (open) BasicText(ctx.getString(R.string.tab_settings), Modifier.padding(start = 12.dp), style = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = ink2))
        }
    }
}

private const val LIB_OPEN = 280f
private const val TOP_H = 56f

/**
 * 2, revised (user 12-23 "스포티파이 Pc판 앱을 참고한 홈 탐색 메뉴도"): how one moves about as in that app, in Siren's own
 * glass. Back / forward, the home and explore places and a wide search field along the pages' top; the library (filters,
 * playlists and albums) as the left column, narrowed to its covers; the player beside the pages as today.
 */
@Composable
private fun Lib(app: SirenApp, m: BrowseModel, w: Float, h: Float, motion: PlayerMotion, back: HazeState, bar: Boolean, st: PcMockTest.Shot) {
    val d = LocalDensity.current
    val win = WindowSpec(w, h, Insets(), 1920f, 1080f, d.density)
    val kind = WindowKind.of(win)
    val menu = if (st.menuOpen) LIB_OPEN else MENU_FOLDED
    PcMock.startDp = menu; PcMock.topDp = TOP_H + FLOAT - 6f; PcMock.noAvatar = true
    PlayerScreen(app, win, motion, object : PlayerHost { override fun output() {} }, NoActions) { mod, _ ->
        Pages(app, m, mod, win, kind, motion.open.value >= 1f, back, bar, menu, lib = true)
    }
}

/** The row along the pages' top: back and forward, the places, the search field, the account. */
@Composable
private fun TopRow(app: SirenApp, m: BrowseModel, menu: Float, paneW: Float, back: HazeState) {
    val ctx = LocalContext.current
    val look = LocalLook.current
    val s by app.store.state.collectAsState()
    val glow = if (s.track != null) s.palette.glow.take(2) else null
    val ink = inkOf(look.dark); val ink2 = ink2Of(look.dark)
    Row(Modifier.offset((menu + 4f).dp, FLOAT.dp).requiredSize((paneW - menu - 4f - FLOAT).dp, TOP_H.dp)
        .frosted(back, RoundedCornerShape(Dock.CARD_R.dp), look.dark, wash = glow).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(BIcon.BACK, ink2.copy(alpha = 0.55f), Modifier.size(40.dp), 22f)
        Icon(BIcon.BACK, ink2.copy(alpha = 0.3f), Modifier.size(40.dp).graphicsLayer { scaleX = -1f }, 22f)
        Spacer(Modifier.width(6.dp))
        for (t in listOf(BIcon.HOME to (m.tab == NavTabs.tabOf(m.nav.places.value.first())), BIcon.EXPLORE to false)) {
            Box(Modifier.size(44.dp).background(if (t.second) look.accent.copy(alpha = if (look.dark) 0.24f else 0.14f) else ink.copy(alpha = 0.08f), CircleShape),
                contentAlignment = Alignment.Center) { Icon(t.first, if (t.second) look.accent else ink, Modifier.size(24.dp)) }
            Spacer(Modifier.width(8.dp))
        }
        Row(Modifier.weight(1f).height(44.dp).background(ink.copy(alpha = 0.08f), CircleShape).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.SEARCH, ink2, Modifier.size(20.dp))
            BasicText("어떤 음악을 찾으세요?", Modifier.padding(start = 10.dp).weight(1f), style = TextStyle(fontSize = 14.5.sp, color = ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (paneW - menu >= 420f) BasicText("Ctrl K", style = TextStyle(fontSize = 11.sp, color = ink2.copy(alpha = 0.7f)))
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.requiredSize(46.dp), contentAlignment = Alignment.Center) { com.oneuibook.siren.next.browse.AccountButton(m) }
        Spacer(Modifier.width(2.dp))
    }
}

/** The library as the left column: its filters, then playlists and albums; [width] under 100dp: the covers only. */
@Composable
private fun Library(app: SirenApp, m: BrowseModel, width: Float, h: Float, back: HazeState) {
    val look = LocalLook.current
    val s by app.store.state.collectAsState()
    val glow = if (s.track != null) s.palette.glow.take(2) else null
    val open = width >= 100f
    val ink = inkOf(look.dark); val ink2 = ink2Of(look.dark)
    Column(Modifier.offset(FLOAT.dp, FLOAT.dp).requiredSize((width - FLOAT).dp, (h - 2 * FLOAT).dp).frosted(back, RoundedCornerShape(Dock.CARD_R.dp), look.dark, wash = glow)
        .clipToBounds().padding(horizontal = if (open) 10.dp else 8.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = if (open) 6.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
            Icon(BIcon.LIBRARY, ink, Modifier.size(24.dp))
            if (open) {
                BasicText("보관함", Modifier.padding(start = 10.dp).weight(1f), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink))
                Icon(BIcon.PLUS, ink2, Modifier.size(40.dp), 20f)
                Icon(BIcon.CHEVRON, ink2, Modifier.size(36.dp).graphicsLayer { scaleX = -1f }, 18f)
            }
        }
        if (open) {
            Row(Modifier.padding(top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((i, name) in listOf("플레이리스트", "앨범", "아티스트").withIndex()) {
                    val on = i == 0
                    BasicText(name, Modifier.background(if (on) look.accent.copy(alpha = if (look.dark) 0.24f else 0.14f) else ink.copy(alpha = 0.08f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 8.dp), style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = if (on) look.accent else ink))
                }
            }
        } else Spacer(Modifier.height(6.dp))
        @Composable fun row(name: String, sub: String, tile: @Composable () -> Unit) {
            Row(Modifier.fillMaxWidth().height(54.dp).padding(horizontal = if (open) 4.dp else 0.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (open) Arrangement.Start else Arrangement.Center) {
                tile()
                if (open) Column(Modifier.padding(start = 10.dp)) {
                    BasicText(name, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(sub, style = TextStyle(fontSize = 11.5.sp, color = ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        row("좋아요 표시한 곡", "플레이리스트 · 128곡") {
            Box(Modifier.size(44.dp).background(look.accent.copy(alpha = 0.85f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { Icon(BIcon.HEART_FILL, Color.White, Modifier.size(22.dp)) }
        }
        for ((id, name, owner) in PcMockTest.PLAYLISTS)
            row(name, if (owner == "Me") "플레이리스트" else "플레이리스트 · $owner") { Art("https://i.scdn.co/image/$id", Modifier.size(44.dp), RoundedCornerShape(10.dp), px = 160, rim = true) }
        for ((id, name, artist) in listOf(Triple("wasure", "wasurerumaeni", "Vaundy"), Triple("plazma", "Plazma", "Kenshi Yonezu")))
            row(name, "앨범 · $artist") { Art("https://i.scdn.co/image/$id", Modifier.size(44.dp), RoundedCornerShape(10.dp), px = 160, rim = true) }
    }
}

/** 2: the menu column at the left, the pages, the player beside them as today (the tablet's split, its handle and all). */
@Composable
private fun Side(app: SirenApp, m: BrowseModel, w: Float, h: Float, motion: PlayerMotion, back: HazeState, bar: Boolean, st: PcMockTest.Shot) {
    val d = LocalDensity.current
    val win = WindowSpec(w, h, Insets(), 1920f, 1080f, d.density)
    val kind = WindowKind.of(win)
    val menu = if (st.menuOpen) MENU_OPEN else MENU_FOLDED
    PcMock.startDp = menu
    PlayerScreen(app, win, motion, object : PlayerHost { override fun output() {} }, NoActions) { mod, _ ->
        Pages(app, m, mod, win, kind, motion.open.value >= 1f, back, bar, menu)
    }
}

/**
 * 3: the menu column, the pages over the rest of the window, one playback bar along the window's foot; the lyrics (the
 * player's own lyrics page, its controls away) open as a panel at the right.
 */
@Composable
private fun Bar(app: SirenApp, m: BrowseModel, w: Float, h: Float, back: HazeState, bar: Boolean, st: PcMockTest.Shot) {
    val d = LocalDensity.current
    val s by app.store.state.collectAsState()
    val menu = if (st.menuOpen) MENU_OPEN else MENU_FOLDED
    val barH = 76f
    val foot = barH + FLOAT
    val panel = if (st.lyrics > 0f) 400f else 0f
    PcMock.startDp = menu
    PcMock.endDp = panel
    val win = WindowSpec(w, h, Insets(), 1920f, 1080f, d.density)
    val pill = remember { com.oneuibook.siren.next.browse.PillPlace(top = { foot + FLOAT }, foot = { FLOAT }) }
    CompositionLocalProvider(LocalWin provides Win(win.w, win.h), LocalPillPlace provides pill, LocalPageW provides w - panel - menu) {
        BrowseHost(m, NoPcActions, Modifier.fillMaxSize(), padding = remember { FootPadding { (foot + FLOAT).dp } },
            cover = s.palette.corners.take(3), sheets = false)
    }
    if (bar) Menu(app, m, menu, h, back, foot = foot)
    if (panel > 0f) {
        // the lyrics page as the player draws it in a window this size, its floating controls gone
        val pm = remember { PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = true).also { runBlocking { it.lyrics.snapTo(1f); it.controls.snapTo(0f) } } }
        Box(Modifier.offset((w - panel).dp, FLOAT.dp).requiredSize((panel - FLOAT).dp, (h - foot - 2 * FLOAT).dp).clip(RoundedCornerShape(Dock.CARD_R.dp))) {
            PlayerScreen(app, WindowSpec(panel - FLOAT, h - foot - 2 * FLOAT, Insets(), 1920f, 1080f, d.density), pm, object : PlayerHost { override fun output() {} }, NoActions) { mod, _ -> Box(mod) }
        }
    }
    if (bar) PlayBar(app, m, w, h, barH, back, lyricsOn = panel > 0f)
}

/** 3's playback bar: the music bar grown to the window's width, the plateau's own glyphs in one row. */
@Composable
private fun PlayBar(app: SirenApp, m: BrowseModel, w: Float, h: Float, barH: Float, back: HazeState, lyricsOn: Boolean) {
    val look = LocalLook.current
    val s by app.store.state.collectAsState()
    val t = s.track ?: return
    val ink = inkOf(look.dark); val ink2 = ink2Of(look.dark)
    val glow = s.palette.glow.take(2)
    val frac = (s.playback.positionMs.toFloat() / maxOf(1L, s.playback.durationMs)).coerceIn(0f, 1f)
    fun clock(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
    Row(Modifier.offset(FLOAT.dp, (h - barH - FLOAT).dp).requiredSize((w - 2 * FLOAT).dp, barH.dp).frosted(back, RoundedCornerShape(Dock.CARD_R.dp), look.dark, wash = glow)
        .padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        // the song
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Art(t.artUrl, Modifier.size(52.dp), RoundedCornerShape(12.dp), px = 320, rim = true)
            Column(Modifier.padding(start = 12.dp).weight(1f, fill = false)) {
                BasicText(t.title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(t.artist, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = 12.5.sp, color = ink2), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            GlyphIcon(Glyph.PLUS, ink, Modifier.padding(start = 16.dp).size(22.dp))
            GlyphIcon(Glyph.MORE_V, ink, Modifier.padding(start = 12.dp).size(22.dp))
        }
        // the buttons over the seek line
        Column(Modifier.width(minOf(560f, w * 0.4f).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.SHUFFLE, ink.copy(alpha = 0.45f), Modifier.size(20.dp))
                GlyphIcon(Glyph.PREV, ink, Modifier.padding(start = 28.dp).size(26.dp))
                GlyphIcon(if (s.playback.playing) Glyph.PAUSE else Glyph.PLAY, ink, Modifier.padding(horizontal = 24.dp).size(32.dp))
                GlyphIcon(Glyph.NEXT, ink, Modifier.padding(end = 28.dp).size(26.dp))
                GlyphIcon(Glyph.REPEAT, ink.copy(alpha = 0.45f), Modifier.size(20.dp))
            }
            Row(Modifier.padding(top = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(clock(s.playback.positionMs), style = TextStyle(fontSize = 11.sp, color = ink2))
                ComposeCanvas(Modifier.padding(horizontal = 10.dp).weight(1f).height(12.dp)) {
                    val y = size.height / 2f
                    drawLine(ink.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round)
                    drawLine(look.accent, Offset(0f, y), Offset(size.width * frac, y), 3.dp.toPx(), StrokeCap.Round)
                    drawCircle(Color.White, 5.dp.toPx(), Offset(size.width * frac, y))
                }
                BasicText("-" + clock(s.playback.durationMs - s.playback.positionMs), style = TextStyle(fontSize = 11.sp, color = ink2))
            }
        }
        // the sound and the panels
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
            BasicText("AAC 256kbps", style = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = ink2))
            Box(Modifier.padding(start = 18.dp).size(36.dp).then(if (lyricsOn) Modifier.background(look.accent.copy(alpha = 0.24f), CircleShape) else Modifier), contentAlignment = Alignment.Center) {
                GlyphIcon(Glyph.LYRICS, if (lyricsOn) look.accent else ink, Modifier.size(22.dp))
            }
            GlyphIcon(Glyph.LIST, ink, Modifier.padding(start = 10.dp).size(22.dp))
            GlyphIcon(Glyph.DEVICE_PC, ink, Modifier.padding(start = 16.dp).size(22.dp))
            GlyphIcon(Glyph.VOLUME, ink, Modifier.padding(start = 16.dp).size(22.dp))
            ComposeCanvas(Modifier.padding(start = 8.dp, end = 6.dp).width(92.dp).height(12.dp)) {
                val y = size.height / 2f
                drawLine(ink.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), 3.dp.toPx(), StrokeCap.Round)
                drawLine(ink, Offset(0f, y), Offset(size.width * 0.7f, y), 3.dp.toPx(), StrokeCap.Round)
                drawCircle(Color.White, 5.dp.toPx(), Offset(size.width * 0.7f, y))
            }
        }
    }
}

/** The mini window: the player as it draws itself in a window that small. */
@Composable
private fun Mini(app: SirenApp, w: Float, h: Float, motion: PlayerMotion) {
    val d = LocalDensity.current
    PlayerScreen(app, WindowSpec(w, h, Insets(), 1920f, 1080f, d.density), motion, object : PlayerHost { override fun output() {} }, NoActions) { mod, _ -> Box(mod) }
}


/** The mini window as one row: the cover, the song and the line being sung, the three buttons, on the plateau's own lit face. */
@Composable
private fun MiniBar(app: SirenApp, w: Float, h: Float) {
    val s by app.store.state.collectAsState()
    val t = s.track ?: return
    val frac = (s.playback.positionMs.toFloat() / maxOf(1L, s.playback.durationMs)).coerceIn(0f, 1f)
    val line = PcMockTest.song.lines.lastOrNull { it.startMs <= s.playback.positionMs }
    // the cover spread soft behind the row, as the lyrics page's ground is, a little darker for the letters
    val ground = remember(t.artUrl) {
        val b = PcMockTest.cover(t.artUrl!!).let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        val small = Bitmap.createScaledBitmap(b, 96, 96, true)
        val px = IntArray(96 * 96); small.getPixels(px, 0, 96, 0, 0, 96, 96)
        Blur.box3(px, 96, 96, 14)
        Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, 96, 0, 0, 96, 96) }.asImageBitmap()
    }
    Box(Modifier.requiredSize(w.dp, h.dp).drawBehind {
        drawImage(ground, dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), (size.width).toInt()),
            dstOffset = androidx.compose.ui.unit.IntOffset(0, ((size.height - size.width) / 2f).toInt()), filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
        drawRect(Color.Black.copy(alpha = 0.22f))
        drawRect(Color.White.copy(alpha = 0.18f), Offset(0f, size.height - 3.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx()))
        drawRect(Color.White, Offset(0f, size.height - 3.dp.toPx()), androidx.compose.ui.geometry.Size(size.width * frac, 3.dp.toPx()))
    }) {
        Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Art(t.artUrl, Modifier.size(73.dp), RoundedCornerShape(14.dp), px = 320, rim = true)
            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                BasicText(t.title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(t.artist, Modifier.padding(top = 1.dp), style = TextStyle(fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line != null) BasicText(line.trans ?: line.text, Modifier.padding(top = 7.dp),
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            GlyphIcon(Glyph.PREV, Color.White, Modifier.padding(start = 8.dp).size(24.dp))
            GlyphIcon(if (s.playback.playing) Glyph.PAUSE else Glyph.PLAY, Color.White, Modifier.padding(horizontal = 16.dp).size(30.dp))
            GlyphIcon(Glyph.NEXT, Color.White, Modifier.size(24.dp))
        }
    }
}
