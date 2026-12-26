package com.oneuibook.siren.next.preview

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.AppShell
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.art.CanvasStore
import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.Fixtures
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.NavTabs
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_PREVIEW_CARD
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.browse.UnifiedPicks
import com.oneuibook.siren.next.preview.PreviewSong.Why
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ui.PlayerMotion
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The preview feed's page in the whole app (docs/PREVIEW_FEED_PLAN.md 2.2 to 2.4), driven by fingers: what is on the screen
 * and what is heard are one song, its buttons, the two forms, the bar in one line, and the ways in and out. The sound and
 * the player beside it are made up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = PreviewPageTest.COVER)
class PreviewPageTest {
    internal companion object {
        const val COVER = "ko-w369dp-h905dp-night-mdpi"
        const val INNER = "ko-w707dp-h823dp-night-mdpi"
    }

    private val app = RuntimeEnvironment.getApplication() as SirenApp
    private lateinit var f: Fixtures
    private lateinit var act: ComponentActivity
    private lateinit var motion: PlayerMotion
    private lateinit var feed: PreviewFeed
    private val m: BrowseModel get() = f.model

    private val asked = ArrayList<String>()
    private val player = object : PreviewPlayer {
        val on = MutableStateFlow(true)
        override val sounds get() = on.value
        override val sounding get() = on
        override fun aside() { asked += "aside"; on.value = false }
        override fun back() { asked += "back" }
        override fun stay() { asked += "stay" }
        override fun playNow(item: BrowseItem): Boolean { asked += "play ${item.id}"; return true }
    }
    private val voices = ArrayList<Voice>()
    private inner class Voice(val id: String) : PreviewVoice {
        var on = false; private var at = 0L; private var since = 0L
        override fun prepare(at: Long, ready: () -> Unit, ended: () -> Unit, failed: () -> Unit) { this.at = at; ready() }
        override fun play(fadeMs: Int) { on = true; since = SystemClock.elapsedRealtime() }
        override fun pause(fadeMs: Int) { at = position; on = false }
        override fun seek(ms: Long) { at = ms; since = SystemClock.elapsedRealtime() }
        override val position get() = if (on) at + SystemClock.elapsedRealtime() - since else at
        override val duration = 30_000L
        override fun release(fadeMs: Int) { on = false }
    }
    private val sound = object : PreviewSound {
        override fun open(clip: PreviewClip): PreviewVoice = Voice((clip as PreviewClip.Public).url).also(voices::add)
        override fun take(lost: (PreviewSound.Lost) -> Unit) = true
        override fun letGo() {}
    }
    /** The song heard now. */
    private val heard: String? get() = voices.filter { it.on }.map { it.id }.also { assertTrue("one at a time: $it", it.size <= 1) }.firstOrNull()

    private fun song(n: Int) = PreviewSong(BrowseItem("track", "s$n", "spotify:track:s$n", "Song $n", "Singer $n", "https://i.scdn.co/image/s$n", durationMs = 200_000, artistName = "Singer $n"), Why.LIST, "Discover Weekly")

