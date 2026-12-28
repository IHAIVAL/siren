package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.PixelCopy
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

/** MOCK ONLY, NEVER MERGE (12-28): the real app on two unfolded foldables on their side, as it is and in the tablet's arrangement ([com.oneuibook.siren.next.layout.FoldMock]). */
abstract class FoldStills(private val window: Pair<Float, Float>) : BehaviourRig() {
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
    override val track get() = songs[4]
    override val looksAsShipped = true
    override val likedIo: java.util.concurrent.Executor? = java.util.concurrent.Executor { }
    override val firstOutput: OutputDevice get() = OutputDevice.THIS_PHONE
    override val firstUpNext: List<Track> get() = songs.drop(5) + songs.take(4)
    override fun coverOf(url: String): ByteArray? = File(covers, url.substringAfterLast('/')).takeIf { it.isFile }?.readBytes()
    override fun imageOf(url: String): ByteArray {
        val name = url.substringAfterLast('/').removeSuffix(".png")
        File(covers, "$name.png").takeIf { it.isFile }?.let { return it.readBytes() }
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

    private fun playAt(ms: Long) = app.store.update { it.copy(playback = it.playback.copy(playing = true, positionMs = ms, reportedAtMs = SystemClock.elapsedRealtime()), upNext = it.upNext.ifEmpty { firstUpNext }) }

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
        insets(34.2f, 0f, 14f)
        val looks = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        com.oneuibook.siren.next.settings.Looks.set(looks, com.oneuibook.siren.next.settings.Looks.PANEL_EXPAND, true)
        com.oneuibook.siren.next.settings.Looks.set(looks, com.oneuibook.siren.next.settings.Looks.VOLUME_BAR, true)
        app.store.update { it.copy(context = PlayContext(ContextKind.ALBUM, "replica", count = 9), bpm = 124f, fileQuality = Quality("AAC", 256, 0, 44.1f)) }
        songs.forEach { app.art.want(it) }
        val until = System.currentTimeMillis() + 20_000
        while (songs.any { app.art.ready.value[it.id]?.sheet == null } && System.currentTimeMillis() < until) { Thread.sleep(30); Frames.run(32) }
        val F = com.oneuibook.siren.next.browse.Fixtures
        f.ok("/me/tracks?limit=50", F.saved(*likedSongs.toTypedArray()))
        f.ok("/me/tracks?limit=20", F.saved(*likedSongs.toTypedArray()))
        val albumSongs = listOf("ZERO", "美電球", "カーニバル", "宮", "常熱", "僕らの事にさせて", "黒子", "replica", "恋風邪にのせて")
            .mapIndexed { i, n -> F.track("lm$i", n, "Vaundy", "c_bokura").put("track_number", i + 1).put("duration_ms", 170_000 + i * 7_000) }
        val album = F.album("c_bokura", "replica", "Vaundy", date = "2023-11-15").put("total_tracks", albumSongs.size)
        f.ok("/albums/c_bokura", org.json.JSONObject(album.toString()).put("tracks", org.json.JSONObject(F.page(*albumSongs.toTypedArray())).put("total", albumSongs.size)).toString())
        f.ok("/albums/c_bokura/tracks?limit=50", org.json.JSONObject(F.page(*albumSongs.toTypedArray())).put("total", albumSongs.size).toString())
        val b = app.browse
        fun home() { while (b.stack().isNotEmpty()) { b.back(); settle(600) }; settle(900) }
        fun openAlbum() { b.openItem(com.oneuibook.siren.next.browse.Items.item(album)!!, null); settle(2500); beat(10) }
        val main = com.oneuibook.siren.next.browse.Route.Settings("main")
        /** Every other frame of the first third of a second, and what is there then. */
        fun film(name: String, act: () -> Unit) { act(); for (i in 1..14) { repeat(2) { Frames.run(16) }; stillNow(name + "_" + "%02d".format(i)) }; settle(1200) }
        /** The band between the pages and the player: every frame of a way. */
        fun way(name: String, a: androidx.compose.animation.core.Animatable<Float, *>, to: Float) { motion.run(a, to); for (i in 1..26) { Frames.run(16); if (i % 2 == 0) { stillNow(name + "_" + "%02d".format(i)); say("$name $i open=${motion.open.value} expand=${motion.expand.value}") } }; settle(1200) }
        val only = env("ST_ONLY", "")
        fun part(p: String, act: () -> Unit) { if (only.isEmpty() || p in only.split(',')) runCatching(act).onFailure { say("$p failed: $it"); it.printStackTrace() } }
        at(0f); settle(1200)
        say("$set kind=${kind()} share=${share()} lines=${SplitShare.lines(kind(), spec())} top=${spec().insets.top}")
        part("down") {
            still(set + "_down_home")
            film(set + "_open") { b.open(main) }
            still(set + "_down_settings")
            film(set + "_shut") { b.back() }
            home(); openAlbum(); still(set + "_down_album"); home()
        }
        part("up") {
            at(1f); settle(1200); still(set + "_up_home")
            openAlbum(); still(set + "_up_album"); home()
            b.open(main); settle(1500); still(set + "_up_settings"); home()
            b.open(com.oneuibook.siren.next.browse.Route.Artist(com.oneuibook.siren.next.browse.BrowseItem("artist", "c_jojo", "spotify:artist:c_jojo", "Vaundy", image = "https://example.invalid/c_jojo.png", bigImage = "https://example.invalid/c_jojo.png")))
            settle(2500); beat(10); still(set + "_up_artist"); home()
        }
        part("band") {
            at(0f); settle(1200); openAlbum()
            way(set + "_rise", motion.open, 1f); way(set + "_fall", motion.open, 0f)
            at(1f); settle(1200); way(set + "_over", motion.expand, 1f); way(set + "_back", motion.expand, 0f)
            home()
        }
        part("rest") { still(set + "_down_home"); openAlbum(); still(set + "_down_album"); home() }
        part("card") { at(1f); settle(1200); openAlbum(); still(set + "_up_album"); home(); still(set + "_up_home") }
        part("panel") { at(0f); settle(1200); openAlbum(); playAt(14_000)
            motion.openAside(SideTab.NOW); settle(1500); still(set + "_p_now")
            motion.showAsideInfo(true); settle(1500); still(set + "_p_info"); motion.showAsideInfo(false); settle(600)
            motion.openAside(SideTab.LYRICS); playAt(12_200); settle(2300); still(set + "_p_lyrics")
            motion.openAside(SideTab.QUEUE); settle(1500); still(set + "_p_queue")
            motion.openAside(SideTab.NOW); settle(900); tallCanvas(); settle(1500); still(set + "_p_tall")
            motion.run(motion.open, 1f); settle(2500); still(set + "_p_whole")
            motion.run(motion.open, 0f); settle(1800); home(); motion.openAside(SideTab.LYRICS); playAt(12_200); settle(2300); still(set + "_p_home")
            motion.shutAside(); settle(1200) }
        part("whole") { at(1f); settle(1200); motion.run(motion.expand, 1f); settle(1800); still(set + "_whole"); motion.run(motion.expand, 0f); settle(1800) }
        part("task") { insets(34.2f, 56f, 56f); at(0f); settle(1200); still(set + "_task_home"); at(1f); settle(1200); openAlbum(); still(set + "_task_album"); home(); insets(34.2f, 0f, 14f) }
        part("three") {
            at(1f); settle(1200); openAlbum()
            playAt(14_000); motion.run(motion.sheet, 1f); settle(2500); still(set + "_queue"); still(set + "_queue"); say("queue share=${share()} pages=${lay().pages} pane=${lay().pane} cover=${lay().cover} panel=${lay().sheetPanel}")
            motion.run(motion.sheet, 0f); settle(1800)
            motion.run(motion.lyrics, 1f); settle(2500); still(set + "_lyrics")
            home(); still(set + "_lyrics_home")
            motion.run(motion.lyrics, 0f); settle(1800)
        }
    }
    /** A tall Canvas for the song that plays: a still one, from another cover. */
    private fun tallCanvas() {
        val from = android.graphics.BitmapFactory.decodeFile(File(covers, "datte.png").path)
        val tall = Bitmap.createBitmap(720, 1280, Bitmap.Config.ARGB_8888)
        val cw = from.height * 9 / 16
        Canvas(tall).drawBitmap(from, android.graphics.Rect((from.width - cw) / 2, 0, (from.width + cw) / 2, from.height), android.graphics.Rect(0, 0, 720, 1280), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        val file = File(app.cacheDir, "tall.jpg"); file.outputStream().use { tall.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        val made = com.oneuibook.siren.next.art.CanvasStore::class.java.getDeclaredField("made").apply { isAccessible = true }.get(app.canvas) as kotlinx.coroutines.flow.MutableStateFlow<Map<TrackId, com.oneuibook.siren.next.art.Clip>>
        made.value = made.value + (app.store.value.track!!.id to com.oneuibook.siren.next.art.StillClip(file, 720, 1280))
    }
    /** What is there on this very frame. */
    private fun stillNow(name: String) {
        val dm = act.resources.displayMetrics
        val hard = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
        val th = android.os.HandlerThread("pc").apply { start() }
        runCatching { PixelCopy.request(act.window, hard, { }, android.os.Handler(th.looper)); Thread.sleep(300); org.robolectric.Shadows.shadowOf(th.looper).idle() }
        File(outDir, "$name.png").outputStream().use { hard.compress(Bitmap.CompressFormat.PNG, 100, it) }
        th.quitSafely()
    }
}

/** The user's Tab S10+ window, light and dark, and a tablet's of 1400dp. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1244dp-h779dp-notnight-240dpi")
class CiderMotionZzUserTest : FoldStills(1244.4f to 778.7f)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1244dp-h779dp-night-240dpi")
class CiderMotionZzNightTest : FoldStills(1244.4f to 778.7f)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-notnight-213dpi")
class CiderMotionZzBigTest : FoldStills(1400f to 876f)
