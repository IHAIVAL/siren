package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.ClipBands
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * 3.7.3, docs/CANVAS_ROUND_PLAN.md 6-1 (user 12-22 08:28 KST "캠버스 잘리는데 전환이 좀 어색하고"): with the plateau's face off
 * the real player shows no step where a clip meets its glow. The clip is one flat colour and so is its glow, so all that
 * could step there is the dark veil behind the controls (3.7.2: 107 → 41 at the foot on the 폴드 울트라 cover screen, 47 → 17
 * at the sides on its main screen). The clip's own still stands for it: a clip's view draws nothing here.
 *
 * One class a window (they run in a JVM each, next/build.gradle.kts): only the first activity of a JVM has a frame clock
 * that moves, and the clip never comes in on another.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class CanvasEdge {
    private val pink = 0xFFC85AA0.toInt()
    private val track = Track(TrackId("spotify:edge"), "Edge", "Artist", "Album", 210_000, artUrl = "https://example.invalid/edge.png")

    @Before fun pace() = Frames.pace()

    private fun flat(w: Int, h: Int, c: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(c) }

    /** A [w] × [h] clip's first picture: black in its [bands], a green stripe down each side of its picture (a twentieth). */
    private fun banded(w: Int, h: Int, bands: ClipBands.Cut, c0: Int): Bitmap = flat(w, h, 0xFF000000.toInt()).also { b ->
        val c = Canvas(b); val p = android.graphics.Paint()
        val t = bands.top.toFloat(); val f = (h - bands.bottom).toFloat()
        p.color = c0; c.drawRect(0f, t, w.toFloat(), f, p)
        p.color = 0xFF20E040.toInt(); c.drawRect(0f, t, w * 0.05f, f, p); c.drawRect(w * 0.95f, t, w.toFloat(), f, p)
    }

    /** The player on a [w] × [h] dp window, whole ([expand] 1) or split, a [cw] × [ch] clip whole on it ([bands]: black rows baked into it). */
    protected fun shot(w: Float, h: Float, density: Float, cw: Int, ch: Int, expand: Float = 0f, lyrics: Float = 0f, bands: ClipBands.Cut? = null,
                       /** The picture it stands at; its glow is always the pink of the whole clip. */ now: Int = pink): Bitmap {
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val dir = File(app.cacheDir, "edge").apply { deleteRecursively(); mkdirs() }
        val cover = java.io.ByteArrayOutputStream().also { flat(64, 64, 0xFF405060.toInt()).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
        Looks.setCanvas(prefs, CanvasStore.Mode.ALWAYS)
        Looks.set(prefs, Looks.PLATEAU_FACE, false)
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { cover }
        app.clips = object : ClipPlayers {
            override val needsSurface = false
            // (its first frame never comes: the still stays)
            override fun make() = object : ClipPlayer {
                override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) {}
                override fun play(on: Boolean) {}
                override val durationMs = 300L
                override fun release() {}
            }
            override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray> = listOf(IntArray(w * h) { pink })
        }
        app.canvas = CanvasStore(File(dir, "canvas").apply { mkdirs() }, { it.run() }, { CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") },
            { CanvasStore.Mode.ALWAYS }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(cw, ch) },
            judge = { bands?.let { ClipBands.Verdict(it.top, it.bottom, ch, 3, 0, null) } },
            firstPicture = { _, out -> out.outputStream().use { (bands?.let { banded(cw, ch, it, now) } ?: flat(cw / 4, ch / 4, pink)).compress(Bitmap.CompressFormat.PNG, 100, it) } })
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> null })
        val play = Playback(playing = true, positionMs = 21_000, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = 210_000)
        app.store.update { it.copy(track = track, playback = play) }
        app.art.follow(app.store.value)
        app.canvas.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while ((app.art.ready.value[track.id] == null || app.canvas.ready.value[track.id] == null) && System.currentTimeMillis() < until) Thread.sleep(20)
        assertTrue("the clip is there", app.canvas.ready.value[track.id]?.still != null)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val m = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = false)
        runBlocking { m.expand.snapTo(expand); m.lyrics.snapTo(lyrics) }
        act.setContent {
            PlayerScreen(app, WindowSpec(w, h, Insets(top = 30f, bottom = 16f), density = density), m, object : PlayerHost { override fun output() {} }, NoActions) { _, _ -> }
        }
        Frames.run(600)
        // (the player shut: the clip's still is read; opened, the clip comes in on it at once)
        Frames.work(20)
        runBlocking { m.open.snapTo(1f) }
        Frames.run(600)
        var n = 0
        while (ClipTrace.shownK < 0.99f && n++ < 100) { Thread.sleep(20); Frames.run(96) }
        assertEquals("the clip whole", 1f, ClipTrace.shownK, 0.01f)
        Frames.work(20)
        Frames.run(1500)
        val b = Bitmap.createBitmap((w * density).toInt(), (h * density).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(b))
        File("build/outputs/ui-screens").apply { mkdirs() }.let { d ->
            File(d, "edge_${w.toInt()}_${cw}x${ch}_${expand.toInt()}${lyrics.toInt()}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        act.finish()
        return b
    }

    private fun light(c: Int) = ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3f

    /** The mean brightness of [xs] × [ys] pixels. */
    protected fun mean(b: Bitmap, xs: IntRange, ys: IntRange): Float {
        var s = 0f; var n = 0
        for (y in ys) for (x in xs) { s += light(b.getPixel(x, y)); n++ }
        return s / n
    }

    /** No step across the line [y] (dp), the pixels [x0]–[x1] (dp), 6 rows each side. */
    protected fun evenAcrossRow(what: String, b: Bitmap, d: Float, y: Float, x0: Float, x1: Float) {
        val xs = (x0 * d).toInt()..(x1 * d).toInt(); val p = (y * d).toInt()
        val above = mean(b, xs, p - 7..p - 2); val below = mean(b, xs, p + 1..p + 6)
        assertTrue("$what: something is shown ($above, $below)", above > 8f && below > 8f)
        assertTrue("$what: no step, $above → $below", abs(above - below) <= 6f)
    }

    protected fun evenAcrossColumn(what: String, b: Bitmap, d: Float, x: Float, y0: Float, y1: Float) {
        val ys = (y0 * d).toInt()..(y1 * d).toInt(); val p = (x * d).toInt()
        val left = mean(b, p - 7..p - 2, ys); val right = mean(b, p + 1..p + 6, ys)
        assertTrue("$what: something is shown ($left, $right)", left > 8f && right > 8f)
        assertTrue("$what: no step, $left → $right", abs(left - right) <= 6f)
    }
}

