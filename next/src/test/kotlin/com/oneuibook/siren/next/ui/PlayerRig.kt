package com.oneuibook.siren.next.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.settings.Lettered
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.After
import org.junit.Before
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Duration
import java.util.concurrent.Executors

/** The real player in a window of its own, frame by frame at 120 a second, with a song and its lyrics: for the tests that count. */
abstract class PlayerRig {
    protected lateinit var app: SirenApp
    protected lateinit var act: ComponentActivity
    protected var ctl: org.robolectric.android.controller.ActivityController<ComponentActivity>? = null
    /** The frames are drawn too, now and then (not where the cover changes: its shader needs a GPU). */
    protected var drawn = true
    protected lateinit var motion: PlayerMotion
    protected lateinit var bmp: Bitmap
    protected val window = mutableStateOf<WindowSpec?>(null)
    protected val words = listOf("ドリブルして歩いていく", "夜の向こうへ駆けていく僕らは", "まだ知らない歌を歌っている", "晴れた日の午後に君を思い出す")

    /** The player made anew in the same window, standing at [expand] from its first frame. */
    protected fun fresh(expand: Float) { opened.value = opened.value.first + 1 to expand; settle(60) }
    private val opened = mutableStateOf(0 to 0f)

    @Before fun pace() { Frames.pace(); Frames.fresh() }

    @After fun quiet() { ctl?.pause()?.stop()?.destroy(); ctl = null; Frames.run(100) }

    /** The song's cover. */
    protected open fun cover(): Bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF406080.toInt()) }

    protected open fun song(n: Int, ms: Long) = Lyrics(List(n) { i ->
        Line(i * (ms / n), (i + 1) * (ms / n), words[i % words.size] + " " + i, trans = "드리블하며 걸어가 " + i)
    }, synced = true)

    protected fun track(n: Int, ms: Long) = Track(TrackId("spotify:keep$n"), "곡 $n", "가수", "앨범", ms, artUrl = "https://example.invalid/k.png")

    /** The player at rest with a song of [n] lines playing at [at] ms, its lyrics found. */
    protected fun open(n: Int, w: Float, h: Float, density: Float, at: Long = 99_000, ms: Long = 220_000) {
        app = (RuntimeEnvironment.getApplication() as SirenApp).also { it.noSession = true }
        val dir = File(app.cacheDir, "keep").apply { deleteRecursively(); mkdirs() }
        val pic = cover()
        val png = ByteArrayOutputStream().also { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        Images.fetch = { png }
        Looks.setCanvas(app.getSharedPreferences("siren", Context.MODE_PRIVATE), CanvasStore.Mode.OFF)
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { png }
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { q, _ ->
            song(q.title.substringAfter(" ").toInt(), ms) })
        play(n, at, ms)
        hook(dir)
        window.value = WindowSpec(w, h, Insets(top = 30f, bottom = 16f), density = density)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().also { ctl = it }.get()
        act.setContent {
            val (which, expand) = opened.value
            androidx.compose.runtime.key(which) {
                val scope = rememberCoroutineScope()
                motion = remember { PlayerMotion(scope, open = openAtFirst).also { m -> if (expand > 0f) kotlinx.coroutines.runBlocking { m.expand.snapTo(expand) } } }
                // (in the letters the user chose, as the app's own root has it)
                Lettered {
                    PlayerScreen(app, window.value!!, motion,
                        object : PlayerHost { override fun output() {} }, NoActions) { m, _ -> Box(m.background(Color(0xFF101012))) }
                }
            }
        }
        bmp = Bitmap.createBitmap((w * density).toInt(), (h * density).toInt(), Bitmap.Config.ARGB_8888)
        Frames.run(600)
        Frames.work(20)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(8))
        settle(120)
    }

    /** What else the song has, before the player is there ([dir]: this test's own folder). */
    protected open fun hook(dir: File) {}
    /** The player stands open from its first frame. */
    protected var openAtFirst = true

    protected fun play(n: Int, at: Long, ms: Long) {
        val t = track(n, ms)
        app.store.update {
            it.copy(track = t, playback = Playback(playing = true, positionMs = at, reportedAtMs = android.os.SystemClock.elapsedRealtime(), durationMs = ms),
                upNext = emptyList(), context = PlayContext(ContextKind.ALBUM, "앨범", count = 11))
        }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while (app.lyrics.lyrics.value[t.id] !is LyricsFor.Found && System.currentTimeMillis() < until) Thread.sleep(20)
    }

    /** One frame at 120 a second. */
    protected fun step() {
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(8))
        // (laid out as the device's frame does: Robolectric's own pass does not come after another test's)
        root(act.window.decorView)?.measureAndLayoutForTest()
    }

    protected fun draw() { bmp.eraseColor(0); act.window.decorView.draw(Canvas(bmp)) }

    /** [frames] frames, the workers given time to finish what they make. */
    protected fun settle(frames: Int = 200) = repeat(frames) { step(); Thread.sleep(2); if (drawn && it % 25 == 0) draw() }

    /** 1.4 s of the song as of the wall's clock: a rest long enough for what is made ahead (look/Moving) and for a hidden page to look again. */
    protected fun rest() = repeat(175) { step(); Thread.sleep(9) }

    protected fun root(v: View): RootForTest? = if (v is RootForTest) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }
    protected fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    protected fun page() = all(root(act.window.decorView)!!.semanticsOwner.rootSemanticsNode).firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PAGE }
}
