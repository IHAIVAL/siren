package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.PixelCopy
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * CI ONLY, NEVER MERGE (stills of claude/unfolded-whole-cover): the real app on the 폴드 울트라 unfolded, upright (the user's 1780 x 2072),
 * a video's song under a picture made for this.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-notnight-380dpi")
open class CiderMotionZzWholeTest : BehaviourRig() {
    protected open val window = 750f to 872f
    protected open val head = 34f
    private fun env(k: String, d: String) = System.getenv(k) ?: d
    private val covers = File(env("ST_COVERS", "/tmp/study/covers"))
    private val outDir = File(env("ST_OUT", "/tmp/study/out"))
    private val set = env("ST_SET", "S")
    private val stops = env("ST_STOPS", "")

    private fun song(n: Int, title: String, artist: String, album: String, ms: Long, cover: String) =
        Track(TrackId("spotify:st$n"), title, artist, album, ms, artUrl = "https://example.invalid/$cover.png")
    private val songs = listOf(
        Track(TrackId("ytm:AAAAAAAAAAA"), "The Way to the Sea (cover)", "Made Up Channel", "", 228_000, artUrl = "https://i.ytimg.com/vi/AAAAAAAAAAA/hq720.jpg"),
        song(2, "The Last of the Real Ones", "Fall Out Boy", "M A N I A", 230_000, "mania"),
        song(3, "The Phoenix", "Fall Out Boy", "Save Rock and Roll", 245_000, "stardust"),
        song(4, "Plazma", "米津玄師", "Plazma", 181_000, "plazma"),
        song(5, "僕らの事にさせて", "Vaundy", "replica", 204_000, "bokura"),
        song(6, "だって僕は", "ヨルシカ", "だって僕は", 221_000, "datte"),
        song(7, "東京フラッシュ", "Vaundy", "strobo", 226_000, "strobo"),
        song(8, "トウキョウ・シャンディ・ランデヴ", "MAISONdes", "Noisy Love Songs", 183_000, "tobu"),
        song(9, "napori", "Vaundy", "strobo", 239_000, "mp3"),
    )
    private val pictures = listOf("loom", "mania", "stardust", "plazma", "bokura", "datte", "jojo", "mp3", "strobo", "tobu")
    override val track get() = songs[0]
    override val looksAsShipped = true
    override val likedIo: java.util.concurrent.Executor? = java.util.concurrent.Executor { }
    override val firstOutput: OutputDevice get() = OutputDevice.THIS_PHONE
    override val firstUpNext: List<Track> get() = songs.drop(1)
    override fun coverOf(url: String): ByteArray? = if ("ytimg" in url) File(covers, "whole.png").readBytes() else File(covers, url.substringAfterLast('/')).takeIf { it.isFile }?.readBytes()
    override fun imageOf(url: String): ByteArray {
        val name = url.substringAfterLast('/').removeSuffix(".png")
        if (name.startsWith("c_")) File(covers, name.drop(2) + ".png").takeIf { it.isFile }?.let { return it.readBytes() }
        return File(covers, pictures[(url.hashCode() and 0x7fffffff) % pictures.size] + ".png").takeIf { it.isFile }?.readBytes() ?: super.imageOf(url)
    }
    private fun liked(id: String, name: String, artist: String, album: String, ms: Int, cover: String) =
        com.oneuibook.siren.next.browse.Fixtures.track(id, name, artist, "c_$cover").put("duration_ms", ms).also { it.getJSONObject("album").put("name", album) }
    private val likedSongs get() = listOf(
        liked("k1", "Take Me to the Beach", "Imagine Dragons", "LOOM", 173_000, "loom"),
        liked("k2", "Wake Up", "Imagine Dragons", "LOOM", 181_000, "loom"),
        liked("k3", "The Last of the Real Ones", "Fall Out Boy", "M A N I A", 230_000, "mania"),
        liked("k4", "The Phoenix", "Fall Out Boy", "Save Rock and Roll", 245_000, "stardust"),
        liked("k5", "Plazma", "米津玄師", "Plazma", 181_000, "plazma"),
        liked("k6", "僕らの事にさせて", "Vaundy", "replica", 204_000, "bokura"),
        liked("k7", "だって僕は", "ヨルシカ", "だって僕は", 221_000, "datte"),
        liked("k8", "東京フラッシュ", "Vaundy", "strobo", 226_000, "strobo"),
        liked("k9", "トウキョウ・シャンディ・ランデヴ", "MAISONdes", "Noisy Love Songs", 183_000, "tobu"),
        liked("k10", "napori", "Vaundy", "strobo", 239_000, "mp3"),
        liked("k11", "Great Days", "Karen Aoki, Daisuke Hasegawa", "JoJo's Bizarre Adventure", 262_000, "jojo"),
        liked("k12", "怪獣の花唄", "Vaundy", "strobo", 224_000, "strobo"),
    )
    // (placeholder lines written for this picture, not a song's own words)
    private val words = listOf(
        "海まで歩いて行こうよ" to "바다까지 걸어서 가자",
        "천천히 걸어도 괜찮아" to "It's fine to walk slowly",
        "Salt on the window" to "창에는 소금기",
        "Only the sea" to "바다뿐",
    )
    override val lyricsOf: Lyrics get() = Lyrics(words.mapIndexed { i, l -> Line(i * 4_000L, (i + 1) * 4_000L, l.first, trans = l.second) }, synced = true)

    private val dd get() = act.resources.displayMetrics.density

    private fun playAt(ms: Long) = app.store.update { it.copy(playback = it.playback.copy(playing = true, positionMs = ms, reportedAtMs = SystemClock.elapsedRealtime())) }

    /** Work on other threads gets real time to end, and its results are laid out and drawn as on a device's next frame. */
    private fun beat(n: Int) = repeat(n) {
        Thread.sleep(120); Frames.run(48); root(act.window.decorView)?.measureAndLayoutForTest()
        if (it % 5 == 4) { val dm = act.resources.displayMetrics
            Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888).also { b -> act.window.decorView.draw(Canvas(b)); b.recycle() } }
    }

    private fun still(name: String) = shot(name, true)
    private fun stillHeld(name: String) = shot(name, false)
    private fun shot(name: String, rest: Boolean) {
        playAt(time); if (rest) { settle(400); beat(12) } else repeat(6) { Frames.run(16) }
        val dm = act.resources.displayMetrics
        outDir.mkdirs()
        val hard = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
        var res = -1
        val th = android.os.HandlerThread("pc").apply { start() }
        runCatching { PixelCopy.request(act.window, hard, { res = it }, android.os.Handler(th.looper)); Frames.run(200); Thread.sleep(300)
            org.robolectric.Shadows.shadowOf(th.looper).idle() }.onFailure { println("PIXELCOPY $it") }
        File(outDir, "$name.png").outputStream().use { hard.compress(Bitmap.CompressFormat.PNG, 100, it) }
        th.quitSafely()
        File(outDir, "$name.txt").writeText("copy=$res share=${share()} kind=${kind()} lines=${SplitShare.lines(kind(), spec())}\n" +
            (com.oneuibook.siren.next.selftest.SelfTest.playerNow?.invoke() ?: "") + "\n")
    }

    // ---- the finger (dp)
    private var downAt = 0L
    private fun touch(action: Int, x: Float, y: Float) {
        if (action == MotionEvent.ACTION_DOWN) downAt = SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x * dd, y * dd, 0).also { it.source = InputDevice.SOURCE_TOUCHSCREEN }
        act.window.decorView.dispatchTouchEvent(e)
        e.recycle()
    }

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
    /** The split at rest with the player at [to] of the window (the nearest place the handle rests in). */
    private fun restAt(to: Float) {
        if (kotlin.math.abs(share() - to) > 0.002f) {
            val g = grip()
            val dx = -(to - share()) * (w - SplitShare.BAND)
            touch(MotionEvent.ACTION_DOWN, g.first, g.second); repeat(3) { Frames.run(16) }
            for (i in 1..14) { touch(MotionEvent.ACTION_MOVE, g.first + dx * i / 14f, g.second); Frames.run(16) }
            repeat(8) { Frames.run(16) }
            touch(MotionEvent.ACTION_UP, g.first + dx, g.second)
        }
        settle(1800)
    }
    /** The handle held by a finger at [to], not let go ([letGo] after the still). */
    private var held: Pair<Float, Float>? = null
    private fun holdAt(to: Float) {
        val g = grip()
        val dx = -(to - share()) * (w - SplitShare.BAND)
        touch(MotionEvent.ACTION_DOWN, g.first, g.second); repeat(3) { Frames.run(16) }
        for (i in 1..14) { touch(MotionEvent.ACTION_MOVE, g.first + dx * i / 14f, g.second); Frames.run(16) }
        repeat(8) { Frames.run(16) }
        held = (g.first + dx) to g.second
    }
    private fun letGo() { held?.let { touch(MotionEvent.ACTION_UP, it.first, it.second) }; held = null; settle(1800) }
    private fun say(line: String) { File(outDir.apply { mkdirs() }, "where_$set.txt").appendText(line + "\n") }
    private fun panel(lyrics: Float = 0f, sheet: Float = 0f, info: Boolean = false) {
        motion.info = info
        kotlinx.coroutines.runBlocking { motion.lyrics.snapTo(lyrics); motion.sheet.snapTo(sheet) }
        settle(1500)
    }

    @Test fun shots() {
        org.junit.Assume.assumeTrue(System.getenv("ST_OUT") != null)
        com.oneuibook.siren.next.look.Stage.inline = true
        com.oneuibook.siren.next.look.MusicBackgroundEffect.inline = true
        boot(window.first, window.second); device("edge_$set", maxOf(window.first, window.second), minOf(window.first, window.second))
        outDir.mkdirs()
        insets(head, 0f, 24f)
        songs.forEach { app.art.want(it) }
        val until = System.currentTimeMillis() + 20_000
        while (app.art.ready.value[songs[0].id]?.sheet == null && System.currentTimeMillis() < until) { Thread.sleep(30); Frames.run(32) }
        at(1f, 1f); settle(1200)
        time = 14_000L; still("${set}_plain")
        time = 2_600L; still("${set}_line")
        for (k in listOf(0.35f, 0.7f, 1f)) { kotlinx.coroutines.runBlocking { motion.lyrics.snapTo(k) }; settle(500); still("${set}_lyrics_${(k * 100).toInt()}") }
        kotlinx.coroutines.runBlocking { motion.lyrics.snapTo(0f) }; settle(900)
        panel(sheet = 1f); still("${set}_queue"); panel()
        for (k in listOf(0f, 0.5f)) { kotlinx.coroutines.runBlocking { motion.expand.snapTo(k) }; settle(500); still("${set}_split_${(k * 100).toInt()}") }
        kotlinx.coroutines.runBlocking { motion.expand.snapTo(1f) }; settle(900)
        // held: the way into the album side
        val l = lay(); val x = l.cover.cx; val y = l.cover.cy
        touch(MotionEvent.ACTION_DOWN, x, y); var n = 0
        while (((com.oneuibook.siren.next.selftest.SelfTest.drive as? PlayerDrive)?.flight?.invoke()?.first ?: 0f) <= 0.001f && n++ < 80) Frames.run(16)
        for (i in 1..4) { stillHeld("${set}_held_$i") }
        touch(MotionEvent.ACTION_UP, x, y); settle(1500); still("${set}_album")
        act.onBackPressedDispatcher.onBackPressed(); settle(1800); still("${set}_back")
    }
    private var time = 2_600L
}