class CanvasEdgeCoverTest : CanvasEdge() {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theFootOnTheCoverScreen() {
        val b = shot(391f, 960f, 2.5f, 720, 1280)
        // (the line under the buttons, away from the strip's handle in the middle)
        evenAcrossRow("cover foot", b, 2.5f, 853f, 20f, 120f)
        // (3.8.3: the clip's foot is here now, over the strip's cover)
        evenAcrossRow("cover foot, 3.8.3", b, 2.5f, 872f, 20f, 120f)
        // (after 3.13.0: here, between the artist and the bar; beside the card)
        evenAcrossRow("cover foot, the next line", b, 2.5f, 730.7f, 1f, 7f)
        evenAcrossRow("its fade's middle", b, 2.5f, 707f, 1f, 7f)
    }
}

class CanvasEdgeSplitTest : CanvasEdge() {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun theFootInTheSplitPane() {
        val b = shot(750f, 872f, 2.5f, 1080, 2340)
        // (the pane is the right one, 377–750: its last line, and where 3.7.2 ended the clip in the 재생 중 strip)
        evenAcrossRow("pane foot", b, 2.5f, 765f, 390f, 480f)
        evenAcrossRow("inside the strip", b, 2.5f, 808f, 380f, 388f)
        evenAcrossRow("pane foot, 3.8.3", b, 2.5f, 786f, 380f, 394f)
    }
}

