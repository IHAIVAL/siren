package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.UrlHttp
import com.oneuibook.siren.next.ytm.YtmHandoff
import com.oneuibook.siren.next.ytm.YtmItem
import com.oneuibook.siren.next.ytm.YtmKind
import com.oneuibook.siren.next.ytm.YtmRange
import com.oneuibook.siren.next.ytm.YtmSearch
import com.oneuibook.siren.next.ytm.YtmStream
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A YouTube Music song tapped on the search page (search speed plan R5, R6). (Its own JVM with the behaviour test, as
 * the other pages that load; so the steps are one test.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class YtmTapTest {
    private val headRunner = YtmStream.headRunner
    /** YouTube answers for a video once its latch is open; [blocked] ones have no playable stream. */
    private val gates = HashMap<String, CountDownLatch>()
    private val blocked = HashSet<String>()

    @Before fun setUp() {
        YtmStream.forget(); YtmStream.useItx = false; YtmStream.headRunner = null
        YtmStream.fetch = { _, _, from, to -> ByteArray((to - from + 1).toInt()) }
        YtmStream.http = Http { _, url, _, body ->
            if (url == YtmStream.VISITOR_URL) return@Http HttpResponse(200, """{"responseContext":{"visitorData":"VD"}}""")
            val id = JSONObject(body ?: "{}").optString("videoId")
            gates[id]?.await(20, TimeUnit.SECONDS)
            val ok = id !in blocked
            HttpResponse(200, JSONObject().put("playabilityStatus", JSONObject().put("status", if (ok) "OK" else "UNPLAYABLE").put("reason", ""))
                .put("videoDetails", JSONObject().put("lengthSeconds", "213"))
                .put("streamingData", JSONObject().put("expiresInSeconds", "21540").put("adaptiveFormats", JSONArray().apply {
                    if (ok) put(JSONObject().put("itag", 140).put("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"").put("bitrate", 130_000)
                        .put("contentLength", "3000000").put("approxDurationMs", "213000").put("url", "https://r1.googlevideo.com/videoplayback?id=$id"))
                })).toString())
        }
    }

    @After fun tearDown() {
        YtmStream.forget(); YtmStream.http = UrlHttp; YtmStream.fetch = YtmRange::httpsFetch
        YtmStream.useItx = true; YtmStream.headRunner = headRunner
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
    private fun textsOf(n: SemanticsNode) = all(n).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }

    private fun song(i: Int) = YtmItem(YtmKind.SONG, "tapsong000$i", "Tap Song $i", "Vaundy • strobo • 3:46", "Vaundy", durationMs = 226_000)

    @Test fun aTappedSongShowsAtOnceAndPlays() {
        val f = Fixtures("ytm_tap")
        val m = f.model
        com.oneuibook.siren.next.ytm.YtmAuth.signOut()
        SearchPeek.ytm.put("Vaundy", YtmSearch(songs = (1..6).map(::song)))
        val played = ArrayList<String>()
        m.search.pick(SearchScope.YTM)
        m.select(Tab.SEARCH)
        m.search.type("Vaundy")
        // (frames follow the test's clock: the playing mark asks for one after another, and an idle looper ran them without end)
        com.oneuibook.siren.next.ui.Frames.pace()
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { CompositionLocalProvider(LocalNowPlaying provides nowPlaying(m.opening, "local:9", true)) { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) { played += uris[index] }
            override fun playYtm(songs: List<YtmItem>, index: Int, placeUri: String?, placeTitle: String?) { played += songs[index].id + " of " + songs.size }
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) } }
        fun step() { ShadowLooper.idleMainLooper(16, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun waitFor(what: String, ok: () -> Boolean) {
            for (i in 0 until 400) { step(); if (ok()) return; Thread.sleep(15) }
            throw AssertionError("never: $what")
        }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        fun tap(t: String) = nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null && t in textsOf(it) }.minByOrNull { all(it).size }!!
            .config[SemanticsActions.OnClick].action!!.invoke()

        // R6: a preview row plays, the answer's other songs after it; no search is sent, the term goes to the recent ones
        waitFor("the preview's rows") { "Tap Song 2" in texts() }
        tap("Tap Song 2")
        waitFor("the song is asked to play") { played.isNotEmpty() }
        assertEquals(listOf("tapsong0002 of 6"), played)
        assertNull("no search sent by the tap", m.search.committed)
        assertEquals("Vaundy", m.search.history().first())
        assertTrue("still the preview", "Tap Song 1" in texts())

        // R5: the mark is on the row in the next frame, the address still being asked for; the song plays when it is there
        fun marks() = nodes().count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PLAYING_BARS }
        m.opened("ytm:tapsong0002")
        step(); step()
        assertEquals("the player's song is not on the page: no mark", 0, marks())
        gates["tapsong0003"] = CountDownLatch(1)
        tap("Tap Song 3")
        step(); step()
        assertEquals("the tapped song", "tapsong0003", m.opening?.id)
        assertEquals("the mark right after the tap", 1, marks())
        assertEquals("not asked to play before its address is there", 1, played.size)
        // (another song tapped before the first one's address came: only the last plays)
        tap("Tap Song 4")
        waitFor("the last song tapped plays") { played.size == 2 }
        gates.getValue("tapsong0003").countDown()
        repeat(40) { step(); Thread.sleep(10) }
        assertEquals(listOf("tapsong0002 of 6", "tapsong0004 of 6"), played)
        // (the player has it: the mark is the player's own)
        m.opened("local:9"); assertEquals("tapsong0004", m.opening?.id)
        m.opened("ytm:tapsong0004"); assertNull(m.opening)

        // no stream for it and the same song nowhere else: the mark goes and the row says why, as before
        blocked += "tapsong0001"
        gates["tapsong0001"] = CountDownLatch(1)
        tap("Tap Song 1")
        step(); step()
        assertEquals("the mark at first", 1, marks())
        gates.getValue("tapsong0001").countDown()
        val why = YtmHandoff.Miss.entries.map { f.ctx.getString(missText(it)) }
        waitFor("why it can't play: ${texts()}") { texts().any { it in why } }
        assertEquals("no mark any more", 0, marks())
        assertNull(m.opening)
        assertEquals(2, played.size)
    }
}
