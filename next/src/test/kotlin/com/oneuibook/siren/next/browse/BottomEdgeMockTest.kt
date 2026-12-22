package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.look.Blur
import com.oneuibook.siren.next.look.Glass
import com.oneuibook.siren.next.look.GlassMock
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.BottomBar
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.Frames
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
 * Design exploration only (12-22, "홈 하단 바 비침": the cards' text shows under and around the floating bottom bar): the
 * app's own home page and bottom bar as they are today next to three ways to settle the list's foot:
 *  1 가: the page's background laid again from the pill's foot down (the list ends behind the pill);
 *  2 나: the list melts into the page's background on its way to the pill, as it does under the header;
 *  3 다: the list is blurred more and more from the pill's head down, nothing fades.
 * The window is drawn in software here, where Haze's blur does not show: the bar's frost is given the page's picture
 * blurred by the same radius with the same colour lift ([GlassMock]). Pictures in build/outputs/ui-screens/edge_*.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BottomEdgeMockTest {
    @Before fun pace() = Frames.pace()

    @Config(sdk = [35], qualifiers = "ko-w373dp-h872dp-notnight-396dpi")
    @Test fun foldSplitLight() = shots("foldsplit_light", 373f, 872f, 750f, dark = false, music = false)

    @Config(sdk = [35], qualifiers = "ko-w373dp-h872dp-night-396dpi")
    @Test fun foldSplitDark() = shots("foldsplit_dark", 373f, 872f, 750f, dark = true, music = false)

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-notnight-420dpi")
    @Test fun phoneLight() = shots("phone_light", 411f, 891f, 411f, dark = false, music = true)

    @Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-420dpi")
    @Test fun phoneDark() = shots("phone_dark", 411f, 891f, 411f, dark = true, music = true)

    private class State(val name: String, val scroll: Float, val folded: Boolean, val music: Boolean, val back: Float = 0f)

    private fun shots(device: String, w: Float, h: Float, winW: Float, dark: Boolean, music: Boolean) {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        Images.fetch = ::cover
        Images.dir = null
        val f = Fixtures("edge_mock_$device")
        library(f)
        val m = f.model
        m.app.setTheme(if (dark) "dark" else "light")
        // (the user's screenshot: the accent follows the cover, and no Wrapped pill beside the title)
        m.app.setAccent("album")
        Wrapped.today = { java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.JUNE, 5) } }

        // the playing song: MANIA, its cover's colours on the page's wash and in the bars
        val coverBytes = cover("https://i.scdn.co/image/mania")
        val coverBmp = BitmapFactory.decodeByteArray(coverBytes, 0, coverBytes.size)
        val track = Track(TrackId("spotify:track:mania1"), "Stay Frosty Royal Milk Tea", "Fall Out Boy", "MANIA", 171_000, artUrl = "https://i.scdn.co/image/mania")
        val dir = File(app.cacheDir, "edge_$device").apply { deleteRecursively(); mkdirs() }
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { coverBytes }
        app.store.update { it.copy(track = track, playback = Playback(playing = false, positionMs = 84_000, durationMs = 171_000),
            palette = CoverPalette.pick(CoverPalette.corners(coverBmp))) }
        app.art.follow(app.store.value)
        m.coverAccent = app.store.value.palette.corners.firstOrNull() ?: 0
        val until = System.currentTimeMillis() + 10_000
        while (app.art.ready.value[track.id] == null && System.currentTimeMillis() < until) Thread.sleep(20)

        m.select(Tab.HOME)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val back = HazeState()
        GlassMock.back = back
        GlassMock.image = null
        var bar by mutableStateOf(false)
        var folded by mutableStateOf(false)
        var playing by mutableStateOf(music)
        var soft by mutableStateOf<ImageBitmap?>(null)
        var softFrom by mutableStateOf(0f)
        var softTo by mutableStateOf(0f)
        act.setContent { Screen(app, m, w, h, winW, playing, folded, bar, back, soft, softFrom, softTo) }
        Frames.run(900); Frames.work(20)

        val d = act.resources.displayMetrics.density
        val pw = (w * d).toInt(); val ph = (h * d).toInt()
        fun draw(): Bitmap = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
        fun settle() = repeat(3) { Frames.run(400); draw(); Frames.work(10) }
        val out = File("build/outputs/ui-screens").apply { mkdirs() }

        val end = 1e6f
        val states = if (music) listOf(
            State("mid_open", end, false, true, MID_PHONE * d), State("mid_folded", end, true, true, MID_PHONE * d), State("end_folded", end, true, true))
        else listOf(State("mid", 0f, false, false), State("mid2", MID_FOLD * d, false, false), State("end", end, false, false))
        // (the rows load as they come near the screen: once through the whole list first, so every row has its answer)
        FootMock.mode = 0
        for (y in listOf(600f, 1400f, 2400f, 3600f, end)) { FootMock.scroll = y * d; settle() }

        for (st in states) for (mode in 0..3) {
            folded = st.folded; playing = st.music
            val gap = maxOf(FOOT + Dock.RAISE, 10f)
            val pill = if (st.folded) Dock.FOLD_BTN else Dock.TABS_H
            FootMock.mode = mode
            when (mode) {
                1 -> { FootMock.clearDp = gap + pill - 6f; FootMock.solidDp = gap + 8f }
                2 -> { FootMock.clearDp = gap + pill + 24f; FootMock.solidDp = gap + pill * 0.5f }
            }
            FootMock.scroll = st.scroll; FootMock.back = st.back
            // the pages alone, then their blurred copies for the bar's glass (and for 다 the foot's soft copy)
            bar = false; soft = null; GlassMock.image = null
            settle()
            val pages = draw()
            if (mode == 3) {
                soft = blurred(pages, SOFT_DP * d, lift = false).asImageBitmap()
                softFrom = h - (gap + pill + 22f); softTo = h - (gap + pill - 10f)
            }
            GlassMock.image = blurred(pages, Glass.MIN_BLUR * d, lift = true).asImageBitmap()
            bar = true
            settle()
            File(out, "edge_${device}_${st.name}_$mode.png").outputStream().use { draw().compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        GlassMock.back = null; GlassMock.image = null; FootMock.mode = 0; FootMock.scroll = -1f; FootMock.back = 0f
        act.finish()
    }

    companion object {
        /** The navigation inset under the bar (the user's 폴드 울트라 screenshot: the pill's foot 18dp over the window's). */
        const val FOOT = 0f
        const val MID_PHONE = 436f
        const val MID_FOLD = 318f
        const val SOFT_DP = 18f

        /**
         * [src] blurred as RenderEffect's blur of [radius] px does it (a Gaussian of sigma 0.57735 r + 0.5, here three box
         * passes of the same spread); [lift]: Haze's colour effect of the app's glass, saturation ×1.5 and +15 a channel.
         */
        fun blurred(src: Bitmap, radius: Float, lift: Boolean): Bitmap {
            val w = src.width; val h = src.height
            val px = IntArray(w * h)
            src.getPixels(px, 0, w, 0, 0, w, h)
            val sigma = 0.57735f * radius + 0.5f
            val r = ((kotlin.math.sqrt(4f * sigma * sigma + 1f) - 1f) / 2f).roundToInt().coerceAtLeast(1)
            Blur.box3(px, w, h, r)
            if (lift) for (i in px.indices) {
                val c = px[i]
                val rr = (c shr 16 and 255).toFloat(); val g = (c shr 8 and 255).toFloat(); val b = (c and 255).toFloat()
                val s = Glass.SATURATION
                val lum = 0.213f * rr + 0.715f * g + 0.072f * b
                fun ch(v: Float) = (lum + (v - lum) * s + Glass.LIFT).roundToInt().coerceIn(0, 255)
                px[i] = (0xFF shl 24) or (ch(rr) shl 16) or (ch(g) shl 8) or ch(b)
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { it.setPixels(px, 0, w, 0, 0, w, h) }
        }

        private val made = HashMap<String, ByteArray>()

        /** The covers cut from the user's own screenshot (EDGE_MOCK_COVERS/<name>.png), else a drawn two-tone one. */
        fun cover(url: String): ByteArray = synchronized(made) { made.getOrPut(url) {
            val name = url.substringAfterLast('/')
            System.getenv("EDGE_MOCK_COVERS")?.let { File(it, "$name.png") }?.takeIf { it.isFile }?.let { return@getOrPut it.readBytes() }
            val b = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val k = url.hashCode() and 0x7fffffff
            val hue = (k % 360).toFloat()
            fun hsv(dh: Float, s: Float, v: Float) = android.graphics.Color.HSVToColor(floatArrayOf((hue + dh + 360f) % 360f, s, v))
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            p.shader = android.graphics.LinearGradient(0f, 0f, 320f, 320f, hsv(0f, 0.5f, 0.82f), hsv(60f, 0.7f, 0.3f), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 320f, 320f, p)
            p.shader = null; p.color = hsv(-30f, 0.25f, 0.97f); p.alpha = 210
            c.drawCircle(205f, 128f, 86f, p)
            ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        } }

        /** The user's home as their screenshot has it: the recent places, today's picks, new music for them, and more under. */
        fun library(f: Fixtures) {
            fun al(id: String, name: String, artist: String, date: String = "2024-05-01") = Fixtures.album(id, name, artist, date = date)
            fun tr(id: String, name: String, artist: String, album: JSONObject) = Fixtures.track(id, name, artist).put("album", album)
            val recentAlbums = listOf(al("mania", "MANIA", "Fall Out Boy"), al("mp3", "mp3", "いよわ"), al("datte", "だって僕は", "ヨルシカ"),
                al("guap", "GUAP Radio", "GUAP"), al("saverock", "Save Rock And Roll", "Fall Out Boy"), al("bokura", "僕らの事にさせて (Prod. by Vaundy)", "Vaundy"),
                al("jojo", "JOJO's Bizarre Adventure", "Various Artists"), al("loom", "LOOM", "Imagine Dragons"))
            val tracks = recentAlbums.mapIndexed { i, a -> tr("t$i", listOf("Stay Frosty Royal Milk Tea", "一千光年", "だって僕は", "GUAP", "The Phoenix", "僕らの事にさせて", "Great Days", "Wake Up")[i],
                a.getJSONArray("artists").getJSONObject(0).optString("name"), a) }
            f.ok("/me", """{"id":"me","display_name":"맨하탄","product":"premium","images":[{"url":"https://i.scdn.co/image/mp3","width":160}]}""")
            f.ok("/me/player/recently-played?limit=50", JSONObject().put("items", JSONArray(tracks.map { JSONObject().put("track", it).put("context", JSONObject.NULL) })).toString())
            for (r in listOf("short_term", "medium_term", "long_term")) for (n in listOf(20, 50)) f.ok("/me/top/tracks?limit=$n&time_range=$r", Fixtures.page(*tracks.toTypedArray()))
            val artists = listOf(Fixtures.artist("a1", "Imagine Dragons"), Fixtures.artist("a2", "Kenshi Yonezu"), Fixtures.artist("a3", "Fall Out Boy"), Fixtures.artist("a4", "Vaundy"))
            for (r in listOf("short_term", "medium_term", "long_term")) for (n in listOf(15, 20, 50)) f.ok("/me/top/artists?limit=$n&time_range=$r", Fixtures.page(*artists.toTypedArray()))
            f.ok("/me/following?type=artist&limit=50", JSONObject().put("artists", JSONObject(Fixtures.page(*artists.toTypedArray()))).toString())
            f.ok("/me/playlists?limit=50", Fixtures.page(Fixtures.playlist("jojo", "JOJO's Bizarre Adventure", "Spotify"), Fixtures.playlist("guap", "GUAP Radio", "Spotify"),
                Fixtures.playlist("datte", "드라이브"), Fixtures.playlist("loom", "Workout"), Fixtures.playlist("mp3", "보카로")))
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
    }
}

private object NoEdgeActions : BrowseActions {
    override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
    override fun playUris(uris: List<String>, index: Int) {}
    override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) {}
    override fun openPlayer() {}
    override fun login() {}
}

/** The pages pane as the shell builds it (AppShell): the page under the bottom bar, the bar's glass over the page. */
@Composable
private fun Screen(app: SirenApp, m: BrowseModel, w: Float, h: Float, winW: Float, music: Boolean, folded: Boolean, bar: Boolean,
                   back: HazeState, soft: ImageBitmap?, softFrom: Float, softTo: Float) {
    val ctx = LocalContext.current
    val s by app.store.state.collectAsState()
    val theme by m.app.theme.collectAsState()
    val accentKey by m.app.accentKey.collectAsState()
    val dark = m.app.dark(false).also { theme.length }
    val look = Look(dark, m.app.accent(ctx, dark, accentKey, m.coverAccent))
    val tablet = Classic.tabletDock(winW, h)
    val foot = BottomEdgeMockTest.FOOT
    val places by m.nav.places.collectAsState()
    val barH = Dock.chrome(Dock.geometry(w, h, foot, tablet, places.size + 1, if (music) 1f else 0f, if (folded && music && winW < Dock.ROW_MIN_W) 1f else 0f, winW), h)
    Box(Modifier.fillMaxSize().background(look.bg)) {
        CompositionLocalProvider(LocalWin provides Win(winW, h), LocalPageW provides w) {
            BrowseHost(m, NoEdgeActions, Modifier.fillMaxSize(), PaddingValues(bottom = barH.dp), cover = s.palette.corners.take(3), sheets = false)
        }
        // 다: the page's soft copy over its foot, coming in between two heights
        if (soft != null) Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawImage(soft)
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.25f to Color.Black.copy(alpha = 0.156f), 0.5f to Color.Black.copy(alpha = 0.5f),
                0.75f to Color.Black.copy(alpha = 0.844f), 1f to Color.Black, startY = softFrom.dp.toPx(), endY = softTo.dp.toPx()), blendMode = BlendMode.DstIn)
        })
        if (bar) BottomBar(app, m, w, h, folded, foot, tablet, {}, Modifier.fillMaxSize(), showMusic = music, windowW = winW, backdrop = back)
    }
}
