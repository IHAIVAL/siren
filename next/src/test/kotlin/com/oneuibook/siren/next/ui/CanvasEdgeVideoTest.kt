package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.os.SystemClock
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.Layout
import com.oneuibook.siren.next.layout.PlayerLayout
import com.oneuibook.siren.next.layout.VideoPlace
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.SongVideos
import com.oneuibook.siren.next.playback.VideoClip
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ytm.YtmVideos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * docs/VIDEO_PLAN.md 4–6 (user card 12-23 17:29 KST "영상인 곡부터"): a song's own video on the real player, its button pressed
 * with a finger. The decoder is a made-up one: what it is told, and when, is what is looked at; the picture on the screen is
 * the video's still. One class a window (they run in a JVM each, [CanvasEdge]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class CanvasEdgeVideo {
    protected class Film(val clip: VideoClip) : ClipPlayer {
        var opened = false
        var playing = false
        var released = false
        lateinit var first: () -> Unit
        override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) { opened = true; first = firstFrame }
        override fun play(on: Boolean) { playing = on }
        override val durationMs = 0L
        override fun release() { released = true }
    }

    protected val films = ArrayList<Film>()
    /** The decoders that run now. */
    protected val live: List<Film> get() = films.filter { it.opened && !it.released }
    protected val said = ArrayList<Int>()
    protected lateinit var app: SirenApp
    protected lateinit var act: ComponentActivity
    protected lateinit var screen: ActivityController<ComponentActivity>
    protected lateinit var motion: PlayerMotion
    protected lateinit var win: WindowSpec
    private val d get() = act.resources.displayMetrics.density

    protected val video = video("AAAAAAAAAAA", "밤 산책")
    protected val other = video("BBBBBBBBBBB", "새벽 산책")
    protected val song = Track(TrackId("ytm:CCCCCCCCCCC"), "노래", "가수", "앨범", 200_000, artUrl = "https://lh3.googleusercontent.com/c.png")
    private fun video(id: String, title: String) = Track(TrackId("ytm:$id"), title, "가수", "", 210_000, artUrl = "https://i.ytimg.com/vi/$id/hq720.jpg")

    @Before fun pace() = Frames.pace()

    /** A 16:9 picture, blue, a green mark in each of its corners. */
    protected open fun picture(): Bitmap = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).also { b ->
        b.eraseColor(0xFF3060C0.toInt())
        val c = Canvas(b); val p = Paint().apply { color = 0xFF20E040.toInt() }
        for (x in listOf(0f, 576f)) for (y in listOf(0f, 296f)) c.drawRect(x, y, x + 64f, y + 64f, p)
    }

    /** The player open on [video] in a [w] × [h] dp window, whole ([expand] 1) or beside the pages. */
    protected fun boot(w: Float, h: Float, expand: Float = 0f, on: Boolean = false, insets: Insets = Insets(top = 30f, bottom = 16f), before: () -> Unit = {}) {
        app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val dir = File(app.cacheDir, "video").apply { deleteRecursively(); mkdirs() }
        val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        Looks.setCanvas(prefs, CanvasStore.Mode.OFF)
        val wide = ByteArrayOutputStream().also { picture().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { wide }
        com.oneuibook.siren.next.browse.Images.fetch = com.oneuibook.siren.next.browse.Fixtures::fakeImage
        app.videos = SongVideos(prefs, YtmVideos::isVideo, { Film(it).also { f -> films += f } }, { app.art.wide(it) }, { said += it }).apply { metered = false; show(on) }
        val words = Lyrics(listOf(Line(0, 205_000, "夜の街を歩いていく", trans = "밤거리를 걸어가고 있어"), Line(205_000, 210_000, "…")), synced = true)
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> words })
        win = WindowSpec(w, h, insets, density = app.resources.displayMetrics.density)
        before()
        play(video, listOf(other, song))
        screen = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        act = screen.get()
        motion = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = false)
        runBlocking { motion.expand.snapTo(expand) }
        act.setContent {
            PlayerScreen(app, win, motion, object : PlayerHost { override fun output() {} }, NoActions) { _, _ -> }
        }
        Frames.run(600)
        Frames.work(20)
        runBlocking { motion.open.snapTo(1f) }
        settle()
    }

    /** [t] is the song now, its cover and lyrics there. */
    protected fun play(t: Track, next: List<Track> = emptyList()) {
        app.store.update { it.copy(track = t, upNext = next, playback = Playback(playing = true, positionMs = 21_000, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = 210_000)) }
        app.art.follow(app.store.value); app.lyrics.follow(app.store.value); app.canvas.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while ((app.art.ready.value[t.id] == null || app.lyrics.lyrics.value[t.id] !is LyricsFor.Found) && System.currentTimeMillis() < until) Thread.sleep(20)
        assertNotNull("the cover is there", app.art.ready.value[t.id])
    }

    protected fun settle(ms: Long = 700) { run(ms); Frames.work(6); run(250) }

    /** [ms] go by, frame after frame, each laid out as it would be to be drawn (nothing is drawn here) and a new view given its surface. */
    protected fun run(ms: Long) = repeat((ms / 16).toInt()) { Frames.run(16); laidOut(); surface() }
    private fun laidOut() { look(act.window.decorView) { it as? RootForTest }?.measureAndLayoutForTest() }

    private fun <T : Any> look(v: View, f: (View) -> T?): T? = f(v) ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { look(g.getChildAt(it), f) } }

    /** The view a clip is drawn in; null: none stands on the stage. */
    protected fun view(): TextureView? = look(act.window.decorView) { it as? TextureView }

    /** The window is told to keep the phone's screen on. */
    protected fun awake(): Boolean = look(act.window.decorView) { v -> v.takeIf { it.keepScreenOn && it.isShown } } != null

    /** On a phone a drawn view gets its surface; here nobody gives it one. */
    private val given = java.util.WeakHashMap<TextureView, SurfaceTexture>()
    protected fun surface() {
        val v = view() ?: return
        if (v in given) return
        val st = SurfaceTexture(0)
        given[v] = st
        v.surfaceTextureListener?.onSurfaceTextureAvailable(st, maxOf(1, v.width), maxOf(1, v.height))
    }

    /** The whole file's place in the window now, dp. */
    protected fun file(): com.oneuibook.siren.next.layout.Box? = view()?.let { v ->
        val at = IntArray(2).also { v.getLocationInWindow(it) }
        com.oneuibook.siren.next.layout.Box(at[0] / d, at[1] / d, (at[0] + v.width) / d, (at[1] + v.height) / d)
    }

    private fun texts(n: SemanticsNode): Sequence<SemanticsNode> = sequence { yield(n); for (c in n.children) yieldAll(texts(c)) }
    /** The button that says [res], where it is (px); null: none. */
    protected fun chip(res: Int): androidx.compose.ui.geometry.Rect? {
        val said = app.getString(res)
        val root = look(act.window.decorView) { it as? RootForTest } ?: return null
        return texts(root.semanticsOwner.unmergedRootSemanticsNode).firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == said } == true }?.boundsInWindow
    }

    protected fun touch(xPx: Float, yPx: Float) {
        val t = SystemClock.uptimeMillis()
        fun ev(a: Int) = MotionEvent.obtain(t, SystemClock.uptimeMillis(), a, xPx, yPx, 0)
        act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN)); run(48)
        act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP)); run(16)
    }

    protected fun press(res: Int) {
        val at = chip(res)
        assertNotNull("the button ${app.getString(res)}", at)
        touch(at!!.center.x, at.center.y)
    }

    protected fun lay(at: VideoPlace.At?): PlayerLayout = Layout.compute(win, motion.progress, stripShow = Looks.strip, face = Looks.plateauFace, volume = Looks.volumeBar, video = at)

    protected fun near(what: String, a: com.oneuibook.siren.next.layout.Box, b: com.oneuibook.siren.next.layout.Box, by: Float = 1f) =
        assertTrue("$what: $a, not $b", listOf(a.l - b.l, a.t - b.t, a.r - b.r, a.b - b.b).all { abs(it) <= by })

    protected fun shot(name: String): Bitmap {
        val b = Bitmap.createBitmap((win.w * d).toInt(), (win.h * d).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(b))
        File("build/outputs/ui-screens").apply { mkdirs() }.let { File(it, "video_$name.png") }.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b
    }

    /** All four corners of the picture are on the screen, at [at]'s. */
    protected fun wholeAt(what: String, b: Bitmap, at: com.oneuibook.siren.next.layout.Box) {
        for (x in listOf(at.l + at.w * 0.05f, at.r - at.w * 0.05f)) for (y in listOf(at.t + at.h * 0.09f, at.b - at.h * 0.09f)) {
            val c = b.getPixel((x * d).toInt().coerceIn(0, b.width - 1), (y * d).toInt().coerceIn(0, b.height - 1))
            assertTrue("$what: the corner at $x, $y is ${Integer.toHexString(c)}", (c shr 8 and 255) > (c shr 16 and 255) + 60 && (c shr 8 and 255) > (c and 255) + 60)
        }
    }

    /** The songs have a Canvas too, pink all over (YouTube Music's songs take their Spotify twin's). */
    protected fun canvas() {
        Looks.setCanvas(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CanvasStore.Mode.ALWAYS)
        val pink = 0xFFC85AA0.toInt()
        app.clips = object : com.oneuibook.siren.next.playback.ClipPlayers {
            override val needsSurface = false
            // (its first frame never comes: its still stays)
            override fun make() = object : ClipPlayer {
                override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) {}
                override fun play(on: Boolean) {}
                override val durationMs = 300L
                override fun release() {}
            }
            override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray> = listOf(IntArray(w * h) { pink })
        }
        app.canvas = CanvasStore(File(app.cacheDir, "video/canvas").apply { mkdirs() }, { it.run() }, { CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") }, { CanvasStore.Mode.ALWAYS }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(720, 1280) }, judge = { null },
            firstPicture = { _, out -> out.outputStream().use { Bitmap.createBitmap(180, 320, Bitmap.Config.ARGB_8888).apply { eraseColor(pink) }.compress(Bitmap.CompressFormat.PNG, 100, it) } },
            spotifyOf = { "0123456789012345678901" })
    }
    protected fun clipThere() {
        var n = 0
        while (ClipTrace.shownK < 0.99f && n++ < 100) { Thread.sleep(20); run(96) }
        assertEquals("the Canvas is there", 1f, ClipTrace.shownK, 0.01f)
        settle()
    }

    /** Presses 영상 and looks at every frame of the change: in place, one way, no step larger than the change's own. */
    protected fun turn(on: Boolean): List<com.oneuibook.siren.next.layout.Box> {
        press(R.string.video_chip)
        val seen = ArrayList<com.oneuibook.siren.next.layout.Box>()
        for (i in 0 until 40) { file()?.let { seen += it }; run(16) }
        val cover = lay(null).cover; val pic = lay(VideoPlace.At(1f)).picture
        for ((a, b) in seen.zipWithNext()) {
            assertTrue("one way: ${a.h} then ${b.h}", if (on) b.h <= a.h + 0.5f else b.h >= a.h - 0.5f)
            assertTrue("no jump: ${a.h} then ${b.h}", abs(b.h - a.h) < (cover.h - pic.h) * 0.2f + 1f)
            assertEquals("its middle stays", cover.cy, b.cy, 1f)
        }
        return seen
    }
}

