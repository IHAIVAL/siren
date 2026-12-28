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
 * CI ONLY, NEVER MERGE (stills of claude/tablet-one-pane): the real app on the Tab S10+ on its side, stills of the
 * player beside the pages in its one place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-notnight-320dpi")
open class CiderMotionZzPaneTest : BehaviourRig() {
    protected open val window = 1400f to 876f
    protected open val head = 24f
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
        boot(window.first, window.second); device("tablet", window.first, window.second)
        outDir.mkdirs()
        insets(head, 0f, 32f)
        val looks = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        if (System.getenv("ST_VOL") != null) com.oneuibook.siren.next.settings.Looks.set(looks, com.oneuibook.siren.next.settings.Looks.VOLUME_BAR, true)
        // (off, as in the user's recording of 12-28)
        com.oneuibook.siren.next.settings.Looks.set(looks, com.oneuibook.siren.next.settings.Looks.PANEL_EXPAND, false)
        app.store.update { it.copy(context = PlayContext(ContextKind.ALBUM, "LOOM", count = 9), bpm = 124f, fileQuality = Quality("AAC", 256, 0, 44.1f)) }
        songs.forEach { app.art.want(it) }
        val until = System.currentTimeMillis() + 20_000
        while (songs.any { app.art.ready.value[it.id]?.sheet == null } && System.currentTimeMillis() < until) { Thread.sleep(30); Frames.run(32) }
        at(0f)
        settle(1200)
        say("$set kind=${kind()} share=${share()} lines=${SplitShare.lines(kind(), spec())}")
        val F = com.oneuibook.siren.next.browse.Fixtures
        f.ok("/me/tracks?limit=50", F.saved(*likedSongs.toTypedArray()))
        f.ok("/me/tracks?limit=20", F.saved(*likedSongs.toTypedArray()))
        val albumSongs = listOf("Wake Up", "Nice to Meet You", "Eyes Closed", "Take Me to the Beach", "In Your Corner", "Gods Don't Pray", "Don't Forget Me", "Kid", "Fire in These Hills")
            .mapIndexed { i, n -> F.track("lm$i", n, "Imagine Dragons", "c_loom").put("track_number", i + 1).put("duration_ms", 170_000 + i * 7_000) }
        val album = F.album("c_loom", "LOOM", "Imagine Dragons", date = "2024-06-28").put("total_tracks", albumSongs.size)
        f.ok("/albums/c_loom", org.json.JSONObject(album.toString()).put("tracks", org.json.JSONObject(F.page(*albumSongs.toTypedArray())).put("total", albumSongs.size)).toString())
        f.ok("/albums/c_loom/tracks?limit=50", org.json.JSONObject(F.page(*albumSongs.toTypedArray())).put("total", albumSongs.size).toString())
        fun home() { while (app.browse.stack().isNotEmpty()) { app.browse.back(); settle(600) }; settle(900) }
        // MOCK: the bar at the bottom with the player down, and its own two buttons pressed by a finger
        fun has(n: androidx.compose.ui.semantics.SemanticsNode): List<androidx.compose.ui.semantics.SemanticsNode> = listOf(n) + n.children.flatMap(::has)
        fun press(name: Int) {
            val label = act.getString(name)
            val r = has(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).filter { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.contains(label) == true }
                .map { it.boundsInRoot }.last { it.top / dd > h - 90f }
            val x = r.center.x / dd; val y = r.center.y / dd
            touch(MotionEvent.ACTION_DOWN, x, y); repeat(3) { Frames.run(16) }; touch(MotionEvent.ACTION_UP, x, y)
        }
        val L = com.oneuibook.siren.next.R.string.set_lyrics; val Q = com.oneuibook.siren.next.R.string.lyrics_queue
        fun down() { motion.lyrics.let { kotlinx.coroutines.runBlocking { motion.lyrics.snapTo(0f); motion.sheet.snapTo(0f) } }; at(0f); settle(1200) }
        fun both(page: String) {
            still("${set}_${page}_0")
            press(L); settle(1800); still("${set}_${page}_lyrics")
            if (motion.open.value > 0f) down()   // (the old way: the bar is under the player)
            press(Q); settle(1800); app.store.update { it.copy(upNext = firstUpNext) }; still("${set}_${page}_queue")
            if (motion.open.value > 0f) down() else { press(Q); settle(1800) }
        }
        down()
        if (System.getenv("ST_BAR") != null) {
            // MOCK: what the row says of the sound, here and on two other devices
            val K = OutputDevice.Kind.SIREN
            val flac = Quality("FLAC", 0, 24, 44.1f)
            val was = Quality.ofSpotify
            Quality.ofSpotify = { flac }
            // (a title longer than the old room and one longer than any)
            val t0 = app.store.value.track!!
            fun named(t: String, a: String) = app.store.update { it.copy(track = it.track!!.copy(title = t, artist = a)) }
            val here = app.store.value.output
            (app.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager).let { am -> am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, Math.round(am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC) * 0.6f), 0) }
            val long = "I've Got a Dark Alley and a Bad Idea That Says You Should Shut Your Mouth"
            app.store.update { it.copy(output = OutputDevice.THIS_PHONE, fileQuality = flac) }
            named("Plazma", "米津玄師"); still("${set}_short")
            named(long, "Fall Out Boy"); still("${set}_longest")
            app.store.update { it.copy(output = OutputDevice("s1", "로갈리", K, "PC"), fileQuality = flac) }; still("${set}_remote")
            app.store.update { it.copy(output = here) }
            named(t0.title, t0.artist)
            Quality.ofSpotify = was
            return
        }
        both("home")
        app.browse.open(com.oneuibook.siren.next.browse.Route.Listing("좋아요 표시한 곡", "liked")); settle(2500); beat(10); both("liked"); home()
        app.browse.openItem(com.oneuibook.siren.next.browse.Items.item(album)!!, null); settle(2500); beat(10); both("album"); home()
        for ((n, i) in listOf("in" to 0, "out" to 1)) { way("${set}_${n}0"); Frames.run(64); press(L); for (k in 1..5) { repeat(4) { Frames.run(16) }; way("${set}_$n$k") }; settle(1800); if (motion.open.value > 0f) break }
    }
    /** As it is on its way: no time is given to anything. */
    private fun way(name: String) {
        val dm = act.resources.displayMetrics
        val hard = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
        val th = android.os.HandlerThread("pc").apply { start() }
        runCatching { PixelCopy.request(act.window, hard, { }, android.os.Handler(th.looper)); org.robolectric.Shadows.shadowOf(th.looper).idle() }.onFailure { println("PIXELCOPY $it") }
        File(outDir, "$name.png").outputStream().use { hard.compress(Bitmap.CompressFormat.PNG, 100, it) }
        th.quitSafely()
        val soft = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888); act.window.decorView.draw(Canvas(soft))
        File(outDir, "${name}_soft.png").outputStream().use { soft.compress(Bitmap.CompressFormat.PNG, 100, it) }
        say("$name share=${share()} pane=${lay().pane} lyrics=${motion.lyrics.value}")
    }
}

/** The user's own Tab S10+ window. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1244dp-h779dp-notnight-320dpi")
class CiderMotionZzPaneUserTest : CiderMotionZzPaneTest() {
    override val window = 1244.4f to 778.7f
    override val head = 34.2f
}

/** The same with the dark colours. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1244dp-h779dp-night-320dpi")
class CiderMotionZzPaneNightTest : CiderMotionZzPaneTest() {
    override val window = 1244.4f to 778.7f
    override val head = 34.2f
}

/** MOCK: an unfolded phone on its side, once the tablet's arrangement is on there (another branch's work). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w933dp-h704dp-notnight-320dpi")
class CiderMotionZzPaneWideTest : CiderMotionZzPaneTest() {
    override val window = 933f to 704f
}
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w873dp-h750dp-notnight-320dpi")
class CiderMotionZzPaneUltraTest : CiderMotionZzPaneTest() {
    override val window = 873f to 750f
}
