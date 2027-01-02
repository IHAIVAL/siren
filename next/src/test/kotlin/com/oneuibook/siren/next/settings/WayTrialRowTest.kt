package com.oneuibook.siren.next.settings

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.BrowseActions
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.ci.WayTrial
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.LyricsStore
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.Frames
import java.io.File
import java.util.concurrent.Executors
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** docs/STUTTER_ROUND5_PLAN.md W5: Settings > Debug > 가사 길 진단 begins only with a song that has lyrics, and says so without one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-xxhdpi")
class WayTrialRowTest {
    private lateinit var act: ComponentActivity
    private fun root(v: View): RootForTest? = if (v is RootForTest) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun settle() = repeat(20) { Thread.sleep(5); Frames.run(48); root(act.window.decorView)?.measureAndLayoutForTest() }
    /** The row's words, title and what is under it. */
    private fun row() = all(root(act.window.decorView)!!.semanticsOwner.rootSemanticsNode).single { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && words(n).any { it == act.getString(R.string.way_trial) } }
    private fun words(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun tap() { row().config[SemanticsActions.OnClick].action!!.invoke(); settle() }

    @Before fun pace() { Frames.pace(); Frames.fresh() }
    @After fun end() { WayTrial.stop(); WayTrial.reset() }

    @Test fun onlyWithLyrics() {
        val app = RuntimeEnvironment.getApplication() as SirenApp
        app.noSession = true
        val dir = File(app.cacheDir, "trialrow").apply { deleteRecursively(); mkdirs() }
        app.lyrics = LyricsStore(dir, Executors.newSingleThreadExecutor(), { q, _ -> if (q.title == "없는 곡") null else Lyrics(listOf(Line(0, 1_000, "가")), synced = true) })
        val m = Fixtures("trialrow").model
        fun play(id: String, title: String) {
            app.store.update { it.copy(track = Track(TrackId("spotify:$id"), title, "가수", "앨범", 200_000), playback = Playback(playing = true, positionMs = 0, reportedAtMs = 0, durationMs = 200_000)) }
            app.lyrics.follow(app.store.value)
            repeat(20) { Thread.sleep(10) }
        }
        play("none", "없는 곡")
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { SettingsPage(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }, "", PaddingValues()) }
        settle()
        assertTrue(words(row()).toString(), act.getString(R.string.way_trial_none) in words(row()))
        tap()
        assertFalse("not without lyrics", WayTrial.on)

        play("some", "있는 곡"); settle()
        assertTrue(words(row()).toString(), act.getString(R.string.way_trial_idle) in words(row()))
        tap()
        assertTrue(WayTrial.on)
    }
}
