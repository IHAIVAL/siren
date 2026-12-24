package com.oneuibook.siren.next.browse

import android.database.MatrixCursor
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.core.ffi.Usable
import com.oneuibook.siren.next.playback.PlayOrder
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ytm.YtmAuth
import com.oneuibook.siren.next.ytm.YtmCatalog
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * "전체" with YouTube Music in it (search redesign S3) on the page itself: a slow YouTube Music holds nothing back and
 * moves nothing when it comes, a song of two sources is one row, Spotify is asked as often as without it, and signed
 * out YouTube Music is not asked at all. (Its own JVM with the behaviour test, one test: [SearchFlowPageTest] says why.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h2400dp-night-mdpi")
class SearchAllPageTest {
    private var shown: ActivityController<ComponentActivity>? = null
    private val own = ytmFor
    private val order = SearchMerge.first
    // (given at once, the frames of a row's shimmer never end: a step of the clock then lasted until the slow source had answered)
    @Before fun frames() { Frames.pace(); Frames.fresh() }
    @After fun close() { SearchMerge.first = order; shown?.pause()?.stop()?.destroy(); ytmFor = own; YtmAuth.signOut() }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }

    private fun row(id: String, title: String) = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},"flexColumns":[
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title","navigationEndpoint":{"watchEndpoint":{"videoId":"$id","watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_ATV"}}}}}]}}},
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"노래"},{"text":" • "},{"text":"Vaundy"},{"text":" • "},{"text":"3:21"}]}}}]}}"""
    private val songs = """{"contents":[${listOf(row("ytsong00001", "踊り子"), row("ytsong00002", "Only On YouTube"), row("ytsong00003", "Tokyo Flash")).joinToString(",")}]}"""

    @Test fun youTubeMusicJoinsWithoutHoldingBackOrMovingAnything() {
        val f = Fixtures("search_all")
        val m = f.model
        val spotify = JSONObject().put("tracks", JSONObject(Fixtures.page(Fixtures.track("s1", "踊り子", "Vaundy"), Fixtures.track("s2", "Tokyo Flash", "Vaundy"),
            Fixtures.track("s3", "napori", "Vaundy"), Fixtures.track("s4", "不可幸力", "Vaundy"), Fixtures.track("s5", "花占い", "Vaundy"))))
            .put("artists", JSONObject(Fixtures.page(Fixtures.artist("v", "Vaundy")))).put("albums", JSONObject(Fixtures.page(Fixtures.album("a1", "strobo", "Vaundy"))))
        for (q in listOf("Vaundy", "slow", "signed out")) f.ok(SearchState.PATH + SpotifyBrowse.enc(q), spotify.toString())
        val rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply { addRow(arrayOf<Any?>(1L, "踊り子", "Vaundy", "Vaundy", 10L, 201_000L, 300L, 1, "Vaundy")) } }
        PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, rows = rows, permitted = { true }).also { it.load(); m.local = it }

        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        var gate = CountDownLatch(1)
        ytmFor = { sent -> YtmCatalog(Http { _, url, _, body ->
            asked += (if (sent) "sent " else "typed ") + JSONObject(body ?: "{}").optString("query") + url.substringAfterLast('/').substringBefore('?').let { if (it == "search") "" else " $it" }
            gate.await(20, TimeUnit.SECONDS)
            HttpResponse(200, songs)
        }, "ko", "KR") }
        YtmAuth.init(f.prefs)
        assertTrue(YtmAuth.save("SAPISID=test; other=1"))

        // (the app's own rule, with every source able to play: the test's app is not signed in to Spotify)
        SearchMerge.first = { has -> PlayOrder.from(has, f.prefs, Usable(spotify = true, ytm = true, phone = true, elsewhere = false)) }
        val played = ArrayList<String>()
        m.pickSource(Source.SPOTIFY)
        m.search.pick(SearchScope.ALL)
        m.select(Tab.SEARCH)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().also { shown = it }.get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += contextUri }
            override fun playUris(uris: List<String>, index: Int) { played += uris[index] + " of " + uris.size }
            override fun playLocal(ids: List<String>, index: Int, sourceKey: String?, sourceTitle: String?, shuffle: Boolean) { played += "file " + ids[index] }
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        fun step(ms: Long = 16) { ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun settle(n: Int = 60) = repeat(n) { Thread.sleep(15); step(50) }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
        /** Every text on the page with where it stands. */
        fun places() = nodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { Triple(it.text, n.positionInRoot.x, n.positionInRoot.y) } }
        fun marks(t: String) = nodes().filter { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && all(n).any { x -> x.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true } }
            .minBy { all(it).size }.let(::all).flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
        fun searches() = f.sent.count { it.startsWith("GET /search?type=track,artist,album") }
        fun str(id: Int) = f.ctx.getString(id)
        val here = str(R.string.source_local); val sp = str(R.string.nav_source_spotify); val yt = str(R.string.nav_source_ytm)

        // while typing YouTube Music is not asked: the list is full without it
        m.search.type("Vaundy")
        settle()
        assertEquals("Spotify once", 1, searches())
        assertTrue("$asked", asked.isEmpty())
        assertEquals("one row for the song two sources have: ${texts()}", 1, texts().count { it == "踊り子" })
        assertTrue("${marks("踊り子")}", "$here, $sp" in marks("踊り子"))

        // Enter: the card, four songs and the shelves are there while YouTube Music is still asked
        m.search.submit("Vaundy")
        settle(20)
        assertEquals("YouTube Music's two requests are out: $asked", listOf("sent Vaundy", "sent Vaundy"), asked.toList())
        val before = places()
        assertTrue("${texts()}", listOf("踊り子", "Tokyo Flash", "napori", "不可幸力", str(R.string.search_all_songs), "strobo", str(R.string.search_top)).all { it in texts() })
        assertEquals("nothing of it yet", 0, texts().count { it == "Only On YouTube" })
        // its answer comes: its marks join, and not one text has moved
        gate.countDown()
        settle()
        val after = places()
        // (a row's second line makes room for the mark that joins before it, to the side; nothing else moves at all)
        assertEquals("every text stands where it stood", emptyList<Any>(), before.filter { b -> b !in after && after.none { it.first == b.first && it.third == b.third && " · " in b.first } })
        assertTrue("${marks("Tokyo Flash")}", "$sp, $yt" in marks("Tokyo Flash"))
        assertTrue("${marks("踊り子")}", "$here, $sp, $yt" in marks("踊り子"))
        assertEquals("the song once", 1, texts().count { it == "Tokyo Flash" })
        assertEquals("Spotify not asked again", 1, searches())
        assertEquals("the times keep each source's: ${SearchTrace.searches().first().line()}", setOf(Source.LOCAL, Source.SPOTIFY, Source.YTM), SearchTrace.searches().first().rows.keys)

        // the row of the phone's file plays Spotify's (user 12-13 "스포티-유튭뮤-내기기"), among Spotify's songs
        nodes().filter { n -> n.config.getOrNull(SemanticsActions.OnClick) != null && all(n).any { x -> x.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "踊り子" } == true } }
            .minBy { all(it).size }.config[SemanticsActions.OnClick].action!!.invoke()
        settle(5)
        assertEquals("spotify:track:s1 of 5", played.last())

        // all the songs: YouTube Music's own after the others, each once
        m.search.kind = SearchKind.SONGS
        settle()
        assertEquals(listOf("踊り子", "Tokyo Flash", "napori", "不可幸力", "花占い", "Only On YouTube"),
            places().filter { it.first in setOf("踊り子", "Tokyo Flash", "napori", "不可幸力", "花占い", "Only On YouTube") }.sortedBy { it.third }.map { it.first })
        assertEquals(1, searches())
        m.search.kind = null

        // Spotify slow and YouTube Music there: it is waited for a moment, then YouTube Music's rows show, and stay when Spotify's come
        val late = CountDownLatch(1)
        for (q in SLOW) f.answers[SearchState.PATH + SpotifyBrowse.enc(q)] = { late.await(20, TimeUnit.SECONDS); HttpResponse(200, spotify.toString()) }
        // (the wait runs on the real clock: looked at as soon as YouTube Music's answer is there. A machine that needs longer
        // than the wait to draw that one frame has seen nothing either way, so it looks again with another search)
        val keptAtFirst = SLOW.any { q ->
            m.search.type("")
            m.search.submit(q)
            var from = System.nanoTime()
            for (i in 0 until 400) { if (m.search.answers.of(Source.YTM).value?.found != null) break; Thread.sleep(5); from = System.nanoTime(); step() }
            assertTrue("YouTube Music has answered", m.search.answers.of(Source.YTM).value?.found != null)
            val there = texts().count { it == "Only On YouTube" }
            val inTime = System.nanoTime() - from < TimeUnit.MILLISECONDS.toNanos(SearchPlan.PATIENCE_MS)
            if (inTime) assertEquals("Spotify's places are kept at first", 0, there)
            inTime
        }
        assertTrue("one of the searches was looked at within the wait", keptAtFirst)
        settle(80)
        assertEquals("then YouTube Music's show: ${texts()}", 1, texts().count { it == "Only On YouTube" })
        val led = places().first { it.first == "Only On YouTube" }
        late.countDown()
        settle()
        assertTrue("Spotify's shelf came: ${texts()}", "strobo" in texts())
        assertEquals("and moved nothing", led, places().first { it.first == "Only On YouTube" })

        // signed out: as before S3
        YtmAuth.signOut()
        asked.clear()
        m.search.type("")
        m.search.submit("signed out")
        settle()
        assertTrue("$asked", asked.isEmpty())
        assertTrue("${texts()}", "花占い" in texts() && "strobo" in texts() && "Only On YouTube" !in texts())
        assertTrue("no word of YouTube Music: ${marks("Tokyo Flash")}", nodes().none { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { yt in it } })
        assertTrue("nor its videos' chip", str(R.string.ytm_videos) !in texts())
    }

    private companion object { val SLOW = listOf("slow", "slow again", "slow once more", "slow a last time") }
}