class CanvasEdgeVideoCoverTest : CanvasEdgeVideo() {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theCoverScreen() {
        boot(391f, 960f)
        val pic = lay(VideoPlace.At(1f)).picture
        // (off at first: the cover alone, nothing opened)
        assertNotNull("the button", chip(R.string.video_chip))
        assertNull("no 크게 here", chip(R.string.video_big))
        assertTrue("nothing decoded", films.isEmpty() && view() == null)
        // on
        val grown = turn(on = true)
        assertTrue("out of the cover: ${grown.first().h}", grown.first().h > lay(null).cover.h * 0.8f)
        near("the whole picture", file()!!, pic)
        assertEquals("one decoder", 1, live.size)
        assertTrue("with the song", live[0].playing)
        assertEquals(video.id, live[0].clip.id)
        wholeAt("its still", shot("cover"), pic)
        assertEquals("fetched as large as it stands", (pic.w * act.resources.displayMetrics.density).toInt().toFloat(), live[0].clip.boxW.toFloat(), 2f)
        assertFalse("its still alone keeps nothing on", awake())
        live[0].first(); settle()
        assertEquals(1f, ClipTrace.shownK, 0.01f)
        assertTrue("watched: the screen stays on", awake())
        assertTrue(said.isEmpty())
        // the song paused, and on
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle()
        assertFalse(live.single().playing)
        assertFalse("paused: the phone's own time", awake())
        app.store.update { it.copy(playback = it.playback.copy(playing = true)) }; settle()
        assertTrue(live.single().playing)
        assertTrue("on again", awake())
        // (the queue's sheet over half of it)
        runBlocking { motion.sheet.snapTo(1f) }; settle()
        assertFalse("not under the queue", awake())
        runBlocking { motion.sheet.snapTo(0f) }; settle()
        assertTrue("after it", awake())
        // the screen off, or another app in front: in that call, before anything is drawn
        screen.pause()
        screen.stop()
        assertTrue("let go at once", live.isEmpty())
        Frames.run(3_000)
        assertTrue("and not taken up behind", live.isEmpty())
        screen.start().resume(); settle()
        assertEquals("back: again", 1, live.size)
        live[0].first(); settle()
        // the lyrics page: the small cover alone, nothing fetched under it
        runBlocking { motion.lyrics.snapTo(1f) }; settle()
        assertTrue("not under the lyrics", live.isEmpty())
        assertFalse("nor the screen kept on", awake())
        runBlocking { motion.lyrics.snapTo(0f) }; settle()
        assertEquals("again after them", 1, live.size)
        near("in its place", file()!!, pic)
        // the network asks for money now: gone; back on Wi-Fi: there
        app.videos.metered = true; settle()
        assertTrue("not on mobile data", live.isEmpty())
        assertNotNull("the button stays", chip(R.string.video_chip))
        app.videos.metered = false; settle()
        assertEquals(1, live.size)
        // the next song is a video too: its own, there at once
        play(other, listOf(song)); settle(1_200)
        assertEquals(other.id, live.single().clip.id)
        near("the next one's", file()!!, pic)
        // the one after is not
        play(song); settle(1_200)
        assertTrue("none for a song", live.isEmpty())
        assertNull("no button either", chip(R.string.video_chip))
        // back to the video: the button was left on
        play(video, listOf(other)); settle(1_200)
        assertEquals(video.id, live.single().clip.id)
        // it does not come: the cover, and the sound knows nothing of it
        app.videos.lost(video.id); settle()
        assertTrue(live.isEmpty())
        assertTrue("the song plays on", app.store.value.playback.playing)
        // pressed again: tried again; and off
        press(R.string.video_chip); settle()
        assertEquals(1, live.size)
        live[0].first(); settle()
        val shut = turn(on = false)
        assertTrue("back into the cover: ${shut.last().h}", shut.last().h > lay(null).cover.h * 0.8f)
        settle()
        assertTrue("let go", live.isEmpty())
        assertFalse("off: the phone's own time", awake())
        // closing the player: nothing goes on under the pages
        press(R.string.video_chip); settle()
        assertEquals(1, live.size)
        live[0].first(); settle()
        assertTrue(awake())
        runBlocking { motion.open.snapTo(0f) }; settle()
        assertTrue("not with the player shut", live.isEmpty())
        assertFalse(awake())
        assertEquals("one at a time, always", films.size, films.count { it.released || !it.opened })
    }
}

