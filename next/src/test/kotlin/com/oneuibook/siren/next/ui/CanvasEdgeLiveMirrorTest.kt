package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.ci.LyricsProbe
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.look.CoverLook
import com.oneuibook.siren.next.look.Without
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipPlayers
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * docs/LIVE_MIRROR_PLAN.md M1 (user 01-02 12:18 KST "음직이는 커버용 미러 말인데 실시간 되나?"): a moving cover on the real player, its
 * mirror following the clip's pictures ([clipMirror]). No decoder runs: each picture is laid over the clip's view and told as the
 * view tells one of its own. What is looked at is the window as the graphics chip's way draws it (PixelCopy: the blurs are made
 * there alone). One class a window (they run in a JVM each, [CanvasEdge]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class CanvasEdgeLiveMirror {
    protected lateinit var app: SirenApp
    protected lateinit var act: ComponentActivity
    protected lateinit var motion: PlayerMotion
    protected lateinit var win: WindowSpec
    private val track = Track(TrackId("spotify:livemirror"), "노래", "가수", "앨범", 210_000, artUrl = "https://example.invalid/c.png")
    /** To be told as the clip's first picture is there. */
    private var came: (() -> Unit)? = null
    private val hand by lazy { HandlerThread("copy").apply { start() } }

    /** A cover of four soft fields: [colors] at the left top, right top, left foot, right foot. */
    private fun fields(vararg colors: Int): Bitmap {
        val small = Bitmap.createBitmap(intArrayOf(colors[0], colors[1], colors[2], colors[3]), 2, 2, Bitmap.Config.ARGB_8888)
        return Bitmap.createBitmap(480, 480, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(small, null, Rect(0, 0, 480, 480), Paint(Paint.FILTER_BITMAP_FLAG)) }
    }

    /** The clip's first picture, which the still sheet is made from, and a later one. */
    protected val first = fields(0xFFC04038.toInt(), 0xFFD09030.toInt(), 0xFFA03070.toInt(), 0xFFC06848.toInt())
    protected val later = fields(0xFF2050C0.toInt(), 0xFF20A0B0.toInt(), 0xFF4038A0.toInt(), 0xFF209060.toInt())

    @Before fun pace() { LyricsProbe.withAll(); Frames.pace() }
    @After fun clean() { LyricsProbe.withAll(); FrameStats.report(true) }

    /** The player open in a [w] × [h] dp window on a song with a moving cover, its clip whole. */
    protected fun boot(w: Float, h: Float, expand: Float = 0f, insets: Insets = Insets(top = 30f, bottom = 16f)) {
        app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val dir = File(app.cacheDir, "livemirror").apply { deleteRecursively(); mkdirs() }
        val cover = ByteArrayOutputStream().also { first.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        Images.fetch = { cover }
        val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        Looks.setCanvas(prefs, CanvasStore.Mode.OFF)
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { cover }
        app.clips = object : ClipPlayers {
            override val needsSurface = false
            override fun make() = object : ClipPlayer {
                override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) { came = firstFrame }
                override fun play(on: Boolean) {}
                override val durationMs = 3000L
                override fun release() {}
            }
            override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray> =
                listOf(IntArray(w * h).also { Bitmap.createScaledBitmap(first, w, h, true).getPixels(it, 0, w, 0, 0, w, h) })
        }
        Looks.set(prefs, Looks.APPLE_MOTION, true)
        app.motion = MotionStore(File(app.cacheDir, MotionStore.DIR).apply { deleteRecursively(); mkdirs() }, { it.run() },
            albumOf = { MotionStore.Look("1") }, squareOf = { MotionStore.Look("https://mvod.itunes.apple.com/a/P.m3u8") },
            fileOf = { AppleMotion.OneFile("https://mvod.itunes.apple.com/a/c.mp4", 480, 480) to "" }, asking = { true },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); CanvasStore.Fetched.OK }, strip = { a, b -> a.copyTo(b, true); intArrayOf(480, 480) },
            firstPicture = { _, out -> out.writeBytes(cover); true }, recordFile = File(dir, "record.json"))
        val words = Lyrics(listOf(Line(0, 205_000, "夜の街を歩いていく", trans = "밤거리를 걸어가고 있어"), Line(205_000, 210_000, "…")), synced = true)
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> words })
        // (paused: the clip's pictures are the test's alone, and nothing else on the screen moves)
        app.store.update { it.copy(track = track, playback = Playback(playing = false, positionMs = 21_000, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = 210_000)) }
        app.art.follow(app.store.value); app.lyrics.follow(app.store.value); app.motion.follow(app.store.value)
        wait { app.art.ready.value[track.id]?.whole == true && app.lyrics.lyrics.value[track.id] is LyricsFor.Found && app.motion.ready.value[track.id] != null }
        app.motionArt.follow(app.store.value)
        wait { app.motionArt.ready.value[track.id]?.whole == true }
        assertNotNull("the moving cover's own art", app.motionArt.ready.value[track.id])
        win = WindowSpec(w, h, insets, density = app.resources.displayMetrics.density)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        motion = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = false)
        runBlocking { motion.expand.snapTo(expand) }
        act.setContent { PlayerScreen(app, win, motion, object : PlayerHost { override fun output() {} }, NoActions) { _, _ -> } }
        Frames.run(600); Frames.work(20)
        runBlocking { motion.open.snapTo(1f) }
        Frames.run(600)
        var n = 0
        while ((came == null || seek() == null) && n++ < 100) { Thread.sleep(20); Frames.run(96) }
        picture(first); came!!()
        while (ClipTrace.shownK < 0.99f && n++ < 100) { Thread.sleep(20); Frames.run(96) }
        assertEquals("the clip whole", 1f, ClipTrace.shownK, 0.01f)
        settle(1500)
    }

    private fun wait(until: () -> Boolean) { val end = System.currentTimeMillis() + 10_000; while (!until() && System.currentTimeMillis() < end) Thread.sleep(20) }
    protected fun settle(ms: Long = 400) { Frames.run(ms); Frames.work(8); Frames.run(200) }

    private fun <T : Any> look(v: View, f: (View) -> T?): T? = f(v) ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { look(g.getChildAt(it), f) } }
    private fun seek(): TextureView? = look(act.window.decorView) { it as? TextureView }
    protected fun view(): TextureView = seek()!!

    private var shown: BitmapDrawable? = null
    private val surface by lazy { SurfaceTexture(0) }
    /** The clip's next picture is [p]: it stands where the view would have drawn it, and the view tells of it. */
    protected fun picture(p: Bitmap, ms: Long = 32) {
        val v = view(); val over = (v.parent as ViewGroup).overlay
        shown?.let { over.remove(it) }
        // (as the view's own: always as large as the view is)
        shown = object : BitmapDrawable(act.resources, p) {
            override fun draw(c: Canvas) { c.drawBitmap(p, null, Rect(0, 0, v.width, v.height), Paint(Paint.FILTER_BITMAP_FLAG)) }
        }.apply { setBounds(0, 0, 4096, 4096) }.also { over.add(it) }
        v.surfaceTextureListener!!.onSurfaceTextureUpdated(surface)
        if (ms > 0) Frames.run(ms)
    }

    protected fun shot(name: String? = null): Bitmap {
        val b = Bitmap.createBitmap((win.w * win.density).toInt(), (win.h * win.density).toInt(), Bitmap.Config.ARGB_8888)
        var came = -1
        PixelCopy.request(act.window, b, { came = it }, Handler(hand.looper))
        Frames.run(32); shadowOf(hand.looper).idle()
        assertEquals("copied", PixelCopy.SUCCESS, came)
        if (name != null) File("build/outputs/ui-screens").apply { mkdirs() }.let { File(it, "live_mirror_$name.png") }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b
    }

    /** The largest difference of two shots, where it is, and how many points are off by more than [over] levels. */
    protected fun apart(a: Bitmap, b: Bitmap, over: Int = 6): Triple<Int, String, Int> {
        val w = a.width; val p = IntArray(w * a.height); val q = IntArray(p.size)
        a.getPixels(p, 0, w, 0, 0, w, a.height); b.getPixels(q, 0, w, 0, 0, w, a.height)
        var most = 0; var at = 0; var n = 0
        for (i in p.indices) {
            val d = maxOf(abs(Color.red(p[i]) - Color.red(q[i])), abs(Color.green(p[i]) - Color.green(q[i])), abs(Color.blue(p[i]) - Color.blue(q[i])))
            if (d > most) { most = d; at = i }
            if (d > over) n++
        }
        return Triple(most, "${at % w / win.density}, ${at / w / win.density}", n)
    }

    protected fun mirrorDraws(): Long = Regex("cover\\.mirror: [0-9.]+, (\\d+),").find(FrameStats.report(false))?.groupValues?.get(1)?.toLong() ?: 0L
    protected fun lay() = Layout.compute(win, motion.progress, stripShow = Looks.strip, face = Looks.plateauFace, volume = Looks.volumeBar)

    /** The same with the mirror as it was before: still, made from the first picture. */
    protected fun <T> still(what: () -> T): T {
        LyricsProbe.without(Without.LIVE_MIRROR, true); settle()
        try { return what() } finally { LyricsProbe.without(Without.LIVE_MIRROR, false); settle() }
    }

    /** One picture on the clip and in the still sheet: the live mirror is the still one, as strong and as far. ([WORDS]: the quality's letters change their colours by themselves.) */
    protected fun same(what: String, a: Bitmap, b: Bitmap) {
        val (most, at, n) = apart(a, b)
        println("LiveMirror $what: at most $most at $at, $n of ${a.width * a.height} points")
        assertTrue("$what: $n points are not the still sheet's, most at $at ($most levels)", n < a.width * a.height * WORDS)
    }

    /** How far the colour steps over each of the cover's edges that has a mirror beside it, levels: by [FROM] dp inside and outside. */
    protected fun steps(b: Bitmap): Map<String, Int> {
        val l = lay(); val c = l.cover; val p = l.pane; val out = LinkedHashMap<String, Int>()
        fun px(x: Float, y: Float) = b.getPixel((x * win.density).toInt().coerceIn(0, b.width - 1), (y * win.density).toInt().coerceIn(0, b.height - 1))
        fun step(name: String, room: Float, inside: Pair<Float, Float>, outside: Pair<Float, Float>) {
            if (room < ROOM) return
            val i = px(inside.first, inside.second); val o = px(outside.first, outside.second)
            out[name] = maxOf(abs(Color.red(i) - Color.red(o)), abs(Color.green(i) - Color.green(o)), abs(Color.blue(i) - Color.blue(o)))
        }
        val y = c.t + c.h * 0.4f; val x = c.l + c.w * 0.3f
        step("foot", p.b - c.b, x to c.b - FROM, x to c.b + FROM)
        step("left", c.l - p.l, c.l + FROM to y, c.l - FROM to y)
        step("right", p.r - c.r, c.r - FROM to y, c.r + FROM to y)
        return out
    }

    /** At rest: the mirror goes on from the picture that is there now, over every edge; the one that stands still does not. */
    protected fun follows(what: String) {
        picture(later)
        val a = steps(shot("${what}_later")); println("LiveMirror $what steps $a")
        assertTrue("$what: an edge to look at", a.isNotEmpty())
        for ((edge, d) in a) assertTrue("$what: $edge, a step of $d", d <= 24)
    }

    protected fun window(name: String) {
        picture(first)
        val rest = lay().cover
        same("$name at rest", shot("${name}_rest"), still { picture(first); shot() })
        follows(name)
        for ((e, d) in still { picture(later); steps(shot()) }) assertTrue("$name: still, $e is the first picture's ($d)", d > 60)
        // (half way of each way, the clip going on: what stands there is the still sheet, and not one blur is made)
        val ways = listOf<Pair<String, suspend (Float) -> Unit>>("open" to { k -> motion.open.snapTo(1f - k) }, "lyrics" to { k -> motion.lyrics.snapTo(k) }, "queue" to { k -> motion.sheet.snapTo(k) })
        for ((way, go) in ways) {
            fun half(save: String): Bitmap {
                picture(first)
                runBlocking { go(0.5f) }; Frames.run(32)
                val n = mirrorDraws(); picture(first); val b = shot(save)
                // (the queue only lifts the cover, and on its side a phone's stays where it is as the lyrics come: its mirror goes on)
                if (!save.endsWith("still") && (way == "open" || way == "lyrics" && lay().cover != rest)) assertEquals("$name, $way: nothing of the mirror is made on the way", n, mirrorDraws())
                runBlocking { go(0f) }; settle(600)
                return b
            }
            // (once before: what the player makes the first time it goes there is there both times then)
            half("${name}_$way")
            same("$name, $way half way", half("${name}_$way"), still { half("${name}_${way}_still") })
            follows("$name after $way")
        }
    }

    private companion object {
        const val FROM = 1.5f
        const val ROOM = 12f
        const val WORDS = 0.004f
    }
}

