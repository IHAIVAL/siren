package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.AppShell
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.Items
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.PlayerLayout
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.state.Panel
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.spotify.InAppDevice
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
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

/**
 * The app's behaviour, driven as a person would (b25, user "앱 동작 재검토"): the whole app (pages, bottom bar, player)
 * on each device's windows, with real touches — taps, drags, swipes, Back — and the window resized as a fold / unfold
 * or a rotation does (the activity takes those without being re-created, as on the device). Each check is one line of
 * build/outputs/behaviour/<device>.tsv (id, window, pass, detail) and a frame in <device>_frames.png; the test fails
 * if any check fails, listing them all.
 *
 * The windows sit in a square display at least as large as the biggest one, so the display's shape (which tells a
 * foldable's inner screen from a tablet) is the device's own.
 */
abstract class BehaviourRig {
    private var device = ""
    private var display by mutableStateOf(891f to 891f)
    private val allFailed = ArrayList<String>()
    @Before fun pace() = Frames.pace()

    /** Where the liked list is read ([Fixtures]): a check that needs no likes gives one that reads none, and starts a minute sooner. */
    protected open val likedIo: java.util.concurrent.Executor? = null

    protected lateinit var app: SirenApp
    protected lateinit var act: ComponentActivity
    protected lateinit var motion: PlayerMotion
    protected lateinit var f: Fixtures
    private var size by mutableStateOf(1f to 1f)
    private var insetTop = 0f
    private var insetBottom = 0f
    private val rows = ArrayList<List<String>>()
    private val frames = ArrayList<Pair<String, Bitmap>>()
    private val d get() = act.resources.displayMetrics.density
    protected val w get() = size.first
    protected val h get() = size.second

    private val track = Track(TrackId("spotify:t1"), "Supernova Love", "IVE", "Album Supernova Love", 201_000,
        artUrl = "https://example.invalid/beh-cover.png")
    private val song = Lyrics(listOf(
        Line(0, 0, "作词 : Someone"),
        Line(8000, 11000, "夜に駆ける 君の声が", trans = "밤을 달리는 너의 목소리가"),
        Line(12000, 15000, "Second line of the song", trans = "두 번째 줄"),
        Line(16000, 19000, "Third line"),
    ), synced = true)

    private object NoDevice : InAppDevice {
        override val ready = false
        override val deviceId: String? = null
        override val failed = true
        override fun togglePlay(wasPlaying: Boolean, fadeMs: Int) {}
        override fun next() {}
        override fun previous() {}
        override fun seek(ms: Long) {}
        override fun switchTrack(playingHere: Boolean, currentId: String, send: () -> Unit) = send()
    }

    protected var localAllowed = false

    // id, title, artist, album, album id, duration, added, track, album artist (PhoneLibrary.COLUMNS)
    private fun localRows() = android.database.MatrixCursor(com.oneuibook.siren.next.local.PhoneLibrary.COLUMNS).apply {
        addRow(arrayOf<Any?>(1L, "Zulu Dawn", "Device Band", "Garage Tapes", 10L, 200_000L, 500L, 2, null))
        addRow(arrayOf<Any?>(2L, "Amber Road", "Device Band", "Garage Tapes", 10L, 180_000L, 500L, 1, null))
        addRow(arrayOf<Any?>(3L, "Mellow Tide", "Device Band", "Garage Tapes", 10L, 150_000L, 500L, 3, null))
        addRow(arrayOf<Any?>(4L, "Quiet Hours", "Night Owl", "Lamp Light", 11L, 240_000L, 400L, 1, null))
        addRow(arrayOf<Any?>(5L, "Paper Moon", "Night Owl", "Lamp Light", 11L, 210_000L, 400L, 2, null))
    }

