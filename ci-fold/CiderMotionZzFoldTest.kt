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
        boot(window.first, window.second); device("fold", window.first, window.second)
        outDir.mkdirs()
        // (what the user's own Fold6 has on its side, self-test records; the 와이드 폴드's are taken to be the same)
        insets(29.9f, 0f, 31.9f)
        val looks = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        fun look(key: String, on: Boolean) = com.oneuibook.siren.next.settings.Looks.set(looks, key, on)
        look(com.oneuibook.siren.next.settings.Looks.PANEL_EXPAND, true)
        app.store.update { it.copy(context = PlayContext(ContextKind.ALBUM, "LOOM", count = 9), bpm = 124f, fileQuality = Quality("AAC", 256, 0, 44.1f)) }
        songs.forEach { app.art.want(it) }
        val until = System.currentTimeMillis() + 20_000
        while (songs.any { app.art.ready.value[it.id]?.sheet == null } && System.currentTimeMillis() < until) { Thread.sleep(30); Frames.run(32) }
        at(1f)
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
        fun pages(tag: String) {
            still(tag + "home")
            app.browse.open(com.oneuibook.siren.next.browse.Route.Listing("좋아요 표시한 곡", "liked")); settle(2500); beat(10); still(tag + "liked"); home()
            app.browse.openItem(com.oneuibook.siren.next.browse.Items.item(album)!!, null); settle(2500); beat(10); still(tag + "album"); home()
        }
        fun fold(to: Boolean) { if (app.browse.prefs.getBoolean(ColumnFold.PREF, false) != to) {
            val n = nodes().last { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) == TAG_COLUMN_FOLD }.boundsInRoot.center
            tap(n.x / dd, n.y / dd); settle(900) } }
        fun liked() { app.browse.open(com.oneuibook.siren.next.browse.Route.Listing("좋아요 표시한 곡", "liked")); settle(2500); beat(10) }
        /** A real finger pulls the player up to [k] of its way and stays there. */
        fun held(name: String, k: Float) {
            val b = PlayBar.box(spec()); val x = 190f; val way = com.oneuibook.siren.next.layout.Layout.openTravel(PlayBar.spot(spec())) * k + 12f
            touch(MotionEvent.ACTION_DOWN, x, b.cy); repeat(3) { Frames.run(16) }
            for (i in 1..14) { touch(MotionEvent.ACTION_MOVE, x, b.cy - way * i / 14f); Frames.run(16) }
            repeat(30) { Frames.run(16) }; beat(5)
            say("$name open=${motion.open.value}"); stillHeld(name)
            touch(MotionEvent.ACTION_MOVE, x, b.cy - 4f); repeat(4) { Frames.run(16) }; touch(MotionEvent.ACTION_UP, x, b.cy - 4f); settle(1800)
            say("$name let go open=${motion.open.value}"); if (motion.open.value > 0f) { at(0f); settle(1200) }
        }
        fun edges(name: String, k: Float) {
            // (the first quarter of a second, frame by frame)
            val b = PlayBar.box(spec()); val x = 190f; val way = com.oneuibook.siren.next.layout.Layout.openTravel(PlayBar.spot(spec())) * k + 12f
            for ((i, n) in listOf(5, 9).withIndex()) {
                touch(MotionEvent.ACTION_DOWN, x, b.cy); repeat(3) { Frames.run(16) }
                for (j in 1..n) { touch(MotionEvent.ACTION_MOVE, x, b.cy - way * j / 14f); Frames.run(16) }
                stillNow(name + i); touch(MotionEvent.ACTION_MOVE, x, b.cy - 4f); repeat(4) { Frames.run(16) }; touch(MotionEvent.ACTION_UP, x, b.cy - 4f); settle(1800); at(0f); settle(1200)
            }
        }
        if (window.first >= 1200f) {
            for ((tag, to) in listOf("_open" to false, "_slim" to true)) {
                at(0f); settle(1200); fold(to); pages(set + tag + "_")
                at(1f); settle(1500); pages(set + tag + "up_")
                panel(lyrics = 1f); still(set + tag + "_lyrics"); panel()
            }
            return
        }
        look(com.oneuibook.siren.next.settings.Looks.FOLD_COLUMN, true)
        fun tapTag(tag: String) { val n = nodes().last { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) == tag }.boundsInRoot.center; tap(n.x / dd, n.y / dd); settle(1200) }
        fun openAlbum() { app.browse.openItem(com.oneuibook.siren.next.browse.Items.item(album)!!, null); settle(2500); beat(10) }
        fun part(p: String, act: () -> Unit) { runCatching(act).onFailure { say("$p failed: $it"); it.printStackTrace() } }
        at(0f); settle(1200); motion.asideWas(false, SideTab.NOW)
        say("$set kind=${kind()} room=${SidePane.room(spec())} box=${SidePane.box(spec())} bar=${PlayBar.box(spec())}")
        still(set + "_open_home")
        part("album") { openAlbum(); still(set + "_open_album"); home() }
        part("whole") { at(1f); settle(1200); still(set + "_whole"); at(0f); settle(1200) }
        for ((tag, share) in listOf("a" to 0.5f, "b" to 0.4f, "c" to 1f / 3f)) part(tag) {
            look(com.oneuibook.siren.next.settings.Looks.FOLD_COLUMN, false); settle(900); SidePane.FOLD_SHARE = share
            say("$tag switch off: open=${motion.open.value} kind=${kind()}")
            look(com.oneuibook.siren.next.settings.Looks.FOLD_COLUMN, true); settle(900)
            say("$tag switch on: open=${motion.open.value} kind=${kind()}"); at(0f); settle(900); say("$tag down: open=${motion.open.value}")
            if (tag == "a") { motion.openAside(SideTab.NOW); for (i in 1..14) { Frames.run(16); if (i % 3 == 0) stillNow(set + "_way_$i") } }
            motion.openAside(SideTab.NOW); settle(1500); say("$tag room=${SidePane.room(spec())} box=${SidePane.box(spec())}"); still(set + "_" + tag + "_now")
            motion.openAside(SideTab.LYRICS); settle(1500); beat(8); still(set + "_" + tag + "_lyrics")
            motion.openAside(SideTab.QUEUE); settle(1500); still(set + "_" + tag + "_queue")
            if (tag != "c") { motion.openAside(SideTab.NOW); settle(900); openAlbum(); still(set + "_" + tag + "_album")
                motion.openAside(SideTab.LYRICS); settle(1500); beat(8); still(set + "_" + tag + "_albumlyrics"); home() }
            if (tag == "a") { motion.openAside(SideTab.NOW); settle(900); tapTag(ColumnButton.TAG); still(set + "_over"); back(); settle(900)
                liked(); still(set + "_a_liked"); home() }
            motion.shutAside(); settle(1200); say("$tag shut: open=${motion.open.value}")
        }
        part("slim") { at(0f); settle(900); fold(true); say("slim: open=${motion.open.value}"); still(set + "_slim_home"); motion.openAside(SideTab.NOW); settle(1500); still(set + "_slim_now"); motion.shutAside(); settle(1200); fold(false); say("unfold: open=${motion.open.value} stack=${app.browse.stack()}") }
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

/** 폴드 울트라 (Fold6): the window its self-test records have on its side. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w873dp-h750dp-night-396dpi")
class CiderMotionZzUltraTest : FoldStills(872.7f to 749.9f)

/** 와이드 폴드 (Fold8): WindowKind's reference window, turned. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w933dp-h704dp-night-420dpi")
class CiderMotionZzWideTest : FoldStills(933f to 704f)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w873dp-h750dp-notnight-396dpi")
class CiderMotionZzUltraDayTest : FoldStills(872.7f to 749.9f)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w933dp-h704dp-notnight-420dpi")
class CiderMotionZzWideDayTest : FoldStills(933f to 704f)

