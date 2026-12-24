package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import com.oneuibook.siren.next.layout.SplitMock
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.io.File
import java.time.Duration

/**
 * MOCK ONLY (tablet split round, user 12-25 "태블릿 전환이 이상하넹"): the real app on the Tab S10+ on its side, the handle
 * between the pages and the player dragged by a finger from one third line to the other and back, filmed frame by
 * frame (16 ms a frame). [SplitMock.mode] 0 as shipped, 1 and 2 the two proposals. Frames: $SF_OUT/<take>/f_NNNN.jpg
 * with log.txt (frame, what, the finger in px, the player as drawn). Never to main.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-320dpi")
class CiderMotionZzSplitFilmTest : BehaviourRig() {
    private fun env(k: String, d: String) = System.getenv(k) ?: d
    private val covers = File(env("SF_COVERS", "/mnt/project-files/bottom-bar-edge/src/covers"))
    private val outDir = File(env("SF_OUT", "/tmp/sf/out"))   // (SF_OUT must be set, see film())
    private val modes = env("SF_MODES", "012").map { it - '0' }
    private val scenes = env("SF_SCENES", "R")
    private val probe = env("SF_PROBE", "0") == "1"
    private val scale = env("SF_SCALE", "0.5").toFloat()

    private fun song(n: Int, title: String, artist: String, album: String, ms: Long, cover: String) =
        Track(TrackId("spotify:sf$n"), title, artist, album, ms, artUrl = "https://example.invalid/$cover.png")
    private val songs = listOf(
        song(1, "Take Me to the Beach", "Imagine Dragons", "LOOM", 173_000, "loom"),
        song(2, "The Last of the Real Ones", "Fall Out Boy", "M A N I A", 230_000, "mania"),
        song(3, "The Phoenix", "Fall Out Boy", "Save Rock and Roll", 245_000, "stardust"),
        song(4, "Plazma", "米津玄師", "Plazma", 181_000, "plazma"),
    )
    private val pictures = listOf("loom", "mania", "stardust", "plazma", "bokura", "datte", "jojo", "mp3", "strobo", "tobu")
    override val track get() = songs[0]
    override val looksAsShipped = true
    override val likedIo: java.util.concurrent.Executor? = java.util.concurrent.Executor { }
    override val firstOutput: OutputDevice get() = OutputDevice.THIS_PHONE
    override val firstUpNext: List<Track> get() = songs.drop(1)
    override fun coverOf(url: String): ByteArray? = File(covers, url.substringAfterLast('/')).takeIf { it.isFile }?.readBytes()
    override fun imageOf(url: String): ByteArray =
        File(covers, pictures[(url.hashCode() and 0x7fffffff) % pictures.size] + ".png").takeIf { it.isFile }?.readBytes() ?: super.imageOf(url)

    private val dd get() = act.resources.displayMetrics.density

    // ---- frames
    private fun step() {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME))
    }
    private var full: Bitmap? = null
    private var small: Bitmap? = null
    private var dir = outDir
    private var n = 0
    private val log = StringBuilder()
    private var finger: Pair<Float, Float>? = null

    private fun now(): String = (com.oneuibook.siren.next.selftest.SelfTest.playerNow?.invoke() ?: "").lines()
        .filter { it.startsWith("pane:") || it.startsWith("cover:") || it.startsWith("plateau:") || it.startsWith("strip:") }.joinToString(" ")

    private fun grab(what: String) {
        val pw = (w * dd).toInt(); val ph = (h * dd).toInt()
        val b = full ?: Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { full = it }
        b.eraseColor(0xFF000000.toInt())
        act.window.decorView.draw(Canvas(b))
        val sw = ((pw * scale).toInt() / 2) * 2; val sh = ((ph * scale).toInt() / 2) * 2
        val s = small ?: Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888).also { small = it }
        Canvas(s).drawBitmap(b, android.graphics.Rect(0, 0, pw, ph), android.graphics.Rect(0, 0, sw, sh), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        File(dir, "f_%04d.jpg".format(n)).outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        val f = finger
        log.append("$n $what ${if (f == null) "-1 -1" else "${(f.first * dd * scale).toInt()} ${(f.second * dd * scale).toInt()}"} | ${now()}\n")
        n++
    }
    private fun shoot(what: String, frames: Int) = repeat(frames) { step(); grab(what) }

    private fun take(name: String, body: () -> Unit) {
        dir = File(outDir, name).apply { deleteRecursively(); mkdirs() }
        n = 0; log.setLength(0); finger = null
        body()
        File(dir, "log.txt").writeText("density $dd scale $scale window ${w}x$h\n$log")
    }

    private fun still(name: String) {
        val b = Bitmap.createBitmap((w * dd).toInt(), (h * dd).toInt(), Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(b))
        File(outDir.apply { mkdirs() }, "still_$name.jpg").outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        File(outDir, "still_$name.txt").writeText((com.oneuibook.siren.next.selftest.SelfTest.playerNow?.invoke() ?: "") + "\n")
    }

    // ---- the finger (dp)
    private var downAt = 0L
    private fun touch(action: Int, x: Float, y: Float) {
        if (action == MotionEvent.ACTION_DOWN) downAt = SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x * dd, y * dd, 0).also { it.source = InputDevice.SOURCE_TOUCHSCREEN }
        act.window.decorView.dispatchTouchEvent(e)
        e.recycle()
        finger = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) null else x to y
    }
    /** A finger down at [p], moved by [dx] dp over [frames] frames (a hand's way: slow, fast, slow), filmed; still down after. */
    private fun dragFilm(p: Pair<Float, Float>, dx: Float, frames: Int, what: String, press: Int = 4) {
        touch(MotionEvent.ACTION_DOWN, p.first, p.second)
        shoot(what, press)
        for (i in 1..frames) {
            val u = i / frames.toFloat(); val k = u * u * (3f - 2f * u)
            touch(MotionEvent.ACTION_MOVE, p.first + dx * k, p.second)
            shoot(what, 1)
        }
    }
    private fun lift() { val f = finger ?: return; touch(MotionEvent.ACTION_UP, f.first, f.second) }

    private fun say(line: String) { File(outDir.apply { mkdirs() }, "where.txt").appendText(line + "\n") }

    private fun artReady() {
        songs.forEach { app.art.want(it) }
        val until = System.currentTimeMillis() + 20_000
        while (songs.any { app.art.ready.value[it.id]?.sheet == null } && System.currentTimeMillis() < until) { Thread.sleep(30); Frames.run(32) }
    }
    private fun playAt(ms: Long) = app.store.update { it.copy(playback = it.playback.copy(playing = true, positionMs = ms, reportedAtMs = SystemClock.elapsedRealtime())) }

    private fun insets(top: Float, nav: Float, gesture: Float) {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(act.window, false)
        fun px(v: Float) = Math.round(v * dd)
        val T = android.view.WindowInsets.Type.statusBars(); val N = android.view.WindowInsets.Type.navigationBars(); val G = android.view.WindowInsets.Type.mandatorySystemGestures()
        val ins = android.view.WindowInsets.Builder()
            .setInsets(T, android.graphics.Insets.of(0, px(top), 0, 0)).setVisible(T, true)
            .setInsets(N, android.graphics.Insets.of(0, 0, 0, px(nav))).setVisible(N, true)
            .setInsets(G, android.graphics.Insets.of(0, px(top), 0, px(gesture))).build()
        act.window.decorView.dispatchApplyWindowInsets(ins)
        settle(600)
    }

    /** The handle's middle, dp. */
    private fun grip(): Pair<Float, Float> {
        val l = lay()
        val x = (l.band?.cx ?: l.handle?.cx)!!
        return x to h / 2f
    }
    private fun lineShares() = SplitShare.snaps(kind(), w)
    /** The split at rest on line [i], whatever it was. */
    private fun restOn(i: Int) {
        val to = lineShares()[i]
        if (kotlin.math.abs(share() - to) > 0.002f) {
            val g = grip()
            val dx = -(to - share()) * (w - SplitShare.BAND)
            touch(MotionEvent.ACTION_DOWN, g.first, g.second); repeat(3) { step() }
            for (i2 in 1..12) { touch(MotionEvent.ACTION_MOVE, g.first + dx * i2 / 12f, g.second); step() }
            repeat(6) { step() }
            lift()
        }
        settle(1500)
        playAt(12_600)
        settle(300)
    }

    @Test fun film() {
        // (a film rig, not a check: it runs only when asked for by its output folder)
        org.junit.Assume.assumeTrue(System.getenv("SF_OUT") != null)
        boot(1400f, 876f)
        device("tablet", 1400f, 876f)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME))
        outDir.mkdirs()
        File(outDir, "where.txt").delete()
        insets(24f, 0f, 32f)
        artReady()
        at(1f)
        settle(1200)
        say("kind=${kind()} share=${share()} lines=${lineShares()} spec=${spec()} grip=${grip()}")
        if (probe) {
            for (m in modes) { SplitMock.mode = m; restOn(0); still("m${m}_third"); restOn(1); still("m${m}_two_thirds") }
            return
        }
        val way = (lineShares()[1] - lineShares()[0]) * (w - SplitShare.BAND)
        for (m in modes) {
            SplitMock.mode = m
            if ('R' in scenes) {
                restOn(0)
                take("rest_wide_$m") {
                    shoot("rest", 12)
                    dragFilm(grip(), -way, DRAG, "drag"); shoot("hold", 8); lift(); shoot("let go", 45)
                }
                restOn(1)
                take("rest_narrow_$m") {
                    shoot("rest", 12)
                    dragFilm(grip(), way, DRAG, "drag"); shoot("hold", 8); lift(); shoot("let go", 45)
                }
            }
            // (the lyrics open, between the same lines)
            if ('L' in scenes) {
                restOn(1)
                kotlinx.coroutines.runBlocking { motion.lyrics.snapTo(1f) }; settle(1500)
                still("m${m}_lyrics_two_thirds")
                take("lyrics_narrow_$m") {
                    shoot("rest", 12)
                    dragFilm(grip(), way, DRAG, "drag"); shoot("hold", 8); lift(); shoot("let go", 45)
                }
                settle(1200)
                still("m${m}_lyrics_third")
                take("lyrics_wide_$m") {
                    shoot("rest", 12)
                    dragFilm(grip(), -way, DRAG, "drag"); shoot("hold", 8); lift(); shoot("let go", 45)
                }
                kotlinx.coroutines.runBlocking { motion.lyrics.snapTo(0f) }; settle(1200)
            }
        }
    }

    companion object {
        const val FRAME = 16L
        const val DRAG = 56
    }
}