class CanvasEdgeMainTest : CanvasEdge() {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun theSidesOnTheMainScreen() {
        val b = shot(750f, 872f, 2.5f, 720, 1280, expand = 1f)
        // (654dp wide in 750: 48 and 702, beside the controls, 103–647)
        evenAcrossColumn("left side", b, 2.5f, 48f, 620f, 860f)
        evenAcrossColumn("right side", b, 2.5f, 702f, 620f, 860f)
    }
}

/** Two columns: the veil keeps to the clip's own; the lyrics' side of the screen is not darkened. */
class CanvasEdgeLyricsTest : CanvasEdge() {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun theFootBesideTheLyrics() {
        val b = shot(750f, 872f, 2.5f, 1080, 2340, expand = 1f, lyrics = 1f)
        evenAcrossRow("left column's foot", b, 2.5f, 774f, 12f, 100f)
        evenAcrossRow("left column's foot, 3.8.3", b, 2.5f, 793f, 2f, 16f)
        // (from the column over its seam to the lyrics nothing is lighter than both: no bright stripe between them, and the
        // lyrics' side as it is under them, the cover's own colours. 3.8.1: it said "only darker", which held for the first
        // frame's stand-in ground alone; the ground made for the light theme, now there when the picture is taken, is lighter
        // than the veiled column)
        val rows = (690 * 2.5f).toInt()..(700 * 2.5f).toInt()
        val across = (340..420 step 8).map { x -> mean(b, (x * 2.5f).toInt()..(x * 2.5f).toInt() + 4, rows) }
        for (i in 1 until across.size) assertTrue("no stripe at the seam: $across", across[i] <= maxOf(across.first(), across.last()) + 6f)
        // (nor a line one pixel wide in it: each column of pixels no lighter than the one before)
        val fine = ((360 * 2.5f).toInt()..(395 * 2.5f).toInt()).map { x -> mean(b, x..x, rows) }
        for (i in 1 until fine.size) assertTrue("no line at the seam, pixel $i: ${fine[i - 1]} → ${fine[i]}", fine[i] <= fine[i - 1] + 3f)
        // (right beside it: that ground has its own slow gradient)
        val words = mean(b, (440 * 2.5f).toInt()..(480 * 2.5f).toInt(), rows)
        assertEquals("the lyrics' side is not veiled past the seam", words, across.last(), 3f)
    }
}

/**
 * 3.8.1 (user 12-22 10:14 KST "hero는 자르고 나면 거의 풀스크린인데 이렇게 나옴"): HERO's shape, a 1080 × 1317 picture in a
 * 1080 × 2340 file, on the 폴드 울트라 main screen: its picture reaches both edges of the window and nothing of its black shows.
 */
class CanvasEdgeBandedTest : CanvasEdge() {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun aBandedPictureFillsTheMainScreen() {
        val b = shot(750f, 872f, 2.5f, 1080, 2340, expand = 1f, bands = ClipBands.Cut(511, 512))
        fun at(x: Float, y: Float) = b.getPixel((x * 2.5f).toInt(), (y * 2.5f).toInt())
        fun green(c: Int) = (c shr 8 and 255) > (c shr 16 and 255) + 40
        for (y in listOf(120f, 300f, 480f)) {
            // (its own edge stripes, 37dp wide, at the window's edges; its middle where they end)
            for (x in listOf(3f, 20f, 730f, 747f)) assertTrue("the picture's side at $x, $y: ${Integer.toHexString(at(x, y))}", green(at(x, y)))
            for (x in listOf(60f, 107f, 643f, 690f)) assertTrue("its middle at $x, $y: ${Integer.toHexString(at(x, y))}", !green(at(x, y)) && (at(x, y) shr 16 and 255) > 60)
        }
        // (no black band at the top)
        assertTrue("the top is the picture's", mean(b, 200..1600, 2..12) > 25f)
    }
}