/** Beside the pages on the 폴드 울트라's inner screen: the cover screen's own place and way, in the pane. */
class CanvasEdgeVideoSplitTest : CanvasEdgeVideo() {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun theSplitPane() {
        boot(750f, 872f)
        turn(on = true)
        val l = lay(VideoPlace.At(1f))
        near("the whole picture", file()!!, l.picture)
        assertTrue("inside the pane", l.pane.contains(l.picture, 0.5f))
        wholeAt("split", shot("split"), l.picture)
        live.single().first(); settle()
        // the handle pulled to the whole window and back: one decoder all the way, one place after another
        var last = file()!!
        for (i in 1..50) {
            runBlocking { motion.expand.snapTo(i / 50f) }; run(16)
            val now = file()!!
            assertTrue("step $i: $last then $now", abs(now.cy - last.cy) < 30f && abs(now.w - last.w) < 40f)
            last = now
        }
        settle()
        near("the whole window's", file()!!, lay(VideoPlace.At(1f)).picture)
        wholeAt("full", shot("full"), lay(VideoPlace.At(1f)).picture)
        assertEquals("the same decoder", 1, films.size)
        assertTrue(live.single().playing)
        // two columns with the lyrics: it stays, in the left one
        runBlocking { motion.lyrics.snapTo(1f) }; settle()
        assertEquals(1, films.size)
        assertTrue("beside the lyrics it goes on", live.single().playing)
        near("in the left column", file()!!, lay(VideoPlace.At(1f)).picture)
        shot("lyrics")
    }
}