class CanvasEdgeLiveMirrorCoverTest : CanvasEdgeLiveMirror() {
    /** A long press to the album side and back: nothing of the mirror is made there, and back it is the clip's again. (The way starts with the press, by the clock: no two are the same frame by frame.) */
    private fun turned() {
        fun press(name: String): List<Bitmap> {
            picture(first); settle(600)
            val c = lay().cover; val t = SystemClock.uptimeMillis()
            fun ev(a: Int) = act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(t, SystemClock.uptimeMillis(), a, c.cx * win.density, c.cy * win.density, 0))
            ev(MotionEvent.ACTION_DOWN); Frames.run(700); val on = (0 until 12).map { i -> shot("${name}_$i").also { Frames.run(16) } }; ev(MotionEvent.ACTION_UP); settle(1200)
            val n = mirrorDraws(); picture(first)
            val side = shot(name)
            assertEquals("none on the album side", n, mirrorDraws())
            act.onBackPressedDispatcher.onBackPressed(); settle(1500)
            return listOf(side, shot("${name}_back")) + on
        }
        press("turned")
        val a = press("turned"); val b = still { press("turned_still") }
        assertTrue("the album side came", apart(a[0], a[1]).third > a[0].width * a[0].height / 2)
        same("turned", a[0], b[0]); same("turned back", a[1], b[1])
        // (on the way the live mirror gives way to the still one and the album side's dark ground comes over that: where either is missing for
        // a frame the background shows, which is lighter than both)
        val c = lay().cover; val at = listOf(0.25f, 0.5f, 0.75f).flatMap { x -> listOf(0.2f, 0.45f).map { d -> ((c.l + c.w * x) * win.density).toInt() to ((c.b + c.h * d) * win.density).toInt() } }
        for ((x, y) in at) { val from = a[2].getPixel(x, y); for (i in 3 until a.size) a[i].getPixel(x, y).let { p ->
            assertTrue("turning, picture ${i - 2}, at $x, $y: ${Integer.toHexString(p)} after ${Integer.toHexString(from)}", Color.red(p) <= Color.red(from) + 8 && Color.green(p) <= Color.green(from) + 8) } }
        follows("turned back")
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-xhdpi")
    @Test fun theCoverScreen() {
        boot(391f, 960f)
        window("cover")
        turned()
        // the clip rests: nothing of the mirror is made, whatever else is drawn
        shot(); val n = mirrorDraws()
        assertTrue("it was made with the pictures", n > 0)
        repeat(5) { Frames.run(200); shot() }
        assertEquals("nothing while it rests", n, mirrorDraws())
        // the record tells the two apart, and nothing of the song
        val line = FrameStats.report(false).lines().single { it.startsWith("moving cover's mirror: ") }
        assertTrue(line, Regex("moving cover's mirror: live \\d+ s, [1-9]\\d* pictures .*; still \\d+ s, [1-9]\\d* pictures .*").matches(line))
        FrameStats.report(true)
        assertTrue(FrameStats.report(false).contains("moving cover's mirror: not shown\n"))
        // a record and a frame: a moving cover stands as it always did, with its mirror
        for (look in listOf(CoverLook.LP, CoverLook.FRAME)) {
            Looks.setCoverLook(app.getSharedPreferences("siren", Context.MODE_PRIVATE), look)
            try {
                settle(); picture(first)
                same("$look", shot("cover_$look"), still { picture(first); shot() })
                follows("$look")
            } finally { Looks.setCoverLook(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CoverLook.FULL) }
        }
    }
}