/**
 * 3.8.2 (user 12-22 16:41 KST "바형에서도 … 구분선에 제목 위까진 븥여야할듯"): the same clip on the 폴드 울트라 cover screen, from
 * the top of the screen to the line above the title; its sides (the green stripes) are past the screen's edges. 3.8.4 (user
 * 12-22 19:56 KST "상단바에 블러 넣어서 제목 바로 위까지"): 23dp lower, the glow over it.
 */
class CanvasEdgeBandedCoverTest : CanvasEdge() {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun aBandedPictureReachesTheTitleOnTheCoverScreen() {
        val b = shot(391f, 960f, 2.5f, 1080, 2340, bands = ClipBands.Cut(511, 512))
        for (y in listOf(90f, 300f, 520f)) for (x in listOf(3f, 100f, 290f, 387f)) {
            val c = b.getPixel((x * 2.5f).toInt(), (y * 2.5f).toInt())
            assertTrue("the picture's middle at $x, $y: ${Integer.toHexString(c)}", (c shr 16 and 255) > 150 && (c shr 8 and 255) < 110)
        }
        assertTrue("the top is the picture's", mean(b, 100..800, 2..12) > 25f)
        // (its foot half a fade under the line above the title, 641: soft, no black under it)
        evenAcrossRow("the foot", b, 2.5f, 641f, 200f, 300f)
        evenAcrossRow("the line above the title", b, 2.5f, 618f, 200f, 300f)
        // (after 3.13.0: half way to the title)
        evenAcrossRow("the foot, half way to the title", b, 2.5f, 649f, 1f, 7f)
        // (its top out of the glow, at 23dp, and where the fade ends: no line)
        evenAcrossRow("the top", b, 2.5f, 23f, 40f, 340f)
        evenAcrossRow("the top's fade", b, 2.5f, 70f, 40f, 300f)
        // (no black band of the file in the strip the glow fills)
        for (x in listOf(3f, 100f, 290f, 387f)) assertTrue("the glow at the top", mean(b, (x * 2.5f).toInt()..(x * 2.5f).toInt() + 4, 5..40) > 60f)
    }
}

/** 3.8.2: beside the lyrics on the 폴드 울트라 main screen, from the top to the line above the title in its own column. */
class CanvasEdgeBandedLyricsTest : CanvasEdge() {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun aBandedPictureReachesTheTitleBesideTheLyrics() {
        val b = shot(750f, 872f, 2.5f, 1080, 2340, expand = 1f, lyrics = 1f, bands = ClipBands.Cut(511, 512))
        for (y in listOf(90f, 300f, 500f)) for (x in listOf(3f, 100f, 300f)) {
            val c = b.getPixel((x * 2.5f).toInt(), (y * 2.5f).toInt())
            assertTrue("the picture's middle at $x, $y: ${Integer.toHexString(c)}", (c shr 16 and 255) > 150 && (c shr 8 and 255) < 110)
        }
        // (its sides, the green stripes, never run out past the column into the lyrics)
        for (x in 376..440 step 4) { val c = b.getPixel((x * 2.5f).toInt(), 750); assertTrue("no stripe at $x: ${Integer.toHexString(c)}", (c shr 8 and 255) <= (c shr 16 and 255) + 40) }
        evenAcrossRow("the foot", b, 2.5f, 575f, 20f, 300f)
    }
}

/**
 * 3.9.1 (user 12-22 22:29 KST, 폴드 울트라 split view: "접었을땬 상단 블러 둘어가는데 스플릿에선 없네"): in the split pane the same
 * picture, at the size it had, is seen to end on the line above the title, with its own blur over it at the status bar.
 */