/** Two columns side by side: the 크게 button, and the whole window with the small plateau that goes by itself. */
class CanvasEdgeVideoWideTest : CanvasEdgeVideo() {
    @Config(sdk = [35], qualifiers = "ko-w872dp-h750dp-400dpi")
    @Test fun theInnerScreenOnItsSide() {
        boot(872f, 750f, expand = 1f)
        assertNull("크게 only with the picture", chip(R.string.video_big))
        turn(on = true)
        near("in its column", file()!!, lay(VideoPlace.At(1f)).picture)
        live.single().first(); settle()
        press(R.string.video_big)
        var last = file()!!
        for (i in 0 until 40) { run(16); val now = file()!!; assertTrue("only larger: $last, $now", now.w >= last.w - 0.5f); last = now }
        settle(300)
        near("the whole window", file()!!, lay(VideoPlace.At(1f, 1f)).picture)
        assertEquals("the same decoder", 1, films.size)
        shot("whole")
        assertEquals("the controls are there", 1f, motion.controls.value, 0.01f)
        run(ControlsClock.HIDE_MS + 1_500)
        assertEquals("and go by themselves", 0f, motion.controls.value, 0.01f)
        near("the picture stays", file()!!, lay(VideoPlace.At(1f, 1f)).picture)
        shot("whole_quiet")
        touch(436f * 2.5f, 300f * 2.5f); settle(500)
        assertEquals("a touch brings them back", 1f, motion.controls.value, 0.01f)
        assertEquals("and does nothing else", 0f, motion.lyrics.targetValue, 0f)
        press(R.string.video_big); settle()
        near("in its column again", file()!!, lay(VideoPlace.At(1f)).picture)
        run(ControlsClock.HIDE_MS + 1_500)
        assertEquals("its plateau stays", 1f, motion.controls.value, 0.01f)
    }
}

