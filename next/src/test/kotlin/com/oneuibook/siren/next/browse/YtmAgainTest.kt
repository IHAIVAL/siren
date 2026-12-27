package com.oneuibook.siren.next.browse

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.look.Without
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ytm.Ytm
import com.oneuibook.siren.next.ytm.YtmAges
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmFeeds
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKeep
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmLink
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 12-26, docs/STUTTER_ROUND4_PLAN.md V5: YouTube Music's pages asked it anew each time the player over them was shut. Now one
 * stands for half an hour ([YtmAges]), as the unified home's rows did; pulled down, changed by the user or another's, it is
 * asked for at once.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-mdpi")
class YtmAgainTest {
    private val f = Fixtures("ytm_again")
    private val m = f.model
    private val asked: MutableList<String> = java.util.Collections.synchronizedList(ArrayList())
    private var over by mutableStateOf(false)
    private var later = 0L
    private val clock = YtmAges.clock
    init { Frames.fresh(); Frames.pace(); YtmAges.clock = { -YtmAges.AGAIN_MS }; YtmAges.changed(); YtmAges.clear(); YtmAges.clock = { SystemClock.elapsedRealtime() + later } }
    private val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    @After fun back() {
        Without.set(Without.REST, false)
        YtmAuth.signOut(); Ytm.http = UrlHttp; YtmKeep.clear(); YtmLibraryPages.forget(); YtmPages.clear(); YtmAges.clock = clock
    }

    private fun fixture(name: String) = javaClass.classLoader!!.getResourceAsStream("ytm/$name")!!.use { it.readBytes().toString(Charsets.UTF_8) }
    private fun albums() = """{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[{"gridRenderer":{"items":[
        {"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"LILAC","navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_LILAC"}}}]},"subtitle":{"runs":[{"text":"앨범 • 아이유"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"MPREb_LILAC"}}}}]}}]}}}}]}}}"""

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun texts() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun settle(times: Int = 3) = repeat(times) { Frames.run(300); Frames.work(4); root(act.window.decorView)?.measureAndLayoutForTest() }

