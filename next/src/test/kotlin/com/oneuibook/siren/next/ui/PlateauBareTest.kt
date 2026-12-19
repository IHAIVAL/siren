package com.oneuibook.siren.next.ui

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Now-playing bar §1 (user 12-20 "끄면 플레이리스트 버튼은 플러스 옆에, 재생기기는 …", card 02:23 KST "가": the output at the
 * artist's line's right end): with the 재생 중 strip off the plateau has the queue button left of ＋ and the output on the
 * artist's line, ending where the remaining time ends; a long artist's name ends before it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PlateauBareTest {
    @Before fun pace() = Frames.pace()

    private var queued = 0
    private var outputs = 0
    private val actions = object : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
        override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}
        override fun output() { outputs++ }
        override fun queue() { queued++ }
    }
    private val w = 395f

    private fun nodes(bare: Boolean, artist: String = "Some Artist"): Pair<List<SemanticsNode>, Float> {
        val s = PlayerState(track = Track(TrackId("spotify:abc"), "Shooting Star", artist, durationMs = 214_000),
            playback = Playback(playing = false, positionMs = 61_000, durationMs = 214_000), output = OutputDevice.THIS_PHONE)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Plateau(s, LBox(0f, 0f, w, PlateauRows.FULL_H), 0f, PlateauRows.Form(bare = bare), OutputLabel("Galaxy Buds3 Pro", Glyph.EARBUDS), actions, null, true)
        }
        Frames.run(30)
        val rt = root(act.window.decorView)!!
        rt.measureAndLayoutForTest()
        return all(rt.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced } to act.resources.displayMetrics.density
    }

    private fun described(n: List<SemanticsNode>, text: String) = n.firstOrNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(text) == true }
    private fun tagged(n: List<SemanticsNode>, tag: String) = n.firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag }

    @Test fun theQueueButtonOpensTheQueueAndTheOutputItsMenu() {
        val (n, d) = nodes(bare = true)
        val rows = PlateauRows.of(w, 0f, PlateauRows.Form(bare = true))
        val q = described(n, "Up next")!!
        assertEquals("left of ＋", rows[Part.ACTIONS].box.l, q.boundsInRoot.right / d, 1f)
        q.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
        assertEquals(1, queued)
        val dev = tagged(n, TAG_DEVICE)!!
        assertEquals("the output's right end on the remaining time's", rows[Part.REMAIN].box.r, dev.boundsInRoot.right / d, 1f)
        assertEquals("on the artist's line", rows[Part.ARTIST].box.cy, (dev.boundsInRoot.top + dev.boundsInRoot.bottom) / 2f / d, 1f)
        dev.config.getOrNull(SemanticsActions.OnClick)!!.action!!.invoke()
        assertEquals(1, outputs)
    }

    @Test fun aLongArtistNameEndsBeforeTheOutput() {
        val (n, d) = nodes(bare = true, artist = "An Artist With A Very Long Name Indeed And Then Some More")
        val dev = tagged(n, TAG_DEVICE)!!
        val artist = n.first { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith("An Artist") } == true }
        assertTrue("the artist's text (${artist.boundsInRoot.right / d}) ends before the output (${dev.boundsInRoot.left / d})",
            artist.boundsInRoot.right <= dev.boundsInRoot.left + 1f)
    }

    @Test fun withTheStripNeitherShows() {
        val (n, _) = nodes(bare = false)
        assertNull(described(n, "Up next"))
        assertNull(tagged(n, TAG_DEVICE))
    }

    @Test fun theSettingIsAutoAtFirstAndKept() {
        val prefs = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("strip_test", android.content.Context.MODE_PRIVATE)
        val L = com.oneuibook.siren.next.settings.Looks
        prefs.edit().clear().commit()
        L.load(prefs)
        assertEquals(com.oneuibook.siren.next.layout.StripShow.AUTO, L.strip)
        L.setStrip(prefs, com.oneuibook.siren.next.layout.StripShow.OFF)
        L.load(prefs)
        assertEquals(com.oneuibook.siren.next.layout.StripShow.OFF, L.strip)
        L.setStrip(prefs, com.oneuibook.siren.next.layout.StripShow.AUTO)
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
}