/** A phone on its side: the whole window at once; the button is on already (a song that comes by itself). */
class CanvasEdgeVideoPhoneSideTest : CanvasEdgeVideo() {
    @Config(sdk = [35], qualifiers = "ko-w960dp-h391dp-400dpi")
    @Test fun thePhoneOnItsSide() {
        boot(960f, 391f, on = true, insets = Insets(top = 24f, bottom = 0f))
        val l = lay(VideoPlace.At(1f, 1f))
        near("the whole window", file()!!, l.picture)
        assertNull("no 크게: there is no other way", chip(R.string.video_big))
        assertEquals(1, live.size)
        live[0].first(); settle(300)
        wholeAt("on its side", shot("side"), l.picture)
        press(R.string.video_chip); settle()
        assertTrue(live.isEmpty())
        assertNull("the cover", view())
        shot("side_off")
    }
}

/** A music video whose song has a Canvas: the one fades into the other, each in its own place, and never both nor the cover between. */
class CanvasEdgeVideoOverClipTest : CanvasEdgeVideo() {
    /** How pink the middle of the picture is: the Canvas 200, the video 48 (its cover too). */
    private fun red(name: String): Int { val b = shot(name); return b.getPixel(b.width / 2, (lay(null).cover.cy * act.resources.displayMetrics.density).toInt()) shr 16 and 255 }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theCanvasAndTheVideo() {
        boot(391f, 960f) { canvas() }
        clipThere()
        assertFalse("a Canvas keeps nothing on", awake())
        assertEquals("the Canvas", 200f, red("clip").toFloat(), 6f)
        val foot = shot("clip").let { b -> b.getPixel(b.width / 2, b.height - 40) shr 16 and 255 }
        press(R.string.video_chip)
        val on = List(40) { run(16); red("clip_on") }
        assertEquals("the video", 48f, on.last().toFloat(), 6f)
        for ((a, b) in on.zipWithNext()) assertTrue("one way, no step: $on", b <= a + 2 && a - b < 40)
        near("in its place at once", file()!!, lay(VideoPlace.At(1f)).picture)
        assertEquals("the Canvas's player went", 1, live.size)
        live.single().first(); settle()
        assertEquals(48f, red("clip_video").toFloat(), 6f)
        press(R.string.video_chip)
        val off = List(40) { run(16); red("clip_off") }
        assertEquals("the Canvas again", 200f, off.last().toFloat(), 6f)
        assertEquals("and its glow with it", foot.toFloat(), (shot("clip_off").let { b -> b.getPixel(b.width / 2, b.height - 40) shr 16 and 255 }).toFloat(), 8f)
        for ((a, b) in off.zipWithNext()) assertTrue("one way, no step: $off", b >= a - 2 && b - a < 40)
        assertTrue(live.isEmpty())
    }
}

