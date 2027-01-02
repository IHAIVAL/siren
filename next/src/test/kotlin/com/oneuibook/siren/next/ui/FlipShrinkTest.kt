package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.MotionStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.playback.ClipPlayer
import com.oneuibook.siren.next.playback.ClipPlayers
import com.oneuibook.siren.next.selftest.SelfTest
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import com.oneuibook.siren.next.layout.Box as LBox

/**
 * docs/COVER_TURN_PLAN.md 4 (user card 12-23 11:24 KST "다: 작은 커버로 줄어듦"): a long press on the real player, by touch, filmed
 * frame by frame there and back. The picture shrinks into the album side's small cover: nothing jumps on its first and
 * last frames, it lands on that cover's box, the controls stand still under it, and with a still cover (user 10:28 KST
 * "앨범은 아트만 움직이지?") the square art goes alone, leaving neither a second picture nor a hole. What lands is the album's
 * own cover, a Canvas song's too (user 20:48 KST "맨 위는 앨범을 보여줘야지"): its clip turns into it on the way.
 *
 * One class a window (a JVM each, next/build.gradle.kts), as [CanvasEdge].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class FlipShrink(private val clip: Boolean, /** The clip a moving cover in the cover's place, not a Canvas. */ private val moving: Boolean = false) {
    private val canvas = clip && !moving
    private val track = Track(TrackId("spotify:shrink"), "Shrink", "Artist", "Album", 210_000, artUrl = "https://example.invalid/shrink.png")

    @Before fun pace() = Frames.pace()

    private class Shot(val what: String, val fk: Float, val flight: Flight?, val b: Bitmap)
    private lateinit var shots: List<Shot>
    private var d = 1f
    private lateinit var thumb: LBox

    /** A cover with green blocks all over a dark blue: a second one of it, or a piece left behind, shows. */
    private fun cover(): Bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val p = Paint()
        c.drawColor(0xFF203060.toInt())
        p.color = 0xFF20C040.toInt()
        for (y in 0 until 4) for (x in 0 until 4) c.drawRect(x * 100f + 25f, y * 100f + 25f, x * 100f + 75f, y * 100f + 75f, p)
        // (bars down to its foot, that its mirror goes on with: where it stood they are a blur, and no line shows between)
        p.color = 0xFF9070B0.toInt()
        for (x in 100 until 300 step 40) c.drawRect(x.toFloat(), 382f, x + 20f, 400f, p)
        // (fine lines over the middle ones, as drawings have: they broke up on the small cover, look/Halves)
        p.color = 0xFF189030.toInt()
        for (x in 125 until 275 step 2) c.drawRect(x.toFloat(), 125f, x + 1f, 275f, p)
    }

    /** The clip's picture: brown to violet down, a yellow block in each corner of every fifth. */
    private fun clipPicture(): Bitmap = Bitmap.createBitmap(360, 640, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val p = Paint()
        for (y in 0 until 640) { p.color = android.graphics.Color.rgb(90 - y / 12, 50, 40 + y / 8); c.drawRect(0f, y.toFloat(), 360f, y + 1f, p) }
        p.color = 0xFFC0A020.toInt()
        for (y in 0 until 5) for (x in 0 until 3) c.drawRect(x * 120f + 40f, y * 128f + 40f, x * 120f + 80f, y * 128f + 80f, p)
    }

    protected fun film(name: String, w: Float, h: Float, density: Float) {
        d = density
        val app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val dir = File(app.cacheDir, "shrink").apply { deleteRecursively(); mkdirs() }
        val png = ByteArrayOutputStream().also { cover().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        Images.fetch = { png }
        val prefs = app.getSharedPreferences("siren", Context.MODE_PRIVATE)
        Looks.setCanvas(prefs, if (canvas) CanvasStore.Mode.ALWAYS else CanvasStore.Mode.OFF)
        Looks.set(prefs, Looks.PLATEAU_FACE, false)
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { png }
        val pic = clipPicture().let { if (moving) Bitmap.createBitmap(it, 0, 128, 360, 360) else it }
        app.clips = object : ClipPlayers {
            override val needsSurface = false
            // (its first frame never comes: the clip stands as its first picture)
            override fun make() = object : ClipPlayer {
                override fun open(file: File, surface: android.view.Surface?, firstFrame: () -> Unit) {}
                override fun play(on: Boolean) {}
                override val durationMs = 300L
                override fun release() {}
            }
            override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray> =
                listOf(IntArray(w * h).also { Bitmap.createScaledBitmap(pic, w, h, true).getPixels(it, 0, w, 0, 0, w, h) })
        }
        app.canvas = CanvasStore(File(dir, "canvas").apply { mkdirs() }, { it.run() }, { CanvasStore.Answer("https://canvaz.scdn.co/x/v.mp4") },
            { if (canvas) CanvasStore.Mode.ALWAYS else CanvasStore.Mode.OFF }, { false },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(pic.width, pic.height) },
            judge = { null },
            firstPicture = { _, out -> out.outputStream().use { pic.compress(Bitmap.CompressFormat.PNG, 100, it) } })
        Looks.set(prefs, Looks.APPLE_MOTION, moving)
        if (moving) app.motion = MotionStore(File(dir, "motion").apply { mkdirs() }, { it.run() },
            albumOf = { MotionStore.Look("1649434996") }, squareOf = { MotionStore.Look("https://mvod.itunes.apple.com/a/P.m3u8") },
            fileOf = { AppleMotion.OneFile("https://mvod.itunes.apple.com/a/c.mp4", pic.width, pic.height) to "" }, asking = { true },
            fetch = { _, f, _ -> f.writeBytes(ByteArray(64)); CanvasStore.Fetched.OK },
            strip = { a, b -> a.copyTo(b, true); intArrayOf(pic.width, pic.height) },
            firstPicture = { _, out -> out.outputStream().use { pic.compress(Bitmap.CompressFormat.PNG, 100, it) } }, recordFile = File(dir, "motion/record.json"))
        val song = Lyrics(listOf(Line(0, 205_000, "A line that stays"), Line(205_000, 210_000, "…")), synced = true)
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> song })
        app.store.update { it.copy(track = track, playback = Playback(playing = false, positionMs = 21_000, reportedAtMs = SystemClock.elapsedRealtime(), durationMs = 210_000)) }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        if (canvas) app.canvas.follow(app.store.value)
        if (moving) app.motion.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while ((app.art.ready.value[track.id]?.whole != true || app.lyrics.lyrics.value[track.id] !is LyricsFor.Found ||
                (canvas && app.canvas.ready.value[track.id] == null) || (moving && app.motion.ready.value[track.id] == null)) && System.currentTimeMillis() < until) Thread.sleep(20)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val m = PlayerMotion(CoroutineScope(Dispatchers.Unconfined), open = false)
        act.setContent {
            PlayerScreen(app, WindowSpec(w, h, Insets(top = 30f, bottom = 16f), density = density), m, object : PlayerHost { override fun output() {} }, NoActions) { _, _ -> }
        }
        Frames.run(600)
        Frames.work(20)
        runBlocking { m.open.snapTo(1f) }
        Frames.run(600)
        var n = 0
        if (clip) while (ClipTrace.shownK < 0.99f && n++ < 100) { Thread.sleep(20); Frames.run(96) }
        if (clip) assertEquals("the clip whole", 1f, ClipTrace.shownK, 0.01f)
        Frames.work(20)
        Frames.run(1500)
        val view = act.window.decorView
        val drive = SelfTest.drive as PlayerDrive
        val out = ArrayList<Shot>()
        fun shoot(what: String) {
            Frames.run(16)
            val b = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
            view.draw(Canvas(b))
            val (fk, f) = drive.flight() ?: (0f to null)
            out += Shot(what, fk, f, b)
        }
        fun ev(a: Int, t: Long, x: Float, y: Float) = view.dispatchTouchEvent(MotionEvent.obtain(t, SystemClock.uptimeMillis(), a, x * d, y * d, 0))
        com.oneuibook.siren.next.look.Softs.reset()
        shoot("rest")
        val at = drive.pane()!!
        val cover = out[0].flight!!.cover.offset(at.l, at.t)
        // (the long press's timeout runs on the wall clock under Robolectric: held for real too)
        var t = SystemClock.uptimeMillis()
        ev(MotionEvent.ACTION_DOWN, t, cover.cx, cover.t + cover.h * 0.4f)
        n = 0
        while (!FlipFrame.turning(drive.flight()!!.first) && n++ < 80) { Thread.sleep(16); shoot("press") }
        assertTrue("the long press was taken", n < 80)
        ev(MotionEvent.ACTION_UP, t, cover.cx, cover.t + cover.h * 0.4f)
        repeat(32) { shoot("go") }
        Frames.work(6)
        repeat(4) { shoot("album") }
        assertEquals("the album side whole", 1f, out.last().fk, 0f)
        thumb = out.last().flight!!.thumb.offset(at.l, at.t)
        // (a tap on the small cover, and on its way back another on the songs, which does nothing)
        t = SystemClock.uptimeMillis()
        ev(MotionEvent.ACTION_DOWN, t, thumb.cx, thumb.cy); Frames.run(16); ev(MotionEvent.ACTION_UP, t, thumb.cx, thumb.cy)
        repeat(6) { shoot("back") }
        assertTrue("on its way back: ${out.last().fk}", out.last().fk < 0.9f && FlipFrame.turning(out.last().fk))
        t = SystemClock.uptimeMillis()
        ev(MotionEvent.ACTION_DOWN, t, thumb.cx + 60f, thumb.cy); Frames.run(16); ev(MotionEvent.ACTION_UP, t, thumb.cx + 60f, thumb.cy)
        repeat(26) { shoot("back") }
        Frames.run(600)
        shoot("rest again")
        // (docs/FULL_SPEC_PLAN.md A2b: the whole turn there and back)
        assertEquals("blurred by a drawing of the turn", 0, com.oneuibook.siren.next.look.Softs.here)
        shots = out
        File("build/outputs/ui-screens").apply { mkdirs() }.let { o ->
            // (the frames side by side, a quarter of their size, for the eye)
            val pick = out.filter { it.what != "press" }.let { l -> listOf(out.last { it.what == "press" && !FlipFrame.turning(it.fk) }) + l }
            val cw = (w * d / 4).toInt(); val ch = (h * d / 4).toInt(); val cols = 12
            val sheet = Bitmap.createBitmap(cw * cols, ch * ((pick.size + cols - 1) / cols), Bitmap.Config.ARGB_8888)
            val c = Canvas(sheet); val p = Paint(Paint.FILTER_BITMAP_FLAG)
            pick.forEachIndexed { i, s -> val x = i % cols * cw; val y = i / cols * ch; c.drawBitmap(s.b, null, android.graphics.Rect(x, y, x + cw, y + ch), p) }
            File(o, "shrink_$name.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        act.finish()

        nothingJumps()
        landsOnTheSmallCover(at)
        controlsStandStill(m, at, cover, w, h)
        if (clip) theClipTurnsIntoTheCover(at) else theArtGoesAlone(at, cover)
    }

    private fun apart(a: Bitmap, b: Bitmap, at: LBox): Float {
        var s = 0L; var n = 0
        val x0 = (at.l * d).toInt().coerceAtLeast(0); val x1 = (at.r * d).toInt().coerceAtMost(a.width)
        val y0 = (at.t * d).toInt().coerceAtLeast(0); val y1 = (at.b * d).toInt().coerceAtMost(a.height)
        for (y in y0 until y1 step 2) for (x in x0 until x1 step 2) {
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            s += abs((p shr 16 and 255) - (q shr 16 and 255)) + abs((p shr 8 and 255) - (q shr 8 and 255)) + abs((p and 255) - (q and 255)); n += 3
        }
        return s / n.coerceAtLeast(1).toFloat()
    }

    private fun whole(b: Bitmap) = LBox(0f, 0f, b.width / d, b.height / d)

    /** The first frame is the one before it, the landing and the leaving are too, and what comes back is what was there. */
    private fun nothingJumps() {
        val i = shots.indexOfFirst { FlipFrame.turning(it.fk) }
        val all = whole(shots[0].b)
        assertEquals("prepared where it stood", 0f, FlipFrame.shrink(shots[i].fk), 1e-4f)
        val first = apart(shots[i - 1].b, shots[i].b, all)
        val land = shots.indexOfFirst { it.fk >= 1f }
        val at = LBox(thumb.l - 4f, thumb.t - 4f, thumb.r + 4f, thumb.b + 4f)
        val landing = apart(shots[land - 1].b, shots[land].b, at)
        val leave = shots.indexOfLast { it.fk >= 1f }
        // (under a tenth of a dp from its place: the frame drawn on its way against the one at rest)
        val end = shots.indexOfLast { FlipFrame.turning(it.fk) }
        val back = apart(shots[end].b, shots[end + 1].b, all)
        val rest = apart(shots[0].b, shots.last().b, all)
        // (the last step is the smallest, however fine the picture's lines: it comes to rest, it is not put there)
        val landingWas = apart(shots[land - 2].b, shots[land - 1].b, at); val backWas = apart(shots[end - 1].b, shots[end].b, all)
        println("shrink ${javaClass.simpleName}: first $first landing $landing after $landingWas (m ${FlipFrame.shrink(shots[land - 1].fk)}) leaving ${apart(shots[leave].b, shots[leave + 1].b, at)} " +
            "(m ${FlipFrame.shrink(shots[leave + 1].fk)}) back $back after $backWas (m ${FlipFrame.shrink(shots[end].fk)}) rest $rest; largest step " +
            (1 until shots.size).filter { FlipFrame.turning(shots[it].fk) }.maxOf { apart(shots[it - 1].b, shots[it].b, all) })
        assertTrue("the first frame moves nothing: $first", first < 1f)
        assertTrue("it lands slowing down: $landing after $landingWas", landing < landingWas)
        assertTrue("it comes back slowing down: $back after $backWas", back < backWas)
        assertTrue("it lands without a step: $landing", landing < 2f)
        assertTrue("the live player is back without a step: $back", back < 1f)
        assertTrue("the player as it was: $rest", rest < 0.5f)
    }

    /** At rest the small cover holds the album's own cover: as it stands on the player, or under a clip as it is, that much smaller. */
    private fun landsOnTheSmallCover(at: LBox) {
        val album = shots.last { it.fk >= 1f }
        val f = album.flight!!
        assertEquals(Flight.THUMB, thumb.w, 0.5f); assertEquals(Flight.THUMB, thumb.h, 0.5f)
        val end = f.frame(1f)
        for ((a, b) in listOf(end.l to f.thumb.l, end.t to f.thumb.t, end.r to f.thumb.r, end.b to f.thumb.b)) assertEquals(b, a, 0.01f)
        val from = if (clip) cover() else shots[0].b
        val c = if (clip) LBox(0f, 0f, from.width / d, from.height / d) else f.cover.offset(at.l, at.t)
        val px = (Flight.THUMB * d).toInt()
        val want = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        // (every pixel of the player's own, a mean of those that fall on one of the small cover's)
        val sx = c.w * d / px
        for (y in 0 until px) for (x in 0 until px) {
            var r = 0; var g = 0; var bl = 0; var n = 0
            for (v in (c.t * d + y * sx).toInt() until (c.t * d + (y + 1) * sx).toInt()) for (u in (c.l * d + x * sx).toInt() until (c.l * d + (x + 1) * sx).toInt()) {
                val q = from.getPixel(u, v); r += q shr 16 and 255; g += q shr 8 and 255; bl += q and 255; n++
            }
            want.setPixel(x, y, android.graphics.Color.rgb(r / n, g / n, bl / n))
        }
        val got = Bitmap.createBitmap(album.b, Math.round(thumb.l * d), Math.round(thumb.t * d), px, px)
        // (inside its round corners)
        val diff = apart(want, got, LBox(6f, 6f, 58f, 58f))
        println("shrink ${javaClass.simpleName}: small cover against the album's own $diff, at $thumb")
        assertTrue("the small cover is the album's own: $diff", diff < 14f)
        // (a corner is round: the ground shows there)
        val corner = album.b.getPixel(Math.round(thumb.l * d) + 1, Math.round(thumb.t * d) + 1)
        val beside = album.b.getPixel(Math.round(thumb.l * d) - 6, Math.round(thumb.t * d) - 6)
        assertTrue("round corners", abs((corner and 255) - (beside and 255)) < 14)
    }

    /**
     * The frame on its way holds the clip's picture, then ever more of the album's cover, all over it: never less than the
     * frame before (a blink), nor one beside the other; whole before it lands. The same back.
     */
    private fun theClipTurnsIntoTheCover(at: LBox) {
        // (how little red there is in a stretch of the frame: the clip is brown to violet, the cover blue and green)
        fun share(s: Shot, top: Float, foot: Float): Float {
            val fr = s.flight!!.frame(FlipFrame.shrink(s.fk)).offset(at.l, at.t)
            var red = 0L; var all = 0L
            for (y in ((fr.t + fr.h * top) * d).toInt() until ((fr.t + fr.h * foot) * d).toInt()) for (x in ((fr.l + fr.w * 0.1f) * d).toInt() until ((fr.l + fr.w * 0.9f) * d).toInt()) {
                val c = s.b.getPixel(x, y); red += c shr 16 and 255; all += (c shr 16 and 255) + (c shr 8 and 255) + (c and 255)
            }
            return 1f - red.toFloat() / all.coerceAtLeast(1)
        }
        val way = shots.indices.filter { FlipFrame.turning(shots[it].fk) }
        val turn = way.first { shots[it].fk >= 1f }; val leave = way.last { shots[it].fk >= 1f }
        val there = way.filter { it <= turn }; val back = way.filter { it >= leave }
        val cover = share(shots[turn], 0.1f, 0.9f)
        println("shrink ${javaClass.simpleName}: cover's share there " + there.joinToString(" ") { "%.2f:%.2f".format(FlipFrame.shrink(shots[it].fk), share(shots[it], 0.1f, 0.5f)) } +
            " back " + back.joinToString(" ") { "%.2f:%.2f".format(FlipFrame.shrink(shots[it].fk), share(shots[it], 0.1f, 0.5f)) })
        // (the player's own controls lie over the foot of a big frame: its upper half)
        for ((a, b) in there.zipWithNext()) assertTrue("ever more of the cover at ${shots[b].fk}", share(shots[b], 0.1f, 0.5f) > share(shots[a], 0.1f, 0.5f) - 0.03f)
        for ((a, b) in back.zipWithNext()) assertTrue("ever less of the cover at ${shots[b].fk}", share(shots[b], 0.1f, 0.5f) < share(shots[a], 0.1f, 0.5f) + 0.03f)
        val late = way.filter { FlipFrame.shrink(shots[it].fk) in 0.82f..0.9999f }
        assertTrue("it was looked at", late.size > 4)
        for (i in late) for ((t, f) in listOf(0.05f to 0.3f, 0.7f to 0.95f))
            assertEquals("the cover alone, all over the frame, at ${shots[i].fk}", cover, share(shots[i], t, f), 0.05f)
    }

    /** The lyric line, the title and the buttons (white) are on the same pixels in every frame. */
    private fun controlsStandStill(m: PlayerMotion, at: LBox, cover: LBox, w: Float, h: Float) {
        val from = maxOf(cover.b + 8f, h * 0.62f)
        fun white(b: Bitmap): BooleanArray {
            val x0 = (at.l * d).toInt(); val x1 = (at.r * d).toInt().coerceAtMost(b.width)
            val ys = (from * d).toInt() until ((h - 90f) * d).toInt()
            return BooleanArray(ys.count() * (x1 - x0)) { k -> val c = b.getPixel(x0 + k % (x1 - x0), ys.first + k / (x1 - x0)); minOf(c shr 16 and 255, c shr 8 and 255, c and 255) > 225 }
        }
        val rest = white(shots[0].b)
        assertTrue("the controls are there", rest.count { it } > 500)
        for (s in shots.filter { FlipFrame.turning(it.fk) }) {
            val now = white(s.b)
            val off = rest.indices.count { rest[it] != now[it] }
            assertTrue("the controls stand still at ${s.fk}: $off of ${rest.count { it }}", off < rest.count { it } * 0.03f)
        }
    }

    /** Where the art stood: no green of it left behind, and no edge there harder than on the player at rest. */
    private fun theArtGoesAlone(at: LBox, cover: LBox) {
        fun light(b: Bitmap, box: LBox): Float {
            var s = 0f; var n = 0
            for (y in (box.t * d).toInt() until (box.b * d).toInt()) for (x in (box.l * d).toInt() until (box.r * d).toInt()) {
                val c = b.getPixel(x, y); s += ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3f; n++
            }
            return s / n
        }
        // (a dark stretch of the cover's foot between two blocks, either side of its edge)
        val x = cover.l + cover.w * 0.97f
        val inside = LBox(x, cover.b - 7f, x + 6f, cover.b - 2f); val outside = LBox(x, cover.b + 2f, x + 6f, cover.b + 7f)
        var most = 0f; var line = 0f; var checked = 0
        for (s in shots.filter { FlipFrame.turning(it.fk) }) {
            val f = s.flight!!; val fr = f.frame(FlipFrame.shrink(s.fk)).offset(at.l, at.t)
            if (fr.b > cover.b - 40f) continue
            checked++
            // (every place the art has left, the songs' white words apart)
            var green = 0; var seen = 0
            var yy = cover.t + 4f
            while (yy < cover.b - 4f) {
                var xx = cover.l + 4f
                while (xx < cover.r - 4f) {
                    if (xx > fr.r + 6f || yy > fr.b + 6f) {
                        val c = s.b.getPixel((xx * d).toInt(), (yy * d).toInt()); seen++
                        if ((c shr 8 and 255) > (c and 255) + 60 && (c shr 8 and 255) > (c shr 16 and 255) + 60) green++
                    }
                    xx += 6f
                }
                yy += 6f
            }
            assertTrue("no second picture at ${s.fk}: $green of $seen", green <= seen * 0.01f)
            most = maxOf(most, abs(light(s.b, inside) - light(s.b, outside)))
            // (every bar and gap of the foot's middle, just over the cover's edge against just under it)
            for (i in 0 until 10) {
                val bx = cover.l + cover.w * (100f + i * 20f + 6f) / 400f; val bw = cover.w * 8f / 400f
                line = maxOf(line, abs(light(s.b, LBox(bx, cover.b - 4f, bx + bw, cover.b - 1f)) - light(s.b, LBox(bx, cover.b + 1f, bx + bw, cover.b + 4f))))
            }
        }
        val rest = abs(light(shots[0].b, inside) - light(shots[0].b, outside))
        println("shrink ${javaClass.simpleName}: step at the foot of the art's place, most $most, a line there $line, at rest $rest, $checked frames")
        assertTrue("it was looked at", checked > 10)
        assertTrue("no line at the foot of the art's place: $line", line <= 6f)
        assertTrue("no hole where the art stood: $most (at rest $rest)", most <= maxOf(rest, 6f))
    }
}