    private fun start() {
        // (what is asked again waits for a rest first, which goes by a clock of its own: PageStartsTest)
        Without.set(Without.REST, true)
        YtmKeep.use(File(f.ctx.cacheDir, "again")); YtmKeep.clear()
        Ytm.http = Http { _, url, _, body ->
            val id = JSONObject(body ?: "{}").optString("browseId")
            if ("/browse" in url && id.isNotEmpty()) asked += id
            when {
                id == YtmFeeds.HOME -> HttpResponse(200, fixture("feed_home_signedin.json"))
                id == YtmFeeds.EXPLORE -> HttpResponse(200, fixture("feed_explore.json"))
                id.startsWith("FEmusic_liked_albums") -> HttpResponse(200, albums())
                // (a mood's own page has shelves; one without any is asked for again after a minute: YtmNothingTest)
                JSONObject(body ?: "{}").optString("params") == "P_WORKOUT" -> HttpResponse(200, fixture("feed_explore.json"))
                id.startsWith("FEmusic_moods_and_genres") -> HttpResponse(200, fixture("feed_moods.json"))
                id.startsWith("FEmusic_charts") -> HttpResponse(200, fixture("feed_charts.json"))
                id.startsWith("MPREb_") -> HttpResponse(200, fixture("album_detail.json"))
                id.startsWith("UC") -> HttpResponse(200, fixture("artist_detail.json"))
                id.startsWith("VL") -> HttpResponse(200, fixture("playlist_songs.json"))
                "/like/" in url || "/subscription/" in url -> HttpResponse(200, "{}")
                else -> HttpResponse(404, """{"error":{"code":404}}""")
            }
        }
        YtmAuth.init(f.ctx.getSharedPreferences("again-ytm", 0))
        check(YtmAuth.save("SAPISID=test/ONLY; HSID=x"))
        m.pickSource(Source.YTM); m.select(Tab.HOME)
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), beneath = { over }) }
        settle()
    }

    /** What is asked for as the player over the page is shut. */
    private fun shut(): List<String> { over = true; settle(1); asked.clear(); over = false; settle(); return asked.toList() }

    private val albumsPage = Route.Listing("앨범", YtmLibraryPages.ALBUMS)
    private val album = Route.Detail(Ytm.item(YtmItem(YtmKind.ALBUM, "MPREb_LILAC", "LILAC")))
    private val artist = Route.Artist(Ytm.item(YtmItem(YtmKind.ARTIST, "UCVAUNDY", "Vaundy")))
    private val pages: List<Triple<String, String, () -> Unit>> = listOf(
        Triple("home", YtmFeeds.HOME) { m.select(Tab.HOME) },
        Triple("explore", YtmFeeds.EXPLORE) { m.select(Tab.EXPLORE) },
        Triple("a mood", YtmFeeds.MOODS) { m.select(Tab.EXPLORE); m.open(Route.Listing("운동", YtmHome.kind(YtmLink("운동", YtmFeeds.MOODS, "P_WORKOUT")))) },
        Triple("the library's albums", "FEmusic_liked_albums") { m.select(Tab.LIBRARY); m.open(albumsPage) },
        Triple("an album", "MPREb_LILAC") { m.select(Tab.LIBRARY); m.open(album) },
        Triple("an artist", "UCVAUNDY") { m.select(Tab.LIBRARY); m.open(artist) },
    )

    @Test fun noPageAsksAgainAsThePlayerIsShutForHalfAnHour() {
        start()
        for ((name, id, open) in pages) {
            if (name != "home") asked.clear()
            open(); settle()
            assertTrue("$name is asked for as it is opened: $asked", id in asked)
            val shown = texts(); assertTrue("$name: $shown", shown.size > 3)
            assertEquals("$name, the player shut", emptyList<String>(), shut())
            later += YtmAges.AGAIN_MS - 60_000
            assertEquals("$name, 29 minutes on", emptyList<String>(), shut())
            assertEquals(name, shown, texts())
            later += 120_000
            assertTrue("$name, after half an hour: $asked", id in shut())
            assertEquals("$name, and then not", emptyList<String>(), shut())
            assertEquals(name, shown, texts())
        }
    }

    /** ♡, ＋, a subscription: whatever of the account's is looked at next is asked for, and once more when YouTube Music has settled. */
    @Test fun whatTheUserChangedIsAskedForAtOnce() {
        start()
        for ((name, id, open) in pages.drop(3)) {
            open(); settle()
            assertEquals(name, emptyList<String>(), shut())
            Ytm.catalog.like("v7bnOxV4jAc", true)
            assertTrue("$name, a song liked", id in shut())
            assertTrue("$name, just after it", id in shut())
            later += 61_000
            assertTrue("$name, settled", id in shut())
            assertEquals("$name, and then not", emptyList<String>(), shut())
        }
        // (opened anew, too: the list the album was put in)
        m.back(); settle(); asked.clear()
        YtmPages.subscribe("ytm:UCVAUNDY", YtmPages.kept("ytm:UCVAUNDY")!!.copy(channelId = "UCVAUNDY"), true)
        m.open(albumsPage); settle()
        assertTrue("$asked", "FEmusic_liked_albums" in asked)
    }

    /** Home and explore are pulled down by the finger; the lists have no pull of their own and are asked for after one of those. */
    @Test fun aPullAndAnotherAccountAskAtOnce() {
        start()
        m.select(Tab.LIBRARY); m.open(albumsPage); settle()
        for ((tab, id) in listOf(Tab.HOME to YtmFeeds.HOME, Tab.EXPLORE to YtmFeeds.EXPLORE)) {
            m.select(tab); settle()
            assertEquals("$tab", emptyList<String>(), shut())
            asked.clear(); pull(); settle()
            assertTrue("$tab pulled down: $asked", id in asked)
        }
        asked.clear(); m.select(Tab.LIBRARY); settle()
        assertEquals("the albums after it", listOf("FEmusic_liked_albums"), asked.toList())
        assertEquals(emptyList<String>(), shut())
        check(YtmAuth.save("SAPISID=other/ONLY; HSID=y"))
        assertTrue("another account's", "FEmusic_liked_albums" in shut())
    }

    private fun pull() {
        val at = SystemClock.uptimeMillis()
        fun touch(what: Int, y: Float) {
            val e = MotionEvent.obtain(at, SystemClock.uptimeMillis(), what, 200f, y, 0).also { it.source = InputDevice.SOURCE_TOUCHSCREEN }
            act.window.decorView.dispatchTouchEvent(e); e.recycle(); Frames.run(16)
        }
        touch(MotionEvent.ACTION_DOWN, 250f)
        for (i in 1..20) touch(MotionEvent.ACTION_MOVE, 250f + i * 20f)
        touch(MotionEvent.ACTION_UP, 650f)
    }
}