    private class LocalVoiceFake : com.oneuibook.siren.next.local.Voice {
        private var on = false
        private var at = 0L
        override fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit) { at = seekTo; prepared() }
        override fun start() { on = true }
        override fun pause() { on = false }
        override fun seekTo(ms: Long) { at = ms }
        override fun setVolume(left: Float, right: Float) {}
        override fun fade(curve: com.oneuibook.siren.next.core.ffi.FadeCurve, from: Float?, to: Float, ms: Int) {}
        override fun follow(next: com.oneuibook.siren.next.local.Voice?) = false
        override val duration get() = 0L
        override val position get() = at
        override val playing get() = on
        override fun release() { on = false }
    }

    /** The one provider of the link sheet's candidates in these checks. */
    protected object LinkedProvider : com.oneuibook.siren.next.lyrics.SyncProvider {
        override val id = "linked"
        override val name = "Linked"
        const val ROW = "Supernova Love — IVE"
        val lyrics = Lyrics(listOf(Line(1000, 4000, "linked one"), Line(5000, 9000, "linked two")), true, "Linked", 201_000)
        override fun lookup(q: com.oneuibook.siren.next.lyrics.LyricsQuery, wantKorean: Boolean): Lyrics? = null
        override fun candidates(keyword: String, q: com.oneuibook.siren.next.lyrics.LyricsQuery?) =
            listOf(com.oneuibook.siren.next.lyrics.LyricsCand(id, "1", "Supernova Love", "IVE", 201_000, true))
        override fun load(c: com.oneuibook.siren.next.lyrics.LyricsCand, wantKorean: Boolean): Lyrics? = lyrics
    }

    private fun cover(): ByteArray {
        val b = Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawRect(0f, 0f, 640f, 640f, Paint().apply { shader = LinearGradient(0f, 0f, 640f, 640f, 0xFFE04060.toInt(), 0xFF3050C0.toInt(), Shader.TileMode.CLAMP) })
        c.drawCircle(320f, 300f, 170f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(300f, 260f, 190f, 0xFFFFE0A0.toInt(), 0xFFE08030.toInt(), Shader.TileMode.CLAMP) })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    /** Signed in (fixture library), a song on a Connect speaker with lyrics and a cover, the app at [w0] × [h0]. */
    protected fun boot(w0: Float, h0: Float) {
        device = "all"
        app = RuntimeEnvironment.getApplication() as SirenApp
        f = Fixtures("beh_$device", likedIo)
        f.library()
        f.ok("/me/player/devices", """{"devices":[{"id":"tv","name":"Living room TV","type":"TV","is_active":true}]}""")
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        app.browse = f.model
        // (the fixture model in place of the app's: the shared playlists and their sending as the app wires them, P3)
        f.model.playlists = app.playlists
        f.model.sync = app.sync
        val bytes = cover()
        val dir = File(app.cacheDir, "beh_$device").apply { deleteRecursively(); mkdirs() }
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { bytes }
        // (lyrics linked by hand, M5: one provider that offers one candidate with its own lines)
        val pins = com.oneuibook.siren.next.lyrics.LyricsPins(File(dir, "pins"))
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> song }, pinned = { pins.shown(it.value) })
        val http = com.oneuibook.siren.next.lyrics.LyricsHttp { _, _, _ -> null }
        app.lyricsLink = com.oneuibook.siren.next.lyrics.LyricsLink(pins, listOf(LinkedProvider),
            com.oneuibook.siren.next.lyrics.Namuwiki(http, null), com.oneuibook.siren.next.lyrics.Genius(http), http, Executors.newFixedThreadPool(2),
            auto = { song }, wantKo = { true }, changed = { app.lyrics.again(it) })
        app.spotify = SpotifyPlayback(app.store, f.api, f.prefs, NoDevice, io = { it() }, later = { ms, r -> app.main.postDelayed(r, ms) },
            clock = SystemClock::elapsedRealtime)
        // (내 기기 음악: a made-up library of five songs on two albums and a voice that plays nothing; the one way to the
        // player's commands is made again for this Spotify side)
        app.library = com.oneuibook.siren.next.local.PhoneLibrary(app, { it.run() }, f.prefs, rows = { localRows() }, permitted = { localAllowed })
        app.local = com.oneuibook.siren.next.local.LocalPlayback(app.store, app.library, f.prefs, open = { LocalVoiceFake() },
            focus = object : com.oneuibook.siren.next.local.Focus { override fun request() = true; override fun abandon() {} },
            clock = SystemClock::elapsedRealtime)
        app.local.onTakeOver = { app.spotify.yieldToOther() }
        app.play = com.oneuibook.siren.next.playback.PlayRouter(app.local, app.spotify, object : com.oneuibook.siren.next.playback.PlayRouter.Host {
            override fun playedFrom(i: Int) = app.upNext.playedFrom(i)
        })
        // (a queue row goes by way of the link, which plays it through the players it was made with)
        app.link = com.oneuibook.siren.next.link.Link(app)
        f.model.local = app.library
        app.noSession = true
        app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        // (the 재생 중 strip shown on every window, as these checks were written for; its 자동 default hides it in a split
        // and on the 와이드 폴드 cover screen, which StripShowTest and PlateauBareTest check)
        com.oneuibook.siren.next.settings.Looks.setStrip(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE),
            com.oneuibook.siren.next.layout.StripShow.ON)
        // (3.6.0 item 9: the face off and the rainbow on are the defaults now; these checks were written for the card's face
        // and the plain quality line, PlateauFaceOffTest checks the new defaults)
        com.oneuibook.siren.next.settings.Looks.set(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE),
            com.oneuibook.siren.next.settings.Looks.PLATEAU_FACE, true)
        com.oneuibook.siren.next.settings.Looks.set(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE),
            com.oneuibook.siren.next.settings.Looks.RAINBOW, false)
        app.store.update {
            it.copy(track = track, playback = Playback(playing = true, positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = 201_000),
                upNext = listOf(Track(TrackId("spotify:t2"), "밤양갱", "비비")),
                output = OutputDevice("tv", "Living room TV", OutputDevice.Kind.CONNECT))
        }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while ((app.art.ready.value[track.id] == null || app.lyrics.lyrics.value[track.id] !is LyricsFor.Found) && System.currentTimeMillis() < until) Thread.sleep(20)
        app.art.ready.value[track.id]?.let { a -> app.store.update { it.copy(palette = a.palette) } }
        size = w0 to h0
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            val scope = rememberCoroutineScope()
            val mo = remember { PlayerMotion(scope).also { motion = it } }
            val dd = LocalDensity.current
            val bars = WindowInsets.systemBars
            insetTop = bars.getTop(dd) / dd.density
            insetBottom = bars.getBottom(dd) / dd.density
            androidx.compose.runtime.CompositionLocalProvider(com.oneuibook.siren.next.LocalDisplayDp provides display) {
                Box(Modifier.fillMaxSize()) { Box(Modifier.size(size.first.dp, size.second.dp)) { AppShell(app, mo) } }
            }
        }
        settle(1500)
    }

    // ---- the window and what is where ----

    /** The window becomes [w1] × [h1] (a fold, unfold or rotation). */
    protected fun resize(w1: Float, h1: Float) { size = w1 to h1; settle(1200) }

    protected fun spec(): WindowSpec = WindowSpec(w, h, Insets(insetTop, insetBottom), display.first, display.second, d, sideForms = true)

    /** The checks that follow are on [name], whose display is [long] × [short] dp. */
    protected fun device(name: String, long: Float, short: Float) {
        if (rows.isNotEmpty()) finish()
        device = name
        display = long to short
        settle(300)
    }

    protected fun kind() = WindowKind.of(spec())

    protected fun share(): Float {
        val p = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE).getFloat("split_share_${w.toInt()}", -1f)
        return SplitShare.resolve(kind(), spec(), p.takeIf { it > 0f })
    }

    protected fun lay(): PlayerLayout = Layout.compute(spec(), motion.progress, share())

    /** The bottom bar over the pages ([pagesW] wide). */
    protected fun bar(pagesW: Float = lay().pages?.w ?: w, music: Boolean = true): Dock.Geo {
        val places = app.browse.nav.places.value.size + 1
        // (landscape spec 12-24: on a low window on its side it stands at the window's left)
        return Dock.geometry(pagesW, h, insetBottom, Classic.tabletDock(w, h), places, if (music) 1f else 0f, 0f, w, stand = spec().let { s -> s.insets.takeIf { Dock.stands(s) } })
    }

    protected fun tabAt(g: Dock.Geo, i: Int, slots: Int): Pair<Float, Float> {
        val p = g.pill
        if (g.stand != null) return p.cx to g.cellY(i.toFloat())
        return (p.l + 5f + (i + 0.5f) * (p.w - 10f) / slots) to p.cy
    }

    /** The search field's place: the tabs' pill turned into it, its own beside the standing bar, or the library column's. */
    protected fun searchAt(g: Dock.Geo): LBox = columnAt(TAG_COLUMN_SEARCH).firstOrNull() ?: g.stand?.field ?: g.pill

    /** A tablet on its side has the library's column in place of the tabs, and what plays along the foot (user card 12-27); an unfolded foldable while the player is down (12-28). */
    protected fun hasColumn() = LibraryColumn.on(kind(), w) || columnLeaves() && motion.open.targetValue <= 0f
    /** An unfolded foldable on its side: its column is there with the player down, and the tabs beside the player. */
    protected fun columnLeaves() = LibraryColumn.leaves(kind(), spec())
    protected fun columnAt(tag: String): List<LBox> = if (!hasColumn()) emptyList() else nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
        .map { n -> n.positionInRoot.let { LBox.ltwh(it.x / d, it.y / d, n.size.width / d, n.size.height / d) } }

    /** What the player shut goes down to: the music's bar beside the tabs, or the row along the foot. */
    protected fun music(): LBox? = if (PlayBar.on(spec())) PlayBar.box(spec()) else bar(w).mini

    /** On the music bar, clear of its ⏯: the standing bar's is the cover. */
    protected fun onMusic(g: Dock.Geo): Pair<Float, Float>? = g.mini?.let { m -> if (g.stand != null) Dock.standArt(m).let { it.cx to it.cy } else (m.l + 60f) to m.cy }

    // ---- touches (dp, the window's coordinates) ----

    protected fun ev(action: Int, down: Long, x: Float, y: Float) = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x * d, y * d, 0)

    protected fun tap(x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x, y))
        Frames.run(48)
        act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, x, y))
        settle(700)
    }

    protected fun drag(x0: Float, y0: Float, x1: Float, y1: Float, steps: Int = 12, settleMs: Long = 800) {
        val v = act.window.decorView
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x0, y0))
        for (i in 1..steps) {
            Frames.run(16)
            v.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t, x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps))
        }
        Frames.run(16)
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, x1, y1))
        settle(settleMs)
    }

    /** A finger put down on ([x0], [y0]) and moved to ([x1], [y1]), still down; returns its down time for [cancel]. */
    protected fun press(x0: Float, y0: Float, x1: Float, y1: Float, steps: Int = 12): Long {
        val v = act.window.decorView
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x0, y0))
        for (i in 1..steps) {
            Frames.run(16)
            v.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t, x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps))
        }
        Frames.run(16)
        return t
    }

    /** The finger [press]ed at [t] taken away, not lifted (ACTION_CANCEL: the system's home / recents swipe took it). */
    protected fun cancel(t: Long, x: Float, y: Float, settleMs: Long = 800) {
        act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_CANCEL, t, x, y))
        settle(settleMs)
    }

    protected fun back() { act.onBackPressedDispatcher.onBackPressed(); settle(700) }

    /** A finger held still on ([x], [y]) for [ms], then lifted (a long press). */
    protected fun hold(x: Float, y: Float, ms: Long = 800) {
        val t = SystemClock.uptimeMillis()
        act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x, y))
        var left = ms
        // (the long press's timeout runs on the wall clock under Robolectric: hold for real too)
        while (left > 0) { Frames.run(16); Thread.sleep(16); left -= 16 }
        act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, x, y))
        settle(900)
    }


    protected fun settle(ms: Long = 700) {
        // the app's own threads (pictures, lyrics) a moment, then the frames; each step also measures and lays out
        // (as the device's next frame would) so a new window size is composed at once
        repeat((ms / 100).toInt().coerceAtLeast(1)) {
            Thread.sleep(5); Frames.run(100)
            if (::act.isInitialized) root(act.window.decorView)?.measureAndLayoutForTest()
        }
    }

    /** Puts the player at rest in the given state at once (to start a check from a known place). */
    protected fun at(open: Float, expand: Float = 0f, lyrics: Float = 0f, sheet: Float = 0f) {
        kotlinx.coroutines.runBlocking {
            motion.open.snapTo(open); motion.expand.snapTo(expand); motion.lyrics.snapTo(lyrics); motion.sheet.snapTo(sheet)
        }
        settle(500)
    }

    // ---- what is on screen ----

    protected fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    protected fun nodes(): List<SemanticsNode> {
        val out = ArrayList<SemanticsNode>()
        // (only what is placed, as TalkBack reads it: the queue made ahead is composed but not on the screen, and this raw
        // tree still lists its rows where they last stood; nor what is under a node that says nothing of what is in it, as
        // the page kept made under the one shown)
        fun walk(n: SemanticsNode) { if (!n.layoutInfo.isPlaced) return; out += n; if (!n.config.isClearingSemantics) n.children.forEach(::walk) }
        root(act.window.decorView)?.let { it.measureAndLayoutForTest(); it.updateSemanticsForTest(); walk(it.semanticsOwner.unmergedRootSemanticsNode) }
        return out
    }

    private fun texts(n: SemanticsNode): List<String> =
        (n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()) + (n.config.getOrNull(SemanticsProperties.ContentDescription) ?: emptyList())

    /** Where text [s] is drawn (its centre, dp): the topmost match inside the window. */
    protected fun textAt(s: String): Pair<Float, Float>? = nodes().lastOrNull { n ->
        val b = n.boundsInRoot
        texts(n).any { it == s || (s.length > 8 && it.endsWith(s)) } && b.width > 0f && b.center.x in 0f..(w * d) && b.center.y in 0f..(h * d)
    }?.let { n -> (n.boundsInRoot.center.x / d) to (n.boundsInRoot.center.y / d) }

    /** Where exactly text [s] is drawn inside [box] (dp), or null. */
    protected fun textIn(s: String, box: LBox): Pair<Float, Float>? = nodes().lastOrNull { n ->
        val c = n.boundsInRoot.center
        texts(n).any { it == s } && n.boundsInRoot.width > 0f && c.x / d in box.l..box.r && c.y / d in box.t..box.b
    }?.let { n -> (n.boundsInRoot.center.x / d) to (n.boundsInRoot.center.y / d) }

    /** How tall the text node matching [re] inside [box] is laid (dp) and its centre's y, or null. */
    protected fun lineIn(re: Regex, box: LBox): Pair<Float, Float>? = nodes().lastOrNull { n ->
        val c = n.boundsInRoot.center
        texts(n).any { re.matches(it) } && n.boundsInRoot.width > 0f && c.x / d in box.l..box.r && c.y / d in box.t..box.b
    }?.let { n -> (n.boundsInRoot.height / d) to (n.boundsInRoot.center.y / d) }

    protected fun allTexts(): String = nodes().flatMap { texts(it) }.distinct().joinToString(",").take(300)

    protected fun shot(): Bitmap {
        val v = act.window.decorView
        val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        return bmp
    }

    /** The window [b] drawn [scale] times its size about its middle, over black. */
    protected fun shrunk(b: Bitmap, scale: Float): Bitmap {
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(0xFF000000.toInt())
        c.scale(scale, scale, b.width / 2f, b.height / 2f)
        c.drawBitmap(b, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }

    /** Brightness 0..255 of the brightest pixel in a small square around ([x], [y]) dp. */
    protected fun bright(b: Bitmap, x: Float, y: Float, r: Float = 3f): Int {
        var best = 0
        var yy = y - r
        while (yy <= y + r) {
            var xx = x - r
            while (xx <= x + r) {
                val px = (xx * d).toInt().coerceIn(0, b.width - 1); val py = (yy * d).toInt().coerceIn(0, b.height - 1)
                val c = b.getPixel(px, py)
                best = maxOf(best, ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3)
                xx += 1f
            }
            yy += 1f
        }
        return best
    }

    /** Brightest less darkest pixel (0..255) in a square around ([x], [y]) dp: a mark there stands out by this much. */
    protected fun contrast(b: Bitmap, x: Float, y: Float, r: Float): Int {
        var hi = 0; var lo = 255
        var yy = y - r
        while (yy <= y + r) {
            var xx = x - r
            while (xx <= x + r) {
                val c = b.getPixel((xx * d).toInt().coerceIn(0, b.width - 1), (yy * d).toInt().coerceIn(0, b.height - 1))
                val v = ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3
                hi = maxOf(hi, v); lo = minOf(lo, v)
                xx += 1f
            }
            yy += 1f
        }
        return hi - lo
    }

    /** Mean colour difference (0..255) between two shots over [box] dp. */
    protected fun diff(a: Bitmap, b: Bitmap, box: LBox): Float {
        var sum = 0L; var n = 0
        var y = box.t
        while (y < box.b) {
            var x = box.l
            while (x < box.r) {
                val px = (x * d).toInt().coerceIn(0, a.width - 1); val py = (y * d).toInt().coerceIn(0, a.height - 1)
                val p = a.getPixel(px, py); val q = b.getPixel(px, py)
                sum += kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) + kotlin.math.abs((p and 255) - (q and 255))
                n++
                x += 2f
            }
            y += 2f
        }
        return if (n == 0) 0f else sum / (3f * n)
    }

    // ---- results ----

    protected fun check(id: String, what: String, ok: Boolean, detail: String = "") {
        val win = "${w.toInt()}x${h.toInt()} ${kind()}"
        rows += listOf(id, what, win, if (ok) "PASS" else "FAIL", detail.replace('\t', ' ').replace('\n', ' '))
        frames += "${if (ok) "✓" else "✗"} $id ${w.toInt()}x${h.toInt()}" to shot()
    }

    protected fun finish() {
        val dir = File("build/outputs/behaviour").apply { mkdirs() }
        File(dir, "$device.tsv").writeText(rows.joinToString("\n") { it.joinToString("\t") } + "\n")
        // a contact sheet: every check's frame, labelled, 6 a row
        val tw = 220
        val cols = 6
        fun hOf(b: Bitmap) = (b.height * (tw - 4) / b.width.toFloat()).toInt()
        val rowsH = frames.chunked(cols).map { r -> r.maxOf { hOf(it.second) } + 24 }
        val sheet = Bitmap.createBitmap(tw * cols, rowsH.sum(), Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        c.drawColor(0xFF202024.toInt())
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f; color = 0xFFFFFFFF.toInt() }
        var y = 0
        frames.chunked(cols).forEachIndexed { ri, r ->
            r.forEachIndexed { i, (name, b) ->
                val x = i * tw
                c.drawBitmap(Bitmap.createScaledBitmap(b, tw - 4, hOf(b), true), x + 2f, y + 20f, null)
                label.color = if (name.startsWith("✓")) 0xFF9CF0A0.toInt() else 0xFFFF8080.toInt()
                c.drawText(name, x + 4f, y + 15f, label)
            }
            y += rowsH[ri]
        }
        File(dir, "${device}_frames.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        allFailed += rows.filter { it[3] == "FAIL" }.map { "$device | " + it.joinToString(" | ") }
        rows.clear(); frames.clear()
    }

    protected fun done() {
        if (rows.isNotEmpty()) finish()
        assertTrue("failed checks:\n" + allFailed.joinToString("\n"), allFailed.isEmpty())
    }

    // ---- the checks ----

    /** The pages: a tab tap changes the page; Home scrolls; on a phone-wide window scrolling folds the bar. */
    protected fun pageChecks() {
        val m = app.browse
        if (kind().split) at(1f) else at(0f)
        val slots = m.nav.places.value.size + 1
        val g = bar()
        val search = if (m.nav.searchLeft.value) 0 else slots - 1
        val rows = columnAt(TAG_COLUMN_PLACE).map { it.cx to it.cy }
        val (sx, sy) = if (hasColumn()) searchAt(g).let { it.cx to it.cy } else tabAt(g, search, slots)
        // (0.0.7 feedback 11: the search tab turns the pill into the search field, so B1 goes to the second tab and back;
        // search is B8)
        val second = com.oneuibook.siren.next.browse.NavTabs.tabOf(m.nav.places.value[1])
        val (ex, ey) = rows.getOrNull(1) ?: tabAt(g, if (search == 0) 2 else 1, slots)
        tap(ex, ey)
        check("B1", "탭 누르면 페이지 바뀜 (두번째 탭)", m.tab == second, "tab=${m.tab} want=$second")
        val (hx, hy) = rows.getOrNull(0) ?: tabAt(g, if (search == 0) 1 else 0, slots)
        tap(hx, hy)
        check("B1", "탭 누르면 페이지 바뀜 (홈)", m.tab == Tab.HOME, "tab=${m.tab}")
        // B7 (0.0.7 feedback 10, "하단바 터치시 강조 이동하는 애니메이션"): the chosen tab's capsule slides from Home to
        // the second tab over several frames (it was drawn on the new tab at once)
        // (the library's column, 12-27, has no capsule: the row of the page that is open is marked)
        if (hasColumn()) {
            fun marked() = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_COLUMN_PLACE }.map { it.config.getOrNull(SemanticsProperties.Selected) == true }.withIndex().filter { it.value }.map { it.index }
            val home = marked()
            tap(ex, ey); settle(300)
            check("B7", "보관함 열: 누른 줄에 표시가 옮겨 감", home == listOf(0) && marked() == listOf(1), "home=$home then=${marked()}")
            tap(hx, hy)
        } else run {
            settle(300); shot().recycle()
            val from = Dock.drawnLens
            val t = SystemClock.uptimeMillis()
            act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, ex, ey))
            Frames.run(48)
            act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, ex, ey))
            val seen = ArrayList<Float>()
            repeat(30) { Frames.run(16); root(act.window.decorView)?.measureAndLayoutForTest(); shot().recycle(); seen += Dock.drawnLens }
            settle(600); shot().recycle()
            val to = Dock.drawnLens
            val between = seen.count { !it.isNaN() && kotlin.math.abs(it - from) > 2f && kotlin.math.abs(it - to) > 2f }
            check("B7", "탭을 누르면 강조 캡슐이 새 탭으로 미끄러져 감", m.tab == second && kotlin.math.abs(to - (if (g.stand != null) ey else ex)) <= 2f && between >= 3,
                "from=$from to=$to tab x=$ex y=$ey between=$between tab=${m.tab} seen=${seen.take(8).map { it.toInt() }}")
            tap(hx, hy)
        }
        // B8 (0.0.7 feedback 11, "검색탭에 검색창이 없음"): the search tab turns the tab pill into the search field (old
        // Dock search mode), focused; what is typed is the search page's query; ✕ at the pill's end empties it and goes
        // back to the tab search was opened from
        run {
            tap(sx, sy); settle(600)
            fun field() = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == Dock.TAG_SEARCH_FIELD }
            val f0 = field()
            val focused = f0?.config?.getOrNull(SemanticsProperties.Focused) == true
            val inPill = f0 != null && searchAt(bar()).let { p -> f0.boundsInRoot.center.y / d in p.t..p.b && f0.boundsInRoot.left / d >= p.l }
            f0?.config?.getOrNull(androidx.compose.ui.semantics.SemanticsActions.SetText)?.action?.invoke(androidx.compose.ui.text.AnnotatedString("blue"))
            settle(300)
            val typed = m.search.text
            val p = searchAt(bar())
            // (search field plan, 12-23: ✕ takes only the letters away; on the empty field it goes back)
            tap(p.r - 20f, p.cy); settle(600)
            val cleared = m.search.text.isEmpty() && m.tab == Tab.SEARCH && field()?.config?.getOrNull(SemanticsProperties.Focused) == true
            tap(p.r - 20f, p.cy); settle(600)
            check("B8", "검색 탭: 하단바가 검색창으로 바뀌고 입력이 검색어가 됨, ✕로 비우고 한 번 더 ✕로 원래 탭으로",
                f0 != null && focused && inPill && typed == "blue" && cleared && m.tab == Tab.HOME && (if (hasColumn()) field()?.config?.getOrNull(SemanticsProperties.Focused) != true else field() == null),
                "field=${f0?.boundsInRoot} focused=$focused inPill=$inPill typed=$typed cleared=$cleared tab=${m.tab} after=${m.search.text}")
        }
        m.go("home"); settle(1500)
        val av = textAt("account")
        if (av == null) check("A1", "홈 프로필 사진 보임", false, allTexts())
        else {
            tap(av.first, av.second)
            check("A1", "프로필 누르면 계정 창 열림", m.accountOpen, "accountOpen=${m.accountOpen}")
            val st = textAt(app.getString(com.oneuibook.siren.next.R.string.tab_settings))
            if (st != null) tap(st.first, st.second)
            check("A2", "계정 창의 설정 누르면 설정 열림", !m.accountOpen && m.stack().lastOrNull() is Route.Settings, "route=${m.stack().lastOrNull()}")
            back()
            check("A3", "뒤로가기로 설정 닫힘", m.stack().lastOrNull() !is Route.Settings, "route=${m.stack().lastOrNull()}")
        }
        // B6 (b32, user "화면 전환될때마다 홈화면 1프레임씩 뜸"): three frames into a Back the page that leaves is still
        // itself (its title is drawn) and home is there once, coming in; the leaving page had turned into a second home
        run {
            val al = Items.of(JSONArray().put(JSONObject(f.answers.getValue("/albums/al_t1")().body))).first()
            m.select(Tab.HOME); m.open(Route.Detail(al)); settle(1500)
            val had = nodes().count { n -> texts(n).any { it == al.title } }
            act.onBackPressedDispatcher.onBackPressed()
            // (each of the first six frames: the leaving page's title as often as before, home only once)
            var still = Int.MAX_VALUE; var homes = 0
            repeat(6) {
                Frames.run(16)
                val ns = nodes()
                still = minOf(still, ns.count { n -> texts(n).any { it == al.title } })
                homes = maxOf(homes, ns.count { n -> texts(n).any { it == "account" } })
            }
            check("B6", "뒤로 갈 때 사라지는 페이지가 끝까지 자기 모습 (홈이 먼저 뜨지 않음)", had >= 2 && still >= had && homes <= 1 && m.stack().isEmpty(),
                "title before=$had during=$still homes=$homes stack=${m.stack().size}")
            settle(700)
        }
        m.go("home"); settle(800)
        val before = shot()
        val probe = listOf("Today's picks", "New music for you", "Your top artists", "Recently and most played").firstNotNullOfOrNull { s -> textAt(s)?.let { s to it } }
        val px = (lay().pages?.w ?: w) / 2f
        drag(px, h * 0.6f, px, h * 0.25f, steps = 14)
        val after = probe?.let { textAt(it.first) }
        val moved = probe != null && (after == null || after.second < probe.second.second - 40f)
        check("B2", "홈 목록이 스크롤됨", moved, "probe=${probe?.first} ${probe?.second?.second} → ${after?.second}")
        if (w < Dock.ROW_MIN_W && !Classic.tabletDock(w, h)) {
            val g2 = bar()
            val tab2 = tabAt(g2, 1, slots)
            val changed = diff(before, shot(), LBox(tab2.first - 20f, g2.pill.t + 8f, tab2.first + 20f, g2.pill.b - 8f))
            check("B3", "스크롤하면 하단바 접힘", changed > 12f, "tab area change $changed")
            val places = app.browse.nav.places.value.size + 1
            val gf = Dock.geometry(w, h, insetBottom, false, places, 1f, 1f, w)
            gf.mini?.let { mm -> tap(mm.l + 40f, mm.cy) }
            check("B3", "접힌 바의 음악 바 누르면 플레이어 열림", motion.open.value >= 0.99f, "open=${motion.open.value}")
            at(0f)
            drag(px, h * 0.3f, px, h * 0.7f, steps = 14)
            val back = diff(before, shot(), LBox(tab2.first - 20f, g2.pill.t + 8f, tab2.first + 20f, g2.pill.b - 8f))
            check("B3", "위로 스크롤하면 하단바 다시 펼침", back < changed / 2f, "tab area change $back")
        }
    }

    /** Playing from a list: a tap on a song in an album sends a play and shows it playing. */
    protected fun playFromList() {
        if (kind().split) at(1f) else at(0f)
        val m = app.browse
        val al = Items.of(JSONArray().put(JSONObject(f.answers.getValue("/albums/al_t1")().body))).first()
        m.select(Tab.HOME); m.open(Route.Detail(al)); settle(1500)
        f.sent.clear()
        val px = (lay().pages?.w ?: w) / 2f
        // (the list is moved once first, which also folds the bottom bar away: on a tall narrow screen the row sits
        // under the open bar before it)
        // (the bar standing at the right covers none of the page's foot: only the navigation inset is kept clear of)
        val clear = if (bar().stand != null) h - insetBottom - 10f else h - 120f
        drag(px, h * 0.7f, px, h * 0.3f); settle(600)
        var at = textAt("Shooting Star")?.takeIf { it.second < clear }
        var tries = 0
        // (b83 album page: the cover runs across the top, so the row is further down, kept clear of the bottom bar; the list is let come to rest
        // before the row is read, so the tap lands where the row is)
        while (at == null && tries++ < 4) { drag(px, h * 0.7f, px, h * 0.3f); settle(600); at = textAt("Shooting Star")?.takeIf { it.second < clear } }
        if (at == null) { check("B4", "목록에서 곡 누르면 재생", false, "song row not on screen: ${allTexts()}"); m.back(); settle(400); unfoldBar(); return }
        tap(at.first, at.second)
        val sent = f.sent.filter { it.startsWith("PUT /me/player/play") }
        check("B4", "목록에서 곡 누르면 재생 요청", sent.isNotEmpty(), sent.joinToString().take(120) + " at=$at tries=$tries clear=$clear")
        m.back(); settle(400)
        unfoldBar()
    }

    /** Scrolls the page back to its top, which unfolds the bottom bar (phone-wide windows). */
    protected fun unfoldBar() {
        val px = (lay().pages?.w ?: w) / 2f
        repeat(2) { drag(px, h * 0.3f, px, h * 0.75f) }
    }

    /** The music bar and the player on a window where the player covers the pages (phone, cover screens, upright single). */
    protected fun playerChecks() {
        at(0f)
        val g = bar(w)
        val mini = g.mini
        if (mini == null) { check("P1", "하단 음악 바 보임", false, "no music bar"); return }
        val (mx, my) = onMusic(g)!!
        tap(mx, my)
        check("P1", "음악 바 누르면 플레이어 열림", motion.open.value >= 0.99f, "open=${motion.open.value}")
        val c = lay().cover
        drag(c.cx, c.t + 40f, c.cx, c.t + 40f + h * 0.45f)
        check("P2", "플레이어 아래로 끌면 닫힘", motion.open.value <= 0.01f, "open=${motion.open.value}")
        f.sent.clear()
        if (g.stand != null) {
            // (the standing bar is at the edge the system's Back swipe starts from: a swipe along it does nothing)
            drag(mx, my, mx + 160f, my, steps = 8)
            check("P3", "세운 바는 옆으로 밀어도 곡이 안 넘어가고 플레이어도 안 열림", f.sent.none { "/me/player/" in it } && motion.open.value <= 0.01f, f.sent.joinToString().take(120))
        } else {
            drag(mini.cx + 80f, mini.cy, mini.cx - 80f, mini.cy, steps = 8)
            check("P3", "음악 바 왼쪽으로 밀면 다음 곡", f.sent.any { it.startsWith("POST /me/player/next") }, f.sent.joinToString().take(120))
        }
        drag(if (g.stand != null) mx else mini.cx, if (g.stand != null) my else mini.cy, if (g.stand != null) mx else mini.cx, (if (g.stand != null) my else mini.cy) - 120f, steps = 8)
        check("P4", "음악 바 위로 밀면 플레이어 열림", motion.open.value >= 0.99f, "open=${motion.open.value}")
        commonPlayerChecks()
        // P11 (0.0.7 feedback 16, "커버 가로에서 하단바 눌렀는데 가사 전체 종료가 아니라 탐색으로 가짐"): a phone-sized
        // window on its side with the lyrics open: a tap on the card folded under the cover closes the lyrics, back to the
        // player; the pages' tabs under the player get nothing
        if (kind() == WindowKind.PHONE_SIDE) {
            at(1f, lyrics = 1f)
            val tab0 = app.browse.tab
            val card = lay().plateau
            tap(card.l + minOf(40f, card.w * 0.2f), card.cy)
            settle(900)
            check("P11", "가로 폰: 가사 열린 채 접힌 카드 누르면 가사 닫히고 플레이어로 (탭 이동 없음)",
                motion.lyrics.value <= 0.01f && motion.open.value >= 0.99f && app.browse.tab == tab0,
                "lyrics=${motion.lyrics.value} open=${motion.open.value} tab $tab0 → ${app.browse.tab} card=$card fold=${lay().plateauFold}")
        }
        at(1f)
        back()
        check("P9", "뒤로가기로 플레이어 닫힘", motion.open.value <= 0.01f, "open=${motion.open.value}")
    }

    /** What every open player does: ⏯, lyrics in and out, the queue (phone), Back order. */
    protected fun commonPlayerChecks() {
        at(1f, if (kind().split) 1f else 0f)
        val was = app.store.value.playback.playing
        val play = textAt(app.getString(if (was) com.oneuibook.siren.next.R.string.a11y_pause else com.oneuibook.siren.next.R.string.a11y_play))
        if (play == null) check("P5", "⏯ 버튼", false, "button not found")
        else {
            f.sent.clear()
            val felt = java.util.Collections.synchronizedList(ArrayList<Haptics.Kind>())
            Haptics.trace = { felt += it }
            tap(play.first, play.second)
            Haptics.trace = null
            check("P5", "⏯ 누르면 일시정지/재생", app.store.value.playback.playing != was, f.sent.joinToString().take(100))
            // (BitChord study 12-12: a short haptic for the press, by its meaning)
            check("P5H", "⏯ 누르면 짧은 햅틱 (재생/일시정지)", felt.toList() == listOf(Haptics.Kind.PLAY), "haptics=$felt")
        }
        // P9 (Ally QA 12-06): repeat names the mode it went to in a short toast, as old repeatBtn did (Next showed none)
        textAt(app.getString(com.oneuibook.siren.next.R.string.a11y_repeat))?.let { rp ->
            val before = app.store.value.repeat
            org.robolectric.shadows.ShadowToast.reset()
            tap(rp.first, rp.second)
            val to = app.store.value.repeat
            val want = app.getString(when (to) {
                com.oneuibook.siren.next.state.RepeatMode.ONE -> com.oneuibook.siren.next.R.string.repeat_one
                com.oneuibook.siren.next.state.RepeatMode.ALL -> com.oneuibook.siren.next.R.string.repeat_all
                else -> com.oneuibook.siren.next.R.string.repeat_off
            })
            check("P9", "반복 버튼을 누르면 바뀐 모드를 토스트로 알림", to != before && org.robolectric.shadows.ShadowToast.getTextOfLatestToast() == want,
                "before=$before to=$to toast=${org.robolectric.shadows.ShadowToast.getTextOfLatestToast()}")
        } ?: check("P9", "반복 버튼", false, "button not found")
        val pv = lay().preview
        if (pv.h > 1f) {
            // L2 (b27, user "가사 누를때 뒤에 이상한거 뭔데": the cover jumped and the preview stayed behind the lyrics):
            // frame by frame, the cover moves in small steps, the preview is gone by a third of the way, and the page
            // shows only from halfway (old lyricsFade)
            val c0 = lay().cover
            val t = SystemClock.uptimeMillis()
            act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, pv.cx, pv.cy))
            Frames.run(48)
            act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, pv.cx, pv.cy))
            val seen = ArrayList<Triple<Float, LBox, String>>()
            for (i in 0 until 50) {
                Frames.run(16)
                val n = nodes()
                val tags = n.mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
                seen += Triple(motion.lyrics.value, lay().cover, (if (TAG_PREVIEW in tags) "p" else "") + (if (TAG_PAGE in tags) "L" else ""))
                if (motion.lyrics.value >= 0.999f) break
            }
            val c1 = lay().cover
            val path = maxOf(1f, kotlin.math.abs(c1.l - c0.l) + kotlin.math.abs(c1.t - c0.t) + kotlin.math.abs(c1.w - c0.w))
            var prev = c0
            var jump = 0f
            for (f in seen) { jump = maxOf(jump, (kotlin.math.abs(f.second.l - prev.l) + kotlin.math.abs(f.second.t - prev.t) + kotlin.math.abs(f.second.w - prev.w)) / path); prev = f.second }
            val ghost = seen.filter { (it.first >= 0.3f && 'p' in it.third) || (it.first < 0.5f && 'L' in it.third) }
            check("L2", "가사 열 때 커버가 끊김 없이 이동, 미리보기 잔상·가사 겹침 없음", (path <= 1f || jump <= 0.18f) && ghost.isEmpty() && seen.size >= 8,
                "frames=${seen.size} jump=${"%.2f".format(jump)} ghost=" + ghost.joinToString(" ") { "${"%.2f".format(it.first)}${it.third}" })
            settle(300)
            check("P6", "가사 미리보기 누르면 가사 열림", motion.lyrics.value >= 0.99f, "lyrics=${motion.lyrics.value}")
            back()
            check("P6", "뒤로가기로 가사 닫힘", motion.lyrics.value <= 0.01f, "lyrics=${motion.lyrics.value}")
        } else check("P6", "가사 미리보기 보임", false, "no preview box")
        val strip = lay().strip
        if (lay().stripAlpha > 0.5f && strip.h > 1f) {
            tap(strip.l + 40f, strip.cy)
            check("P7", "재생 중 줄 누르면 대기열 열림", motion.sheet.value >= 0.99f, "sheet=${motion.sheet.value}")
            back()
            check("P7", "뒤로가기로 대기열 닫힘", motion.sheet.value <= 0.01f, "sheet=${motion.sheet.value}")
        }
        queueChecks()
        // L1 (b27, user "삼점메뉴도 사라졌다 나타나게"): one ⋮, seen at every step of the lyrics opening and of the
        // split's widening with the lyrics open; it never fades out and back
        run {
            val steps = mutableListOf(0f to 0f, 0.3f to 0f, 0.6f to 0f, 1f to 0f)
            if (kind().split) steps += listOf(1f to 0.25f, 1f to 0.5f, 1f to 0.75f, 1f to 1f)
            val seen = steps.map { (l, e) ->
                at(1f, e, l)
                val m = lay().more
                // (seen = the dots stand out from what is around them: white, or the plateau's dark ink in the light
                // theme, old applyInk, diff item 7)
                Triple("l$l/e$e", lay().moreAlpha, contrast(shot(), m.cx, m.cy, 6f))
            }
            check("L1", "가사 열 때·전체화면으로 넓힐 때 ⋮ 계속 보임", seen.all { it.second >= 0.99f && it.third > 70 },
                seen.joinToString(" ") { "${it.first}:${"%.2f".format(it.second)}/${it.third}" })
            at(1f, if (kind().split) 1f else 0f)
        }
        // L3 (b30, user "가사창 계속 재생창 위 버튼 전부 겹쳐짐", diff item 24): the queue opened from the lyrics' ☰ takes the
        // lyrics' place (old setPanel(2)); no lyrics line and no lyrics button stays under it; back brings the lyrics again
        run {
            at(1f, if (kind().split) 1f else 0f, 1f)
            val aa = textAt("Aa")
            if (aa == null) { check("L3", "가사 화면 ☰ 보임", false, allTexts()); return@run }
            tap(aa.first - 38f, aa.second)
            settle(600)
            val tags = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
            // (user 12-23: on the tablet's full window the queue opens beside the lyrics, 1:1:1; T8 has the rest)
            val two = motion.panes
            if (two) {
                check("L3", "태블릿 전체 화면: 가사에서 ☰ 누르면 대기열이 가사 옆에", motion.second == Panel.QUEUE && motion.lyrics.value >= 0.99f && TAG_PAGE in tags && textAt("Aa") != null,
                    "second=${motion.second} lyrics=${motion.lyrics.value} tags=$tags")
                motion.dropSecond()
                at(1f, 1f, 1f)
            } else check("L3", "가사에서 ☰ 누르면 대기열이 가사 자리를 대신함 (가사·버튼 안 겹침)",
                motion.sheet.value >= 0.99f && TAG_PAGE !in tags && textAt("Aa") == null, "sheet=${motion.sheet.value} tags=$tags")
            if (!two) { back(); settle(600) }
            // (two columns, old `wide`: the queue took the lyrics' place for good, setPanel(2), and Back closes it to the
            // player; one column, old fullBleed: back to the page under it, the lyrics. Ally QA 12-06: Next went back to
            // the lyrics on two columns too)
            val beside = motion.onePane
            if (two) {}
            else if (beside) check("L3", "두 칸: 가사에서 연 대기열을 뒤로가기로 닫으면 재생 화면으로 (0.20.0과 같음)",
                motion.sheet.value <= 0.01f && motion.lyrics.value <= 0.01f, "sheet=${motion.sheet.value} lyrics=${motion.lyrics.value}")
            else check("L3", "뒤로가기로 대기열 닫히고 가사 다시 보임", motion.sheet.value <= 0.01f && motion.lyrics.value >= 0.99f &&
                TAG_PAGE in nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }, "sheet=${motion.sheet.value} lyrics=${motion.lyrics.value}")
            if (beside) at(1f, if (kind().split) 1f else 0f, 1f)
            // L6 (Ally QA 12-06, a phone on its side with the lyrics open): the folded card is the old music bar (FoldBar): a
            // dark face from the cover in either theme and white writing; Next had the plateau's light face and dark ink.
            if (lay().plateauFold >= 0.99f) {
                val c = lay().plateau
                val b = shot()
                val face = bright(b, c.l + c.w * 0.62f, c.t + 7f)
                val title = textAt(app.store.value.track?.title.orEmpty())
                check("L6", "폰 가로 가사: 접힌 플래토가 어두운 재생바 모양 (0.20.0과 같음)", face < 150 && title != null && kotlin.math.abs(title.second - (c.cy - 7.3f)) <= 3f,
                    "face=$face title=$title card=$c")
            }
            // L7 (Ally QA 12-06, a phone on its side, a cover of plain blocks): right of the cover its mirror runs on for a
            // twentieth of its width and melts out there, the right column the background alone (old drawLandBleed +
            // edgeFade). Next had the side mirror over the whole right column: darker than old, the cover's shapes behind
            // the lyrics. Just past the melt the picture is no longer the cover's edge turned over.
            val s7 = lay()
            if (s7.plateauFold >= 0.99f) {
                val b = shot()
                val cv = s7.cover
                val out = cv.w * 0.05f + 3f
                var sum = 0L; var n = 0
                var y = cv.t + 8f
                while (y < s7.plateau.t - 8f) {
                    val p = b.getPixel(((cv.r + out) * d).toInt(), (y * d).toInt()); val q = b.getPixel(((cv.r - out) * d).toInt(), (y * d).toInt())
                    sum += kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) + kotlin.math.abs((p and 255) - (q and 255))
                    n++
                    y += 2f
                }
                val apart = if (n == 0) 0f else sum / (3f * n)
                check("L7", "폰 가로: 커버 반사가 커버 끝에서 녹아 사라지고 오른쪽 칸은 배경만 (0.20.0과 같음)",
                    kotlin.math.abs(s7.stageMelt - cv.w * 0.05f) < 0.5f && kotlin.math.abs((s7.stage?.r ?: 0f) - cv.r - s7.stageMelt) < 0.5f && apart > 25f,
                    "melt=${s7.stageMelt} stage=${s7.stage} cover=$cv apart=$apart")
            }
            // lines start under them
            val ly = lay()
            if (ly.lyrics.l >= ly.cover.r - 1f && ly.more.w > 1f) {
                val c = ly.chips; val m = ly.more
                // (Ally QA 12-06: the drawn buttons, not their row's box, on ⋮'s middle (they were 3dp under it); the lines
                // from just under them; 2.5.0 round Q2: on a short window (a phone on its side) too, not beside them)
                val aaNow = textAt("Aa")
                val short = ly.pane.h < 480f
                val from = m.cy + 17f
                // (0.0.8 b49 feedback 6: the row ends 8dp left of ⋮'s drawn dots; it ended at the panel's pad, ~45dp off)
                check("L4", "가로 가사: Aa·Sing이 ⋮ 줄 가운데에, ⋮ 점 8dp 앞에서 끝나고 가사는 그 아래부터 (폰 가로도)",
                    kotlin.math.abs((c.r - Layout.CHIP_END) - (Layout.dotsLeft(m) - Layout.DOTS_GAP)) < 0.5f && aaNow != null && kotlin.math.abs(aaNow.second - m.cy) < 1f && kotlin.math.abs(ly.lyrics.t - from) < 1f,
                    "chips=$c Aa=$aaNow more=$m lyrics=${ly.lyrics} short=$short")
            }
            at(1f, if (kind().split) 1f else 0f)
        }
        run {
            for (e in if (kind().split) listOf(0f, 1f) else listOf(0f)) {
                at(1f, e, 1f)
                val lo = lay()
                // L5 (diff items 26-28): one column, the old small plateau's height (the card's foot from 24dp over its bar's
                // line: phone 144, beside the pages 117), the buttons' foot 10dp over it, their right end the lines' inset + 1
                // in from the pane (old drawSing0; 33dp in the unfolded split, where the lines sit as in the full screen)
                // (b68 item 21: a wide tablet pane beside the pages shows the cover beside the lyrics, its card the one-column
                // pane's; only the one-column page has the cover in its header)
                if (lo.let { (it.form.kind == com.oneuibook.siren.next.layout.Classic.Form.BLEED || it.form.kind == com.oneuibook.siren.next.layout.Classic.Form.BLEED_SIDE) && it.cover.w <= Layout.THUMB + 0.5f }) {
                    val aa2 = textAt("Aa")
                    // (b67, user "축소 플래토 안하기로 했잖아": the whole card's height, as on the player)
                    val want = lo.form.h
                    // (0.0.7 feedback 14: the lines start 24dp in now; the buttons keep ending where the old lines' inset was)
                    val LL = com.oneuibook.siren.next.layout.LyricsLook
                    // (in the 폴드 울트라's split the lines sit as in the full screen, from the window's middle)
                    val oldL = if (kind() == WindowKind.FOLD_SPLIT && lo.pane.l > 1f) w / 2f + LL.FULL_CHIP_IN else lo.pane.l + LL.CHIP_PAD
                    val inset = maxOf(12f, oldL - lo.pane.l + 1f)
                    val sing = textAt("Sing")
                    val right = if (sing != null) null else aa2?.let { it.first + 15f }
                    check("L5", "가사 화면: 플래토는 플레이어와 같은 온전한 높이, 버튼 자리 0.20.0과 같음",
                        aa2 != null && kotlin.math.abs(lo.plateau.h - want) < 0.5f && kotlin.math.abs(aa2.second + 15f - (lo.plateau.t - 10f)) < 1.5f &&
                            (right == null || kotlin.math.abs(right - (lo.pane.r - inset)) < 1.5f) &&
                            // (the 폴드 울트라 split on its side, measured on the old app: Sing's right end 33dp in, lines 22sp;
                            // b32, the user's word: 28sp once the column is 400dp wide, LyricsLook.bigSp)
                            (kind() != WindowKind.FOLD_SPLIT || e > 0f || (kotlin.math.abs(inset - 33f) < 2f &&
                                lo.lyricsSp == com.oneuibook.siren.next.layout.LyricsLook.bigSp(w / 2f - 16f) && (w / 2f - 16f >= 400f || lo.lyricsSp <= 22.5f))),
                        "plateau.h=${lo.plateau.h} want=$want aa=$aa2 right=$right paneR=${lo.pane.r} inset=$inset sp=${lo.lyricsSp}")
                    // SP1 (user 12-27 "플레이어 걍 좀 더 아래로 붙이자 핸들 치우고"; until then the strip's top 20dp stayed): no
                    // strip, the plateau down at the foot, and a swipe up from where the handle stood raises the queue
                    val was = lay()
                    val from = was.queueFrom
                    if (from != null) drag(was.plateau.cx, from.t + 8f, was.plateau.cx, from.t - 220f)
                    settle(900)
                    val up = motion.sheet.value
                    check("SP1", "가사 화면: 재생 중 줄과 손잡이 없이 플래토가 아래에, 그 자리에서 위로 밀면 대기열",
                        up >= 0.99f && !motion.info && was.stripAlpha < 0.01f && was.strip.t >= was.pane.b - 1f,
                        "sheet=$up info=${motion.info} strip=${was.strip} a=${was.stripAlpha} plateau=${was.plateau} from=$from")
                    back(); settle(900)
                }
            }
            at(1f, if (kind().split) 1f else 0f)
        }
        if (kind() == WindowKind.FOLD_SPLIT) run {
            // L12 (0.0.9 feedback 3, "스플릿뷰에서는 가사 크기를 커버 값으로"): the cover screen's page size beside the
            // pages, the main screen's once the player has come to rest at the full window. Sizes set far apart (18 and
            // 48sp): the sung line's letters, the tallest run of bright rows in the lyrics, are less than 0.7 as tall in
            // the split as in the full window.
            val lp = app.browse.lyrics
            val was = lp.sp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.COVER_PAGE) to lp.sp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.MAIN_PAGE)
            lp.setSp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.COVER_PAGE, 18f); lp.setSp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.MAIN_PAGE, 48f)
            fun letters(name: String): Float {
                val b = shot()
                File(File("build/outputs/ui-screens").apply { mkdirs() }, "l12_${w.toInt()}x${h.toInt()}_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val v = lay().lyricsView ?: lay().lyrics
                val x0 = (v.l * d).toInt().coerceAtLeast(0); val x1 = (v.r * d).toInt().coerceAtMost(b.width)
                val y0 = (v.t * d).toInt().coerceAtLeast(0); val y1 = (v.b * d).toInt().coerceAtMost(b.height)
                fun sum(c: Int) = (c shr 16 and 255) + (c shr 8 and 255) + (c and 255)
                // the brightest letters in the lyrics (the sung line or its caption, whichever the light theme lights
                // more), and the tallest run of rows that have them
                var top = 0
                for (y in y0 until y1) for (x in x0 until x1 step 2) top = maxOf(top, sum(b.getPixel(x, y)))
                val thr = top * 0.92f
                var best = 0; var run = 0
                for (y in y0 until y1) {
                    var n = 0
                    for (x in x0 until x1 step 2) if (sum(b.getPixel(x, y)) >= thr) n++
                    if (n >= 2) { run++; best = maxOf(best, run) } else run = 0
                }
                return best / d
            }
            at(1f, 0f, 1f); settle(900)
            val split = letters("split")
            at(1f, 1f, 1f); settle(900)
            val full = letters("full")
            check("L12", "폴드 스플릿 가사는 커버 화면 크기, 전체 화면은 메인 크기", split > 4f && full > 4f && split < full * 0.7f, "split=${split}dp full=${full}dp box=${lay().lyrics} view=${lay().lyricsView}")
            lp.setSp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.COVER_PAGE, was.first); lp.setSp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.MAIN_PAGE, was.second)
            at(1f, 1f)
        }
        if (kind() == WindowKind.FOLD_SPLIT) run {
            // LT1 (b87, user 12-12 "업데이트하고 전환시 가사 리프레시?", recording: after split ↔ full with the lyrics open
            // the column went empty and the lines came back one by one ~0.4 s after the move): frame by frame through the
            // move and 0.8 s after it, both ways, the lyrics column keeps its lines drawn (the size still changes at rest,
            // L12: the cover screen's size in the split, the main screen's in the full window)
            val lp = app.browse.lyrics
            val was = lp.sp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.COVER_PAGE) to lp.sp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.MAIN_PAGE)
            lp.setSp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.COVER_PAGE, 22f); lp.setSp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.MAIN_PAGE, 30f)
            // the lyric letters in [box]: 4dp cells whose brightest and darkest pixels are [INK_EDGE] apart (letters dim over
            // a light background still count; the blurred background alone has no such edge)
            fun ink(b: Bitmap, box: LBox): Int {
                val x0 = (box.l * d).toInt().coerceIn(0, b.width - 1); val x1 = (box.r * d).toInt().coerceIn(x0 + 1, b.width)
                val y0 = (box.t * d).toInt().coerceIn(0, b.height - 1); val y1 = (box.b * d).toInt().coerceIn(y0 + 1, b.height)
                val px = IntArray((x1 - x0) * (y1 - y0)); b.getPixels(px, 0, x1 - x0, x0, y0, x1 - x0, y1 - y0)
                val cell = (4f * d).toInt().coerceAtLeast(2); var n = 0
                var cy = 0
                while (cy < y1 - y0) {
                    var cx = 0
                    while (cx < x1 - x0) {
                        var hi = 0; var lo = 255
                        for (yy in cy until minOf(cy + cell, y1 - y0)) for (xx in cx until minOf(cx + cell, x1 - x0)) {
                            val c = px[yy * (x1 - x0) + xx]; val v = ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3
                            if (v > hi) hi = v; if (v < lo) lo = v
                        }
                        if (hi - lo >= INK_EDGE) n++
                        cx += cell
                    }
                    cy += cell
                }
                return n
            }
            fun rested(): Int { var m = 0; repeat(12) { Thread.sleep(40); settle(200); m = maxOf(m, ink(shot(), lay().lyrics)) }; return m }
            for ((from, to) in listOf(0f to 1f, 1f to 0f)) {
                app.store.update { it.copy(playback = it.playback.copy(positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime())) }
                at(1f, from, 1f)
                val before = rested()
                motion.run(motion.expand, to)
                val seen = ArrayList<Pair<Float, Int>>()
                var after = 0
                for (i in 0 until 120) {
                    Thread.sleep(6); Frames.run(16)
                    val b = shot()
                    seen += motion.expand.value to ink(b, lay().lyrics)
                    if (System.getenv("LT1_DUMP") != null) File(File("build/outputs/ui-screens/lt1").apply { mkdirs() }, "${w.toInt()}_${if (to > from) "full" else "split"}_${"%03d".format(i)}.png").outputStream().use {
                        Bitmap.createScaledBitmap(b, b.width / 3, b.height / 3, true).compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    if (motion.expand.value == to && after++ >= 50) break
                }
                val rest = rested()
                val low = seen.minByOrNull { it.second }
                val floor = minOf(before, rest) / 2
                check("LT1", "가사 열고 스플릿 ↔ 전체화면: 이동 중과 끝난 뒤 가사 줄이 사라졌다 다시 그려지지 않음 (${if (to > from) "전체로" else "스플릿으로"})",
                    before > 20 && rest > 20 && low != null && low.second >= floor,
                    "before=$before rest=$rest low=${low?.second}@e=${low?.first} frames=${seen.size} ink=" + seen.joinToString(" ") { it.second.toString() })
            }
            lp.setSp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.COVER_PAGE, was.first); lp.setSp(com.oneuibook.siren.next.settings.LyricsPrefs.Size.MAIN_PAGE, was.second)
            app.store.update { it.copy(playback = it.playback.copy(positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime())) }
            at(1f, 1f)
        }
        run {
            // P10, S12 (b32 item 2, user 12-06 two recordings: pulling the music bar up, the pages narrowed with the pane on
            // every frame (the recent tiles resizing, a black gap beside the pages) and the bar just vanished; "재생바 →
            // 플레이어 변하는 전환"). Frame by frame while it opens: the player grows out of the music bar (its top edge
            // from the bar's, the page still drawn above it, never the whole window at once), the pages keep the window's
            // width, the recent tiles their size and place; once it is there the pages make room once and the tiles are
            // as wide as before on a fold's 5:5 split.
            app.browse.select(Tab.HOME); at(0f); settle(600)
            fun tiles() = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == com.oneuibook.siren.next.browse.TAG_RECENT }.map { it.boundsInRoot }
            val t0 = tiles()
            val before = shot()
            val rest = Layout.compute(spec(), com.oneuibook.siren.next.state.Progress(open = 1f), share()).pane
            val from = Dock.spot(spec()).bar
            motion.run(motion.open, 1f)
            var seen = 0; var pagesFull = true; var still = true; var above = 0f; var inside = 0f; var tops = true; var last = from.t + 1f
            // (b42: on a split the tiles and the account picture go to their new places with the player; where they
            // were on the last frame of the way, and how far through it that was)
            fun avatar() = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == com.oneuibook.siren.next.browse.TAG_AVATAR }?.boundsInRoot
            val a0 = avatar()
            var tLast = t0; var aLast = a0; var oLast = 0f; var sizes = true; var midMoved = 0f
            repeat(60) {
                if (motion.open.value >= 1f) return@repeat
                Frames.run(16)
                root(act.window.decorView)?.measureAndLayoutForTest()
                val o = motion.open.value
                if (o > 0f && o < 1f) {
                    seen++
                    val l = lay()
                    if (l.pages?.w != w) pagesFull = false
                    if (l.pane.t > last + 0.01f || l.pane.t > from.t + 0.5f || l.pane.b < from.b - 0.5f) tops = false
                    last = l.pane.t
                    val t = tiles()
                    if (t.size != t0.size || t.zip(t0).any { (a, b) -> kotlin.math.abs(a.width - b.width) > 0.5f || kotlin.math.abs(a.left - b.left) > 0.5f || kotlin.math.abs(a.top - b.top) > 0.5f }) still = false
                    if (t.size != t0.size || (kind() == WindowKind.FOLD_SPLIT && !columnLeaves() && t.zip(t0).any { (a, b) -> kotlin.math.abs(a.width - b.width) > 1f })) sizes = false
                    if (t.size == t0.size) { tLast = t; aLast = avatar(); oLast = o }
                    if (o in 0.3f..0.7f && t.size == t0.size) midMoved = maxOf(midMoved, t.zip(t0).maxOfOrNull { (a, b) -> kotlin.math.abs(a.left - b.left) + kotlin.math.abs(a.top - b.top) } ?: 0f)
                    if (o in 0.25f..0.7f && l.pane.t > 90f) {
                        val now = shot()
                        // (pictures of the way, to look at: build/outputs/ui-screens/grow_*.png)
                        File(File("build/outputs/ui-screens").apply { mkdirs() }, "grow_${kind().name.lowercase()}_${w.toInt()}_${"%02d".format((o * 100).toInt())}.png")
                            .outputStream().use { now.compress(Bitmap.CompressFormat.PNG, 100, it) }
                        // (3.15.0, user 12-23 "하단바 올리기": the page above it is the one from before, a little smaller about
                        // the middle, [UnderPlayer]; beside a split's pane it stays as it was)
                        val under = if (kind().split) before else shrunk(before, com.oneuibook.siren.next.UnderPlayer.scale(o))
                        above = maxOf(above, diff(under, now, LBox(rest.l + 24f, 40f, rest.r - 24f, l.pane.t - 14f)))
                        inside = maxOf(inside, diff(before, now, LBox(l.pane.l + 20f, l.pane.t + 20f, l.pane.r - 20f, minOf(l.pane.b, from.t) - 20f)))
                    }
                }
            }
            settle(900)
            // (b42: beside a split's pane the page above it is no longer the picture from before: its tiles and the rows
            // under them move with the player there, S12)
            check("P10", "재생바를 열면 플레이어가 재생바 자리에서 자라남 (위쪽은 열리는 동안 원래 화면이 가운데로 조금 작아진 것 그대로)",
                seen >= 5 && tops && (above < 6f || kind().split) && inside > 8f && motion.open.value >= 0.99f && lay().pane == rest,
                "frames=$seen tops=$tops above=$above inside=$inside open=${motion.open.value} bar=$from rest=$rest")
            if (kind().split) {
                val t1 = tiles()
                val across = t1.count { kotlin.math.abs(it.top - (t1.firstOrNull()?.top ?: 0f)) < 1f }
                // (beside a foldable's column the page is narrower, and its tiles, before the player comes: they widen with it, as a tablet's do)
                val sameW = t0.isNotEmpty() && t1.size == t0.size && (kind() != WindowKind.FOLD_SPLIT || columnLeaves() || (across == 2 && t1.zip(t0).all { (a, b) -> kotlin.math.abs(a.width - b.width) <= 1f }))
                // (b42, user "최근재생이 움직이는 애니메이션이 하단바 올라오고 나서 움직이는데 하단바 움직임에 맞춰서 움직이게" /
                // "계정 프로필 순간이동": the pages still keep the window's width on the way and the tiles their size, but
                // the tiles and the account picture now go to their new places WITH the player: half way they have left
                // their old ones, and on the last frame of the way they are where the narrower page then has them, but
                // for what was left of the way. They had stood still until the player was there (`still`), then jumped
                // and glided.)
                val a1 = avatar()
                val left = 1f - oLast
                fun far(a: androidx.compose.ui.geometry.Rect, b: androidx.compose.ui.geometry.Rect) = kotlin.math.abs(a.left - b.left) + kotlin.math.abs(a.top - b.top)
                val travel = t1.zip(t0).maxOfOrNull { (a, b) -> far(a, b) } ?: 0f
                val landT = t1.size == tLast.size && t1.zip(tLast).all { (a, b) -> far(a, b) <= travel * left + 3f }
                val aTravel = if (a0 != null && a1 != null) kotlin.math.abs(a1.left - a0.left) else 0f
                val landA = a0 != null && a1 != null && aLast != null && aTravel > 20f && kotlin.math.abs(a1.left - aLast!!.left) <= aTravel * left + 3f
                val withIt = travel < 1f || midMoved > 4f
                check("S12", "플레이어가 올라오는 동안 탐색 화면 폭·최근 타일 크기 그대로, 타일·프로필이 플레이어 움직임에 맞춰 제자리로 (다 올라온 뒤 튐 없음)",
                    seen >= 5 && pagesFull && sizes && sameW && withIt && landT && landA && (lay().pages?.w ?: w) < w - 1f,
                    "frames=$seen pagesFull=$pagesFull sizes=$sizes withIt=$withIt($midMoved of $travel) landT=$landT landA=$landA(${aLast?.left} → ${a1?.left}, from ${a0?.left}) at=$oLast tiles=${t0.size}/${t1.size} across=$across w0=${t0.firstOrNull()?.width} w1=${t1.firstOrNull()?.width} pages=${lay().pages}")
            }
            at(1f, if (kind().split) 1f else 0f)
        }
        run {
            // B83-13 (b83 item 13, user 12-12 "가사 아직 로딩 안될땐 눌러도 가사창으로 이동이 안됨"): while the lyrics are
            // looked for the preview's place says so and a tap opens the page, which says so too; the lines come in when
            // found, the page staying; none found, the page says so and offers linking lyrics yourself.
            val kept = app.lyrics.lyrics.value[track.id]
            at(1f, if (kind().split) 1f else 0f, 0f)
            app.lyrics.testShow(track.id, LyricsFor.Looking)
            settle(600)
            fun tags() = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
            val pre = lay().preview
            val word = pre.h > 1f && TAG_PREVIEW in tags()
            tap(pre.cx, pre.b - 10f)
            settle(800)
            val opened = motion.lyrics.targetValue > 0.5f && TAG_PAGE_WAIT in tags()
            if (kept != null) app.lyrics.testShow(track.id, kept)
            settle(1200)
            val lines = motion.lyrics.targetValue > 0.5f && TAG_PAGE in tags() && TAG_PAGE_WAIT !in tags()
            check("B83-13", "가사 찾는 중: 미리보기 자리를 누르면 가사창이 열리고, 찾으면 그대로 줄이 들어옴",
                word && opened && lines && kept is LyricsFor.Found, "preview=$pre word=$word opened=$opened lines=$lines kept=${kept?.javaClass?.simpleName}")
            app.lyrics.testShow(track.id, LyricsFor.None)
            settle(600)
            val none = TAG_PAGE_WAIT in tags() && TAG_LINK_LYRICS in tags()
            if (kept != null) app.lyrics.testShow(track.id, kept)
            settle(600)
            check("B83-13b", "가사 없음: 가사창에 '찾지 못했어요'와 직접 연결 버튼", none, "none=$none")
            at(1f, if (kind().split) 1f else 0f, 0f)
            settle(400)
        }
        run {
            // L8, L9 (b32 item 13, user "가사 애니메이션 직접 판거 너무 이상한데 걍 외부 라이브러리 써": the lines are the
            // Accompanist library's; it lays them out off the main thread, so the check waits for them): the page shows
            // its lines and a tap on one seeks to it; the preview over the plateau shows the sung line.
            fun marks(box: LBox): Int {
                val b = shot(); var best = 0
                var y = box.t + 10f
                while (y < box.b - 10f) { var x = box.l + 14f; while (x < box.r - 14f) { best = maxOf(best, contrast(b, x, y, 6f)); x += 12f }; y += 12f }
                return best
            }
            fun waitFor(box: () -> LBox): Int { var n = 0; var m = marks(box()); while (m < LINES_SHOW && n++ < 30) { Thread.sleep(40); settle(200); m = marks(box()) }; return m }
            // (the song's clock has run on through the checks before; back to the second line, so a line is sung)
            app.store.update { it.copy(playback = it.playback.copy(positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime())) }
            at(1f, 0f, 0f)
            val pre = lay().preview
            if (pre.h > 20f && TAG_PREVIEW in nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }) {
                val m = waitFor { lay().preview }
                check("L9", "플래토 위 미리보기에 지금 부르는 줄이 그려짐 (Accompanist)", m >= LINES_SHOW, "marks=$m preview=$pre")
            }
            at(1f, 0f, 1f)
            val box = lay().lyrics
            val m = waitFor { lay().lyrics }
            // (the lines come to rest first: the page scrolls the sung line to its place, wherever the song has got to
            // by now; then taps down the page until one falls on a line)
            settle(1500)
            f.sent.clear()
            var hit: String? = null
            var y = box.t + 16f
            while (hit == null && y < box.b - 16f) { tap(box.l + 60f, y); hit = f.sent.firstOrNull { "/me/player/seek" in it }; y += 22f }
            check("L8", "가사 화면: 가사 줄이 그려지고, 줄을 누르면 그 줄로 이동 (Accompanist)",
                m >= LINES_SHOW && hit != null && listOf(0, 8000, 12000, 16000).any { hit!!.endsWith("position_ms=$it") }, "marks=$m hit=$hit box=$box anchor=${lay().lyricsAnchor}")
            app.store.update { it.copy(playback = it.playback.copy(positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime())) }
            at(1f, if (kind().split) 1f else 0f)
        }
        run {
            // L13 (docs/LYRICS_CONTROLS_PLAN.md §4, user 12-07 "영상처럼 띄웠다가 가사만"; the plan calls it L8, taken): on
            // one column the small plateau and the buttons' row float over the lyrics and leave 3 s after opening (b68 item 3); the
            // lines are then drawn to the foot; a touch brings them back; paused they stay; a tap on a line still seeks
            // with them gone. Two columns: nothing hides.
            app.store.update { it.copy(playback = it.playback.copy(playing = true, positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime())) }
            at(1f, 0f, 1f)
            val one = lay().let { (it.form.kind == com.oneuibook.siren.next.layout.Classic.Form.BLEED || it.form.kind == com.oneuibook.siren.next.layout.Classic.Form.BLEED_SIDE) && it.cover.w <= Layout.THUMB + 0.5f }
            val shownAa = textAt("Aa") != null
            val pl0 = lay().plateau
            settle(3300)
            val goneAa = textAt("Aa") == null
            val face = TAG_FACE in nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
            val bottom = lay().pane.b - insetBottom - Layout.FLOAT
            val foot = lay().lyricsFoot
            if (!one) {
                check("L13", "두 칸 가사: 3초 지나도 플래토·Aa 그대로", shownAa && !goneAa && face && motion.controls.value >= 0f,
                    "aa=$shownAa/${!goneAa} face=$face kind=${kind()}")
            } else {
                // (2.5.0 round LB1, user 12-09: queue · Aa · Sing stay, moved down to the foot; the lines end over them)
                val chipsDown = lay().chips
                check("L13", "가사 화면: 3초 뒤 작은 플래토가 사라지고 Aa·Sing 줄은 맨 아래로, 가사는 그 위까지",
                    shownAa && !goneAa && !face && motion.controls.value <= 0.001f && foot != null && kotlin.math.abs(chipsDown.b - bottom) < 0.5f &&
                        kotlin.math.abs(foot - (chipsDown.t - 4f)) < 0.5f,
                    "aa=$shownAa→${!goneAa} face=$face controls=${motion.controls.value} foot=$foot chips=$chipsDown bottom=$bottom")
                // a tap on Aa with the controls gone: its menu opens, the plateau stays away
                val aa = textAt("Aa")
                if (aa != null) {
                    tap(aa.first, aa.second)
                    val menu = app.getString(com.oneuibook.siren.next.R.string.lyrics_sync_offset).let { off -> nodes().any { n -> texts(n).any { it.startsWith(off) } } }
                    check("L13", "가사 화면: 컨트롤이 숨은 상태에서 Aa를 누르면 메뉴만 열리고 플래토는 돌아오지 않음",
                        menu && motion.controls.value <= 0.001f && TAG_FACE !in nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) },
                        "menu=$menu controls=${motion.controls.value}")
                    if (menu) back()
                }
                // a tap where ⏯ was: nothing under it takes it, the controls come back
                val wasPlaying = app.store.value.playback.playing
                tap(pl0.cx, pl0.cy)
                check("L13", "가사 화면: 숨은 뒤 누르면 컨트롤이 돌아옴 (숨은 플래토 버튼은 안 눌림)",
                    textAt("Aa") != null && motion.controls.value >= 0.999f && app.store.value.playback.playing == wasPlaying,
                    "aa=${textAt("Aa")} controls=${motion.controls.value} playing $wasPlaying → ${app.store.value.playback.playing}")
                // (Ally QA b65, 3/3: a tap on a line with the controls gone brought them back AND seeked) a tap on the
                // lines with the controls gone only brings them back; with them shown, a tap on a line seeks (the lines
                // round the sung one, as L8 scans)
                f.sent.clear()
                val box = lay().lyrics
                var hiddenSeek: String? = null
                var hiddenBack = true
                for (dy in listOf(0f, 30f, 52f, 74f, -40f)) {
                    settle(5300)
                    if (motion.controls.value > 0.001f) { hiddenBack = false; break }
                    tap(box.l + 60f, box.t + lay().lyricsAnchor + dy)
                    hiddenSeek = hiddenSeek ?: f.sent.firstOrNull { "/me/player/seek" in it }
                    if (motion.controls.value < 0.999f) hiddenBack = false
                }
                check("L13", "가사 화면: 컨트롤이 숨은 상태에서 줄을 누르면 컨트롤만 돌아오고 이동하지 않음", hiddenSeek == null && hiddenBack,
                    "seek=$hiddenSeek back=$hiddenBack controls=${motion.controls.value}")
                f.sent.clear()
                var hit: String? = null
                for (dy in listOf(0f, 30f, 52f, 74f, 96f, 118f, 140f, -40f, -62f)) {
                    settle(300)
                    if (motion.controls.value < 0.999f) break
                    tap(box.l + 60f, box.t + lay().lyricsAnchor + dy)
                    hit = f.sent.firstOrNull { "/me/player/seek" in it }
                    if (hit != null) break
                }
                check("L13", "가사 화면: 컨트롤이 보일 때 줄을 누르면 그 줄로 이동", hit != null, "sent=${f.sent.joinToString().take(160)} controls=${motion.controls.value}")
                // paused: they stay
                app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
                settle(300)
                val back = textAt("Aa") != null
                settle(10_000)
                check("L13", "가사 화면: 일시정지 중엔 컨트롤이 사라지지 않음", back && textAt("Aa") != null && motion.controls.value >= 0.999f,
                    "back=$back aa=${textAt("Aa")} controls=${motion.controls.value}")
                app.store.update { it.copy(playback = it.playback.copy(playing = true, positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime())) }
            }
            at(1f, if (kind().split) 1f else 0f)
        }
        val k = kind()
        // (the split's pane beside the pages is one column too: b30 "곡 정보 안나온다고", diff item 34)
        if (k != WindowKind.PHONE_SIDE && k != WindowKind.SHORT_SIDE) {
            at(1f)
            // I3 (Ally QA 12-06: on the real app a slow swipe up of 45 % of the screen left the song info down, the old app
            // raised it): the sheet follows the finger by its own travel (old sheetK = dy / travel), so that far up is past
            // half way and it stays up when let go, with no fling.
            run {
                val pl = lay().plateau
                drag(pl.cx, pl.t + pl.h * 0.25f, pl.cx, pl.t + pl.h * 0.25f - h * 0.45f, steps = 60, settleMs = 1200)
                check("I3", "천천히 화면 45% 위로 끌어도 곡 정보가 올라옴", motion.sheet.value >= 0.99f && motion.info,
                    "sheet=${motion.sheet.value} info=${motion.info} travel=${lay().sheetTravel}")
                // (3.12.0, user 12-23 "이라믄 가사 작아질필요 없지 않나": that line is the preview itself, as large as over the cover)
                // R1 (b32, user "곡 정보, 다음재생 띄울때 가사를 플래토 안에 놓지 말것(.20.0 참조)"): in the block raised over
                // the sheet the lyric line stands above the card's background, which starts at the title's row; the
                // background had run from the block's top, the line inside it.
                run {
                    val ns = nodes()
                    fun tagged(t: String) = ns.lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }
                    val pill = tagged(TAG_PREVIEW)?.boundsInRoot
                    val faceN = tagged(TAG_FACE)
                    val face = faceN?.let { it.boundsInRoot.top / d + (it.config.getOrNull(FaceTop) ?: 0f) }
                    val title = textAt(track.title)
                    check("R1", "올라간 블록: 가사 줄은 플래토 배경 위에 따로, 배경은 제목 줄부터", pill != null && face != null && title != null &&
                        pill.bottom / d <= face && face < title.second - 8f, "pill=${pill?.let { "${it.top / d}..${it.bottom / d}" }} face=$face title=$title")
                }
                // (old strip: its picture and bare face are the sheet's handle, down from either list; its text is the queue's)
                val st0 = lay().strip
                tap(st0.l + 30f, st0.cy)
                settle(900)
                check("I4", "곡 정보에서 재생 중 줄의 그림을 누르면 내려감", motion.sheet.value <= 0.01f, "sheet=${motion.sheet.value} info=${motion.info}")
                at(1f)
                // I9 (b42, user "지금 재생중은 스크롤하면 애니메이션과 같이 그거만 열리게"): a swipe up that begins on the
                // strip raises the queue, following the finger, not the song info (every swipe up had raised the info).
                val st1 = lay().strip
                drag(st1.cx, st1.cy, st1.cx, st1.cy - h * 0.45f, steps = 60, settleMs = 1200)
                check("I9", "재생 중 줄을 위로 쓸면 다음 재생만 올라옴 (곡 정보 아님)", motion.sheet.value >= 0.99f && !motion.info,
                    "sheet=${motion.sheet.value} info=${motion.info} strip=$st1")
                at(1f)
                // I13 (와이드 폴드 self test 12-20: the sheet rested at 0.10, plateau and strip 38dp too high): a swipe up
                // from the strip that the system takes (home / recents from the bottom edge) is no let-go; the sheet it
                // moved part-way goes back down, as a let-go without speed
                run {
                    val st = lay().strip
                    val t = press(st.cx, st.cy, st.cx, st.cy - 60f, steps = 10)
                    val mid = motion.sheet.value
                    val strip0 = st.t
                    cancel(t, st.cx, st.cy - 60f)
                    check("I13", "재생 중 줄에서 위로 끌다 시스템이 가져가면 (홈/최근 앱 제스처) 곡 시트가 제자리로",
                        mid > 0.02f && motion.sheet.value <= 0.001f && kotlin.math.abs(lay().strip.t - strip0) <= 0.5f,
                        "sheet mid=$mid after=${motion.sheet.value} strip ${strip0} → ${lay().strip.t}")
                }
                // I14: the same for the player pulled down part-way from the cover: back open
                run {
                    at(1f)
                    val c = lay().cover
                    val t = press(c.cx, c.t + 40f, c.cx, c.t + 40f + h * 0.12f, steps = 10)
                    val mid = motion.open.value
                    cancel(t, c.cx, c.t + 40f + h * 0.12f)
                    check("I14", "커버를 아래로 끌다 시스템이 가져가면 플레이어가 다시 끝까지 열림",
                        mid < 0.98f && motion.open.value >= 0.999f, "open mid=$mid after=${motion.open.value}")
                }
                at(1f)
                // I11 (user 12-12, 폴드 울트라 split with the lyrics open: "스와이프 제스처(곡정보, 재생중) 안먹음"): with the
                // lyrics open, a swipe up that begins on the plateau opens the song info, on the strip the queue
                if (k.split) {
                    at(1f, 0f, lyrics = 1f)
                    val pl2 = lay().plateau
                    drag(pl2.cx, pl2.t + 12f, pl2.cx, pl2.t + 12f - 120f, steps = 30, settleMs = 1200)
                    check("I11", "가사 열린 상태: 플래토를 위로 쓸면 곡 정보", motion.sheet.value >= 0.99f && motion.info,
                        "sheet=${motion.sheet.value} info=${motion.info} card=$pl2 lyrics=${motion.lyrics.value}")
                    at(1f, 0f, lyrics = 1f)
                    val st2 = lay().strip
                    if (lay().stripAlpha > 0.5f) {
                        val y = minOf(st2.cy, lay().pane.b - 6f)
                        drag(st2.cx, y, st2.cx, y - 120f, steps = 30, settleMs = 1200)
                        check("I12", "가사 열린 상태: 재생 중 줄을 위로 쓸면 다음 재생", motion.sheet.value >= 0.99f && !motion.info,
                            "sheet=${motion.sheet.value} info=${motion.info} strip=$st2")
                    }
                    at(1f)
                }
            }
            val c = lay().cover
            drag(c.cx, c.cy + 60f, c.cx, c.cy + 60f - h * 0.4f)
            // I1 (b27, user "곡 정보 패널은 통으로 없어지는거 어디감"): a swipe up brings the song info (old U1 4.6), its cards
            // (artist / album cards from /tracks/t1, as the old SongInfoPanel)
            // (its answers are read off the main thread: on a slow machine they can take longer than the swipe, so the
            // check gives them up to about six seconds)
            settle(1500)
            fun infoCards() = listOf(com.oneuibook.siren.next.R.string.np_info_artist, com.oneuibook.siren.next.R.string.np_info_album,
                com.oneuibook.siren.next.R.string.np_info_details).mapNotNull { r ->
                app.getString(r).takeIf { textAt(it) != null } }
            var cards = infoCards(); var waited = 0
            while (cards.isEmpty() && waited++ < 15) { Thread.sleep(60); settle(250); cards = infoCards() }
            check("P8", "플레이어 위로 끌면 곡 정보", motion.sheet.value >= 0.99f && motion.info && cards.isNotEmpty(),
                "sheet=${motion.sheet.value} info=${motion.info} cards=$cards waited=$waited")
            val st = lay().strip
            // (the strip's text: old queueText; the name starts 64dp in)
            tap(st.l + 70f, st.cy + 8f)
            settle(600)
            check("I2", "곡 정보에서 재생 중 줄 글자를 누르면 대기열로", motion.sheet.value >= 0.99f && !motion.info, "sheet=${motion.sheet.value} info=${motion.info}")
            back()
        } else {
            // I5 / I6 (Ally QA 12-06, phone on its side): the strip opens the queue beside the cover (old toggleSheet:
            // pickPane(2)), and a swipe up of 72dp on the player opens the song info there (old showWideInfo); Next had
            // the strip open the song info and the swipe do nothing.
            at(1f)
            val st = lay().strip
            tap(st.l + 70f, st.cy)
            settle(900)
            check("I5", "두 칸: 재생 중 줄 누르면 옆에 대기열", motion.sheet.value >= 0.99f && !motion.info, "sheet=${motion.sheet.value} info=${motion.info}")
            val side = lay().form.kind != com.oneuibook.siren.next.layout.Classic.Form.V4
            tap(lay().strip.l + 70f, lay().strip.cy)
            settle(900)
            val shut = motion.sheet.value <= 0.01f
            val pl = lay().plateau
            drag(pl.cx, pl.t + 20f, pl.cx, pl.t + 20f - 100f, steps = 30, settleMs = 1200)
            check("I6", "두 칸: 위로 쓸면 옆에 곡 정보", shut && motion.sheet.value >= 0.99f && motion.info, "shut=$shut sheet=${motion.sheet.value} info=${motion.info}")
            // I8 (old infoPaneTop, user 12-02 "곡정보랑 삼점 겹침"): the song info's first card starts under ⋮, its heading
            // 27dp under ⋮'s foot; Next had the card under ⋮.
            if (side) {
                settle(1500)
                val head = textAt(app.getString(com.oneuibook.siren.next.R.string.np_info_artist))
                val more = lay().more
                check("I8", "두 칸: 곡 정보 첫 카드가 ⋮ 아래에서 시작 (⋮와 안 겹침)", head != null && kotlin.math.abs(head.second - (more.b + 27f)) <= 4f, "artist=$head more=$more")
            }
            back()
            settle(900)
            // I7 (old showWideInfo(false)): the song info swiped up over the queue goes back to the queue, then Back closes it
            tap(lay().strip.l + 70f, lay().strip.cy)
            settle(900)
            val pq = lay().plateau
            drag(pq.cx, pq.t + 20f, pq.cx, pq.t + 20f - 100f, steps = 30, settleMs = 1200)
            val over = motion.sheet.value >= 0.99f && motion.info
            back()
            settle(600)
            val toQueue = motion.sheet.value >= 0.99f && !motion.info
            back()
            settle(900)
            check("I7", "두 칸: 대기열 위에 올린 곡 정보는 뒤로가기로 대기열로, 한 번 더 누르면 닫힘", over && toQueue && motion.sheet.value <= 0.01f,
                "over=$over toQueue=$toQueue sheet=${motion.sheet.value} info=${motion.info}")
            motion.info = false
            // I10 (b42): two columns, a swipe up that begins on the strip opens the queue beside the cover
            settle(600)
            val sq = lay().strip
            drag(sq.cx, sq.cy, sq.cx, sq.cy - 100f, steps = 30, settleMs = 1200)
            check("I10", "두 칸: 재생 중 줄을 위로 쓸면 옆에 다음 재생", motion.sheet.value >= 0.99f && !motion.info, "sheet=${motion.sheet.value} info=${motion.info} strip=$sq")
            back()
            settle(900)
            motion.info = false
        }
    }

    /**
     * T1–T7 (Ally QA 12-06, tab_s10p h2–h4; old tabletFullWindowOpensTwoPanesSideBySide, user 12-03 16:35 KST "10 전부
     * 플레이어일때 옆에 띄우는거 / 세가지 / 가사 곡정보 다음재생", "두개만 띄울땐 4:6", "앨범 커버가 4", "두개 띄워서 1:1:1"):
     * on the tablet's full window the lyrics, the queue and the song info open as panes beside the cover, cover 4 : pane 6
     * with one, a third each with two. Another pane's way in opens it as the second; the same again closes its own pane
     * (the second moving into the first's place); a third kind replaces the second; Back closes the second first; the
     * split keeps the first only. Next had them half and half, one at a time.
     */
    protected fun tabletPanes() {
        // (pictures for the side-by-side look check against 0.20.0's u1_tablet_panes_* shots)
        fun keep(name: String) = File(File("build/outputs/ui-screens").apply { mkdirs() }, "panes_$name.png").outputStream().use { shot().compress(Bitmap.CompressFormat.PNG, 100, it) }
        fun tags() = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        fun pane2At(): LBox? = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PANE2 }?.boundsInRoot
            ?.let { LBox(it.left / d, it.top / d, it.right / d, it.bottom / d) }
        val cont = act.getString(com.oneuibook.siren.next.R.string.continue_playing)
        // (0.0.7 feedback 14: the lines LyricsLook.BIG_PAD in from the panel, their text 24dp; were 26, 0.20.0's)
        val BIG = com.oneuibook.siren.next.layout.LyricsLook.BIG_PAD
        // (2.5.0 round T4·5: one pane open, the cover's column stays where it is at rest, half)
        val ONE = com.oneuibook.siren.next.layout.Layout.TABLET_ONE_PANE
        // (the cover's column ends at [x] (the stage less its melt) and the cover stands in its middle: at half the
        // window the column is wider than the cover the height allows)
        fun colAt(l: com.oneuibook.siren.next.layout.PlayerLayout, x: Float) = l.stage != null &&
            kotlin.math.abs(l.stage!!.r - l.stageMelt - x) < 1f && kotlin.math.abs(l.cover.cx - x / 2f) < 1f
        at(1f, expand = 1f)
        settle(900)
        val pv = lay().preview
        tap(pv.cx, pv.cy)
        settle(1200)
        var l = lay()
        keep("1_lyrics")
        check("T1", "태블릿 전체 화면: 가사는 옆 패널 (커버 1 : 패널 2, 2.5.0 T3–T5)",
            motion.lyrics.value >= 0.99f && motion.second == null && colAt(l, w * ONE) && l.lyrics.l >= w * ONE + 16f + BIG - 0.5f
                && kotlin.math.abs(l.lyrics.r - (w - 16f - BIG)) < 1f && TAG_PAGE in tags(),
            "lyrics=${motion.lyrics.value} second=${motion.second} cover=${l.cover} stage=${l.stage} melt=${l.stageMelt} lines=${l.lyrics}")
        tap(l.strip.l + 70f, l.strip.cy)
        settle(1400)
        l = lay()
        var p2 = pane2At()
        keep("2_lyrics_queue")
        check("T2", "가사 옆에서 재생 중 줄을 누르면 대기열이 둘째 패널 (1:1:1), 가사는 그대로",
            motion.second == Panel.QUEUE && motion.lyrics.value >= 0.99f && motion.sheet.value <= 0.01f && kotlin.math.abs(l.cover.r - w / 3f) < 1f
                // (12-27: as wide as beside the pages, 8dp into its third, so one movement brings it here from there)
                && kotlin.math.abs(l.lyrics.l - (w / 3f + 8f)) < 1f && l.lyrics.r <= w * 2f / 3f - 8f && kotlin.math.abs(l.pane2.l - (w * 2f / 3f + 16f)) < 1f && kotlin.math.abs(l.pane2.r - (w - 16f)) < 1f
                && p2 != null && kotlin.math.abs(p2.l - l.pane2.l) < 1f && kotlin.math.abs(p2.r - l.pane2.r) < 1f && TAG_PAGE in tags() && textIn(cont, l.pane2) != null,
            "second=${motion.second} lyrics=${motion.lyrics.value} sheet=${motion.sheet.value} cover=${l.cover} lines=${l.lyrics} pane2=${l.pane2} drawn=$p2 ${allTexts()}")
        val pl = l.plateau
        drag(pl.cx, pl.t + 20f, pl.cx, pl.t + 20f - 100f, steps = 30, settleMs = 1400)
        l = lay()
        keep("2_lyrics_info")
        check("T3", "패널 둘일 때 위로 쓸면 곡 정보가 둘째 패널을 대신함",
            motion.second == Panel.INFO && motion.lyrics.value >= 0.99f && kotlin.math.abs(l.cover.r - w / 3f) < 1f && pane2At() != null && textIn(cont, l.pane2) == null,
            "second=${motion.second} lyrics=${motion.lyrics.value} cover=${l.cover} ${allTexts()}")
        tap(l.strip.l + 70f, l.strip.cy)
        settle(1400)
        l = lay()
        check("T4", "곡 정보 패널 옆에서 재생 중 줄을 누르면 대기열이 그 자리를 대신함", motion.second == Panel.QUEUE && motion.lyrics.value >= 0.99f && textIn(cont, l.pane2) != null,
            "second=${motion.second} ${allTexts()}")
        // the queue's own way to the lyrics (its fourth capsule): the lyrics, the first pane, close; the queue moves over
        val tw = (l.pane2.w - 48f - 30f) / 4f
        tap(l.pane2.l + 24f + 3f * (tw + 10f) + tw / 2f, l.pane2.t + 4f + 18f)
        settle(1400)
        l = lay()
        keep("1_queue")
        check("T5", "첫 패널(가사)을 닫으면 둘째(대기열)가 그 자리로, 다시 1 : 2",
            motion.second == null && motion.lyrics.value <= 0.01f && motion.sheet.value >= 0.99f && !motion.info && colAt(l, w * ONE)
                && TAG_PAGE !in tags() && pane2At() == null && textIn(cont, l.sheetPanel) != null,
            "second=${motion.second} lyrics=${motion.lyrics.value} sheet=${motion.sheet.value} info=${motion.info} cover=${l.cover} ${allTexts()}")
        val pq = l.plateau
        drag(pq.cx, pq.t + 20f, pq.cx, pq.t + 20f - 100f, steps = 30, settleMs = 1400)
        val two = motion.second == Panel.INFO && motion.sheet.value >= 0.99f && !motion.info
        keep("2_queue_info")
        back()
        settle(1200)
        l = lay()
        check("T6", "뒤로가기는 둘째 패널부터 닫고 첫 패널은 남음", two && motion.second == null && motion.sheet.value >= 0.99f && !motion.info && colAt(l, w * ONE),
            "two=$two second=${motion.second} sheet=${motion.sheet.value} info=${motion.info} cover=${l.cover}")
        drag(pq.cx, pq.t + 20f, pq.cx, pq.t + 20f - 100f, steps = 30, settleMs = 1400)
        val again = motion.second == Panel.INFO
        val hd = lay().handle!!
        drag(hd.cx, hd.cy, hd.cx + w * 0.45f, hd.cy)
        settle(900)
        check("T7", "스플릿으로 돌아가면 첫 패널만 남음", again && motion.expand.value <= 0.01f && motion.second == null && motion.pane2.value <= 0.001f && motion.sheet.value >= 0.99f,
            "again=$again expand=${motion.expand.value} second=${motion.second} pane2=${motion.pane2.value} sheet=${motion.sheet.value}")
        back()
        settle(900)
        motion.info = false
        tabletPaneButtons(::keep, ::pane2At)
    }

    /**
     * T8–T12 (user 12-23 02:56 KST, Tab S10+ 3.10.0: "가사 펼치고재생중들어가면 삼분할이 아니라대체됨. 그후 가사 누르면
     * 삼분할됨.근데가사쪽 버튼이 한줄 아래고 안눌림"): the lyrics' ☰ opens the queue beside them, as the queue's own capsule
     * opens the lyrics beside it, so either order gives cover | first | second, a third each; the lyrics' buttons stand on
     * ⋮'s row, ending short of its dots, whichever pane they are over, and every one of them answers a tap where it is
     * drawn. The song info beside the lyrics or the queue the same.
     */
    private fun tabletPaneButtons(keep: (String) -> Unit, pane2At: () -> LBox?) {
        val sizeRow = act.getString(com.oneuibook.siren.next.R.string.lyrics_size)
        fun thirds(l: com.oneuibook.siren.next.layout.PlayerLayout) = kotlin.math.abs(l.cover.r - w / 3f) < 1f && kotlin.math.abs(l.pane2.l - (w * 2f / 3f + 16f)) < 1f
        fun menuUp() = nodes().any { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(sizeRow) } == true }
        fun row(what: String) = "$what Aa=${textAt("Aa")} Sing=${textAt("Sing")} more=${lay().more} second=${motion.second} lyrics=${motion.lyrics.value} sheet=${motion.sheet.value} info=${motion.info} pane2=${lay().pane2}"
        // the lyrics' buttons on ⋮'s row, ending DOTS_GAP short of the dots where ⋮ is over their pane, and Aa and Sing answering
        fun buttons(id: String, what: String, byDots: Boolean) {
            val aa = textAt("Aa"); val sing = textAt("Sing"); val m = lay().more
            val end = sing?.let { nodes().last { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "Sing" } == true }.boundsInRoot.right / d + 14f }
            check(id, "$what: 가사 버튼이 ⋮ 줄에", aa != null && sing != null && kotlin.math.abs(aa.second - m.cy) < 1f && kotlin.math.abs(sing.second - m.cy) < 1f &&
                (!byDots || kotlin.math.abs(end!! - (Layout.dotsLeft(m) - Layout.DOTS_GAP)) < 1f), row("end=$end"))
            if (aa == null || sing == null) return
            tap(aa.first, aa.second)
            val up = menuUp()
            if (up) back()
            check(id, "$what: Aa 누르면 가사 팝업", up && !menuUp() && textAt("Aa") != null, row("up=$up"))
            val was = app.store.value.singOn
            // (near its right end, where ⋮'s own touch area reaches)
            tap(end!! - 3f, sing.second)
            val turned = app.store.value.singOn != was
            check(id, "$what: Sing 누르면 켜짐", turned && !menuUp(), row("sing $was → ${app.store.value.singOn}"))
            if (turned) app.toggleSing()
            settle(300)
        }
        fun list() { val aa = textAt("Aa"); if (aa != null) tap(aa.first - 38f, aa.second); settle(1400) }

        // (a pronunciation line, so Sing is there too)
        app.lyrics.amend(track.id) { r -> r.copy(lines = r.lines.mapIndexed { i, l -> if (i == 1) l.copy(pron = "요루니 카케루 키미노 코에가") else l }) }
        settle(1200)

        // the lyrics first, then the queue by their ☰
        at(1f, expand = 1f, lyrics = 1f)
        settle(900)
        list()
        keep("3_lyrics_then_queue")
        check("T8", "가사 열고 ☰ 누르면 대기열이 옆에 열려 1:1:1 (가사 자리를 대신하지 않음)", motion.second == Panel.QUEUE && motion.lyrics.value >= 0.99f && motion.sheet.value <= 0.01f &&
            thirds(lay()) && pane2At() != null && textAt("Aa") != null, row(""))
        if (motion.second == Panel.QUEUE) {
            buttons("T8", "가사 | 대기열", byDots = false)
            list()
            check("T8", "☰ 다시 누르면 대기열만 닫히고 가사는 그대로", motion.second == null && motion.lyrics.value >= 0.99f && motion.sheet.value <= 0.01f, row(""))
        }

        // the queue first, then the lyrics by its capsule
        motion.dropSecond()
        at(1f, expand = 1f, sheet = 1f)
        settle(900)
        val cap = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_QUEUE_LYRICS }?.boundsInRoot
        if (cap != null) tap(cap.center.x / d, cap.center.y / d)
        settle(1400)
        keep("3_queue_then_lyrics")
        check("T9", "대기열 열고 가사 누르면 가사가 옆에 열려 1:1:1", motion.second == Panel.LYRICS && motion.sheet.value >= 0.99f && !motion.info && thirds(lay()) && pane2At() != null, row("cap=$cap"))
        buttons("T9", "대기열 | 가사", byDots = true)
        val head = pane2At()
        list()
        check("T9", "대기열 | 가사: ☰ 누르면 대기열이 닫히고 가사가 그 자리로", motion.second == null && motion.lyrics.value >= 0.99f && motion.sheet.value <= 0.01f, row(""))
        check("T9", "가사 줄은 어느 칸에서나 같은 높이에서 시작", head != null && kotlin.math.abs(head.t - lay().lyrics.t) < 1f, "second=$head first=${lay().lyrics}")

        // the song info beside the lyrics; the lyrics' ☰ then puts the queue in the song info's place, the lyrics staying
        val pl = lay().plateau
        drag(pl.cx, pl.t + 20f, pl.cx, pl.t + 20f - 100f, steps = 30, settleMs = 1400)
        keep("3_lyrics_info")
        check("T10", "가사 | 곡 정보 1:1:1", motion.second == Panel.INFO && motion.lyrics.value >= 0.99f && thirds(lay()), row(""))
        buttons("T10", "가사 | 곡 정보", byDots = false)
        list()
        check("T10", "가사 | 곡 정보에서 ☰ 누르면 대기열이 곡 정보 자리에, 가사는 그대로", motion.second == Panel.QUEUE && motion.lyrics.value >= 0.99f && motion.sheet.value <= 0.01f, row(""))

        // the song info first, the lyrics beside it
        motion.dropSecond()
        motion.info = true
        at(1f, expand = 1f, sheet = 1f)
        settle(900)
        motion.toggleLyrics()
        settle(1400)
        keep("3_info_lyrics")
        check("T11", "곡 정보 | 가사 1:1:1", motion.second == Panel.LYRICS && motion.sheet.value >= 0.99f && motion.info && thirds(lay()), row(""))
        buttons("T11", "곡 정보 | 가사", byDots = true)

        // the song info first, the queue beside it by the strip
        motion.dropSecond()
        at(1f, expand = 1f, sheet = 1f)
        settle(900)
        val st = lay().strip
        tap(st.l + 70f, st.cy)
        settle(1400)
        check("T12", "곡 정보 | 대기열 1:1:1", motion.second == Panel.QUEUE && motion.sheet.value >= 0.99f && motion.info && thirds(lay()), row(""))

        // T13 (user 12-23 "이거 이전곡 다음곡 빼고 플러스 라님? 제목 너무 큼"): the 1:1:1's card has ⏯ and ＋ alone, so a swipe
        // on the cover changes the song there, the cover sliding inside its own column; one pane: ⏮ ⏯ ⏭ as before
        fun has(id: Int) = nodes().any { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(act.getString(id)) == true }
        val prev = com.oneuibook.siren.next.R.string.a11y_previous; val next = com.oneuibook.siren.next.R.string.a11y_next
        check("T13", "삼분할: ⏮ ⏭ 없이 ⏯와 ＋만", !has(prev) && !has(next) && has(com.oneuibook.siren.next.R.string.a11y_pause) && has(com.oneuibook.siren.next.R.string.a11y_add), row(""))
        run {
            val kept = app.store.value
            val c = lay().cover
            val cy = c.t + c.h * 0.4f
            // (the second pane's ground, which the cover must not slide over)
            val px = ((lay().pane2.cx) * d).toInt(); val py = (h * 0.7f * d).toInt()
            app.store.update { it.copy(upNext = listOf(Track(TrackId("spotify:t2"), "밤양갱", "비비"))) }
            settle(300)
            f.sent.clear()
            val was = shot().getPixel(px, py)
            val held = press(c.cx + c.w * 0.3f, cy, c.cx - c.w * 0.25f, cy, steps = 8)
            val mid = shot()
            mid.compress(Bitmap.CompressFormat.PNG, 100, File("build/outputs/ui-screens/panes_3_swipe.png").outputStream())
            check("T13", "삼분할: 커버를 미는 동안 옆 칸은 그대로", mid.getPixel(px, py) == was, "was=$was now=${mid.getPixel(px, py)}")
            act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, held, c.cx - c.w * 0.25f, cy))
            settle(400)
            check("T13", "삼분할: 커버를 왼쪽으로 밀면 다음 곡", f.sent.any { it.startsWith("POST /me/player/next") }, f.sent.joinToString().take(160))
            // (the song asked for comes, as Spotify's answer brings it: until then the cover's place is held for it)
            app.store.update { it.copy(track = it.upNext.first(), upNext = emptyList()) }
            settle(1500)
            // (well into the song)
            app.store.update { it.copy(playback = it.playback.copy(positionMs = 60_000, reportedAtMs = SystemClock.elapsedRealtime())) }
            settle(100)
            f.sent.clear()
            drag(c.cx - c.w * 0.3f, cy, c.cx + c.w * 0.3f, cy, steps = 8, settleMs = 400)
            // (audit 12-25 PLAYER1-1: the song before from anywhere in this one, the old app's rule 4.4; it went to the song's
            // start past three seconds, the cover of the song before standing there for three more)
            check("T13", "삼분할: 오른쪽으로 밀면 언제나 이전 곡", f.sent.any { it.startsWith("POST /me/player/previous") } && f.sent.none { it.startsWith("POST /me/player/next") || it.startsWith("PUT /me/player/seek") }, f.sent.joinToString().take(160))
            check("T13", "밀어도 삼분할 그대로", motion.second == Panel.QUEUE && motion.info && thirds(lay()), row(""))
            settle(3600)
            app.store.update { kept }
            settle(600)
        }
        back()
        settle(900)
        check("T13", "한 패널이면 ⏮ ⏯ ⏭ 그대로", motion.second == null && has(prev) && has(next), row(""))
        motion.dropSecond()
        at(1f, expand = 1f)
        motion.info = false
        app.lyrics.amend(track.id) { r -> r.copy(lines = r.lines.map { it.copy(pron = null) }) }
        settle(1200)
    }

    /**
     * S15, S16: the tablet's split and its lines: the player alone in one place of its own, as wide as its cover can be, with a
     * panel there or at 2/3, player and panel half and half (user 12-27 "529dp, 가사 폈을때 1대1"; alone at 1/3 or 1/2 before). S15 (user 12-23 "1대2아닌데", the pages at 26 %):
     * whatever moved the player, beside the pages it rests on a line; a handle let go a little way into the full window
     * left the largest share, and that was remembered. S16 (the same day "한단계씯이 아니라 한번에 전체로 가네", "ㅇㅇㅇ" to
     * its own place → 2/3 → the whole window): with the setting on each opening goes one step, each closing takes it back.
     */
    protected fun tabletLines() {
        val prefs = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        val (one, two) = SplitShare.lines(kind(), spec())
        val key = "split_share_${w.toInt()}"
        // (the pane as it is drawn, not worked out again here)
        fun pane() = (com.oneuibook.siren.next.selftest.SelfTest.drive as PlayerDrive).pane()!!
        fun on(x: Float) = kotlin.math.abs(pane().w - (w - SplitShare.BAND) * x) < 0.5f && kotlin.math.abs(share() - x) < 1e-3f && motion.expand.value == 0f
        fun say() = "pane=${pane()} share=${share()} saved=${prefs.getFloat(key, -1f)} expand=${motion.expand.value} lyrics=${motion.lyrics.value} sheet=${motion.sheet.value} info=${motion.info} second=${motion.second}"
        fun handle(to: Float, steps: Int = 40) { val g = lay().handle!!; drag(g.cx, g.cy, to, g.cy, steps = steps, settleMs = 1500) }
        at(1f)
        settle(900)
        handle(w * 0.55f)
        check("S15", "핸들을 가운데 가까이 놓아도 제자리로", on(one), say())
        handle(w / 3f)
        check("S15", "혼자일 때 1:2까지 끌어도 제자리로", on(one), say())
        handle(SplitShare.SIDE_MIN - 60f)
        check("S15", "전체화면 쪽으로 조금만 더 끌다 놓아도 정확히 제자리", on(one), say())
        handle(2f, steps = 24)
        val full = motion.expand.value
        back()
        settle(1200)
        check("S15", "전체화면에서 뒤로: 정확히 제자리", full == 1f && on(one), "full=$full " + say())
        handle(2f, steps = 24)
        // (past the middle of its way back, which is as long as the pages are wide)
        handle(w * 0.45f)
        check("S15", "전체화면에서 핸들로: 정확히 제자리", on(one), say())
        fun flick(by: Float) { val g = lay().handle!!; drag(g.cx, g.cy, g.cx + by, g.cy, steps = 5, settleMs = 1500) }
        flick(-110f)
        check("S15", "제자리에서 왼쪽으로 튕기면 전체화면", motion.expand.value == 1f, say())
        flick(220f)
        check("S15", "전체화면에서 오른쪽으로 튕기면 제자리로", on(one), say())
        flick(110f)
        check("S15", "오른쪽으로 튕겨도 제자리로", on(one), say())
        // (a quick pull, then the finger held still and let go: no flick, it settles where it is nearest)
        fun pullAndHold(by: Float) {
            val g = lay().handle!!; val t = press(g.cx, g.cy, g.cx + by, g.cy, steps = 5)
            Frames.run(300)
            act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, g.cx + by, g.cy))
            settle(1500)
        }
        pullAndHold(-110f)
        check("S15", "왼쪽으로 끌고 멈췄다 놓으면 전체화면이 아니라 제자리로", on(one), say())
        pullAndHold(60f)
        check("S15", "오른쪽으로 조금 끌고 멈췄다 놓으면 제자리로", on(one), say())
        // (called back in the middle of its way there)
        val g0 = lay().handle!!
        drag(g0.cx, g0.cy, g0.cx - 110f, g0.cy, steps = 5, settleMs = 60)
        val under = motion.expand.value
        back()
        settle(1500)
        check("S15", "전체화면으로 가는 길에 뒤로: 제자리로", under > 0f && under < 1f && on(one), "under=$under " + say())
        motion.toggleLyrics()
        settle(1500)
        check("S15", "가사를 열면 2/3로", on(two) && motion.lyrics.value == 1f, say())
        lay().let { l -> check("S15", "2/3에서 플레이어와 가사가 1:1", kotlin.math.abs(l.plateau.w - l.pane.w / 2f) < 40f && l.lyrics.l >= l.pane.cx - 0.5f && l.cover.r <= l.pane.cx + 0.5f, "pane=${l.pane} plateau=${l.plateau} lyrics=${l.lyrics}") }
        handle(w * 0.55f)
        check("S15", "가사가 열려 있으면 가운데에서 놓았을 때 가까운 제자리로", on(one) && motion.lyrics.value == 1f, say())
        handle(w * 0.4f)
        check("S15", "가사가 열려 있으면 2/3로", on(two), say())
        handle(SplitShare.SIDE_MIN - 60f)
        check("S15", "가사가 열린 채 전체화면 쪽으로 조금 끌다 놓아도 정확히 1:2", on(two), say())
        flick(-60f)
        check("S15", "가사가 열린 2/3에서 왼쪽으로 튕겨도 2/3 그대로", on(two) && motion.lyrics.value == 1f, say())
        motion.toggleLyrics()
        settle(1500)
        check("S15", "손으로 놓은 2/3에서 가사를 닫으면 제자리로, 기억도 제자리", on(one) && motion.lyrics.value == 0f && kotlin.math.abs(prefs.getFloat(key, -1f) - one) < 1e-3f, say())
        motion.toggleSheet()
        settle(1500)
        check("S15", "다음 재생을 열어도 2/3로", on(two) && motion.sheet.value == 1f, say())
        // (the whole window with the queue, the queue closed there: the player alone comes back to a line of its own)
        handle(2f, steps = 24)
        motion.toggleSheet()
        settle(1500)
        back()
        settle(1200)
        check("S15", "전체화면에서 다음 재생을 닫고 돌아오면 제자리", on(one) && motion.sheet.value == 0f, say())
        // (and what an earlier build remembered: 1/3 and 1/2)
        for (bad in listOf(SplitShare.max(w), two, 0.45f, 1f / 3f, 0.5f)) {
            resize(h, w)
            prefs.edit().putFloat(key, bad).commit()
            resize(h, w)
            settle(900)
            check("S15", "어긋나게 저장된 비율($bad)은 불러올 때 바로잡음", on(one), say())
        }

        fun set(on: Boolean) = com.oneuibook.siren.next.settings.Looks.set(prefs, com.oneuibook.siren.next.settings.Looks.PANEL_EXPAND, on)
        set(true)
        try {
            settle(600)
            check("S16", "처음: 플레이어 제자리", on(one), say())
            val pv = lay().preview
            tap(pv.cx, pv.cy)
            settle(1500)
            check("S16", "가사를 열면 2/3까지만", on(two) && motion.lyrics.value == 1f, say())
            val aa = textAt("Aa")
            if (aa != null) tap(aa.first - 38f, aa.second)
            settle(2400)
            check("S16", "거기서 대기열을 열면 전체화면, 가사 옆에", motion.expand.value == 1f && motion.lyrics.value == 1f && motion.second == Panel.QUEUE && motion.pane2.value == 1f, say())
            back()
            settle(2000)
            check("S16", "뒤로: 대기열이 닫히고 2/3로, 가사는 그대로", on(two) && motion.second == null && motion.lyrics.value == 1f, say())
            back()
            settle(1800)
            check("S16", "뒤로: 가사가 닫히고 제자리로", on(one) && motion.lyrics.value == 0f && motion.open.value == 1f, say())
            val pl = lay().plateau
            drag(pl.cx, pl.t + 20f, pl.cx, h * 0.25f, steps = 24, settleMs = 1800)
            check("S16", "곡 정보를 손으로 올려도 2/3까지만", on(two) && motion.sheet.value == 1f && motion.info, say())
            back()
            settle(1800)
            check("S16", "곡 정보를 닫으면 제자리로", on(one) && motion.sheet.value == 0f, say())
            motion.toggleSheet()
            settle(1500)
            check("S16", "대기열을 열면 전체화면이 아니라 2/3까지만", on(two) && motion.sheet.value == 1f && !motion.info, say())
            motion.toggleLyrics()
            settle(2400)
            check("S16", "거기서 가사를 열면 전체화면, 대기열 옆에", motion.expand.value == 1f && motion.openPanels == 2, say())
            back()
            settle(2000)
            check("S16", "뒤로: 2/3로, 대기열은 그대로", on(two) && motion.second == null && motion.openPanels == 1, say())
            back()
            settle(1800)
            check("S16", "닫으면 제자리로", on(one) && motion.openPanels == 0, say())
        } finally { set(false) }
        handle(w * 2f / 3f)
        settle(600)
    }

    /** A split window: the player beside the pages, the handle to the full window and back, past the end it closes. */
    protected fun splitChecks() {
        at(0f)
        app.store.update { it.copy(track = null) }; settle(300)
        app.store.update { it.copy(track = track) }; settle(1000)
        check("S1", "스플릿: 곡이 있으면 플레이어가 옆에 열림", kind().split && motion.open.value >= 0.99f && motion.expand.value <= 0.01f,
            "kind=${kind()} open=${motion.open.value} expand=${motion.expand.value}")
        // S13 (0.0.7 feedback 5, "플레이어에서 하단바로 축소할때 메뉴 위치 튐"): the player beside the pages folds away to
        // the music bar; the tabs stay where they stood beside it, frame by frame (they jumped to the middle as the music
        // bar began to fade in, and slid back)
        run {
            settle(300); shot().recycle()
            // (or the library's column, 12-27: its rows. A foldable's comes in for the tabs, 12-28: its right edge, from the window's side)
            fun edge() = columnAt(TAG_COLUMN).firstOrNull()?.r ?: 0f
            fun tabs(): Float? = if (columnLeaves()) edge() else if (hasColumn()) columnAt(TAG_COLUMN_PLACE).firstOrNull()?.cx else Dock.drawn?.pill?.cx
            val x0 = tabs() ?: -1f
            motion.run(motion.open, 0f)
            var worst = 0f; var last = x0; var n = 0; var back = 0f
            repeat(40) { Frames.run(16); root(act.window.decorView)?.measureAndLayoutForTest(); shot().recycle(); tabs()?.let { worst = maxOf(worst, kotlin.math.abs(it - last)); back = maxOf(back, last - it); last = it; n++ } }
            settle(800); shot().recycle()
            val x1 = tabs() ?: -1f
            if (columnLeaves()) check("S13", "펼친 폴드 가로: 플레이어를 내리면 왼쪽 열이 한쪽으로만, 튀지 않고 들어옴", n > 10 && x0 == 0f && back <= 0.5f && worst <= 90f && kotlin.math.abs(x1 - (LibraryColumn.NAMED_W - 6f)) <= 1f && motion.open.value <= 0.01f,
                "from=$x0 to=$x1 worst step=$worst back=$back frames=$n open=${motion.open.value}")
            else check("S13", "스플릿: 플레이어를 하단바로 접을 때 탭 묶음이 제자리 (튀지 않음)", n > 10 && worst <= 4f && kotlin.math.abs(x1 - x0) <= 4f && motion.open.value <= 0.01f,
                "from=$x0 to=$x1 worst step=$worst frames=$n open=${motion.open.value}")
            at(1f)
        }
        // S14 + W1 (0.0.7 feedback 9, "자연스러운 에셋 이동 애니메이션, 앨범커버 글로우 실종"): an album's page opened from
        // the library: its head (cover, title, buttons) goes to the half page's place with the player on the split's way
        // (it stayed on the whole window's place and jumped when the player was there), and the page is washed in the
        // album cover's colours (only home and explore were washed)
        run {
            val m = app.browse
            val al = Items.of(JSONArray().put(JSONObject(f.answers.getValue("/albums/al_t1")().body))).first()
            at(0f)
            m.select(Tab.LIBRARY); settle(1500)
            val sx = (lay().pages?.w ?: w) - 6f; val sy = h * 0.45f
            val plain = shot().getPixel((sx * d).toInt(), (sy * d).toInt())
            m.open(Route.Detail(al)); settle(2000)
            val washed = shot().getPixel((sx * d).toInt(), (sy * d).toInt())
            val dw = listOf(16, 8, 0).sumOf { k -> kotlin.math.abs((plain shr k and 255) - (washed shr k and 255)) } / 3f
            check("W1", "서재에서 연 앨범 페이지에 그 앨범 커버 색 배경 글로우", dw > 6f, "plain=${Integer.toHexString(plain)} page=${Integer.toHexString(washed)} diff=$dw")
            // (the album's artist line under its title: across the head, its text in the middle)
            // (b83 album page design: a page 600dp wide or more has the cover on the left and the names on its right, a
            // narrower one the names centred under the cover, and, as the artist page (12-2 rule 1), the page takes the
            // arrangement of the width it is going to the moment the player starts to open: the head is measured from
            // there, its artist line's middle, in either arrangement)
            // (b83 album page: measured at the cover, which leads the head on both the narrow and the wide head. b92, user
            // 12-12 "앨범 펼쳐지는 애니메이션 고장났다": a page wide in the whole window and narrow beside the player runs from
            // the one form into the other with the move, its cover only growing or shrinking one way: never larger half
            // way than at both ends (the narrow form's edge-to-edge cover grew as wide as the window), and no jump at the end)
            fun hero() = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == com.oneuibook.siren.next.browse.TAG_ALBUM_HERO }
                ?.boundsInRoot?.takeIf { it.width > 0f }
            fun headX() = hero()?.let { it.center.x / d } ?: -1f
            fun heroW() = hero()?.let { it.width / d } ?: -1f
            at(0.03f); root(act.window.decorView)?.measureAndLayoutForTest()
            val x0 = headX(); val w0 = heroW()
            val diag0 = nodes().mapNotNull { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.takeIf { it.startsWith("album") }?.let { "$it@${n.boundsInRoot}" } }.joinToString()
            at(0.5f); root(act.window.decorView)?.measureAndLayoutForTest()
            val xm = headX(); val wm = heroW()
            at(1f); settle(500)
            val x1 = headX(); val w1 = heroW()
            val mid = (x0 + x1) / 2f
            // (a head that goes with the player: smoothly, half way at half way (within 2dp for a small move); one that
            // stays (both widths wide, the tablet): where it was all the way, no jump)
            val moves = kotlin.math.abs(x0 - x1) > 2f
            check("S14", "스플릿: 플레이어가 열리는 동안 앨범 페이지 머리(커버·제목·버튼)가 같이 반쪽 자리로 감 (다 열린 뒤 튐 없음)",
                x0 > 0f && x1 > 0f && (if (moves) kotlin.math.abs(xm - mid) <= maxOf(kotlin.math.abs(x0 - x1) * 0.2f, 2f) else kotlin.math.abs(xm - x0) <= 2f),
                "title x full=$x0 half way=$xm open=$x1 " + (if (x0 < 0f) diag0.take(300) else ""))
            check("S14b", "스플릿: 앨범 커버가 움직이는 동안 양 끝보다 커지지 않음 (한쪽으로만 줄거나 늚)",
                w0 > 0f && w1 > 0f && wm <= maxOf(w0, w1) + 1f && wm >= minOf(w0, w1) - 1f, "cover w full=$w0 half way=$wm open=$w1")
            // (b97, user 12-13 recording "이갓더 장난치냐": frame by frame over the whole move, the start's first hundredths
            // included (where the head used to swap to the narrow form at the window's whole width): the cover's size only
            // ever goes one way, no frame jumps, and it never runs past the page's height)
            val ks = listOf(0f, 0.005f, 0.01f, 0.015f, 0.02f, 0.025f, 0.03f, 0.05f, 0.075f) + (2..20).map { it / 20f }
            val ws = ks.map { k -> at(k); root(act.window.decorView)?.measureAndLayoutForTest(); heroW() }
            val up = ws.last() >= ws.first()
            val oneWay = ws.zipWithNext().all { (a, b) -> if (up) b >= a - 1f else b <= a + 1f }
            val step = ws.zipWithNext().maxOf { (a, b) -> kotlin.math.abs(b - a) }
            val most = ws.maxOrNull() ?: -1f
            check("S14c", "스플릿: 열고 닫는 동안 프레임마다 앨범 커버 크기가 한쪽으로만 변하고 튀지 않음 (창 폭만 한 커버 없음)",
                ws.all { it > 0f } && oneWay && step <= kotlin.math.abs(ws.last() - ws.first()) * 0.2f + 2f && most <= maxOf(ws.first(), ws.last()) + 1f && most < h * 0.75f,
                "cover w by k: " + ks.zip(ws).joinToString(" ") { (k, v) -> "$k:${v.toInt()}" })
            at(1f); settle(300)
            // (b97, the same on a shared playlist's page: its head goes with the page, half way at half way, no jump)
            val pl = m.playlists?.create("S14d", null)
            if (pl == null) check("S14d", "스플릿: 열고 닫는 동안 공용 플레이리스트 머리가 페이지와 같이 움직임 (튐 없음)", false, "no shared playlists in this app")
            else run {
                m.back(); m.open(Route.Shared(pl.id)); settle(1500)
                fun shared() = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == com.oneuibook.siren.next.browse.SharedPages.TAG_DETAIL }
                    ?.boundsInRoot?.takeIf { it.width > 0f }?.let { it.center.x / d } ?: -1f
                // (a foldable's column goes by its own clock as the player sets out, and the page with it: from there on)
                val sk = (if (columnLeaves()) emptyList() else listOf(0f)) + listOf(0.01f, 0.03f) + (1..10).map { it / 10f }
                val sx = sk.map { k -> at(k); root(act.window.decorView)?.measureAndLayoutForTest(); shared() }
                val far = kotlin.math.abs(sx.first() - sx.last())
                val sStep = sx.zipWithNext().maxOf { (a, b) -> kotlin.math.abs(b - a) }
                val sMid = sx[sk.indexOf(0.5f)]
                check("S14d", "스플릿: 열고 닫는 동안 공용 플레이리스트 머리가 페이지와 같이 움직임 (튐 없음)",
                    sx.all { it > 0f } && sStep <= far * 0.2f + 2f && kotlin.math.abs(sMid - (sx.first() + sx.last()) / 2f) <= far * 0.2f + 2f,
                    "head x by k: " + sk.zip(sx).joinToString(" ") { (k, v) -> "$k:${v.toInt()}" })
                at(1f); settle(300)
                m.playlists?.delete(pl.id)
            }
            m.back(); m.select(Tab.HOME); settle(800)
        }
        handleToFull("S2")
        val hd = lay().handle
        val b = shot()
        check("S3", "전체화면에서 핸들이 왼쪽 가장자리에 보임", hd != null && bright(b, Layout.PARKED_X, h / 2f) > 150,
            "handle=$hd brightness=${bright(b, Layout.PARKED_X, h / 2f)}")
        if (hd != null) {
            drag(hd.cx, hd.cy, hd.cx + w * 0.45f, hd.cy)
            check("S4", "핸들을 오른쪽으로 끌면 스플릿으로 돌아옴", motion.expand.value <= 0.01f && motion.open.value >= 0.99f,
                "expand=${motion.expand.value}")
        }
        at(1f)
        val before = share()
        handleToFull("S5")
        back()
        // (Ally QA 12-06, the tablet: the drag to the full window left the largest share remembered, and Back came back
        // to pages 23 : player 77; 0.20.0 comes back to the ratio from before the drag)
        check("S5", "전체화면에서 뒤로가기 → 끌기 전 비율의 스플릿", motion.expand.value <= 0.01f && motion.open.value >= 0.99f && kotlin.math.abs(share() - before) < 1e-3f,
            "expand=${motion.expand.value} share $before → ${share()}")
        // S11 (b32, user "가사에서 뒤로 가기 하고 싶은데 설정만 뒤로 가짐"): Settings open beside the lyrics; Back closes the
        // lyrics first (old np.backStep), the next Back is the pages' own, and the player stays open through both
        run {
            app.browse.select(Tab.HOME); app.browse.open(Route.Settings("main")); motion.toggleLyrics(); settle(900)
            val was = motion.inner && app.browse.stack().lastOrNull() is Route.Settings
            back()
            val first = !motion.inner && app.browse.stack().lastOrNull() is Route.Settings
            back()
            check("S11", "스플릿: 설정이 열려 있어도 뒤로가기는 가사부터 닫고 그다음 설정 (0.20.0 순서)",
                was && first && app.browse.stack().isEmpty() && motion.open.value >= 0.99f,
                "was=$was first=$first stack=${app.browse.stack().size} open=${motion.open.value} lyrics=${motion.lyrics.value}")
        }
        // S10 (Ally QA 12-06): in the split, with the pages on their first page, Back closes the player and the music bar
        // comes back (old MainActivity.onBackPressed: np.close); Next's Back did nothing there
        back()
        settle(900)
        check("S10", "스플릿에서 뒤로가기: 플레이어가 닫히고 음악 바가 돌아옴 (0.20.0과 같음)", motion.open.value <= 0.01f && music() != null,
            "open=${motion.open.value} mini=${music()}")
        commonPlayerChecks()
        at(1f)
        if (kind() == WindowKind.TABLET_SPLIT) {
            tabletPanes()
            at(1f)
            val s0 = share()
            val lines = SplitShare.lines(kind(), spec())
            if (lines.isNotEmpty()) {
                // (2.0.0 b68 item 27, user "딱 붙는게 애니메이션 유리할듯" / "삼분할선 두개": let go, the handle glides to the
                // nearer line; was free, any ratio kept. 12-27, "529dp": with nothing open there is one, the player's own place)
                val h0 = lay().handle!!
                // (slowly: let go moving on to the left it takes the whole window, S15)
                drag(h0.cx, h0.cy, h0.cx - w * 0.22f, h0.cy, steps = 90)
                settle(700)
                val saved = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE).getFloat("split_share_${w.toInt()}", -1f)
                check("S7", "태블릿: 핸들을 놓으면 제자리로 돌아오고 기억됨", kotlin.math.abs(share() - lines[0]) < 1e-3f && motion.expand.value == 0f &&
                    motion.open.value >= 0.99f && kotlin.math.abs(saved - share()) < 1e-3f, "share $s0 → ${share()} saved $saved")
                val h2 = lay().handle!!
                drag(h2.cx, h2.cy, h2.cx + w * 0.06f, h2.cy, steps = 24)
                settle(700)
                check("S7", "태블릿: 조금만 끌고 놓아도 제자리로 돌아감", kotlin.math.abs(share() - lines[0]) < 1e-3f, "share ${share()}")
                val h3 = lay().handle!!
                drag(h3.cx, h3.cy, h3.cx + w * 0.22f, h3.cy, steps = 24)
                settle(700)
                check("S7", "태블릿: 반대로 끌어도 제자리로 돌아감", kotlin.math.abs(share() - lines[0]) < 1e-3f && motion.expand.value == 0f, "share ${share()}")
                // (item 27, user "탭 플레이어가 1/3인데 가사 누르면 자동으로 2/3 연장되면서 가사 나오게"; item 21: there the
                // lyrics open beside the cover; 2.5.0 round T3: half and half, so 1:1:1 with the pages)
                motion.toggleLyrics()
                settle(1200)
                val wl = lay()
                // (12-12 "계속 1:2 연속성": the 2/3 pane is cut in half, so each of the three is about a third of the window,
                // the pages' third less the handle's few dp)
                val half = wl.pane.l + wl.pane.w / 2f
                check("S7b", "태블릿에서 가사 열면 플레이어가 2/3로 넓어지고 페이지 | 커버 | 가사 1:1:1",
                    kotlin.math.abs(share() - lines[1]) < 1e-3f && wl.lyrics.l >= half - 0.5f && wl.cover.r <= half + 0.5f &&
                        kotlin.math.abs(wl.pane.l - w / 3f) < 4f && wl.plateau.r <= half + 0.5f, "share ${share()} pane=${wl.pane} cover=${wl.cover} lyrics=${wl.lyrics} plateau=${wl.plateau}")
                motion.toggleLyrics()
                settle(1500)
                check("S7b", "가사 닫으면 플레이어 제자리로 돌아감", kotlin.math.abs(share() - lines[0]) < 1e-3f, "share ${share()}")
                tabletLines()
            } else {
                val h0 = lay().handle!!
                drag(h0.cx, h0.cy, h0.cx + 160f, h0.cy)
                val saved = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE).getFloat("split_share_${w.toInt()}", -1f)
                check("S7", "태블릿: 핸들로 비율 조절, 기억됨", share() < s0 - 0.05f && motion.open.value >= 0.99f && kotlin.math.abs(saved - share()) < 1e-3f,
                    "share $s0 → ${share()} saved $saved")
            }
        }
        val h1 = lay().handle!!
        drag(h1.cx, h1.cy, w - 8f, h1.cy, steps = 16)
        // S6 (b32, user "핸들잡고 플레이어 하단바까지 치워지는데 이거 반반 보려는거에 불편함 / 핸들은 딱 반까지만"; was
        // "핸들을 오른쪽 끝까지 끌면 플레이어 닫힘", b19 item 6, changed on the user's word): the handle dragged to the right
        // end leaves the split standing at its smallest share, the 폴드 울트라 at 5:5
        // (b68 item 27: on a tablet with lines, the smallest)
        val least = SplitShare.lines(kind(), spec()).firstOrNull() ?: SplitShare.resolve(kind(), spec(), 0f)
        check("S6", "핸들을 오른쪽 끝까지 끌어도 플레이어는 안 닫히고 스플릿(가장 작은 비율)에서 멈춤",
            motion.open.value >= 0.99f && motion.expand.value <= 0.01f && kotlin.math.abs(share() - least) < 1e-3f && lay().handle != null,
            "open=${motion.open.value} expand=${motion.expand.value} share=${share()} least=$least")
        back()
        settle(900)
        val mini = music()
        check("S6", "뒤로가기로 닫으면 하단 음악 바가 돌아옴", mini != null && bright(shot(), mini.l + 30f, mini.cy, 6f) > 40, "mini=$mini")
        if (mini != null) {
            tap(mini.l + 60f, mini.cy)
            check("S8", "음악 바 누르면 다시 옆에 열림", motion.open.value >= 0.99f && motion.expand.value <= 0.01f, "open=${motion.open.value}")
            // S9 (b27, user "위로 올라오면서 열려야지"): from the music bar the pane rises out of the bottom with the finger,
            // in its own place (not in from the side), corners round on the way; let go past half, it opens
            at(0f)
            val rest = Layout.compute(spec(), com.oneuibook.siren.next.state.Progress(open = 1f), share()).pane
            val m2 = music()
            if (m2 == null) check("S9", "음악 바 위로 끌면 아래에서 올라옴", false, "no music bar")
            else {
                val v = act.window.decorView
                val t0 = SystemClock.uptimeMillis()
                val x0 = m2.l + 60f; val y0 = m2.cy
                v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t0, x0, y0))
                val lift = h * 0.55f
                for (i in 1..14) { Frames.run(16); v.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t0, x0, y0 - lift * i / 14)) }
                Frames.run(32)
                val mid = lay()
                val open = motion.open.value
                // (b32 item 2: the pane grows out of the music bar, its top edge with the finger; it rose whole from under
                // the window before)
                val from = Dock.spot(spec()).bar
                val follows = kotlin.math.abs(open - lift / from.t) < 0.12f
                val rises = mid.pane.l >= minOf(from.l, rest.l) - 0.5f && mid.pane.r <= maxOf(from.r, rest.r) + 0.5f && mid.pane.t > rest.t + h * 0.2f && mid.pane.t < from.t && mid.paneR > 1f
                check("S9", "음악 바 위로 끌면 손가락 따라 재생바에서 자라남", follows && rises,
                    "open=${"%.2f".format(open)} pane=${mid.pane} rest=$rest r=${mid.paneR}")
                v.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t0, x0, y0 - lift))
                settle(900)
                check("S9", "놓으면 끝까지 열림", motion.open.value >= 0.99f && lay().pane.t == rest.t, "open=${motion.open.value}")
            }
        }
    }

    private fun handleToFull(id: String) {
        at(1f)
        val hd = lay().handle
        if (hd == null) { check(id, "핸들 있음", false, "no handle"); return }
        drag(hd.cx, hd.cy, hd.cx - w * 0.6f, hd.cy)
        check(id, "핸들을 왼쪽으로 끌면 전체화면", motion.expand.value >= 0.99f, "expand=${motion.expand.value}")
    }

    /** Fold and unfold (the window resized): the handle still works and shows, in the split and in the full window. */
    protected fun foldChecks(inner: Pair<Float, Float>, cover: Pair<Float, Float>) {
        // (a fold changes the display itself, not only the window: the cover screen's or the inner one's)
        fun fold(to: Pair<Float, Float>) { display = maxOf(to.first, to.second) to minOf(to.first, to.second); resize(to.first, to.second) }
        val keep = display
        fold(inner)
        at(1f)
        // F1 (user 12-06 05:52 KST, "스플릿뷰에서 접으면 => 탐색메뉴"; before that the player stayed over the pages): out of
        // the split the pages stay, the music bar under them; unfolded, the split is back
        fold(cover)
        check("F1", "스플릿뷰에서 접으면 탐색 화면 + 하단 재생바", !kind().split && lay().handle == null && motion.open.value <= 0.01f && bar(w).mini != null,
            "kind=${kind()} open=${motion.open.value} mini=${bar(w).mini}")
        fold(inner)
        check("F1", "펴면 다시 스플릿", kind().split && motion.open.value >= 0.99f && motion.expand.value <= 0.01f, "open=${motion.open.value} expand=${motion.expand.value}")
        fold(cover)
        bar(w).mini?.let { tap(it.l + 60f, it.cy) }
        check("F1", "접은 화면의 재생바를 누르면 플레이어", motion.open.value >= 0.99f, "open=${motion.open.value}")
        fold(inner)
        check("F1", "거기서 펴면 스플릿", kind().split && motion.open.value >= 0.99f && motion.expand.value <= 0.01f, "open=${motion.open.value} expand=${motion.expand.value}")
        // F5 (user 12-06 05:52 KST, "전체화면에서 접으면 => 플레이어"): out of the full window the player stays, one screen
        handleToFull("F5")
        fold(cover)
        check("F5", "전체화면에서 접으면 플레이어 그대로 (핸들 없음)", !kind().split && lay().handle == null && motion.open.value >= 0.99f, "kind=${kind()} open=${motion.open.value}")
        fold(inner)
        check("F5", "다시 펴면 전체화면", kind().split && motion.open.value >= 0.99f && motion.expand.value >= 0.99f, "open=${motion.open.value} expand=${motion.expand.value}")
        lay().handle?.let { drag(it.cx, it.cy, it.cx + w * 0.45f, it.cy) }
        handleToFull("F2")
        val hd = lay().handle
        if (hd != null) {
            drag(hd.cx, hd.cy, hd.cx + w * 0.45f, hd.cy)
            check("F2", "접었다 펴도 핸들로 스플릿 복귀", motion.expand.value <= 0.01f, "expand=${motion.expand.value}")
        }
        // folded while full screen, then unfolded: the handle waits at the left edge and works
        handleToFull("F3")
        fold(cover)
        fold(inner)
        val p = lay().handle
        val bb = shot()
        check("F3", "전체화면에서 접었다 펴도 핸들 보임", p != null && bright(bb, Layout.PARKED_X, h / 2f) > 150,
            "expand=${motion.expand.value} handle=$p brightness=${bright(bb, Layout.PARKED_X, h / 2f)}")
        if (p != null) {
            drag(p.cx, p.cy, p.cx + w * 0.45f, p.cy)
            check("F3", "전체화면에서 접었다 펴도 핸들 동작", motion.expand.value <= 0.01f, "expand=${motion.expand.value}")
        }
        // closed on the cover screen, then unfolded: the player opens beside the pages
        fold(cover)
        at(0f)
        fold(inner)
        check("F4", "바깥에서 플레이어 닫고 펴면 옆에 열림", motion.open.value >= 0.99f && motion.expand.value <= 0.01f, "open=${motion.open.value}")
        // F7 (와이드 폴드 self test 12-20: after split screen the sheet rested at 0.013): the window changes under a finger
        // that is pulling the sheet up from the strip (the drag's detector starts again for the new window and never
        // hears of that finger's let-go): the sheet goes back to its end; the finger then lifted changes nothing
        run {
            fold(inner)
            at(1f)
            val st = lay().strip
            val t = press(st.cx, st.cy, st.cx, st.cy - 60f, steps = 10)
            val mid = motion.sheet.value
            fold(cover)
            val after = motion.sheet.value
            act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, st.cx, st.cy - 60f))
            settle(800)
            check("F7", "재생 중 줄을 끄는 중에 접으면 곡 시트가 제자리로 (중간에 멈추지 않음)",
                mid > 0.02f && after <= 0.001f && motion.sheet.value <= 0.001f, "sheet mid=$mid after fold=$after after lift=${motion.sheet.value}")
            fold(inner)
            at(1f)
        }
        // F6 (b32, user "여기서 열면 스플릿뷰일지 전체화면일지 옵션 토글로 주자"): a player opened on the cover screen and
        // then unfolded takes the whole window when Settings > 화면 says so, and stands beside the pages by default
        run {
            val prefs = app.browse.prefs
            fold(cover)
            at(0f)
            bar(w).mini?.let { tap(it.l + 60f, it.cy) }
            val opened = motion.open.value >= 0.99f
            prefs.edit().putString(com.oneuibook.siren.next.UNFOLD_PLAYER, com.oneuibook.siren.next.UNFOLD_FULL).apply()
            fold(inner)
            check("F6", "접은 화면에서 연 플레이어: 설정이 전체화면이면 펴도 전체화면", opened && kind().split && motion.open.value >= 0.99f && motion.expand.value >= 0.99f,
                "opened=$opened open=${motion.open.value} expand=${motion.expand.value}")
            // (and from then on it is the full window through a fold and back, as any full window: F5)
            fold(cover)
            fold(inner)
            check("F6", "그 뒤로 접었다 펴도 전체화면 그대로", motion.open.value >= 0.99f && motion.expand.value >= 0.99f,
                "open=${motion.open.value} expand=${motion.expand.value}")
            fold(cover)
            at(0f)
            bar(w).mini?.let { tap(it.l + 60f, it.cy) }
            prefs.edit().putString(com.oneuibook.siren.next.UNFOLD_PLAYER, com.oneuibook.siren.next.UNFOLD_SPLIT).apply()
            fold(inner)
            check("F6", "설정이 스플릿뷰(기본)이면 펴면 스플릿", motion.open.value >= 0.99f && motion.expand.value <= 0.01f,
                "open=${motion.open.value} expand=${motion.expand.value}")
            prefs.edit().remove(com.oneuibook.siren.next.UNFOLD_PLAYER).apply()
        }
        display = keep
    }

    /** Runs the checks that fit each window in turn. */
    protected fun windows(vararg ws: Pair<Float, Float>) {
        for ((ww, hh) in ws) {
            resize(ww, hh)
            pageChecks()
            playFromList()
            if (kind().split) splitChecks() else playerChecks()
            gestureChecks()
            menuChecks()
        }
    }

    /**
     * 내 기기 음악 (0.0.8, user 12-06 "로컬 파일을 0.0.8에": the old app's local source): without the permission its home
     * asks for it; with it the home lists the device's albums and songs, a song plays through the on-device player and
     * Spotify's side lets go, an album's page plays in track order with its numbers, the sort chips sort, ⏭ goes on in
     * the album, the library lists its rows, and Spotify's play takes the player back.
     */
    protected fun localChecks() {
        val R = com.oneuibook.siren.next.R.string::class.java
        fun str(name: String) = app.getString(R.getField(name).getInt(null))
        val m = app.browse
        val keep = app.store.value
        at(0f)
        m.pickSource(com.oneuibook.siren.next.state.Source.LOCAL)
        m.select(Tab.HOME); m.select(Tab.HOME); settle(1200)
        check("LM1", "내 기기 음악, 권한 없음: 홈에 권한 안내와 버튼", textAt(str("local_permission")) != null && textAt(str("allow")) != null, allTexts())
        localAllowed = true
        app.library.reload(); settle(1200)
        val album = textAt("Garage Tapes")
        check("LM2", "권한 있음: 홈에 인사말, 최근 추가 앨범, 모든 노래", textAt(str("recently_added")) != null && album != null &&
            textAt(str("all_songs")) != null && listOf("greet_morning", "greet_afternoon", "greet_evening").any { textAt(str(it)) != null }, allTexts())
        // a song of "모든 노래" plays on the device's own player
        f.sent.clear()
        var song = textAt("Amber Road")?.takeIf { it.second < h - 150f }
        var tries = 0
        while (song == null && tries++ < 4) { drag(w / 2f, h * 0.7f, w / 2f, h * 0.4f); song = textAt("Amber Road")?.takeIf { it.second < h - 150f } }
        if (song == null) check("LM3", "홈의 노래 누르면 기기에서 재생", false, "row not on screen: ${allTexts()}")
        else {
            tap(song.first, song.second)
            val st = app.store.value
            check("LM3", "홈의 노래 누르면 기기에서 재생 (Spotify 요청 없음)", st.track?.id?.value == "local:2" && st.playback.playing && app.play.localOwns &&
                f.sent.none { it.startsWith("PUT /me/player/play") }, "track=${st.track?.id?.value} playing=${st.playback.playing} sent=${f.sent.joinToString().take(80)}")
        }
        unfoldBar()
        // the album's page: track order with numbers, play, the sort chips, ⏭
        val al = com.oneuibook.siren.next.browse.LocalPages.groups(app.library.songs, true).first { it.title == "Garage Tapes" }
        m.openItem(al, null); settle(1200)
        val rows = listOf("Amber Road", "Zulu Dawn", "Mellow Tide").map { textAt(it)?.second ?: -1f }
        check("LM4", "앨범 페이지: 트랙 번호 순서 (1 Amber Road, 2 Zulu Dawn, 3 Mellow Tide)", rows.all { it > 0f } && rows[0] < rows[1] && rows[1] < rows[2] &&
            textAt(str("sort_track")) != null, "y=$rows ${allTexts()}")
        val playBtn = textAt(str("play"))
        if (playBtn == null) check("LM5", "앨범 페이지 재생 버튼", false, allTexts())
        else {
            tap(playBtn.first, playBtn.second)
            val st = app.store.value
            check("LM5", "재생 버튼: 첫 트랙부터, 이어질 곡은 앨범 순서, 출처는 앨범", st.track?.title == "Amber Road" &&
                st.upNext.map { it.title } == listOf("Zulu Dawn", "Mellow Tide") && st.context.name == "Garage Tapes",
                "track=${st.track?.title} next=${st.upNext.map { it.title }} ctx=${st.context.name}")
            app.play.next(); settle(300)
            check("LM6", "다음 곡: 앨범의 다음 트랙", app.store.value.track?.title == "Zulu Dawn", "track=${app.store.value.track?.title}")
        }
        val byTitle = textAt(str("sort_title"))
        if (byTitle == null) check("LM7", "정렬 칩 보임", false, allTexts())
        else {
            tap(byTitle.first, byTitle.second); settle(600)
            val ys = listOf("Amber Road", "Mellow Tide", "Zulu Dawn").map { textAt(it)?.second ?: -1f }
            check("LM7", "정렬 칩 '제목': 제목 순서로 바뀜", ys.all { it > 0f } && ys[0] < ys[1] && ys[1] < ys[2], "y=$ys")
            f.prefs.edit().remove("lsort_album").commit()
        }
        m.back(); settle(400)
        // the library's rows, and a search on the device
        m.select(Tab.LIBRARY); settle(900)
        check("LM8", "보관함: 모든 노래, 앨범, 아티스트 줄과 곡 수", textAt(str("all_songs")) != null && textAt(str("lib_albums")) != null &&
            textAt(str("lib_artists")) != null && textAt(app.getString(com.oneuibook.siren.next.R.string.n_tracks, 5)) != null, allTexts())
        m.select(Tab.SEARCH); m.search.submit("night"); settle(1500)
        check("LM9", "검색: 기기의 노래에서 찾음 (아티스트 Night Owl의 두 곡)", textAt("Quiet Hours") != null && textAt("Paper Moon") != null &&
            textAt("Amber Road") == null, allTexts())
        m.search.submit(""); m.closeSearch(); settle(300)
        // LM11 (내 기기 음악, cover back: it said "앨범 정보 없음" for a song on the device): the playing song's album from
        // the library, in track order; a tap plays it from there
        run {
            val al2 = com.oneuibook.siren.next.browse.LocalPages.groups(app.library.songs, true).first { it.title == "Garage Tapes" }
            m.openItem(al2, null); settle(1000)
            textAt(str("play"))?.let { tap(it.first, it.second) }
            m.back(); settle(400)
            at(1f)
            val c = lay().cover
            hold(c.cx, c.t + c.h * 0.4f)
            settle(1500)
            val pane = lay().pane.let { p -> LBox(p.l, p.t, p.r, lay().plateau.t) }
            val rows = listOf("Amber Road", "Zulu Dawn", "Mellow Tide").map { textIn(it, pane)?.second ?: -1f }
            val mellow = textIn("Mellow Tide", pane)
            if (mellow != null) { tap(mellow.first, mellow.second); settle(600) }
            check("LM11", "기기 곡의 커버 뒷면: 앨범 곡이 트랙 순서로, 누르면 그 곡부터 재생",
                rows.all { it > 0f } && rows[0] < rows[1] && rows[1] < rows[2] && app.store.value.track?.title == "Mellow Tide" && app.play.localOwns,
                "y=$rows track=${app.store.value.track?.title} " + allTexts())
            at(0f)
        }
        // Spotify's play takes the player back: the on-device player lets go
        app.play.playUris(listOf("spotify:track:t1"), 0); settle(300)
        check("LM10", "Spotify 재생을 시작하면 기기 재생은 놓음", !app.local.active && !app.play.localOwns, "active=${app.local.active}")
        // back as it was for the checks after this
        m.pickSource(com.oneuibook.siren.next.state.Source.SPOTIFY)
        m.select(Tab.HOME); m.select(Tab.HOME)
        app.store.update { keep.copy(playback = keep.playback.copy(reportedAtMs = SystemClock.elapsedRealtime())) }
        settle(1200)
    }

    /**
     * The player's menus (diff 17–23, b30): ⋮ raises the song's sheet, the output label its popover, Aa the lyrics'
     * popover (size steps keep it open), ＋ likes at once and raises the playlists; Back closes the menu and nothing else.
     */
    /**
     * 이어서 재생 (b30, user "플레이리스트에서 틀었는데 대기 하나도 안나옴"; diff items 29-32, old loadQueue): a row plays from
     * that song and the rows up to it go; the ∞ capsule and the way to the playlist it plays from are there; the way
     * leaves the player for that playlist's page.
     */
    /**
     * The cover's gestures (diff items 35-39, 43; old U1 4.4/4.5, pager, toggleFlip, goArtist): one column, a swipe left on
     * the cover asks for the next song, a long press turns it over to its album and a tap on the album's picture turns it
     * back, the artist's name opens the artist's page and shuts the player; two columns, a tap on the cover opens the lyrics
     * beside it and a second tap shuts them; a drag down on the player (the split's pane too) shuts it to the music bar.
     */
    protected fun gestureChecks() {
        at(1f)
        val l = lay()
        val c = l.cover
        if (kind() != WindowKind.PHONE_SIDE && kind() != WindowKind.SHORT_SIDE) {
            // G7 (Ally QA 12-06: after a quick tap on the cover it stayed risen, 3.5 % bigger, for good; in the full window
            // that put the cover's edge and its melt about 10dp further right than 0.20.0's): a quick tap leaves the cover
            // as it was (old: the rise starts only as the long press counts, and goes back on letting go)
            val b0 = shot()
            tap(c.cx, c.t + c.h * 0.3f)
            settle(900)
            val b1 = shot()
            // (the most any pixel of the cover's upper half changed: risen, the picture's edges move by up to 7dp)
            var grown = 0
            var yy = c.t + 8f
            while (yy < c.t + c.h * 0.5f) {
                var xx = c.l + 8f
                while (xx < c.r - 8f) {
                    val p = b0.getPixel((xx * d).toInt(), (yy * d).toInt()); val q = b1.getPixel((xx * d).toInt(), (yy * d).toInt())
                    grown = maxOf(grown, kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)), kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)), kotlin.math.abs((p and 255) - (q and 255)))
                    xx += 2f
                }
                yy += 2f
            }
            check("G7", "커버를 짧게 눌렀다 떼면 커버가 커진 채 남지 않음", grown < 12, "most=$grown cover=$c")
            app.store.update { it.copy(upNext = listOf(Track(TrackId("spotify:t2"), "밤양갱", "비비"))) }
            settle(200)
            f.sent.clear()
            val y = c.t + c.h * 0.4f
            drag(c.cx + c.w * 0.3f, y, c.cx - c.w * 0.3f, y, steps = 8, settleMs = 400)
            check("G1", "커버 왼쪽으로 밀면 다음 곡", f.sent.any { it.startsWith("POST /me/player/next") }, "cover=$c pane=${l.pane} preview=${l.preview} " + f.sent.joinToString().take(120))
            settle(3600)
            // G8 (b42, user "앨범 스크롤 하면 한틱씩 튄다"): from the moment the pulled cover is out and the next one stands
            // in its place, through the song changing under it, every frame shows the next song's cover there. The
            // incoming cover was read from the queue on each frame, so it became the song after the next (here one with
            // no picture: the dim square) once the queue moved on, and went a frame before the stage was back.
            run {
                val keep = app.store.value
                val t2 = Track(TrackId("spotify:t2"), "밤양갱", "비비", artUrl = "https://i.scdn.co/image/t2")
                val t3 = Track(TrackId("spotify:t3"), "셋째 곡", "셋")
                app.store.update { it.copy(upNext = listOf(t2, t3)) }
                var n = 0
                while (app.art.ready.value[t2.id]?.whole != true && n++ < 100) settle(100)
                drag(c.cx + c.w * 0.3f, y, c.cx - c.w * 0.3f, y, steps = 8, settleMs = 400)
                // (the cover's middle: the picture's circle; mean difference per channel between two frames there)
                fun apart(a: Bitmap, b: Bitmap): Int {
                    var sum = 0L; var cnt = 0
                    var yy = c.t + c.h * 0.2f
                    while (yy < c.t + c.h * 0.8f) {
                        var xx = c.l + c.w * 0.2f
                        while (xx < c.l + c.w * 0.8f) {
                            val p = a.getPixel((xx * d).toInt(), (yy * d).toInt()); val q = b.getPixel((xx * d).toInt(), (yy * d).toInt())
                            sum += kotlin.math.abs((p shr 16 and 255) - (q shr 16 and 255)) + kotlin.math.abs((p shr 8 and 255) - (q shr 8 and 255)) + kotlin.math.abs((p and 255) - (q and 255))
                            cnt += 3
                            xx += 4f
                        }
                        yy += 4f
                    }
                    return (sum / maxOf(1, cnt)).toInt()
                }
                val held = shot()
                app.store.update { it.copy(track = t2, upNext = listOf(t3)) }
                val frames = ArrayList<Bitmap>()
                repeat(14) { Frames.run(16); frames += shot() }
                settle(700)
                val end = shot()
                val each = frames.map { apart(it, end) }
                check("G8", "커버를 밀어 곡이 바뀌는 동안 매 프레임 다음 곡 커버가 제자리에 (한 틱 튐 없음)",
                    app.art.ready.value[t2.id]?.whole == true && apart(held, end) < 12 && each.all { it < 12 }, "held=${apart(held, end)} frames=$each")
                app.store.update { keep }
                settle(900)
            }
            // G9 (b42, user "버튼으로 다음곡 하면 넘어가지 않고 탁탁 바뀜"; old skipByButton): ⏭ slides the cover out and the
            // next one in, 200 ms; since 0.0.17 (skip latency K1) the song is asked for at the press, during the slide.
            run {
                val keep = app.store.value
                val t2 = Track(TrackId("spotify:t2"), "밤양갱", "비비", artUrl = "https://i.scdn.co/image/t2")
                // (G8 put the song back: the queue is asked for again on a worker thread and its (empty) answer replaced
                // the list set here a moment later or not, so ⏭ found no song beside and asked at once now and then.
                // Let that and G8's cover hold (CoverMoves.HOLD_MS, 3 s) end first, then set the list.)
                settle(3200)
                app.store.update { it.copy(upNext = listOf(t2)) }
                settle(300)
                val pl = lay().plateau
                val nx = com.oneuibook.siren.next.layout.PlateauRows.of(pl.w, 0f, lay().form)[com.oneuibook.siren.next.layout.PlateauRows.Part.NEXT].box.offset(pl.l, pl.t)
                f.sent.clear()
                val t = SystemClock.uptimeMillis()
                val v = act.window.decorView
                v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, nx.cx, nx.cy))
                Frames.run(32)
                v.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, nx.cx, nx.cy))
                Frames.run(96)
                val early = f.sent.any { it.startsWith("POST /me/player/next") }
                settle(600)
                // (asked once; the fixture's speaker makes the request go out a second time with its id)
                val asked = f.sent.count { it.startsWith("POST /me/player/next") }
                // (0.0.15 skip latency K1: the song is asked for at the press, the slide running meanwhile; it was asked only
                // after the 200 ms slide, 310–450 ms after the press with the fade)
                check("G9", "⏭ 버튼: 누르는 순간 다음 곡 요청, 커버는 그동안 밀려 나감 (곡 넘김 K1)", early && asked >= 1, "early=$early asked=$asked next=$nx up=${app.store.value.upNext.map { it.id.value }} " + f.sent.joinToString().take(120))
                settle(3600)
                app.store.update { keep }
                settle(600)
            }
            val name = "Album Supernova Love"
            hold(c.cx, c.t + c.h * 0.4f)
            settle(1500)
            val head = textIn(name, LBox(l.pane.l, l.pane.t, l.pane.r, maxOf(c.b, l.preview.b)))
            check("G2", "커버 길게 누르면 앨범으로 뒤집힘", head != null, "cover=$c preview=${l.preview} ly=${motion.lyrics.value} " + allTexts())
            // (old setTopInset: the album side starts 24dp under the status bar, 52 in the pane beside the pages; Ally QA
            // 12-06: Next's began 12dp higher and the same tap fell one row up)
            nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BACK_THUMB }?.let { th ->
                val want = l.pane.t + spec().insets.top + if (kind().split && motion.expand.value < 0.5f) 52f else 24f
                // (the row's top: the picture's, or the album's name's where two lines of it make the row taller)
                // (the name on the album side itself, in the player's pane: the pages beside it can show the same album)
                val nameTop = nodes().filter { n -> n.boundsInRoot.left >= l.pane.l * d - 1f && texts(n).any { it == name } }.minOfOrNull { it.boundsInRoot.top } ?: Float.MAX_VALUE
                val rowTop = minOf(th.boundsInRoot.top, nameTop) / d
                check("G2", "뒤집힌 앨범 면이 상태바 아래 24dp(분할 칸 52dp)에서 시작", kotlin.math.abs(rowTop - want) < 1.5f, "row top=$rowTop thumb top=${th.boundsInRoot.top / d} want=$want")
            } ?: check("G2", "뒤집힌 앨범 면의 그림", false, "not found")
            if (head != null) {
                // the album's picture sits left of its name (64dp, 16dp in)
                tap(l.pane.l + 16f + 32f, head.second + 8f)
                settle(600)
                check("G2", "앨범 그림 누르면 다시 커버", textIn(name, LBox(l.pane.l, l.pane.t, l.pane.r, maxOf(c.b, l.preview.b))) == null, allTexts())
            }
            run {
                // b83 items 6, 6b and 5 (user 12-12, album side of Mercury with the plateau up): the album's songs end 8dp
                // over the preview's drawn line; the queue coming turns the cover back (nothing of the album side through
                // the sheet); the album's name opens the album's page, its cover along (item 7)
                fun tags() = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
                val drv = com.oneuibook.siren.next.selftest.SelfTest.drive as? PlayerDrive
                at(1f)
                settle(400)
                // (the cover where it is now)
                val cc = lay().cover
                hold(cc.cx, cc.t + cc.h * 0.4f)
                settle(1500)
                val flipped = TAG_BACK_THUMB in tags()
                val (end, top) = drv?.albumEnd?.invoke() ?: (Float.NaN to Float.NaN)
                val pre = lay().preview
                val clear = pre.h <= 1f || (!end.isNaN() && !top.isNaN() && end <= top - 7.5f)
                check("B83-6", "앨범면: 곡 목록이 미리보기 가사 줄 8dp 위에서 끝남", flipped && clear, "flipped=$flipped end=$end top=$top preview=$pre")
                at(1f, sheet = 1f)
                settle(800)
                check("B83-6b", "앨범면에서 다음 곡 목록 열면 커버로 돌아가고 앨범면이 비치지 않음",
                    TAG_BACK_THUMB !in tags(), "tags=${tags().filter { it.startsWith("back") }}")
                at(1f)
                settle(600)
                hold(cc.cx, cc.t + cc.h * 0.4f)
                settle(1500)
                val album = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BACK_ALBUM }?.boundsInRoot
                if (album == null) check("B83-5", "앨범면 앨범 이름", false, "not found")
                else {
                    // (b83 items 7 + 8, user 12-12 "움직이는 커버 여기서도" / "앨범 설명": the album page asks for its moving
                    // cover and its editor's notes; made-up stores stand in for Apple)
                    val keepMotion = app.motion; val keepNotes = app.notes; val keepFollow = app.followAlbumPage
                    val mdir = File(app.cacheDir, "beh_album_motion").apply { deleteRecursively(); mkdirs() }
                    val pm = com.oneuibook.siren.next.art.MotionStore(mdir, { it.run() },
                        albumOf = { com.oneuibook.siren.next.art.MotionStore.Look(null) },
                        squareOf = { com.oneuibook.siren.next.art.MotionStore.Look("https://mvod.itunes.apple.com/a/P.m3u8") },
                        fileOf = { com.oneuibook.siren.next.art.AppleMotion.OneFile("https://mvod.itunes.apple.com/a/c.mp4", 1080, 1080) to "" },
                        asking = { true },
                        fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); com.oneuibook.siren.next.art.CanvasStore.Fetched.OK },
                        strip = { a, b -> a.copyTo(b, true); intArrayOf(1080, 1080) }, firstPicture = { _, _ -> false },
                        recordFile = File(mdir, "record.json"))
                    val pn = com.oneuibook.siren.next.art.AlbumNotes(File(mdir, "notes.json"), { it.run() }, albumOf = { k, f -> pm.appleAlbum(k, f) },
                        read = { Triple(com.oneuibook.siren.next.art.AppleMotion.Notes("Made-up short line.", "Made-up long text.", "editorialNotes"), "", false) })
                    val asked = ArrayList<String>()
                    app.motion = pm; app.notes = pn
                    app.followAlbumPage = { uri, artist, _, cover ->
                        asked += "$uri|$artist|$cover"
                        val key = com.oneuibook.siren.next.art.MotionStore.pageKey(uri)
                        val find = { com.oneuibook.siren.next.art.MotionStore.Look("1649434996") }
                        if (cover) pm.followPage(key, find)
                        pn.follow(key, find)
                    }
                    tap(album.center.x / d, album.center.y / d)
                    settle(900)
                    val route = app.browse.stack().lastOrNull()
                    val item = (route as? com.oneuibook.siren.next.browse.Route.Detail)?.item
                    check("B83-5", "앨범면 앨범 이름 누르면 그 앨범 페이지로 (커버 그림 함께), 플레이어 내려감",
                        item?.type == "album" && item.image != null && (if (kind().split) motion.expand.value <= 0.01f else motion.open.value <= 0.01f),
                        "route=$route open=${motion.open.value}")
                    settle(600)
                    fun box(tag: String) = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }?.boundsInRoot
                    val mv = box("album_motion")
                    check("B83-7", "앨범 페이지: 같은 앨범의 움직이는 커버가 커버 자리에 (정사각)",
                        asked.any { it.endsWith("|true") && it.startsWith(item?.uri ?: "-") } && mv != null && mv.width > 100f &&
                            kotlin.math.abs(mv.width - mv.height) < 2f,
                        "asked=$asked motion=$mv")
                    val nb = box("album_notes")
                    var whole = false
                    if (nb != null) {
                        // (the notes may sit under the bars on a short window now the cover runs across the top: their
                        // own click, not a touch at where they are)
                        nodes().filter { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick) != null && it.boundsInRoot.contains(nb.center) }
                            .minByOrNull { it.boundsInRoot.width * it.boundsInRoot.height }?.config?.get(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke()
                        settle(900)
                        whole = box("album_notes_full") != null
                    }
                    check("B83-8", "앨범 페이지: Apple Music 앨범 소개 두 줄 + 더 보기, 누르면 전체", nb != null && whole, "notes=$nb whole=$whole")
                    app.motion = keepMotion; app.notes = keepNotes; app.followAlbumPage = keepFollow
                    if (route != null) app.browse.back()
                }
            }
            at(1f)
            val pl = lay().plateau
            val who = textIn("IVE", pl)
            if (who == null) check("G3", "플래토 아티스트 이름 보임", false, allTexts())
            else {
                tap(who.first, who.second)
                settle(900)
                val top = app.browse.stack().lastOrNull()
                check("G3", "아티스트 이름 누르면 아티스트 페이지로, 플레이어 내려감",
                    top is com.oneuibook.siren.next.browse.Route.Artist && (if (kind().split) motion.expand.value <= 0.01f else motion.open.value <= 0.01f),
                    "top=$top open=${motion.open.value} expand=${motion.expand.value}")
                if (top != null) app.browse.back()
            }
            if (kind().split) {
                at(1f, 0f)
                val c2 = lay().cover
                drag(c2.cx, c2.t + 30f, c2.cx, c2.t + 30f + h * 0.45f)
                check("G5", "스플릿 창 아래로 끌면 닫혀 음악 바로", motion.open.value <= 0.01f, "open=${motion.open.value}")
            }
        }
        // T1 (diff items 13-14, old layoutBleed stripOneLine): the phone strip says "Playing from" on top; the output's
        // name sits beside its icon on the playlist's line where both fit, else after "Playing from · " on the top line.
        // (A Connect speaker here: this phone's own output would start the media session, which Robolectric cannot bind.)
        if (kind() == WindowKind.PHONE) {
            val keep = app.store.value
            val from = app.getString(com.oneuibook.siren.next.R.string.strip_playing_from)
            val tv = "Living room TV"
            fun ctx(n: String) = com.oneuibook.siren.next.state.PlayContext(com.oneuibook.siren.next.state.ContextKind.PLAYLIST, n, null, "spotify:playlist:pl9")
            app.store.update { it.copy(context = ctx("Mix")) }
            at(1f); settle(300)
            val st = lay().strip
            val one = textIn(from, st) != null && textIn(tv, st) != null
            app.store.update { it.copy(context = ctx("A playlist with a very long name that fills the strip")) }
            settle(300)
            val two = textIn("$from · $tv", st) != null && textIn(tv, st) == null
            check("T1", "재생 중 줄: 짧으면 기기 이름이 아이콘 옆 한 줄, 길면 '재생 중 · 기기'", one && two, "one=$one two=$two ${allTexts()}")
            // T2 (Ally QA 12-06, old fromCount): the number of songs follows the playlist's name on the phone's strip.
            app.store.update { it.copy(context = ctx("Mix").copy(count = 6)) }
            settle(300)
            check("T2", "재생 중 줄: 플레이리스트 이름 뒤에 곡 수", textIn("Mix", st) != null && textIn("6", st) != null, allTexts())
            // T3 (Ally QA 12-06: the times sat above the quality between them, the title higher than old): each line of the
            // plateau is laid at its own height and centred in its row (old Ui.text), not stretched to the row and left
            // at its top: the title 24sp is about 28dp tall, the times 12sp about 14dp, and both sit mid-row.
            val pl = lay().plateau
            val title = app.store.value.track?.title.orEmpty()
            val tl = lineIn(Regex(Regex.escape(title)), pl)
            val tm = lineIn(Regex("\\d+:\\d\\d"), pl)
            // (the rows of the old card: the title 34dp from 20dp down, the times 16dp centred 35dp under the bar's 92dp;
            // b67 "플래토 상하 좀 더 줄이지?": the title Classic.bleedPad down; 12-12 "재생바와 아티스트 사이 간격 복구": the bar
            // 72dp under the title again)
            val pad = com.oneuibook.siren.next.layout.Classic.bleedPad(false)
            val okTitle = tl != null && tl.first in 26f..31f && kotlin.math.abs(tl.second - (pl.t + pad + 33.9f / 2f)) <= 1f
            val okTime = tm != null && tm.first in 12.5f..15.5f &&
                kotlin.math.abs(tm.second - (pl.t + pad + 72f + 35f)) <= 1f
            check("T3", "제목·시간 글자가 줄 가운데 (0.20.0과 같은 높이)", okTitle && okTime, "title=$tl time=$tm plateau.t=${pl.t}")
            app.store.update { it.copy(output = keep.output, context = keep.context) }
            settle(300)
        }
        run {
            at(1f, if (kind().split) 1f else 0f)
            val l2 = lay()
            // (two columns: the plateau beside the cover)
            if (l2.cover.r <= l2.plateau.l + 1f) {
                val c2 = l2.cover
                tap(c2.cx, c2.cy)
                settle(900)
                val opened = motion.lyrics.value >= 0.99f
                tap(lay().cover.cx, lay().cover.cy)
                settle(900)
                check("G4", "두 칸: 커버 누르면 옆에 가사, 다시 누르면 닫힘", opened && motion.lyrics.value <= 0.01f,
                    "opened=$opened now=${motion.lyrics.value}")
                // G6 (Ally QA 12-06): the old two-column cover has no long press, so a finger held on it and let go opens
                // the lyrics all the same (Next did nothing).
                hold(lay().cover.cx, lay().cover.cy, 700)
                val held = motion.lyrics.value >= 0.99f
                tap(lay().cover.cx, lay().cover.cy)
                settle(900)
                check("G6", "두 칸: 커버를 길게 눌렀다 떼도 가사가 열림", held && motion.lyrics.value <= 0.01f, "held=$held now=${motion.lyrics.value}")
            }
        }
        at(1f, if (kind().split) 1f else 0f)
    }

    protected fun queueChecks() {
        val R = com.oneuibook.siren.next.R.string::class.java
        fun str(name: String) = app.getString(R.getField(name).getInt(null))
        val keep = app.store.value
        app.store.update {
            it.copy(upNext = listOf(Track(TrackId("spotify:t2"), "밤양갱", "비비"), Track(TrackId("spotify:t3"), "Hype Boy", "NewJeans")),
                context = com.oneuibook.siren.next.state.PlayContext(com.oneuibook.siren.next.state.ContextKind.PLAYLIST, "Night Drive", null, "spotify:playlist:pl9"))
        }
        at(1f, if (kind().split) 1f else 0f)
        motion.openQueue()
        settle(900)
        val row = textAt("Hype Boy")
        val go = textAt(str("go_current_playlist"))
        check("Q2", "대기열에 '현재 재생목록으로 이동'", go != null, "go=$go ${allTexts()}")
        // Q4 / Q5 (b32, user "전체화면 스플릿뷰에서 다음에 재생 패널 열었을때 삼점메뉴랑 가사버튼 겹침, 정렬 안맞음, 가사
        // 안눌림"): beside the cover the queue's capsules sit on ⋮'s row and end left of ⋮, and the lyrics capsule gives the
        // place to the lyrics. (Q4 was "30dp under the status bar, as 0.20.0", cloud compare 12-06: changed on the user's
        // word; Next's full window had the row 4dp under the status bar, its last capsule under ⋮, which took the tap.)
        if (lay().sheetTravel <= 1f) {
            val cap = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_QUEUE_LYRICS }?.boundsInRoot
            val more = lay().more
            val pane = lay().sheetPanel
            val over = more.l < pane.r && more.r > pane.l
            check("Q4", "두 칸: 대기열 버튼 줄이 ⋮ 줄에 있고 ⋮ 왼쪽에서 끝남", cap != null && kotlin.math.abs(cap.center.y / d - more.cy) <= 2f &&
                (!over || cap.right / d <= more.l - 2f), "capsule=${cap?.let { "${it.left / d},${it.top / d},${it.right / d},${it.bottom / d}" }} more=$more pane=$pane")
            if (cap != null) {
                tap(cap.center.x / d, cap.center.y / d)
                settle(900)
                val swapped = motion.sheet.value <= 0.01f && motion.lyrics.value >= 0.99f
                check("Q5", "두 칸: 대기열의 가사 버튼을 누르면 가사가 열림", swapped || motion.second == Panel.LYRICS,
                    "sheet=${motion.sheet.value} lyrics=${motion.lyrics.value} second=${motion.second}")
                motion.dropSecond()
                at(1f, if (kind().split) 1f else 0f)
                motion.openQueue()
                settle(900)
            }
        }
        if (row == null) check("Q1", "대기열 곡 보임", false, allTexts())
        else {
            f.sent.clear()
            tap(row.first, row.second)
            val sent = f.sent.filter { it.startsWith("PUT /me/player/play") }
            check("Q1", "대기열 곡 누르면 그 곡부터 재생 요청, 그 위 곡들은 빠짐", sent.isNotEmpty() && app.store.value.upNext.none { it.title == "Hype Boy" || it.title == "밤양갱" },
                "sent=$sent upNext=${app.store.value.upNext.map { it.title }}")
        }
        app.store.update { it.copy(upNext = listOf(Track(TrackId("spotify:t9"), "Next One", "Someone"))) }
        settle(300)
        val go2 = textAt(str("go_current_playlist"))
        if (go2 != null) {
            tap(go2.first, go2.second)
            settle(900)
            val top = app.browse.stack().lastOrNull()
            check("Q3", "'현재 재생목록으로 이동' 누르면 그 재생목록 페이지로", (top as? com.oneuibook.siren.next.browse.Route.Detail)?.item?.uri == "spotify:playlist:pl9" &&
                motion.sheet.value <= 0.01f, "top=$top sheet=${motion.sheet.value}")
            if (top != null) app.browse.back()
        }
        app.store.update { it.copy(upNext = keep.upNext, context = keep.context, track = keep.track) }
        motion.info = false
        at(1f, if (kind().split) 1f else 0f)
        settle(300)
    }

    protected fun menuChecks() {
        val R = com.oneuibook.siren.next.R.string::class.java
        fun str(name: String) = app.getString(R.getField(name).getInt(null))
        at(1f)
        val more = lay().more
        if (more.w > 1f) {
            tap(more.cx, more.cy)
            check("M1", "⋮ 누르면 곡 시트 (Spotify에서 열기…)", textAt(str("open_in_spotify")) != null, allTexts())
            back()
            check("M1", "뒤로가기: 시트만 닫히고 플레이어는 그대로", textAt(str("open_in_spotify")) == null && motion.open.targetValue >= 1f,
                "open=${motion.open.targetValue} ${allTexts()}")
        }
        // the output's icon at the strip's right end (old actionPill device button; the full plateau shows no device)
        val st = lay().strip
        val dev = if (lay().stripAlpha > 0.5f && st.h > 1f) (st.r - 28f) to st.cy else null
        if (dev == null) check("M2", "재생 중 줄의 기기 아이콘 보임", false, "strip=$st a=${lay().stripAlpha}")
        else {
            tap(dev.first, dev.second)
            val row = textAt(str("open_spotify_app"))
            check("M2", "기기 아이콘 누르면 그 자리에서 기기 팝업", row != null && kotlin.math.abs(row.second - dev.second) < h * 0.6f, "label=$dev row=$row")
            back()
            check("M2", "뒤로가기: 기기 팝업만 닫힘", textAt(str("open_spotify_app")) == null && motion.open.targetValue >= 1f, "open=${motion.open.targetValue}")
        }
        at(1f, lyrics = 1f)
        val aa = textAt("Aa")
        if (aa == null) check("M3", "가사 화면 Aa 보임", false, allTexts())
        else {
            val lp = app.browse.lyrics
            // (0.0.7 feedback 13: Aa changes the size of the page shown, this screen's)
            // (0.0.9 feedback 3: in a foldable's split the cover screen's size, the main screen's in the full window)
            val sz = com.oneuibook.siren.next.settings.LyricsPrefs.Size.of(
                com.oneuibook.siren.next.settings.LyricsPrefs.mainSizes(w, h, kind() == WindowKind.FOLD_SPLIT, motion.expand.value >= 1f), page = true)
            // (0.0.8 b49 feedback 3: the size is in sp, 1sp a step)
            lp.setSp(sz, 26f)
            tap(aa.first, aa.second)
            val minus = str("lyrics_size") + " − (26sp)"
            val at0 = textAt(minus)
            check("M3", "Aa 누르면 가사 팝업 (글자 크기…)", at0 != null, allTexts())
            if (at0 != null) {
                tap(at0.first, at0.second)
                check("M3", "글자 크기 −는 팝업을 닫지 않고 값이 바뀜", textAt(str("lyrics_size") + " − (25sp)") != null && lp.sp(sz) == 25f, "sp=${lp.sp(sz)}")
                // (b52 QA: the + row said the old size after a tap on −)
                check("M3", "− 한 번에 + 줄도 같은 크기", textAt(str("lyrics_size") + " + (25sp)") != null, allTexts())
            }
            back()
            check("M3", "뒤로가기: 팝업만 닫히고 가사는 그대로", textAt(str("lyrics_size") + " − (25sp)") == null && motion.lyrics.targetValue >= 1f,
                "lyrics=${motion.lyrics.targetValue}")
            lp.setSp(sz, sz.baseSp)
        }
        // M5 (b32 item 8, user: the lyrics' link by hand was not ported): Aa > "가사 직접 연결" raises the link sheet; its
        // search lists the providers' candidates; a tap on one makes its lyrics the song's.
        textAt("Aa")?.let { aa5 ->
            fun shownSource() = (app.lyrics.lyrics.value[track.id] as? LyricsFor.Found)?.lyrics?.source
            fun waitFor(ok: () -> Boolean) { var n = 0; while (!ok() && n++ < 40) { Thread.sleep(25); settle(200) } }
            tap(aa5.first, aa5.second)
            var row = textAt(str("lyrics_hook"))
            if (row == null) { drag(aa5.first, h * 0.62f, aa5.first, h * 0.25f); row = textAt(str("lyrics_hook")) }
            if (row != null) tap(row.first, row.second)
            waitFor { textAt(str("lyrics_hook_search")) != null }
            val find = textAt(str("lyrics_hook_search"))
            val opened = app.linking != null && find != null
            if (find != null) tap(find.first, find.second)
            waitFor { textAt(LinkedProvider.ROW) != null }
            val cand = textAt(LinkedProvider.ROW)
            if (cand != null) tap(cand.first, cand.second)
            waitFor { shownSource() == LinkedProvider.name && app.linking == null }
            check("M5", "Aa > 가사 직접 연결: 시트가 열리고, 검색하면 후보가 나오고, 후보를 누르면 그 가사가 곡의 가사가 됨",
                row != null && opened && cand != null && shownSource() == LinkedProvider.name && app.linking == null,
                "row=$row opened=$opened cand=$cand source=${shownSource()} linking=${app.linking != null} ${allTexts()}")
            app.linking = null
            app.lyricsLink.backToAutomatic(track)
            waitFor { shownSource() == song.source }
            settle(500)
            // M6 (b42 feedback 13, "가사 직접연결할때 내장브라우저로 찾는거"): the sheet's "브라우저로 찾기" opens Siren's own
            // browser on the search for the song's words; no file access and no bridge; a page that is not lyrics says so
            // and stays; 닫기 closes only the browser.
            val B = com.oneuibook.siren.next.browse.LyricsBrowser
            app.linking = track
            waitFor { textAt(str("lyrics_hook_browser")) != null }
            val br = textAt(str("lyrics_hook_browser"))
            if (br != null) tap(br.first, br.second)
            waitFor { B.open != null }
            val o = B.open
            if (o == null) check("M6", "가사 직접 연결 > 브라우저로 찾기: 앱 안 브라우저가 열림", false, "row=$br ${allTexts()}")
            else {
                val sh = org.robolectric.Shadows.shadowOf(o.web)
                val want = B.searchUrl(app.lyricsLink.defaultQuery(track), str("lyrics_hook_search_word"))
                val st = o.web.settings
                check("M6", "가사 직접 연결 > 브라우저로 찾기: 앱 안 브라우저가 곡 검색으로 열림 (파일 접근·브리지 없음)",
                    o.dialog.isShowing && sh.lastLoadedUrl == want && want.startsWith("https://www.google.com/search?q=") && !st.allowFileAccess && !st.allowContentAccess
                        && sh.getJavascriptInterface("siren") == null,
                    "showing=${o.dialog.isShowing} url=${sh.lastLoadedUrl} want=$want file=${st.allowFileAccess} content=${st.allowContentAccess}")
                sh.pushEntryToHistory("https://www.google.com/search?q=abc")
                o.link.performClick()
                waitFor { o.status.text.toString() == str("lyrics_hook_unsupported") }
                check("M6", "가사가 아닌 페이지에서 '이 가사 연결': 안내만 나오고 브라우저는 그대로",
                    o.status.text.toString() == str("lyrics_hook_unsupported") && o.dialog.isShowing && shownSource() == song.source,
                    "status=${o.status.text} showing=${o.dialog.isShowing} source=${shownSource()}")
                o.close.performClick()
                settle(300)
                check("M6", "닫기: 브라우저만 닫히고 연결 시트는 그대로", B.open == null && !o.dialog.isShowing && app.linking != null,
                    "open=${B.open != null} showing=${o.dialog.isShowing} linking=${app.linking != null}")
            }
            app.linking = null
            settle(500)
            // M7 (b42 feedback 14, "가사 출처버튼"): Aa > "가사 출처" raises the source sheet with the lyrics' source; Back
            // closes only the sheet.
            textAt("Aa")?.let { aa7 ->
                tap(aa7.first, aa7.second)
                var r7 = textAt(str("lyrics_info"))
                // (the menu opens up from Aa; scrolled from inside it, just over the button: b67's whole plateau stands
                // higher than the compact one did, so a fixed 62 % of the window can be under the menu)
                // (down from Aa at the top: from its lower part up)
                if (r7 == null) {
                    if (aa7.second < h / 2f) drag(aa7.first, h * 0.62f, aa7.first, h * 0.25f) else drag(aa7.first, aa7.second - 60f, aa7.first, h * 0.12f)
                    r7 = textAt(str("lyrics_info"))
                }
                if (r7 != null) tap(r7.first, r7.second)
                val line = str("lyrics_info_lyrics").replace("%1\$s", song.source.ifEmpty { "?" })
                waitFor { textAt(line) != null }
                check("M7", "Aa > 가사 출처: 시트에 가사 출처·번역 출처, 다시 찾기, 복사",
                    r7 != null && app.lyricsInfo != null && textAt(line) != null && textAt(str("lyrics_info_search_again")) != null && textAt(str("lyrics_info_copy")) != null,
                    "row=$r7 open=${app.lyricsInfo != null} want=$line ${allTexts()}")
                back()
                settle(600)
                check("M7", "뒤로가기: 출처 시트만 닫히고 가사는 그대로", app.lyricsInfo == null && motion.lyrics.targetValue >= 1f,
                    "open=${app.lyricsInfo != null} lyrics=${motion.lyrics.targetValue}")
                app.lyricsInfo = null
                settle(300)
            }
        }
        at(1f)
        app.store.update { it.copy(track = it.track?.copy(liked = false)) }
        settle(300)
        val plus = textAt(str("a11y_add"))
        if (plus == null) check("M4", "플래토 ＋ 보임", false, allTexts())
        else {
            // (2.5.2 review R2: the ✓ is the one value the lists read, Spotify's likes and the app's; a song Spotify has
            // liked already shows it before any tap)
            val was = app.store.value.track?.appLiked == true
            tap(plus.first, plus.second)
            // (user card 12-12 "＋를 예전처럼 되돌리기", as 2.5.0 / P3 / Q3 12-06: an app like at once (sent to Spotify in
            // batches by SpotifySync), ＋ turns into the ✓, then the one sheet with app and Spotify playlists)
            settle(300)
            val pick = textAt("+ " + str("upl_create"))
            val appLiked = app.playlists.isLiked(app.store.value.track?.id)
            val ticked = app.store.value.track?.appLiked == true
            check("M4", "＋ 누르면 바로 좋아요(✓), 이어서 플레이리스트 시트", (was || appLiked) && ticked && pick != null,
                "was=$was appLiked=$appLiked ticked=$ticked pick=$pick")
            // the sheet's first row takes the like back, and the ✓ goes at once
            val un = textAt(str("unlike"))
            check("M4", "시트 첫 줄 '좋아요 취소' 보임", un != null, allTexts())
            if (un != null) {
                tap(un.first, un.second)
                settle(300)
                val off = app.playlists.isLiked(app.store.value.track?.id)
                val tickOff = app.store.value.track?.appLiked == true
                check("M4", "첫 줄로 좋아요 취소, ✓도 바로 ＋로", !off && !tickOff, "appLiked=$off ticked=$tickOff")
                tap(plus.first, plus.second)
                settle(300)
            }
            back()
            check("M4", "뒤로가기: 시트만 닫힘", textAt("+ " + str("upl_create")) == null && motion.open.targetValue >= 1f, "open=${motion.open.targetValue}")
        }
    }

    // ---- Spotify Canvas (docs/CANVAS_PLAN.md V4–V6) ----

    /** A clip player that needs no surface: its first picture comes at once; what it was told is kept. */
    private class FakeClips : com.oneuibook.siren.next.playback.ClipPlayers {
        var live = 0
        var playing = false
        override val needsSurface = false
        override fun make() = object : com.oneuibook.siren.next.playback.ClipPlayer {
            var on = true
            override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) { live++; app0.main.post(firstFrame) }
            override fun play(on: Boolean) { playing = on }
            override val durationMs = 300L
            override fun release() { if (on) { on = false; live-- } }
        }
        /** A green frame: the glow that shows where the clip is is green. */
        var framesAsked = 0
        override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray> {
            framesAsked++
            return listOf(IntArray(w * h) { 0xFF20D040.toInt() })
        }
        lateinit var app0: SirenApp
    }

    private fun green(b: Bitmap, x: Float, y: Float): Boolean {
        val c = b.getPixel((x * d).toInt().coerceIn(0, b.width - 1), (y * d).toInt().coerceIn(0, b.height - 1))
        val r = c shr 16 and 255; val g = c shr 8 and 255; val bl = c and 255
        return g > r + 40 && g > bl + 40
    }

    /**
     * One column: a song with a clip shows it (its glow, green here) in the cover's place, the cover not; Canvas off is
     * the player as it was, pixel for pixel; a tap on the clip changes nothing (b67: the
     * small plateau of b65 G5 is gone); the lyrics page and the queue sheet show the cover's own transition; ⋮ has "커버 보기",
     * the only way to the cover; the clip pauses with the song and is let go when the player closes; its frames are
     * read from the file once (frame report B). Two columns: a tap on the cover still opens the lyrics; the phone on its
     * side has no clip (b65 user "폰 가로만!!").
     */
    protected fun canvasChecks() {
        fun near(a: Float, b: Float, e: Float) = kotlin.math.abs(a - b) <= e
        val R = com.oneuibook.siren.next.R.string::class.java
        fun str(name: String) = app.getString(R.getField(name).getInt(null))
        val prefs = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        val keepStore = app.canvas
        val keepClips = app.clips
        val keepState = app.store.value
        val clips = FakeClips().also { it.app0 = app }
        val dir = File(app.cacheDir, "beh_canvas").apply { deleteRecursively(); mkdirs() }
        app.clips = clips
        app.canvas = com.oneuibook.siren.next.art.CanvasStore(dir, { it.run() }, { com.oneuibook.siren.next.art.CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") },
            { com.oneuibook.siren.next.art.CanvasStore.Mode.of(prefs.getString(com.oneuibook.siren.next.art.CanvasStore.PREF, null)) }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); com.oneuibook.siren.next.art.CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(720, 1280) })
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.OFF)
        app.store.update { it.copy(track = track, playback = Playback(playing = true, positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = 201_000)) }
        settle(800)
        at(1f)
        val l = lay()
        val c = l.cover
        val before = shot()
        // (the clip itself is blank here: it is seen by its view and the strength the player draws it at. Its glow, the
        // frames averaged, is green. 2.8.2, user 12-13 with a phone's screenshot "여기 앰비언트 캔버스 평균값 안들어감": the
        // glow is round the clip on a phone too, which 2.5.0 round CA1 had taken off)
        fun clipView0(): android.view.TextureView? {
            fun find(v: android.view.View): android.view.TextureView? = when (v) {
                is android.view.TextureView -> v
                is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
                else -> null
            }
            return find(act.window.decorView)
        }
        @Suppress("UNUSED_PARAMETER") fun clipOn(b: Bitmap) = clipView0() != null && com.oneuibook.siren.next.ui.ClipTrace.shownK >= 0.99f
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS)
        app.canvas.follow(app.store.value)
        settle(1500)
        var b = shot()
        check("CV1", "영상 있는 곡: 커버 자리에 영상(영상 평균색 앰비언트), 커버 숨김",
            app.canvas.ready.value[track.id] != null && clipOn(b) && green(b, c.cx, c.cy) && !green(before, c.cx, c.cy) && clips.live == 1,
            "clip=${app.canvas.ready.value[track.id] != null} live=${clips.live} cover=$c k=${com.oneuibook.siren.next.ui.ClipTrace.shownK} view=${clipView0() != null}")
        // (V5: the setting off with the clip on disk: the player as it was, pixel for pixel)
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.OFF)
        settle(600)
        val off = shot()
        // (the cover, its mirror and the background down to the moving lyric lines)
        val still = LBox(0f, 0f, w, if (l.preview.h > 1f) minOf(c.b, l.preview.t) else c.b)
        check("CV0", "Canvas 끔: 플레이어가 한 픽셀도 다르지 않음", diff(before, off, still) < 0.01f && clips.live == 0,
            "diff=${diff(before, off, still)} live=${clips.live}")
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS)
        settle(1500)
        val readOn = clips.framesAsked
        val under = l.plateau
        b = shot()
        // (b65 "플래토 아래·옆도 영상 색", back in 2.8.2 on a phone too: under and beside the plateau is the clip's averaged
        // colour, not the cover's mirror as with Canvas off)
        val side = LBox(0f, under.t, maxOf(1f, under.l - 1f), under.b)
        check("CV1b", "폰도 플래토 아래·옆은 영상 평균색, 커버 거울 아님 (2.8.2)",
            (green(b, under.l + 4f, under.b + 6f) || green(b, 6f, l.pane.b - 8f)) && diff(off, b, side) > 4f,
            "plateau=$under side diff=${diff(off, b, side)}")
        // (b67, user "빼지 뭐": the small plateau is gone; a tap on the clip changes nothing, the clip staying)
        tap(c.cx, c.t + c.h * 0.3f)
        settle(700)
        b = shot()
        check("CV2", "영상 탭 → 아무 변화 없음: 플래토 그대로, 영상 그대로, 가사 안 열림 (b67 축소 삭제)",
            near(lay().plateau.t, l.plateau.t, 0.5f) && near(lay().plateau.b, l.plateau.b, 0.5f) && motion.lyrics.targetValue <= 0f &&
                clipOn(b) && track.id !in app.canvas.covers.value,
            "plateau ${l.plateau} → ${lay().plateau} lyrics=${motion.lyrics.targetValue}")
        // (b68 item 19 X2, user "canvas 꾹 눌러서 앨범으로 전환될때 미러가 떴다 돌아가는거야": the finger held on the clip
        // lifts it with the cover; the clip stays, no mirror before the long press counts)
        run {
            val t0 = SystemClock.uptimeMillis()
            act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t0, c.cx, c.t + c.h * 0.3f))
            var left = 330L
            while (left > 0) { Frames.run(16); Thread.sleep(16); left -= 16 }
            val held = shot()
            act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t0, c.cx, c.t + c.h * 0.3f))
            settle(700)
            check("CV2b", "꾹 누르는 동안: 영상이 커버와 같이 떠오르고 그대로 (미러로 안 바뀜)", clipOn(held), "k=${com.oneuibook.siren.next.ui.ClipTrace.shownK}")
            // (the long press turns it over; the clip waits paused, and is there again as the face turns back)
            hold(c.cx, c.t + c.h * 0.3f, 700)
            settle(600)
            val thumb = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_BACK_THUMB }?.boundsInRoot
            val paused = !clips.playing
            thumb?.let { tap(it.center.x / d, it.center.y / d) }
            settle(900)
            check("CV2c", "뒤집으면 영상은 멈춰 기다리고, 되돌리면 그 자리에서 다시 영상", thumb != null && paused &&
                clipOn(shot()) && clips.playing, "back=$thumb paused=$paused playing=${clips.playing}")
        }
        check("CV3b", "영상 프레임은 파일에서 한 번만 읽음 (화면에서 읽지 않음, 끊김 B)", clips.framesAsked == readOn, "asked=${clips.framesAsked} at on=$readOn")
        // (P2: paused with the song)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        settle(400)
        val paused = !clips.playing
        app.store.update { it.copy(playback = it.playback.copy(playing = true)) }
        settle(400)
        check("CV4", "재생 멈추면 영상도 멈춤, 다시 재생하면 이어감", paused && clips.playing)
        // (the lyrics page: the cover's own transition, no clip)
        at(1f, lyrics = 1f)
        settle(400)
        val ly = lay()
        check("CV5", "가사 화면에서는 영상 대신 지금의 커버 전환 그대로", !green(shot(), ly.cover.cx, ly.cover.cy) && !green(shot(), w / 2f, h * 0.5f) && com.oneuibook.siren.next.ui.ClipTrace.shownK <= 0.01f, "k=${com.oneuibook.siren.next.ui.ClipTrace.shownK}")
        at(1f)
        // (T3: ⋮ has "커버 보기")
        val more = lay().more
        if (more.w > 1f) {
            tap(more.cx, more.cy)
            val row = textAt(str("canvas_show_cover"))
            if (row != null) tap(row.first, row.second) else back()
            settle(500)
            check("CV6", "⋮ 메뉴 '커버 보기' → 커버", row != null && track.id in app.canvas.covers.value && com.oneuibook.siren.next.ui.ClipTrace.shownK <= 0.01f, allTexts())
            app.canvas.showCover(track.id, false)
            settle(500)
        }
        // (P3: the player closed to the bar: the clip is let go)
        at(0f)
        settle(400)
        check("CV7", "플레이어 닫히면 영상 재생기 놓아줌", clips.live == 0, "live=${clips.live}")
        at(1f)
        settle(600)
        check("CV8", "다시 열면 파일에서 다시 틀어 영상", clips.live == 1 && clipOn(shot()), "live=${clips.live}")
        // (T2: two columns, a tap on the cover opens the lyrics as before)
        resize(891f, 411f)
        at(1f)
        settle(600)
        val sc = lay().cover
        tap(sc.cx, sc.cy)
        settle(600)
        check("CV9", "두 단: 커버 탭은 그대로 가사 열기, 영상 전환 아님", motion.lyrics.targetValue > 0.5f && track.id !in app.canvas.covers.value,
            "lyrics=${motion.lyrics.targetValue}")
        check("CV10", "폰 가로: 영상 없음 (b65 사용자 \"폰 가로만!!\")", clips.live == 0 && !green(shot(), sc.cx, sc.cy), "live=${clips.live}")
        // (b83 item 1, the user's card 12-12 "미리보기 빼고 전체 플래토" and "그건 괜찮고": a phone on its side rests on the
        // full card with no preview; the raised block's one-line pill stands over it, and a tap on it opens the lyrics)
        at(1f)
        settle(600)
        val pill = lay().preview
        val pillShown = lay().previewPill && pill.h > 20f && TAG_PREVIEW in nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        val fullCard = lay().plateauCompact == 0f
        tap(pill.cx, pill.cy)
        settle(600)
        check("B83-1", "폰 가로: 전체 플래토 위 한 줄 가사, 누르면 가사 열기", pillShown && fullCard && motion.lyrics.targetValue > 0.5f,
            "pill=$pill shown=$pillShown full=$fullCard lyrics=${motion.lyrics.targetValue}")
        // (b68 N1 / N6 / V1, user "ㅇㅇ" to the lyrics pane on the cover's colours, "침범시발 침범": two columns on a wide
        // window on its side: the clip and its glow stay in the left column, past its melt nothing of them; the right
        // column, the lyrics open or not, is the cover's background and the plateau card there too)
        // (the 폴드 울트라 inner screen on its side, for this check only: the phone's own display has no two columns
        // with a clip)
        val phoneDisplay = display
        display = 823f to 707f
        resize(823f, 707f)
        at(1f, expand = 1f)
        settle(900)
        for (ly in listOf(0f, 1f)) {
            at(1f, expand = 1f, lyrics = ly)
            settle(700)
            val tl = lay()
            val edge = (tl.stage?.r ?: (tl.pane.l + tl.pane.w / 2f)) + 4f
            b = shot()
            val spots = listOf(0.62f, 0.75f, 0.9f).flatMap { fx -> listOf(0.1f, 0.5f, 0.95f).map { fy -> tl.pane.l + tl.pane.w * fx to tl.pane.t + tl.pane.h * fy } } +
                listOf(edge to tl.pane.t + tl.pane.h * 0.3f, tl.plateau.cx to tl.plateau.b - 4f)
            val leak = spots.filter { (x, y) -> x > edge - 0.5f && x < tl.pane.r - 1f && green(b, x, y) }
            check("CV11", "두 칸 (가사 ${if (ly > 0f) "열림" else "닫힘"}): 영상과 앰비언트는 왼쪽 칸 안에만, 오른쪽 칸과 그 위 플래토는 커버 색",
                tl.form.kind == com.oneuibook.siren.next.layout.Classic.Form.TWO_COL && clips.live == 1 && green(b, tl.cover.cx, tl.cover.cy) && leak.isEmpty(),
                "kind=${kind()} live=${clips.live} cover=${tl.cover} stage=${tl.stage} melt=${tl.stageMelt} leak=$leak")
        }
        // (b68 item 1 B2', user "커버는 자르지 않고 메인은 … 이쁘게": a clip with baked black bands shows its picture alone
        // on the main screens, its file reaching past the picture's top, clipped; a phone and the cover screen
        // since 3.8.2 too, down to the line above the title, CV12)
        fun clipView(): android.view.TextureView? {
            fun find(v: android.view.View): android.view.TextureView? = when (v) {
                is android.view.TextureView -> v
                is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
                else -> null
            }
            return find(act.window.decorView)
        }
        fun viewTop(v: android.view.View): Float { val xy = IntArray(2); v.getLocationInWindow(xy); return xy[1] / d }
        val bandDir = File(app.cacheDir, "beh_canvas_bands").apply { deleteRecursively(); mkdirs() }
        app.canvas = com.oneuibook.siren.next.art.CanvasStore(bandDir, { it.run() }, { com.oneuibook.siren.next.art.CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") },
            { com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); com.oneuibook.siren.next.art.CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(720, 1280) },
            judge = { com.oneuibook.siren.next.art.ClipBands.Verdict(22, 22, 100, 32, 0, null) })
        // (the app has one store for its life, and the player looks for another only as it is composed: a movement no longer
        // composes it, docs/STUTTER_ROUND3_PLAN.md U1, the setting does)
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.OFF)
        settle(100)
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS)
        app.canvas.follow(app.store.value)
        at(1f, expand = 1f)
        settle(900)
        val bl = lay()
        val bv = clipView()
        val bStage = (bl.clipStage ?: bl.stage ?: bl.pane)
        val bTop = bv?.let { viewTop(it) }
        check("CV12", "메인 (펼친 화면): 검은 띠가 박힌 영상은 그림만, 파일은 위아래로 넘쳐 잘림",
            bv != null && bTop != null && bTop < bStage.t - 20f && kotlin.math.abs(bv.height / d - bv.width / d * 1280f / 720f) < 2f,
            "kind=${kind()} view=${bv?.width}x${bv?.height} top=$bTop stage=$bStage")
        // (2.5.2 M4/M5, user 12-12 "움직이는 커버" / card 12-08 "Canvas 먼저, 없으면 애플": a song Canvas says has none gets
        // its album's Apple Music moving cover, on the cover itself (same place and size), the cover's mirror round it as
        // without a clip, no glow)
        val bandStore = app.canvas
        val keepMotion = app.motion
        app.canvas = com.oneuibook.siren.next.art.CanvasStore(File(app.cacheDir, "beh_canvas_none").apply { deleteRecursively(); mkdirs() }, { it.run() },
            { com.oneuibook.siren.next.art.CanvasStore.Answer(null) }, { com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS }, { false })
        app.motion = com.oneuibook.siren.next.art.MotionStore(File(app.cacheDir, "beh_motion").apply { deleteRecursively(); mkdirs() }, { it.run() },
            albumOf = { com.oneuibook.siren.next.art.MotionStore.Look("1649434996") },
            squareOf = { com.oneuibook.siren.next.art.MotionStore.Look("https://mvod.itunes.apple.com/a/P.m3u8") },
            fileOf = { com.oneuibook.siren.next.art.AppleMotion.OneFile("https://mvod.itunes.apple.com/a/c.mp4", 1080, 1080) to "" },
            asking = { true },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); com.oneuibook.siren.next.art.CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(1080, 1080) }, firstPicture = { _, _ -> false },
            recordFile = File(app.cacheDir, "beh_motion/record.json"))
        // (2.9.5: the moving covers have their own switch, Canvas off no longer stills them; both off for the bare cover)
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.OFF)
        com.oneuibook.siren.next.settings.Looks.set(prefs, com.oneuibook.siren.next.settings.Looks.APPLE_MOTION, false)
        settle(700)
        val mOff = shot()
        com.oneuibook.siren.next.settings.Looks.set(prefs, com.oneuibook.siren.next.settings.Looks.APPLE_MOTION, true)
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS)
        app.canvas.follow(app.store.value)
        app.motion.follow(app.store.value)
        settle(1500)
        val ml = lay()
        val mc = ml.cover
        val mv = clipView()
        val mTop = mv?.let { viewTop(it) }
        val mStage = ml.clipStage ?: ml.stage ?: ml.pane
        val mSide = if (mc.l - mStage.l > 24f) LBox(mStage.l + 2f, mc.t + 12f, mc.l - 6f, mc.b - 12f) else LBox(mc.l + 12f, mc.b + 6f, mc.r - 12f, minOf(mc.b + 60f, ml.plateau.t - 4f))
        val mOn = shot()
        check("CV13", "Canvas 없는 곡: Apple 움직이는 커버가 커버 자리 그대로 (같은 위치·크기), 둘레는 커버 거울 그대로 (앰비언트 없음)",
            app.canvas.said(track.id.local) == false && app.motion.ready.value[track.id]?.onCover == true && mv != null && mTop != null &&
                kotlin.math.abs(mTop - mc.t) < 1.5f && kotlin.math.abs(mv.width / d - mc.w) < 2f && kotlin.math.abs(mv.height / d - mc.h) < 2f &&
                diff(mOff, mOn, mSide) < 4f,
            "kind=${kind()} cover=$mc view=${mv?.width}x${mv?.height} top=$mTop said=${app.canvas.said(track.id.local)} side=$mSide diff=${diff(mOff, mOn, mSide)}")
        // (2.9.1, user 12-14 "커버 가로화면에서는 애니메이션 커버 작동 안하네" and "ㅇㅇ" to "움직이는 커버만 가로에서도": a phone or a
        // cover screen on its side plays the moving cover on the cover; Canvas stays off there, CV10)
        display = phoneDisplay
        resize(891f, 411f)
        at(1f)
        settle(1500)
        val sl = lay()
        val scv = sl.cover
        val sv = clipView()
        val sTop = sv?.let { viewTop(it) }
        check("CV14", "폰·커버 화면 가로: 움직이는 커버는 커버 자리에서 재생 (Canvas는 그대로 없음)",
            kind() == com.oneuibook.siren.next.layout.WindowKind.PHONE_SIDE && sv != null && sTop != null &&
                kotlin.math.abs(sTop - scv.t) < 1.5f && kotlin.math.abs(sv.width / d - scv.w) < 2f && kotlin.math.abs(sv.height / d - scv.h) < 2f,
            "kind=${kind()} cover=$scv view=${sv?.width}x${sv?.height} top=$sTop")
        app.canvas = bandStore
        app.canvas.follow(app.store.value)
        settle(600)
        // (2.9.5, user 12-14 "지금 캔버스 있으면 움직이는 커버를 아예 안가져와서 가로에서 움직이는 커버가 안뜨고": a song WITH
        // a Canvas still gets its moving cover, and a phone on its side plays it on the cover; upright the Canvas wins, CV12)
        at(1f)
        settle(900)
        val wl = lay()
        val wcv = wl.cover
        val wv = clipView()
        val wTop = wv?.let { viewTop(it) }
        check("CV15", "Canvas가 있는 곡도 폰 가로: 움직이는 커버가 커버 자리에서 재생",
            kind() == com.oneuibook.siren.next.layout.WindowKind.PHONE_SIDE && app.canvas.ready.value[track.id] != null &&
                app.motion.ready.value[track.id]?.onCover == true && wv != null && wTop != null &&
                kotlin.math.abs(wTop - wcv.t) < 1.5f && kotlin.math.abs(wv.width / d - wcv.w) < 2f && kotlin.math.abs(wv.height / d - wcv.h) < 2f,
            "kind=${kind()} canvas=${app.canvas.ready.value[track.id] != null} motion=${app.motion.ready.value[track.id] != null} cover=$wcv view=${wv?.width}x${wv?.height} top=$wTop")
        at(1f)
        display = phoneDisplay
        at(0f)
        resize(411f, 891f)
        at(1f)
        settle(900)
        val pv = clipView()
        val pTop = pv?.let { viewTop(it) }
        val pStage = lay().let { it.clipStage ?: it.stage ?: it.pane }
        // (3.8.2, user 12-22 16:41 KST "바형에서도 3:4로 하기보다던 구분선에 제목 위까진 븥여야할듯": the picture between the
        // bands from the top of the screen to the line above the title, in the middle, its sides past the screen's by at
        // most 21 % each. Was, 2.5.0 V1/V2: the whole file, its picture at the setting's share of the space, 50 %.
        // 3.8.4, user 12-22 19:56 KST "상단바에 블러 넣어서 제목 바로 위까지 맞추자": that size, 6 % of the screen's width lower)
        val pPlat = lay().plateau
        val pBand = 22 * 1280 / 100
        val pS = (pPlat.t - pStage.t) / (1280 - 2 * pBand)
        val pLeft = pv?.let { v -> val xy = IntArray(2); v.getLocationInWindow(xy); xy[0] / d }
        // (after 3.13.0, user 12-23 09:28 KST "모든 선을 그 요소간에 중간위치로": the line is half way between the lyrics' preview and
        // the title's card, 3.7dp over the card here, its glass on)
        val pLine = (lay().preview.b.coerceIn(pPlat.t - 12f, pPlat.t) + pPlat.t) / 2f
        val pDown = 0.06f * pStage.w + pLine - pPlat.t
        val pWant = LBox((pStage.l + pStage.r - 720 * pS) / 2f, pStage.t + pDown - pBand * pS, (pStage.l + pStage.r + 720 * pS) / 2f, pPlat.t + pDown + pBand * pS)
        check("CV12", "폰 / 커버 화면: 띠 사이의 그림이 상단바 블러 아래부터 제목 바로 위까지, 좌우만 잘림",
            pv != null && pTop != null && pLeft != null && kotlin.math.abs(pTop - pWant.t) < 1f && kotlin.math.abs(pLeft - pWant.l) < 1f &&
                kotlin.math.abs(pv.height / d - pWant.h) < 2f && kotlin.math.abs(pv.width / d - pWant.w) < 2f &&
                pWant.l <= pStage.l && (pStage.l - pWant.l) / pWant.w <= 0.21f,
            "kind=${kind()} view=${pv?.width}x${pv?.height} at $pLeft,$pTop want=$pWant plateau=$pPlat stage=$pStage")
        app.motion = keepMotion
        at(0f)
        app.canvas = keepStore
        app.clips = keepClips
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.DEFAULT)
        app.store.update { keepState }
        settle(800)
    }

    /**
     * 3.2.0 C3 (docs/CUSTOM_MOTION_PLAN.md 8): the user's own moving cover. CM0 none: nothing changes; CM1 a square one
     * on a song that has a Canvas too plays in the cover's own place and size (before the Canvas, user card 12-19 19:21
     * KST "내 영상 먼저"); CM2 the same on the unfolded 폴드 울트라; CM3 a phone on its side plays it on the cover; CM4 a
     * tall one is the Canvas's place (the clip's own shape, not the cover's) and not on a phone on its side; CM5 taken
     * off: the Canvas again.
     */
    /**
     * 3.3.0 E4 (docs/COVER_EDIT_PLAN.md 3, 6 E4; user card 12-20 01:41 KST "B. 모양 그대로도"): the user's cover photos on
     * the player. CE1 a square one on a song with a Canvas: no clip, the cover and its mirror of the photo; CE2 a tall one
     * where a Canvas is, whole, no player; CE3 on a phone on its side its 대표 네모 on the cover; CE4 a wide one on the
     * unfolded screen with its own sides beside the cover; CE5 taken off: the Canvas again.
     */
    protected fun coverEditChecks() {
        val prefs = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        val keepStore = app.canvas
        val keepMine = app.myMotion
        val keepClips = app.clips
        val keepState = app.store.value
        val clips = FakeClips().also { it.app0 = app }
        app.clips = clips
        fun clipView(): android.view.TextureView? {
            fun find(v: android.view.View): android.view.TextureView? = when (v) {
                is android.view.TextureView -> v
                is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
                else -> null
            }
            return find(act.window.decorView)
        }
        app.canvas = com.oneuibook.siren.next.art.CanvasStore(File(app.cacheDir, "beh_ce_canvas").apply { deleteRecursively(); mkdirs() }, { it.run() },
            { com.oneuibook.siren.next.art.CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") },
            { com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); com.oneuibook.siren.next.art.CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(720, 1280) })
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS)
        val root = File(app.filesDir, "beh_ce").apply { deleteRecursively(); mkdirs() }
        // (the covers' own folder: the only one the player reads "file://" covers from)
        val covers = File(app.filesDir, "covers")
        val mine = com.oneuibook.siren.next.art.MyMotionStore(File(root, "my_motion"), covers, File(root, "keep/my_motion.json"), { it.run() })
        app.myMotion = mine
        // (this test's art store is a fresh one (boot): wired to the user's covers as SirenApp wires its own)
        val keepArtOf = app.art.artOf
        val keepLocal = app.art.local
        val keepWide = app.art.wideOf
        val px = com.oneuibook.siren.next.art.TrackArtStore.MAX_COVER_PX
        app.art.artOf = { mine.coverKey(it) }
        app.art.local = { com.oneuibook.siren.next.local.LocalArt.load(app, it, px) }
        app.art.wideOf = { k -> mine.wideFile(k)?.let { f -> com.oneuibook.siren.next.local.LocalArt.load(app, "file://" + f.path, px) } }
        val t = track.copy(id = com.oneuibook.siren.next.state.TrackId.of(com.oneuibook.siren.next.state.Source.SPOTIFY, "ce" + System.nanoTime()))
        app.store.update { it.copy(track = t, playback = Playback(playing = true, positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = 201_000)) }
        app.canvas.follow(app.store.value)
        mine.follow(app.store.value)
        /** A [w] × [h] photo in bands of [cols] (left to right when wide, top to foot when tall). */
        fun photo(w: Int, h: Int, vararg cols: Int): ByteArray {
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val p = android.graphics.Paint()
            cols.forEachIndexed { i, col ->
                p.color = col
                if (w > h) c.drawRect(w * i / cols.size.toFloat(), 0f, w * (i + 1) / cols.size.toFloat(), h.toFloat(), p)
                else c.drawRect(0f, h * i / cols.size.toFloat(), w.toFloat(), h * (i + 1) / cols.size.toFloat(), p)
            }
            return java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
        fun colourAt(b: Bitmap, x: Float, y: Float): Int = b.getPixel((x * d).toInt().coerceIn(0, b.width - 1), (y * d).toInt().coerceIn(0, b.height - 1))
        fun near(c: Int, want: Int, tol: Int = 60) = kotlin.math.abs(android.graphics.Color.red(c) - android.graphics.Color.red(want)) < tol &&
            kotlin.math.abs(android.graphics.Color.green(c) - android.graphics.Color.green(want)) < tol && kotlin.math.abs(android.graphics.Color.blue(c) - android.graphics.Color.blue(want)) < tol
        fun hex(c: Int) = "#%06X".format(c and 0xFFFFFF)
        // (what the app does on the store's changes, SirenApp: its own store's are collected, not this one's)
        fun changed() { app.art.remake(t); app.sessionPlayer.changed() }
        /** Until the song's art is [want] in its middle with its whole sheet (CI 148: the test's one art thread still busy). */
        fun artIs(want: Int) {
            var n = 0
            while (n++ < 150) {
                val a = app.art.ready.value[t.id]
                if (a != null && a.whole && near(a.cover.getPixel(a.cover.width / 2, a.cover.height / 2), want, 40)) break
                settle(100)
            }
        }
        val green = 0xFF20C040.toInt(); val red = 0xFFE03020.toInt(); val blue = 0xFF2040E0.toInt(); val orange = 0xFFF09020.toInt(); val purple = 0xFF8020C0.toInt()
        at(1f)
        settle(1200)
        // CE1: a square photo on a song with a Canvas
        val sq = mine.stagePhoto { photo(1200, 1200, green).inputStream() }
        mine.putPhotoSong(t, sq.src!!, com.oneuibook.siren.next.art.CropMath.fit(sq.w, sq.h, 1f))
        changed()
        artIs(green)
        settle(1500)
        run {
            val c = lay().cover
            val b = shot()
            val mid = colourAt(b, c.l + c.w / 2f, c.t + c.h / 2f)
            val art = app.art.ready.value[t.id]
            val sheetGreen = art?.sheet?.bitmap?.let { sh -> near(sh.getPixel(sh.width / 2, sh.height / 2), green, 40) } == true
            check("CE1", "정사각형 사진: Canvas가 있어도 영상 없이 커버 자리에 사진, 미러 판도 사진으로",
                clipView() == null && near(mid, green) && sheetGreen && t.id in mine.hides.value,
                "kind=${kind()} view=${clipView()} mid=${hex(mid)} sheet=$sheetGreen hides=${mine.hides.value.size} cover=$c " +
                    "art=${art?.cover?.let { hex(it.getPixel(it.width / 2, it.height / 2)) }} whole=${art?.whole}")
        }
        // CE2: a tall photo where a Canvas is, whole: its top (orange) and foot (purple) both on the screen; no player
        val tall = mine.stagePhoto { photo(900, 1600, orange, purple).inputStream() }
        mine.putPhotoSong(t, tall.src!!, com.oneuibook.siren.next.art.CropMath.fit(tall.w, tall.h, 9f / 16f).copy(sq = 0f))
        changed()
        settle(2500)
        run {
            val c = lay().cover
            val b = shot()
            val opened = clips.live
            val clip = mine.ready.value[t.id]
            // (the clip's place: from the cover's top, its width; the photo's foot lies under the cover's foot)
            val top = colourAt(b, c.l + c.w / 2f, c.t + c.h * 0.2f)
            val foot = colourAt(b, c.l + c.w / 2f, c.t + c.w * 16f / 9f * 0.65f)
            check("CE2", "세로 사진: Canvas 자리에 사진 전체(위·아래 모두 보임), 영상 재생기 없음",
                clip?.stillOnly == true && clipView() == null && opened == 0 && near(top, orange) && near(foot, purple),
                "kind=${kind()} clip=$clip live=$opened top=${hex(top)} foot=${hex(foot)} cover=$c")
        }
        // CE3: a phone on its side: the 대표 네모 (its top, orange) on the cover
        val phoneDisplay = display
        at(1f); at(0f)
        resize(891f, 411f)
        at(1f)
        settle(2000)
        run {
            val c = lay().cover
            val b = shot()
            val mid = colourAt(b, c.l + c.w / 2f, c.t + c.h / 2f)
            check("CE3", "폰 가로: 세로 사진의 대표 네모가 커버 자리에", kind() == com.oneuibook.siren.next.layout.WindowKind.PHONE_SIDE && near(mid, orange),
                "kind=${kind()} mid=${hex(mid)} cover=$c")
        }
        // CE4: a wide photo on the unfolded screen, full: its own sides (red, blue) right beside the cover, its middle (green) the cover
        val wide = mine.stagePhoto { photo(1920, 1080, red, green, blue).inputStream() }
        mine.putPhotoSong(t, wide.src!!, com.oneuibook.siren.next.art.CropMath.fit(wide.w, wide.h, 16f / 9f))
        changed()
        artIs(green)
        at(1f); at(0f)
        display = 823f to 707f
        resize(823f, 707f)
        at(1f, expand = 1f)
        settle(3000)
        run {
            val c = lay().cover
            val b = shot()
            val mid = colourAt(b, c.l + c.w / 2f, c.t + c.h / 2f)
            // (the 5:5 here has the cover at the window's left edge, so its sides are read off the mirror sheet the
            // player draws round it: just outside the cover's cell, left and right)
            val sh = app.art.ready.value[t.id]?.sheet
            val left = sh?.let { it.bitmap.getPixel(it.margin - it.cell / 20, it.margin + it.cell / 2) } ?: 0
            val right = sh?.let { it.bitmap.getPixel(it.margin + it.cell + it.cell / 20, it.margin + it.cell / 2) } ?: 0
            check("CE4", "가로 사진, 펼친 화면 전체: 커버는 가운데(초록), 미러 판의 바로 양옆은 사진 그대로(빨강·파랑)",
                near(mid, green) && near(left, red, 80) && near(right, blue, 80),
                "kind=${kind()} mid=${hex(mid)} left=${hex(left)} right=${hex(right)} cover=$c")
        }
        at(1f); at(0f)
        display = phoneDisplay
        resize(411f, 891f)
        at(1f)
        // CE5: back to the original cover: the Canvas again
        mine.unbindSong(t)
        changed()
        settle(1500)
        check("CE5", "원래 커버로: Canvas가 다시, 내 사진 파일 없음",
            clipView() != null && mine.ready.value[t.id] == null && covers.list().orEmpty().none { it.startsWith("my_") } &&
                File(root, "my_motion").list().orEmpty().isEmpty(),
            "view=${clipView()} covers=${covers.list()?.filter { it.startsWith("my_") }} files=${File(root, "my_motion").list()?.toList()}")
        // CE6 (3.6.0 item 3, user 12-20 "커스텀 앨범 했는데 미리보기, 앨범 보기에선 안나옴"): a tall photo given to an
        // on-device album from a song of it: its page's rows and its tile take the photo's 대표 네모 (its top, orange)
        run {
            val keepAllowed = localAllowed
            localAllowed = true
            app.library.reload()
            app.wireLocalCovers()
            val ls = app.library.songs.first { it.album == "Garage Tapes" }
            val lt = ls.track()
            val before = ls.art
            val ph = mine.stagePhoto { photo(900, 1600, orange, purple).inputStream() }
            val put = mine.putPhotoAlbum(lt.artist, lt.album, lt.artUrl, ph.src!!,
                com.oneuibook.siren.next.art.CropMath.fit(ph.w, ph.h, 9f / 16f).copy(sq = 0f), mine.localAlbum(lt))
            // (what the app does on the store's changes)
            app.library.remakeArt()
            val key = mine.coverKey(lt)
            val rows = app.library.tracksFor(ls.albumKey).map { com.oneuibook.siren.next.local.LocalLibrary.item(it).image }
            val tile = com.oneuibook.siren.next.local.LocalLibrary.groupItem(ls.albumKey, app.library.tracksFor(ls.albumKey), album = true).image
            val pic = key?.let { com.oneuibook.siren.next.local.LocalArt.load(app, it, 256) }
            val mid = pic?.getPixel(pic.width / 2, pic.height / 2) ?: 0
            check("CE6", "기기 앨범에 커버 편집: 앨범 페이지 곡 줄과 앨범 타일 그림이 내 사진의 대표 네모(주황)",
                put == com.oneuibook.siren.next.art.MyMotionStore.Put.OK && key != null && rows.size == 3 && rows.all { it == key } &&
                    tile == key && near(mid, orange),
                "put=$put key=$key rows=$rows tile=$tile mid=${hex(mid)} before=$before")
            mine.unbindAlbum(lt.artist, lt.album, mine.localAlbum(lt))
            app.library.remakeArt()
            check("CE6b", "원래 커버로: 기기 앨범 곡 줄 그림이 원래대로",
                app.library.tracksFor(ls.albumKey).all { it.art == before }, "now=${app.library.tracksFor(ls.albumKey).map { it.art }} before=$before")
            localAllowed = keepAllowed
            app.library.reload()
        }
        at(0f)
        app.myMotion = keepMine
        app.art.artOf = keepArtOf
        app.art.local = keepLocal
        app.art.wideOf = keepWide
        app.canvas = keepStore
        app.clips = keepClips
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.DEFAULT)
        app.store.update { keepState }
        settle(800)
    }

    protected fun myMotionChecks() {
        val prefs = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        val keepStore = app.canvas
        val keepMine = app.myMotion
        val keepClips = app.clips
        val keepState = app.store.value
        val clips = FakeClips().also { it.app0 = app }
        app.clips = clips
        fun clipView(): android.view.TextureView? {
            fun find(v: android.view.View): android.view.TextureView? = when (v) {
                is android.view.TextureView -> v
                is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it)) }
                else -> null
            }
            return find(act.window.decorView)
        }
        fun viewTop(v: android.view.View): Float { val xy = IntArray(2); v.getLocationInWindow(xy); return xy[1] / d }
        app.canvas = com.oneuibook.siren.next.art.CanvasStore(File(app.cacheDir, "beh_mm_canvas").apply { deleteRecursively(); mkdirs() }, { it.run() },
            { com.oneuibook.siren.next.art.CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") },
            { com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); com.oneuibook.siren.next.art.CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(720, 1280) })
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.Mode.ALWAYS)
        val root = File(app.filesDir, "beh_mm").apply { deleteRecursively(); mkdirs() }
        var size = 1080 to 1080
        val mine = com.oneuibook.siren.next.art.MyMotionStore(File(root, "my_motion"), File(root, "covers"), File(root, "keep/my_motion.json"), { it.run() },
            probe = { com.oneuibook.siren.next.art.MyMotionGate.Probe("video/avc", size.first, size.second, 10_000, 300, false) },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(size.first, size.second) },
            firstPicture = { _, f, _ ->
                f.outputStream().use { o -> Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF3050E0.toInt()) }.compress(Bitmap.CompressFormat.JPEG, 90, o) }
            },
            judge = { null })
        app.myMotion = mine
        app.store.update { it.copy(track = track, playback = Playback(playing = true, positionMs = 12_600, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = 201_000)) }
        app.canvas.follow(app.store.value)
        mine.follow(app.store.value)
        at(1f)
        settle(1200)
        val c0 = lay().cover
        val v0 = clipView()
        check("CM0", "내 영상 없음: Canvas 그대로 (내 것 없음)", mine.ready.value[track.id] == null && app.canvas.ready.value[track.id] != null && v0 != null,
            "canvas=${app.canvas.ready.value[track.id] != null} view=${v0?.width}x${v0?.height} cover=$c0")
        // (a square one put in through the store's own steps, as the sheet does)
        val st = mine.stage { ByteArray(256) { it.toByte() }.inputStream() }
        mine.bindSong(track, st)
        settle(1500)
        fun onCover(id: String, what: String) {
            val l = lay(); val c = l.cover; val v = clipView(); val top = v?.let { viewTop(it) }
            check(id, what, st.ok && mine.ready.value[track.id]?.onCover == true && v != null && top != null &&
                kotlin.math.abs(top - c.t) < 1.5f && kotlin.math.abs(v.width / d - c.w) < 2f && kotlin.math.abs(v.height / d - c.h) < 2f,
                "kind=${kind()} ok=${st.ok} mine=${mine.ready.value[track.id]} cover=$c view=${v?.width}x${v?.height} top=$top")
        }
        onCover("CM1", "정사각형 내 영상: Canvas가 있어도 커버 자리·크기 그대로 (내 영상 먼저)")
        val phoneDisplay = display
        display = 823f to 707f
        resize(823f, 707f)
        at(1f, expand = 1f)
        settle(1200)
        onCover("CM2", "펼친 화면 전체: 정사각형 내 영상이 커버 상자와 같은 자리")
        at(1f)
        at(0f)
        display = phoneDisplay
        resize(891f, 411f)
        at(1f)
        settle(1200)
        onCover("CM3", "폰 가로: 정사각형 내 영상이 커버 자리에서 재생")
        // (a tall one in its place: Canvas's, its own shape; not on a phone on its side)
        size = 1080 to 1920
        val tall = mine.stage { ByteArray(300) { (it * 7).toByte() }.inputStream() }
        mine.bindSong(track, tall)
        settle(1200)
        val sideTall = clipView()
        at(1f); at(0f)
        display = phoneDisplay
        resize(411f, 891f)
        at(1f)
        settle(1500)
        val tv = clipView()
        check("CM4", "세로 내 영상: Canvas 자리(영상 모양), 폰 가로에서는 안 나옴",
            tall.ok && mine.ready.value[track.id]?.onCover == false && tv != null && kotlin.math.abs(tv.height.toFloat() / tv.width - 1920f / 1080f) < 0.02f &&
                (sideTall == null || clips.live == 0 || kind() != com.oneuibook.siren.next.layout.WindowKind.PHONE_SIDE),
            "kind=${kind()} mine=${mine.ready.value[track.id]} view=${tv?.width}x${tv?.height} side=${sideTall?.width}x${sideTall?.height}")
        mine.unbindSong(track)
        settle(1200)
        val bv = clipView()
        check("CM5", "빼기: Canvas로 돌아옴, 내 파일 없음",
            mine.ready.value[track.id] == null && bv != null && kotlin.math.abs(bv.height.toFloat() / bv.width - 1280f / 720f) < 0.02f &&
                File(root, "my_motion").list().orEmpty().isEmpty(),
            "view=${bv?.width}x${bv?.height} files=${File(root, "my_motion").list()?.toList()}")
        at(0f)
        app.myMotion = keepMine
        app.canvas = keepStore
        app.clips = keepClips
        com.oneuibook.siren.next.settings.Looks.setCanvas(prefs, com.oneuibook.siren.next.art.CanvasStore.DEFAULT)
        app.store.update { keepState }
        settle(800)
    }
}

