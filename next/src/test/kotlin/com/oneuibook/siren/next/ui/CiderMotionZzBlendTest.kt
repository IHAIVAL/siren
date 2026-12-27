package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.BlendMock
import com.oneuibook.siren.next.layout.BlendMock.Spec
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
 * MOCK ONLY (tablet split study, 12-26, user "1:2 분할시 전체 플레이어 좌우 버리는게 많아서 별로"): the real app on the
 * Tab S10+ on its side, stills of the player beside the pages at every place it rests, as shipped and with [StudyMock].
 * Pictures: $ST_OUT/<name>.png with <name>.txt (the player as drawn). Never to main.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-320dpi")
class CiderMotionZzBlendTest : BehaviourRig() {
    private fun env(k: String, d: String) = System.getenv(k) ?: d
    private val covers = File(env("ST_COVERS", "/tmp/study/covers"))
    private val outDir = File(env("ST_OUT", "/tmp/study/out"))
    private val set = env("ST_SET", "S")
    private val stops = env("ST_STOPS", "")

    private fun song(n: Int, title: String, artist: String, album: String, ms: Long, cover: String) =
        Track(TrackId("spotify:st$n"), title, artist, album, ms, artUrl = "https://example.invalid/$cover.png")
    private val songs = listOf(
        song(1, "Take Me to the Beach", "Imagine Dragons", "LOOM", 173_000, "loom"),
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
    override fun coverOf(url: String): ByteArray? = File(covers, url.substringAfterLast('/')).takeIf { it.isFile }?.readBytes()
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
        "Salt on the window, morning on my hands" to "창에는 소금기, 손에는 아침",
        "The road runs out where the water begins" to "물이 시작되는 곳에서 길이 끝나",
        "Leave the city humming far behind" to "웅웅대는 도시는 멀리 두고",
        "Take the long way down to the shore" to "해변까지 먼 길로 돌아가자",
        "Shoes in the sand and nothing to prove" to "모래 위의 신발, 증명할 것 없이",
        "Let the tide count the hours for me" to "시간은 파도가 대신 세어 주고",
        "Sun goes low and the sky turns gold" to "해가 낮아지면 하늘은 금빛으로",
        "I'll stay till the lights come on" to "불이 켜질 때까지 여기 있을게",
        "Call it a day, call it a dream" to "하루라 불러도, 꿈이라 불러도",
        "Waves keep the time and I keep still" to "파도가 박자를 세고 나는 가만히",
        "Nothing to carry, nowhere to be" to "들 것도 없고 갈 곳도 없이",
        "Only the sea and the song" to "바다와 노래뿐",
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
        playAt(14_600); if (rest) { settle(400); beat(12) } else repeat(6) { Frames.run(16) }
        val dm = act.resources.displayMetrics
        outDir.mkdirs()
        val hard = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
        var res = -1
        val th = android.os.HandlerThread("pc").apply { start() }
        runCatching { PixelCopy.request(act.window, hard, { res = it }, android.os.Handler(th.looper)); Frames.run(200); Thread.sleep(300)
            org.robolectric.Shadows.shadowOf(th.looper).idle() }.onFailure { println("PIXELCOPY $it") }
        File(outDir, "$name.png").outputStream().use { hard.compress(Bitmap.CompressFormat.PNG, 100, it) }
        th.quitSafely()
        File(outDir, "$name.txt").writeText("copy=$res share=${share()} kind=${kind()} lines=${SplitShare.lines(kind(), w)}\n" +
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
        val up = this::class.java.simpleName.contains("Upright")
        if (up) { boot(876f, 1400f); device("tablet", 876f, 1400f) } else { boot(1400f, 876f); device("tablet", 1400f, 876f) }
        outDir.mkdirs()
        insets(24f, 0f, 32f)
        app.store.update { it.copy(context = PlayContext(ContextKind.ALBUM, "LOOM", count = 9), bpm = 124f, fileQuality = Quality("AAC", 256, 0, 44.1f)) }
        songs.forEach { app.art.want(it) }
        val until = System.currentTimeMillis() + 20_000
        while (songs.any { app.art.ready.value[it.id]?.sheet == null } && System.currentTimeMillis() < until) { Thread.sleep(30); Frames.run(32) }
        if (up) {
            // (the tablet upright: no split, the player over the pages)
            at(0f); settle(1200); still("u_pages")
            at(1f); settle(1200); still("u_rest")
            panel(lyrics = 1f); still("u_lyrics")
            panel(sheet = 1f); still("u_queue")
            panel(sheet = 1f, info = true); still("u_info")
            return
        }
        at(1f)
        settle(1200)
        val third = 1f / 3f
        say("$set kind=${kind()} share=${share()} lines=${SplitShare.lines(kind(), w)} spec=${spec()}")
        fun mock(s: Spec) { BlendMock.now = s; settle(900); beat(6) }
        f.ok("/me/tracks?limit=50", com.oneuibook.siren.next.browse.Fixtures.saved(*likedSongs.toTypedArray()))
        f.ok("/me/tracks?limit=20", com.oneuibook.siren.next.browse.Fixtures.saved(*likedSongs.toTypedArray()))
        val likedName = "좋아요 표시한 곡"
        fun openLiked() { app.browse.open(com.oneuibook.siren.next.browse.Route.Listing(likedName, "liked")); settle(2500); beat(10) }
        fun home() { while (app.browse.stack().isNotEmpty()) { app.browse.back(); settle(600) }; settle(900) }
        if ('N' in set) {
            still("n_21_home")
            openLiked(); still("n_21_liked"); home()
            restAt(0.5f); still("n_11_home"); motion.toggleLyrics(); settle(1800); still("n_12_lyrics"); motion.toggleLyrics(); settle(1800); restAt(third)
            at(0f); settle(1500); still("n_down_home"); at(1f); settle(1500)
        }
        if ('A' in set) {
            mock(Spec(col = BlendMock.NAMED)); still("a_21_home")
            restAt(0.5f); mock(Spec(col = BlendMock.RAIL, named = false)); still("a_11_home")
            motion.toggleLyrics(); settle(1800); still("a_12_lyrics")
            motion.toggleLyrics(); settle(1800); restAt(third)
            mock(Spec(col = BlendMock.NAMED, on = likedName)); openLiked(); still("a_21_liked"); home()
            at(0f); settle(1500); mock(Spec(col = BlendMock.NAMED)); still("a_down_home"); at(1f); settle(1500)
            mock(Spec())
        }
        if ('B' in set) {
            mock(Spec(col = BlendMock.NAMED, bar = true, table = true, on = likedName)); openLiked(); still("b_21_liked")
            at(0f); settle(1500); still("b_down_liked")
            home(); mock(Spec(col = BlendMock.NAMED, bar = true)); still("b_down_home")
            at(1f); settle(1500); mock(Spec())
        }
    }
}