/** The 폴드 울트라's inner screen: the whole window, and by the handle from beside the pages to there. */
class CanvasEdgeLiveMirrorMainTest : CanvasEdgeLiveMirror() {
    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-xhdpi")
    @Test fun theWholeWindow() { boot(707f, 823f, expand = 1f); window("main") }
}

class CanvasEdgeLiveMirrorSplitTest : CanvasEdgeLiveMirror() {
    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-night-xhdpi")
    @Test fun besideThePages() {
        boot(707f, 823f); window("split")
        runBlocking { motion.expand.snapTo(1f) }; settle(800)
        follows("split to main")
        runBlocking { motion.expand.snapTo(0f) }; settle(800)
        follows("main to split")
    }
}

class CanvasEdgeLiveMirrorTabletTest : CanvasEdgeLiveMirror() {
    @Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-hdpi")
    @Test fun theTablet() { boot(1400f, 876f, expand = 1f); window("tablet") }
}

class CanvasEdgeLiveMirrorPhoneSideTest : CanvasEdgeLiveMirror() {
    @Config(sdk = [35], qualifiers = "ko-w960dp-h391dp-night-xhdpi")
    @Test fun thePhoneOnItsSide() { boot(960f, 391f, insets = Insets(top = 24f, bottom = 0f)); window("phone_side") }
}