/**
 * Every device in one activity (Compose's main dispatcher keeps the first activity's Choreographer under Robolectric,
 * so a second test's player would never move): phone 411×891; 폴드 울트라 cover 369×905, inner 707×823 (a split both
 * ways); 와이드 폴드 cover 475×751, inner 704×933 upright (one window) and 933×704 (split); Tab S10+ 876×1400 and
 * 1400×876. Displays: the phone's and cover screens' own, the inner screens' near-square ones, the tablet's 1.6.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1400dp-h1400dp-mdpi")
class BehaviourTest : BehaviourRig() {
    @Test fun behaviour() {
        boot(411f, 891f)
        // (BEH_SPLIT: the 폴드 울트라's inner screen on its side only, a split, for a quick look at the split's checks)
        if (System.getenv("BEH_SPLIT") != null) { device("fold_ultra", 823f, 707f); windows(823f to 707f); done(); return }
        // (BEH_TABLET: the tablet only, its split's handle and panes; "panes": the panes on its side alone, for a quick look)
        if (System.getenv("BEH_TABLET") == "panes") { device("tablet", 1400f, 876f); resize(1400f, 876f); tabletPanes(); tabletLines(); done(); return }
        if (System.getenv("BEH_TABLET") != null) { device("tablet", 1400f, 876f); windows(876f to 1400f, 1400f to 876f); done(); return }
        // (BEH_CE: the phone's cover-photo checks only)
        if (System.getenv("BEH_CE") != null) { device("phone", 891f, 411f); resize(411f, 891f); coverEditChecks(); done(); return }
        device("phone", 891f, 411f)
        windows(411f to 891f, 891f to 411f)
        resize(411f, 891f)
        canvasChecks()
        myMotionChecks()
        coverEditChecks()
        localChecks()
        if (System.getenv("BEH_QUICK") != null) { done(); return }
        device("fold_ultra", 823f, 707f)
        windows(369f to 905f, 707f to 823f, 823f to 707f)
        foldChecks(707f to 823f, 369f to 905f)
        device("wide_fold", 933f, 704f)
        windows(475f to 751f, 704f to 933f, 933f to 704f)
        foldChecks(933f to 704f, 475f to 751f)
        device("tablet", 1400f, 876f)
        windows(876f to 1400f, 1400f to 876f)
        done()
    }
}

/** Brightest-less-darkest level within 12dp by which drawn lyric text stands out from the blurred background behind it. */
private const val LINES_SHOW = 60
/** (LT1) Brightest-less-darkest level within a 4dp cell that a lyric letter's edge reaches, dim lines included. */
private const val INK_EDGE = 28