/**
 * User 12-28 "좌우 충분하면 16:9 다 보여주게", "ㅇㅇ" to the unfolded screen: there a video's cover shows its whole picture with the 영상 button off
 * too, on the real player: standing, as the button is pressed, from song to song, under the lyrics, and out of the music bar.
 */
class CanvasEdgeVideoWholeCoverTest : CanvasEdgeVideo() {
    private val cover = VideoPlace.At(0f, whole = 1f)
    private fun green(b: Bitmap): Int { var n = 0; for (y in 0 until b.height step 6) for (x in 0 until b.width step 6) { val c = b.getPixel(x, y); if ((c shr 8 and 255) > 190 && (c shr 16 and 255) < 90 && (c and 255) < 110) n++ }; return n }
    private fun apart(a: Bitmap, b: Bitmap): Float { var n = 0L; var m = 0; for (y in 0 until a.height step 8) for (x in 0 until a.width step 8) { val p = a.getPixel(x, y); val q = b.getPixel(x, y); for (s in listOf(0, 8, 16)) n += abs((p shr s and 255) - (q shr s and 255)); m += 3 }; return n / m.toFloat() }

    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun theUnfoldedScreen() {
        boot(750f, 872f, expand = 1f)
        val at = lay(cover).picture
        assertEquals("as wide as the window", 750f, at.w, 0.1f)
        assertTrue("no video", films.isEmpty() && view() == null)
        val standing = shot("whole_cover"); val marks = green(standing)
        wholeAt("the cover", standing, at)
        // the button: the same picture in the same place, on every frame, on and off
        press(R.string.video_chip)
        val on = List(30) { run(16); file()?.let { f -> near("no move: frame $it", f, at) }; apart(standing, shot("whole_cover_on")) }
        assertTrue("nothing but the button changes: $on", on.all { it < 1.5f })
        assertEquals(1, live.size)
        near("the video's place", file()!!, at)
        live.single().first(); settle()
        press(R.string.video_chip)
        val off = List(30) { run(16); apart(standing, shot("whole_cover_off")) }
        assertTrue("nor off: $off", off.all { it < 1.5f })
        settle(); assertTrue(live.isEmpty())
        // to the split and back
        for (i in 50 downTo 0) { runBlocking { motion.expand.snapTo(i / 50f) }; run(16); if (i % 10 == 0) { val b = shot("whole_cover_split"); if (i == 0) assertTrue("beside the pages its middle alone", green(b) < marks / 4) } }
        runBlocking { motion.expand.snapTo(1f) }; settle()
        wholeAt("back", shot("whole_cover"), at)
        // the lyrics beside it: the square as before; and back
        runBlocking { motion.lyrics.snapTo(0.5f) }; run(48); shot("whole_cover_lyrics_way")
        runBlocking { motion.lyrics.snapTo(1f) }; settle()
        assertTrue("beside the lyrics the square", green(shot("whole_cover_lyrics")) < marks / 4)
        runBlocking { motion.lyrics.snapTo(0f) }; settle()
        wholeAt("after them", shot("whole_cover"), at)
        // the next song's; one without a wide picture stands as it did
        play(other, listOf(song)); settle(1_500)
        wholeAt("the next one's", shot("whole_cover_next"), at)
        play(song); settle(1_500)
        val square = shot("whole_cover_song"); val was = lay(null).cover
        assertEquals("the square cover's own size, blue to its foot", 0x30, square.getPixel((was.cx * 2.5f).toInt(), ((was.b - 6f) * 2.5f).toInt()) shr 16 and 255, 12)
        // back
        play(video, listOf(other)); settle(1_500)
        wholeAt("and back", shot("whole_cover"), at)
        // out of the music bar: larger all the way, whole at the end
        for (i in 0..20) { runBlocking { motion.open.snapTo(i / 20f) }; run(16) }
        settle(); wholeAt("opened", shot("whole_cover"), at)
    }

