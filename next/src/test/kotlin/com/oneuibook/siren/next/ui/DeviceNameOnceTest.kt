package com.oneuibook.siren.next.ui

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.Classic
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.StripShow
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.oneuibook.siren.next.layout.Box as LBox

/**
 * User 12-25 ("그리고 출력 디바이스 음질줄에 왜 또나오는거더라", the phone as the tablet's remote: "승원의 Tab S10+ · AAC
 * 256kbps" on the quality line and "재생 중 · 승원의 Tab S10+" on the strip under it): the playing device's name is read
 * once on the player, on the strip or the artist's line, and on the quality line only where neither has it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-mdpi")
class DeviceNameOnceTest : PlayerRig() {
    private val name = "승원의 Tab S10+"
    private val bars = Insets(top = 30f, bottom = 16f)
    private val prefs get() = RuntimeEnvironment.getApplication().getSharedPreferences("siren", Context.MODE_PRIVATE)

    init { drawn = false }
    @After fun stripBack() = Looks.setStrip(prefs, StripShow.AUTO)

    /** The user's phone: the tablet plays, this one is its remote. */
    private fun remote(place: String = "앨범") {
        app.store.update { it.copy(output = OutputDevice("s1", name, OutputDevice.Kind.SIREN, "TABLET"), fileQuality = Quality("AAC", 256, 0, 0f), bpm = null, context = it.context.copy(name = place)) }
        settle(12)
    }
    private fun nodes() = under(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
    private fun under(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { under(it) }
    private fun texts(n: List<SemanticsNode> = nodes()) = n.flatMap { x -> x.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty() }.filter { name in it }
    /** What the quality line says, the longest; null: there is none. */
    private fun quality(n: List<SemanticsNode> = nodes()): String? = n.mapNotNull { it.config.getOrNull(QualitySteps) }.also { assertTrue("one quality line at the most", it.size <= 1) }.firstOrNull()?.firstOrNull().orEmpty().ifEmpty { null }

    private fun strip(show: StripShow) { Looks.setStrip(prefs, show); settle(12) }
    /** At rest there (put, not moved: what is asked is what a page shows, not its way). */
    private fun page(lyrics: Boolean, sheet: Boolean) {
        runBlocking { motion.lyrics.snapTo(if (lyrics) 1f else 0f); motion.sheet.snapTo(if (sheet) 1f else 0f) }
        // (beside the pages on a tablet the lyrics widen the pane, PlayerMotion.lines: until it stands it is on its way)
        settle(if ((window.value?.w ?: 0f) > 1200f) 80 else 20)
    }

    /** The user's picture first, then every page of the phone's player, the strip on and off. */
    @Test fun onThePhone() {
        open(6, 411f, 891f, 1f)
        strip(StripShow.ON)
        remote()
        assertEquals("the strip has the name", 1, texts().size)
        assertEquals("the figures alone", "AAC 256kbps", quality())
        page(lyrics = true, sheet = false)
        assertEquals("the lyrics page: the strip's content is gone", emptyList<String>(), texts())
        assertEquals("$name · AAC 256kbps", quality())
        page(lyrics = false, sheet = true)
        assertEquals("the queue up: the strip is its head", 1, texts().size)
        assertEquals("AAC 256kbps", quality())
        page(lyrics = false, sheet = false)
        strip(StripShow.OFF)
        assertEquals("no strip: at the artist's line's end", listOf(name), texts())
        assertEquals("AAC 256kbps", quality())
        page(lyrics = true, sheet = false)
        assertEquals(listOf(name), texts())
        assertEquals("AAC 256kbps", quality())
        page(lyrics = false, sheet = true)
        assertEquals("the sheet's head all the same", 1, texts().size)
        assertEquals("AAC 256kbps", quality())
    }

    /** A wide strip folds the output's name away for a long playlist's: the quality line has it then. */
    @Test fun theWideStripThatFoldedTheNameAway() {
        open(6, 891f, 411f, 1f)
        strip(StripShow.ON)
        remote()
        assertEquals(listOf(name), texts()); assertEquals("AAC 256kbps", quality())
        remote("아주 아주 긴 이름의 플레이리스트라서 재생 기기의 이름이 들어갈 자리가 어디에도 남아 있지 않은 그런 플레이리스트 하나와 또 하나")
        assertEquals(emptyList<String>(), texts()); assertEquals("$name · AAC 256kbps", quality())
        remote()
        assertEquals(listOf(name), texts()); assertEquals("AAC 256kbps", quality())
    }

    /** Every window: never twice, and on the quality line where nothing else has it. */
    @Test fun inEveryWindow() {
        val windows = listOf("phone" to (411f to 891f), "phone side" to (891f to 411f), "폴드 울트라 cover" to (369f to 905f), "폴드 울트라 inner" to (707f to 823f), "폴드 울트라 inner side" to (823f to 707f),
            "와이드 폴드 inner" to (704f to 933f), "와이드 폴드 inner side" to (933f to 704f), "Tab S10+" to (876f to 1400f), "Tab S10+ side" to (1400f to 876f))
        open(6, 411f, 891f, 1f)
        val wrong = ArrayList<String>()
        var onTheLine = 0; var elsewhere = 0
        for ((what, size) in windows) for (show in listOf(StripShow.ON, StripShow.OFF)) {
            window.value = WindowSpec(size.first, size.second, bars, density = 1f)
            strip(show); remote()
            for ((page, at) in listOf("player" to (false to false), "lyrics" to (true to false), "queue" to (false to true), "lyrics + queue" to (true to true))) {
                page(at.first, at.second)
                val n = nodes(); val t = texts(n); val q = quality(n)
                val times = t.size + (if (q != null && name in q) 1 else 0)
                val line = "$what, strip $show, $page: $t / $q"
                if (q != null) { if (name in q) onTheLine++ else elsewhere++ }
                if (times > 1 || (q != null && times != 1)) wrong += line
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
        assertTrue("both kinds of page were there: $onTheLine, $elsewhere", onTheLine > 5 && elsewhere > 20)
    }

    /** One row with the output's icon alone: the name is the quality line's; with the name by the icon it is there. */
    @Test fun theOneRow() {
        val s = PlayerState(track = Track(TrackId("ytm:abcdefghijk"), "Idol", "YOASOBI", durationMs = 213_000), playback = Playback(playing = false, durationMs = 213_000),
            output = OutputDevice("s1", name, OutputDevice.Kind.SIREN, "TABLET"), fileQuality = Quality("AAC", 256, 0, 0f))
        val row = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val room = mutableStateOf(0f)
        row.setContent { Plateau(s, LBox(0f, 0f, 1100f, 96f), 0f, PlateauRows.Form(kind = Classic.Form.LINE, name = room.value), OutputLabel(name, Glyph.DEVICE_TABLET), Still, true) }
        fun look(): List<SemanticsNode> {
            Frames.run(30)
            val rt = find(row.window.decorView)!!
            rt.measureAndLayoutForTest()
            return under(rt.semanticsOwner.unmergedRootSemanticsNode)
        }
        look().let { n -> assertEquals(emptyList<String>(), texts(n)); assertEquals("$name · AAC 256kbps", quality(n)) }
        // (the tablet's row has the name by the icon, 12-28: the figures alone at the left)
        room.value = 80f
        look().let { n -> assertEquals(listOf(name), texts(n)); assertEquals("AAC 256kbps", quality(n)) }
    }
    private object Still : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
        override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}; override fun output() {}
    }
    private fun find(v: View): RootForTest? = if (v is RootForTest) v else (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }

    /** Between two pages the line's words change only while none are seen. */
    @Test fun theWordsChangeUnseen() {
        assertTrue(NameOnce.here(0f)); assertFalse(NameOnce.here(1f))
        assertEquals(1f, NameOnce.alpha(0f), 0f); assertEquals(1f, NameOnce.alpha(1f), 0f)
        var was = true
        for (i in 0..1000) {
            val here = NameOnce.here(i / 1000f)
            if (here != was) assertTrue(NameOnce.alpha(i / 1000f) < 0.01f)
            was = here
        }
    }
}