/** 폴드 울트라 cover screen, a song without Canvas: the art alone. */
class FlipShrinkArtTest : FlipShrink(false) {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi") @Test fun theArtShrinksIntoTheSmallCover() = film("cover_art", 391f, 960f, 2.5f)
}

/** The same screen, a Canvas song: the clip's whole picture, landing as the album's cover. */
class FlipShrinkClipTest : FlipShrink(true) {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi") @Test fun theClipShrinksIntoTheSmallCover() = film("cover_clip", 391f, 960f, 2.5f)
}

/** 폴드 울트라 main screen held upright, split: the player's pane by the same code as the cover screen. */
class FlipShrinkSplitArtTest : FlipShrink(false) {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi") @Test fun theArtShrinksInTheSplitPane() = film("split_art", 750f, 872f, 2.5f)
}

class FlipShrinkSplitClipTest : FlipShrink(true) {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-400dpi") @Test fun theClipShrinksInTheSplitPane() = film("split_clip", 750f, 872f, 2.5f)
}

/** The cover screen, an Apple moving cover in the cover's place: the square alone, landing as the album's cover too. */
class FlipShrinkMovingTest : FlipShrink(true, moving = true) {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi") @Test fun theMovingCoverShrinksIntoTheSmallCover() = film("cover_moving", 391f, 960f, 2.5f)
}