    @Before fun start() {
        Frames.fresh(); Frames.pace()
        Images.fetch = Fixtures::fakeImage; Images.dir = null
        com.oneuibook.siren.next.look.Stage.inline = true
        app.noSession = true
        f = Fixtures("preview_page").also { it.library() }
        app.browse = f.model
        app.playlists = com.oneuibook.siren.next.playlist.UnifiedPlaylists(File(app.cacheDir, "pp_lists").apply { deleteRecursively(); mkdirs() }, { "Liked" }).also { m.playlists = it }
        Looks.load(app.getSharedPreferences("siren", Context.MODE_PRIVATE))
        app.canvas = CanvasStore(File(app.cacheDir, "pp_canvas").apply { mkdirs() }, { it.run() }, { CanvasStore.Answer(null) }, { CanvasStore.Mode.OFF }, { false })
        app.store.update { it.copy(track = Track(TrackId("spotify:mine"), "The Song Before", "Someone", "Album", 200_000), playback = Playback(playing = false, positionMs = 61_000, durationMs = 200_000)) }
        val keep = PreviewKeep(File(app.cacheDir, "pp_keep").apply { deleteRecursively() })
        // (the same place whatever is known of the account by now)
        val picks = PreviewPicks(m, app, keep)
        feed = PreviewFeed(m, player, sound, picks, keep, m.ui, ways = { s -> listOf({ PreviewClip.Public(s.item.id) }) })
        m.preview = feed
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            val scope = rememberCoroutineScope()
            AppShell(app, remember { PlayerMotion(scope, open = false).also { motion = it } })
        }
        until("home") { texts().isNotEmpty() && m.profile.value != null }
        keep.keep(picks.place(), UnifiedPicks.day(), (1..12).map(::song))
    }
    @After fun end() { feed.leave(); act.setContent {}; org.robolectric.shadows.ShadowLooper.idleMainLooper(); act.finish() }

    // ---- the screen

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun nodes(): List<SemanticsNode> = root(act.window.decorView)?.also { it.measureAndLayoutForTest() }?.let { all(it.semanticsOwner.unmergedRootSemanticsNode) }.orEmpty()
    private fun textOf(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text }
    /** What can be read on the screen now. */
    private fun texts() = nodes().filter { it.boundsInRoot.let { b -> b.height > 1f && b.top >= 0f && b.bottom <= act.window.decorView.height } }.map(::textOf).filter { it.isNotEmpty() }
    private fun tagged(tag: String) = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
        .minByOrNull { kotlin.math.abs(it.positionInRoot.y + it.size.height / 2f - act.window.decorView.height / 2f) }
    private fun said(t: String) = nodes().filter { t in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
    private fun word(id: Int) = act.getString(id)
    private fun until(what: String, ok: () -> Boolean) {
        repeat(120) { if (ok()) return; Frames.work(1); Frames.run(48) }
        throw AssertionError("never: $what; ${feed.load} at ${feed.at}, heard $heard, asked $asked\n${texts()}")
    }

    private fun touch(k: Int, p: Offset, t0: Long) { act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(t0, SystemClock.uptimeMillis(), k, p.x, p.y, 0).also { it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN }) }
    private fun drag(from: Offset, to: Offset, frames: Int = 8) {
        val t0 = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, from, t0); Frames.run(16)
        for (i in 1..frames) { touch(MotionEvent.ACTION_MOVE, from + (to - from) * (i / frames.toFloat()), t0); Frames.run(16) }
        touch(MotionEvent.ACTION_UP, to, t0)
        Frames.run(700)
    }
    private fun tap(p: Offset) { val t0 = SystemClock.uptimeMillis(); touch(MotionEvent.ACTION_DOWN, p, t0); Frames.run(48); touch(MotionEvent.ACTION_UP, p, t0); Frames.run(500) }
    private fun tap(n: SemanticsNode) = tap(n.boundsInRoot.center)
    private fun swipe(up: Boolean) { val x = 150f; if (up) drag(Offset(x, 560f), Offset(x, 260f)) else drag(Offset(x, 260f), Offset(x, 560f)) }

    private fun opens() { m.open(Route.Preview); until("the first song is heard") { heard == "s1" }; Frames.run(400) }
    /** The song whose name stands on the page where it can be read. */
    private fun shown() = texts().filter { it.startsWith("Song ") }

    // ---- what it does

    @Test fun theSongOnTheScreenIsTheOneHeard() {
        opens()
        assertEquals(listOf("Song 1"), shown())
        assertTrue(texts().toString(), "Discover Weekly" in texts() && "Singer 1" in texts())
        swipe(up = true)
        assertEquals("s2", heard); assertEquals(1, feed.at); assertEquals(listOf("Song 2"), shown())
        swipe(up = true)
        assertEquals("s3", heard); assertEquals(listOf("Song 3"), shown())
        swipe(up = false)
        assertEquals("s2", heard); assertEquals(1, feed.at); assertEquals(listOf("Song 2"), shown())
        // (a pull too short to be a swipe)
        drag(Offset(150f, 500f), Offset(150f, 440f), frames = 20)
        assertEquals("s2", heard); assertEquals(listOf("Song 2"), shown())
        assertEquals("the player's song waits once, whatever is swiped", listOf("aside"), asked)
        assertTrue("nothing asked of the developer API: ${f.sent}", f.sent.none { "s1" in it || "s2" in it || "contains" in it })
    }

    @Test fun theNextSongComesAfterThirtySecondsAndThePageGoesToIt() {
        opens()
        repeat(33) { Frames.run(1000) }
        assertEquals("s2", heard); assertEquals(1, feed.at)
        assertEquals(listOf("Song 2"), shown())
    }

    @Test fun aTapOnThePictureStopsItAndAnotherGoesOn() {
        opens()
        val at = tagged(TAG_PREVIEW_PICTURE)!!
        tap(at)
        assertTrue(feed.held); assertEquals(null, heard)
        assertNotNull("▶ on the picture", tagged(TAG_PREVIEW_HELD))
        tap(at)
        assertFalse(feed.held); assertEquals("s1", heard)
        assertEquals(null, tagged(TAG_PREVIEW_HELD))
    }

    @Test fun itsButtonsAreForItsSong() {
        opens()
        swipe(up = true)
        tap(tagged(TAG_PREVIEW_LIKE)!!)
        assertTrue("${m.checks.value}", "s2" in m.checks.value && "s1" !in m.checks.value)
        tap(tagged(com.oneuibook.siren.next.browse.TAG_ALBUM_ADD)!!)
        assertTrue("＋ is for a playlist", m.menu.sharing?.songs?.singleOrNull()?.id == "s2" || m.menu.picking?.id == "s2")
        m.menu.sharing = null; m.menu.picking = null; Frames.run(600)
        assertEquals("it is heard all the while", "s2", heard)
        val play = nodes().filter { textOf(it) == word(R.string.play) }.first { it.boundsInRoot.let { b -> b.top > 0 && b.bottom < 905 } }
        tap(play)
        assertEquals("play s2", asked.last())
        assertEquals("the preview gives way to the whole song", null, heard)
        assertTrue(feed.held)
    }

    @Test fun itsMenuHidesASongAndStopsTheNextFromComing() {
        opens()
        tap(tagged(TAG_PREVIEW_MORE)!!)
        assertEquals("s1", m.menu.item?.id)
        assertEquals(listOf(word(R.string.preview_hide), word(R.string.preview_stays)), m.menu.more.map { it.title })
        m.menu.more[1].run(); m.menu.close(); Frames.run(500)
        assertFalse(feed.goesOn)
        tap(tagged(TAG_PREVIEW_MORE)!!)
        assertEquals(word(R.string.preview_goes_on), m.menu.more[1].title)
        m.menu.more[0].run(); m.menu.close(); Frames.run(900)
        assertEquals("the next one in its place", "s2", heard)
        assertEquals(listOf("Song 2"), shown())
        swipe(up = false)
        assertEquals("it is gone", listOf("Song 2"), shown())
    }

    @Test fun itIsLeftByBackByATabAndRestsUnderThePlayer() {
        opens()
        motion.run(motion.open, 1f); Frames.run(900)
        assertEquals("nothing under the open player", null, heard)
        assertEquals("the player's song does not go on by itself there", listOf("aside"), asked)
        motion.run(motion.open, 0f); Frames.run(900)
        until("it goes on") { heard == "s1" }
        tap(said(word(R.string.a11y_back)).first())
        until("left") { asked.last() == "back" }
        assertEquals(null, heard)
        assertTrue(m.stack().isEmpty())
        // (where it was left, not what was heard before)
        m.open(Route.Preview)
        until("again") { heard == "s1" }
        m.select(Tab.LIBRARY); Frames.run(700)
        assertEquals("back", asked.last()); assertEquals(null, heard)
    }

    /** The top of the bar's upper line, or of its only one. */
    private fun bar() = nodes().map { it.boundsInRoot }.filter { it.left <= 12f && it.height in 40f..80f && it.bottom in 720f..895f }.minOf { it.top }

    @Test fun theBarIsOneLineThereAndWholeAgainAfter() {
        until("the bar") { runCatching { bar() }.isSuccess }
        Frames.run(600)
        val whole = bar()
        opens()
        val line = bar()
        assertTrue("one line: $whole, $line", line > whole + 60f)
        swipe(up = false); swipe(up = true); swipe(up = false)
        assertEquals("no swipe unfolds it", line, bar(), 1f)
        val words = nodes().filter { textOf(it) == word(R.string.play) }.map { it.boundsInRoot.bottom }.filter { it < 905f }.max()
        assertTrue("the buttons stand over it: $words, $line", words < line - 12f)
        m.back(); Frames.run(900)
        assertEquals("as it was", whole, bar(), 1f)
    }

    @Test fun homesCardOpensIt() {
        val card = tagged(TAG_PREVIEW_CARD) ?: error("no card: ${texts()}")
        assertTrue("under 최근 재생", card.positionInRoot.y > nodes().first { textOf(it).endsWith(word(R.string.home_recent)) }.positionInRoot.y)
        assertEquals("home asks for no songs", PreviewFeed.Load.NONE, feed.load)
        tap(card)
        until("opened") { heard == "s1" }
        assertEquals(Route.Preview, m.stack().last())
    }

    @Test fun itCanBeAPlaceOfTheBottomBar() {
        assertTrue(NavTabs.PREVIEW in NavTabs.ALL)
        m.nav.save(listOf(NavTabs.HOME, NavTabs.PREVIEW, NavTabs.LIBRARY))
        m.select(Tab.PREVIEW)
        until("the first song") { heard == "s1" }
        Frames.run(500)
        assertEquals(listOf("Song 1"), shown())
        assertEquals("nothing to go back to", 0, said(word(R.string.a11y_back)).size)
        m.select(Tab.HOME); Frames.run(700)
        assertEquals("back", asked.last())
    }

    @Config(sdk = [35], qualifiers = INNER)
    @Test fun aWidePageHasTheNextSongsBesideThePicture() {
        motion.run(motion.open, 0f); Frames.run(900)
        opens()
        assertEquals("the song, and the next ones", listOf("Song 1", "Song 2", "Song 3", "Song 4", "Song 5"), shown())
        val name = nodes().first { textOf(it) == "Song 1" }
        assertTrue("beside the picture", name.boundsInRoot.left >= tagged(TAG_PREVIEW_PICTURE)!!.boundsInRoot.right)
        tap(nodes().first { textOf(it) == "Song 3" })
        Frames.run(600)
        assertEquals("s3", heard); assertEquals("Song 3", shown().first())
        // (under the player beside the pages it is one column, and still heard)
        motion.run(motion.open, 1f); Frames.run(1200)
        assertEquals("s3", heard)
        assertEquals(listOf("Song 3"), shown())
    }
}