class CanvasEdgeBandedSplitTest : CanvasEdge() {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi")
    @Test fun aBandedPictureReachesTheTitleInTheSplitPane() {
        val b = shot(750f, 872f, 2.5f, 1080, 2340, bands = ClipBands.Cut(511, 512))
        // (the pane is the right one, 377–750; the line above the title at 547, half a fade, 22dp, under it the foot)
        for (y in listOf(12f, 90f, 300f, 480f)) for (x in listOf(390f, 560f, 740f)) {
            val c = b.getPixel((x * 2.5f).toInt(), (y * 2.5f).toInt())
            assertTrue("the picture's middle at $x, $y: ${Integer.toHexString(c)}", (c shr 16 and 255) > 120 && (c shr 8 and 255) < 110)
        }
        evenAcrossRow("the line above the title", b, 2.5f, 547f, 500f, 700f)
        evenAcrossRow("the foot", b, 2.5f, 569.4f, 500f, 700f)
        evenAcrossRow("the top", b, 2.5f, 22.4f, 400f, 700f)
    }
}

/**
 * 3.9.1 (폴드 울트라 cover, 12-22 22:28 KST, HERO at a black picture under a grey strip): what fills the status bar over the
 * picture is the picture as it is now, not the average of the whole clip.
 */
class CanvasEdgeDarkTopTest : CanvasEdge() {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theTopIsAsDarkAsThePicture() {
        val b = shot(391f, 960f, 2.5f, 1080, 2340, bands = ClipBands.Cut(511, 512), now = 0xFF040404.toInt())
        for (y in listOf(2, 20, 50, 90, 130, 180)) {
            val m = mean(b, 200..800, y..y + 4)
            assertTrue("as dark as the picture at $y px: $m", m < 12f)
        }
        // (the glow under the picture is the clip's own as before)
        assertTrue("the glow under it", mean(b, 200..800, 1700..1720) > 30f)
    }
}

/**
 * The 와이드 폴드 cover screen on its side (user 12-22 "폴드8 커버 가로 어떻게 뜨지 지금?"): the same clip fills the cover's column,
 * 300dp wide, from the top of the screen to its foot; no black band, its side stripes past the column's edges.
 */
abstract class CanvasEdgeShortSide(private val lyrics: Float) : CanvasEdge() {
    protected fun fills() {
        val b = shot(751f, 475f, 2.5f, 1080, 2340, lyrics = lyrics, bands = ClipBands.Cut(511, 512))
        // (short of the seam's melt at the right, and of the small plateau at the foot with the lyrics open)
        for (y in if (lyrics > 0f) listOf(60f, 150f, 300f) else listOf(60f, 150f, 300f, 420f, 465f)) for (x in listOf(3f, 60f, 150f, 240f)) {
            val c = b.getPixel((x * 2.5f).toInt(), (y * 2.5f).toInt())
            assertTrue("the picture's middle at $x, $y: ${Integer.toHexString(c)}", (c shr 16 and 255) > 150 && (c shr 8 and 255) < 110)
        }
        assertTrue("the top is the picture's", mean(b, 100..600, 2..12) > 25f)
        // (the stripes never run out past the column)
        for (x in 296..360 step 4) { val c = b.getPixel((x * 2.5f).toInt(), 200); assertTrue("no stripe at $x: ${Integer.toHexString(c)}", (c shr 8 and 255) <= (c shr 16 and 255) + 40) }
    }
}

class CanvasEdgeBandedShortSideTest : CanvasEdgeShortSide(0f) {
    @Config(sdk = [35], qualifiers = "ko-w751dp-h475dp-land-400dpi")
    @Test fun aBandedPictureFillsTheColumn() = fills()
}

class CanvasEdgeBandedShortSideLyricsTest : CanvasEdgeShortSide(1f) {
    @Config(sdk = [35], qualifiers = "ko-w751dp-h475dp-land-400dpi")
    @Test fun aBandedPictureFillsTheColumnBesideTheLyrics() = fills()
}
