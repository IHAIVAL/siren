package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.keep.ArtistKeep
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmCatalog
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.math.roundToInt

/**
 * The artist page's releases fold at the row's right edge as home's albums do (user 12-25 02:45 KST "ㅇㅇ", to "늘어나는 커버를
 * YouTube Music 홈과 아티스트 페이지의 앨범 줄에도 넣을까요?"): Spotify's artist and YouTube Music's, a phone's one row with its
 * chips and a wide page's row for each kind. The words under a narrowed cover stay laid out as a whole card's, and its page
 * grows out of the cover as narrow as it stands. (Driven by a finger: [CiderMotionReleaseRailTest].)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h3000dp-night-mdpi")
class CiderMotionReleasesTest {
    private lateinit var act: ComponentActivity
    private lateinit var f: Fixtures
    private val apple = ArtistArt.net
    private val fetch = Images.fetch
    private val ytm = YtmPages.catalog

    @Before fun pace() {
        Frames.fresh(); Frames.pace(); Images.fetch = Fixtures::fakeImage; Images.dir = null
        f = Fixtures("releases_fold").also { it.library() }
        // (Apple has no part in this: the head shows the source's own photo)
        ArtistArt.net = ArtistArt.Net { _, _ -> ArtistArt.Got(404, null) }
        val dir = File(f.ctx.filesDir, "releases_fold").also { it.deleteRecursively() }
        ArtistKeep.use(ArtistKeep(File(dir, "a"), File(dir, "b")))
    }
    @After fun close() {
        act.setContent {}; shadowOf(Looper.getMainLooper()).idle(); act.finish()
        ArtistArt.net = apple; Images.fetch = fetch; ArtistKeep.use(null); YtmPages.catalog = ytm; YtmPages.clear()
    }

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun nodes() = root(act.window.decorView)!!.let { it.measureAndLayoutForTest(); all(it.semanticsOwner.unmergedRootSemanticsNode).filter { n -> n.layoutInfo.isPlaced } }
    private fun box(n: SemanticsNode) = Rect(n.positionInRoot, Size(n.size.width.toFloat(), n.size.height.toFloat()))
    private fun text(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
    private fun settle() { repeat(3) { Frames.run(300); Frames.work(6) } }

    private fun open(artist: BrowseItem) {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(f.model, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        f.model.select(Tab.HOME)
        f.model.open(Route.Artist(artist))
        settle()
    }
    private fun until(what: String, ok: () -> Boolean) {
        repeat(60) { if (ok()) return; Frames.work(2) }
        throw AssertionError("never: $what\n${nodes().mapNotNull(::text)}")
    }

    /** A release as it stands: its card, its cover's place in it (the card's width, square when whole) and its title's box. */
    private class Release(val card: Rect, val title: Rect, val name: String)

    /** The row that holds the release [name], its cards left to right as far as they are seen; and how far the row goes. */
    private fun row(name: String): Pair<List<Release>, Float> {
        val rail = nodes().filter { n -> n.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null && all(n).any { text(it) == name } }.minBy { all(it).size }
        val right = rail.size.width.toFloat()
        val cards = all(rail).filter { it.layoutInfo.isPlaced && it.config.getOrNull(SemanticsActions.OnClick) != null }.map { c ->
            val t = all(c).first { text(it) != null }
            Release(box(c), box(t), text(t)!!)
        }.filter { it.card.left < right }.sortedBy { it.card.left }
        return cards to rail.config[SemanticsProperties.HorizontalScrollAxisRange].maxValue()
    }

    /** The row stands as a folding rail of this gap does ([RailGeometry]), and its words are a whole card's. */
    private fun assertFolds(what: String, name: String, page: Int = 411): List<Release> {
        val (cards, goes) = row(name)
        val full = cards.first().card.width.roundToInt()
        val gap = 14; val end = maxOf(4, PAGE_MARGIN - gap)
        assertTrue("$what is longer than the page: $goes", goes > 0f)
        assertTrue("$what: a card narrowed at the edge: ${cards.map { it.card }}", cards.last().card.width < 0.8f * full)
        val g = RailGeometry(((goes + page - PAGE_MARGIN - end + gap) / (full + gap)).roundToInt(), full, gap, PAGE_MARGIN, end, page)
        assertEquals("$what: as Cider's", g.layout(0f).map { it.left.toFloat() to it.width.toFloat() }, cards.map { it.card.left to it.card.width })
        for (c in cards) {
            assertEquals("$what: ${c.name} from the card's left edge", c.card.left, c.title.left, 0.5f)
            assertEquals("$what: ${c.name} under a cover as tall as ever", cards.first().title.top, c.title.top, 0.5f)
        }
        return cards
    }
    private fun tap(label: String) {
        var at: SemanticsNode? = nodes().first { text(it) == label }
        while (at!!.config.getOrNull(SemanticsActions.OnClick) == null) at = at.parent
        at.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    private fun ive() = Items.of(JSONArray().put(JSONObject(f.answers.getValue("/artists/a1")().body))).first()
    private fun singles(n: Int) = f.ok("/artists/a1/albums?include_groups=single&limit=10", Fixtures.page(*(1..n).map { i ->
        Fixtures.album("s$i", "IVE single $i", "IVE", "single", "2024-%02d-01".format(13 - i))
    }.toTypedArray()))

    @Test fun spotifysArtistOnAPhone() {
        singles(8)
        open(ive())
        until("its releases") { nodes().any { text(it) == "IVE album 2" } }
        assertFolds("every kind", "IVE album 2")
        tap(f.ctx.getString(R.string.singles_eps))
        assertFolds("singles alone", "IVE single 1")
    }

    @Config(sdk = [35], qualifiers = "ko-w800dp-h3000dp-night-mdpi")
    @Test fun aWidePageHasARowForEachKind() {
        singles(8)
        open(ive())
        until("its releases") { nodes().any { text(it) == "IVE single 1" } }
        assertFolds("singles", "IVE single 1", 800)
        // (two albums fit across the page: whole, both)
        val (albums, goes) = row("IVE album 2")
        assertEquals("nowhere to go", 0f, goes, 0f)
        assertEquals("two whole ones", 1, albums.map { it.card.width }.distinct().size)
    }

    @Test fun youTubeMusicsArtist() {
        val page = javaClass.classLoader!!.getResourceAsStream("ytm/artist_detail.json")!!.use { it.readBytes().toString(Charsets.UTF_8) }
        YtmPages.clear()
        YtmPages.catalog = { YtmCatalog(Http { _, _, _, body -> if (JSONObject(body ?: "{}").optString("browseId") == "UCVAUNDY") HttpResponse(200, page) else HttpResponse(404, "") }, "ko", "KR") }
        open(Ytm.item(YtmItem(YtmKind.ARTIST, "UCVAUNDY", "Vaundy")))
        until("its releases") { nodes().any { text(it) == "replica" } }
        assertEquals(listOf("しわあわせ", "replica", "strobo"), assertFolds("releases", "replica").map { it.name })
    }

    /** The narrowed release's cover is its tile: the page comes out of it as narrow as it stands, over the whole height of the cover. */
    @Test fun aNarrowedReleasesPageGrowsOutOfItsCover() {
        singles(8)
        open(ive())
        until("its releases") { nodes().any { text(it) == "IVE album 2" } }
        val cards = assertFolds("every kind", "IVE album 2")
        val card = cards.last { it.card.center.x < 411f }.card
        assertTrue("a narrowed one: $card", card.width < 0.8f * cards.first().card.width)
        act.window.decorView.let { v -> v.draw(Canvas(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888))) }
        val y = card.top + cards.first().card.width / 2
        val t = SystemClock.uptimeMillis()
        fun touch(action: Int) {
            val at = IntArray(2).also { (root(act.window.decorView) as View).getLocationInWindow(it) }
            act.window.decorView.dispatchTouchEvent(MotionEvent.obtain(t, SystemClock.uptimeMillis(), action, card.center.x + at[0], y + at[1], 0).also { it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN })
        }
        fun frame(n: Int = 1) = repeat(n) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
        touch(MotionEvent.ACTION_DOWN); frame(3); touch(MotionEvent.ACTION_UP)
        var n = 0
        while (f.model.grow.move == null) { frame(); assertTrue("it opens", n++ < 40) }
        val at = f.model.grow.move!!.spot.at
        assertEquals("its left", card.left, at.left, 1f); assertEquals("its top", card.top, at.top, 1f)
        assertEquals("as narrow", card.width, at.width, 1f); assertEquals("the cover's own height", cards.first().card.width, at.height, 1f)
        settle()
        assertEquals("the release's page", 2, f.model.stack().size)
    }
}
