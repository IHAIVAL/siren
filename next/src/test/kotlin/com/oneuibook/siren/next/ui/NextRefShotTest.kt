package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.oneuibook.siren.next.AppShell
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.TrackArtStore
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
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

/**
 * The old app side by side (user 12-05 "모든 항목을 그런식으로 비교해봐"): the whole app on the same twelve windows, in
 * the states the old app's ScreenChangeTest.nextReferenceShots pictures, with the same cover (/tmp/refcover.png, not in
 * the repository), song and lyrics. Pictures only: build/outputs/ui-screens/next_<device>_<state>.png. Skipped without
 * the cover.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NextRefShotTest {
    @Before fun pace() {
        Frames.pace()
        com.oneuibook.siren.next.look.Stage.inline = true
        com.oneuibook.siren.next.look.MusicBackgroundEffect.inline = true
    }

    private val coverFile = File(System.getProperty("ref.cover") ?: "/tmp/refcover.png")
    private val track = Track(TrackId("spotify:ref"), "HEAVENLY JUMPSTYLE", "TWXNY, Sxilwix, INNXCENCE", "Glass Rain Over The Quiet City",
        201_000, artUrl = "https://example.invalid/ref-cover.png")
    private val song = Lyrics(listOf(
        Line(0, 5000, "Don't let go"),
        Line(5000, 10000, "Second line of the song that is long enough to wrap onto two lines"),
        Line(10000, 15000, "Third line"), Line(15000, 20000, "Fourth line"), Line(20000, 25000, "Fifth line"), Line(25000, 30000, "Sixth line"),
    ), synced = true)

    private fun prepare(): SirenApp {
        val app = RuntimeEnvironment.getApplication() as SirenApp
        val bytes = coverFile.readBytes()
        val dir = File(app.cacheDir, "ref").apply { deleteRecursively(); mkdirs() }
        app.art = TrackArtStore(File(dir, "art").apply { mkdirs() }, Executors.newSingleThreadExecutor()) { bytes }
        app.lyrics = LyricsStore(File(dir, "lyrics").apply { mkdirs() }, Executors.newSingleThreadExecutor(), { _, _ -> song })
        app.store.update {
            it.copy(track = track, playback = Playback(playing = false, positionMs = 6_000, durationMs = 201_000),
                output = OutputDevice("tv", "Living room TV", OutputDevice.Kind.CONNECT))
        }
        app.art.follow(app.store.value)
        app.lyrics.follow(app.store.value)
        val until = System.currentTimeMillis() + 10_000
        while ((app.art.ready.value[track.id] == null || app.lyrics.lyrics.value[track.id] !is LyricsFor.Found) && System.currentTimeMillis() < until) Thread.sleep(20)
        app.art.ready.value[track.id]?.let { a -> app.store.update { it.copy(palette = a.palette) } }
        return app
    }

    private data class State(val name: String, val open: Float, val lyrics: Float = 0f, val sheet: Float = 0f, val expand: Float = 0f,
        val then: (PlayerMotion) -> Unit = {})

    private fun device(name: String, split: Boolean, panes: Boolean = false) {
        assumeTrue(coverFile.exists())
        val app = prepare()
        val states = listOf(State("home", 0f), State("player", 1f), State("lyrics", 1f, lyrics = 1f), State("queue", 1f, sheet = 1f)) +
            (if (split) listOf(State("full", 1f, expand = 1f), State("full_lyrics", 1f, lyrics = 1f, expand = 1f)) else emptyList()) +
            // (the tablet's full window: a second pane beside the first, as the old test asks for them)
            (if (panes) listOf(
                State("panes_lyrics_queue", 1f, lyrics = 1f, expand = 1f) { it.toggleSheet() },
                State("panes_lyrics_info", 1f, lyrics = 1f, expand = 1f) { it.openInfo() },
                State("panes_queue", 1f, sheet = 1f, expand = 1f),
                State("panes_queue_info", 1f, sheet = 1f, expand = 1f) { it.openInfo() },
            ) else emptyList())
        for (st in states) {
            val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            var motion: PlayerMotion? = null
            act.setContent {
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                val m = androidx.compose.runtime.remember {
                    PlayerMotion(scope, open = st.open > 0f).also { m ->
                        runBlocking { m.open.snapTo(st.open); m.lyrics.snapTo(st.lyrics); m.sheet.snapTo(st.sheet); m.expand.snapTo(st.expand) }
                        motion = m
                    }
                }
                AppShell(app, m)
            }
            Frames.run(800)
            st.then(motion!!)
            Frames.run(1200)
            val dm = act.resources.displayMetrics
            val bmp = Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)
            act.window.decorView.draw(Canvas(bmp))
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "next_${name}_${st.name}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            act.finish()
        }
    }

    @Config(sdk = [35], qualifiers = "w411dp-h891dp-420dpi") @Test fun phone() = device("phone", false)
    @Config(sdk = [35], qualifiers = "w891dp-h411dp-420dpi") @Test fun phoneSide() = device("phone_side", false)
    @Config(sdk = [35], qualifiers = "w369dp-h905dp-420dpi") @Test fun foldUltraCover() = device("fold_ultra_cover", false)
    @Config(sdk = [35], qualifiers = "w905dp-h369dp-420dpi") @Test fun foldUltraCoverSide() = device("fold_ultra_cover_side", false)
    @Config(sdk = [35], qualifiers = "w707dp-h823dp-420dpi") @Test fun foldUltraInner() = device("fold_ultra_inner", false)
    @Config(sdk = [35], qualifiers = "w823dp-h707dp-420dpi") @Test fun foldUltraInnerSide() = device("fold_ultra_inner_side", false)
    @Config(sdk = [35], qualifiers = "w475dp-h751dp-420dpi") @Test fun wideFoldCover() = device("wide_fold_cover", false)
    @Config(sdk = [35], qualifiers = "w751dp-h475dp-420dpi") @Test fun wideFoldCoverSide() = device("wide_fold_cover_side", false)
    @Config(sdk = [35], qualifiers = "w704dp-h933dp-420dpi") @Test fun wideFoldInner() = device("wide_fold_inner", false)
    @Config(sdk = [35], qualifiers = "w933dp-h704dp-420dpi") @Test fun wideFoldInnerSide() = device("wide_fold_inner_side", true)
    @Config(sdk = [35], qualifiers = "w876dp-h1400dp-xhdpi") @Test fun tablet() = device("tablet", false)
    @Config(sdk = [35], qualifiers = "w1400dp-h876dp-xhdpi") @Test fun tabletSide() = device("tablet_side", true, panes = true)
}