    private fun assertEquals(what: String, want: Int, got: Int, by: Int) = assertTrue("$what: $got, not $want", abs(want - got) <= by)
}

/**
 * The 와이드 폴드's inner screen upright, the unfolded screen with one column: held, the whole picture goes, drawing in to
 * the album side's small cover, and comes back out of it. No side of it is gone in one frame.
 */
class CanvasEdgeVideoWholeCoverHeldTest : CanvasEdgeVideo() {
    private val cover = VideoPlace.At(0f, whole = 1f)
    private fun green(b: Bitmap): Int { var n = 0; for (y in 0 until b.height step 6) for (x in 0 until b.width step 6) { val c = b.getPixel(x, y); if ((c shr 8 and 255) > 190 && (c shr 16 and 255) < 90 && (c and 255) < 110) n++ }; return n }

    @Config(sdk = [35], qualifiers = "ko-w704dp-h933dp-400dpi")
    @Test fun held() {
        boot(704f, 933f, expand = 1f)
        val at = lay(cover).picture
        assertEquals("as wide as the window", 704f, at.w, 0.1f)
        val standing = shot("whole_held"); wholeAt("the cover", standing, at)
        val marks = green(standing); assertTrue("$marks", marks > 200)
        val drive = com.oneuibook.siren.next.selftest.SelfTest.drive as PlayerDrive
        fun turned() = drive.flight()!!.first
        val t = SystemClock.uptimeMillis()
        fun ev(a: Int) = act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(t, SystemClock.uptimeMillis(), a, at.cx * 2.5f, at.cy * 2.5f, 0))
        // (the long press's timeout runs on the wall clock under Robolectric: held for real too)
        ev(MotionEvent.ACTION_DOWN)
        var n = 0
        while (!FlipFrame.turning(turned()) && n++ < 80) { Thread.sleep(16); run(16) }
        assertTrue("the long press was taken", n < 80)
        val there = arrayListOf(green(shot("whole_held_0")))
        ev(MotionEvent.ACTION_UP)
        for (i in 1..36) { run(16); there += green(shot(if (i % 4 == 0) "whole_held_${i / 4}" else "whole_held_x")) }
        settle()
        assertEquals("the album side", 1f, turned(), 0f)
        assertTrue("from the whole picture: $there", there.first() > marks * 0.55f)
        assertTrue("it went: $there", there.last() < marks / 10)
        for ((a, b) in there.zipWithNext()) assertTrue("not in one frame: $there", a - b < marks * 0.45f && b < marks * 1.25f)
        act.onBackPressedDispatcher.onBackPressed()
        val back = List(70) { run(16); green(shot("whole_held_x")) }
        settle()
        assertEquals("the front", 0f, turned(), 0f)
        wholeAt("back, whole", shot("whole_held_back"), at)
        for ((a, b) in back.zipWithNext()) assertTrue("not in one frame: $back", b - a < marks * 0.45f)
    }
}
