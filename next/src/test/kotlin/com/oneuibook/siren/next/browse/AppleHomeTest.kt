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
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.apple.AppleKeep
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.state.ContextKind
import com.oneuibook.siren.next.state.PlayContext
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * 0.0.17 round: the Apple Music home built like the Spotify home (H0–H4, user "애플뮤직은 왜 이따위로 생김?") and the
 * on-device places in home's 최근 재생 (L1–L4, user "로컬음악 재생한것도 뜨면 좋겠네"). Apple's answers are made up in the
 * shapes of Apple's documentation (no Apple sign-in here); the self test's skeleton line is there to check them on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class AppleHomeTest {
    // ------------------------------------------------------------------ Apple answers (made up)

    private fun res(type: String, id: String, name: String, extra: JSONObject.() -> Unit = {}) = JSONObject().put("id", id).put("type", type)
        .put("attributes", JSONObject().put("name", name).put("artistName", "Vaundy").put("artwork", JSONObject().put("url", "https://is1-ssl.mzstatic.com/$id/{w}x{h}bb.{f}")).apply(extra))
    private fun song(id: String, name: String) = res("songs", id, name) { put("albumName", "strobo").put("durationInMillis", 200_000) }
    private fun data(vararg o: JSONObject) = JSONObject().put("data", JSONArray(o.toList()))
    private fun group(title: String, vararg o: JSONObject) = JSONObject().put("id", "6-27s5hU6azhJY").put("type", "personal-recommendation")
        .put("attributes", JSONObject().put("title", JSONObject().put("stringForDisplay", title)).put("kind", "music-recommendations"))
        .put("relationships", JSONObject().put("contents", data(*o)))

    private val recent = data(res("library-albums", "l.A1", "strobo"), res("playlists", "pl.P1", "Vaundy Essentials"),
        res("stations", "ra.S1", "Vaundy Station"), song("s0", "a song is not a place"))
    private val recs = data(group("Made for You", res("playlists", "pl.M1", "Favourites Mix"), res("playlists", "pl.M2", "Chill Mix")),
        group("Recently Played", res("albums", "1501", "replica")), group("Empty group"))
    private val charts = JSONObject().put("results", JSONObject()
        .put("songs", JSONArray().put(JSONObject().put("chart", "most-played").put("name", "Top Songs").put("data", JSONArray().put(song("c1", "怪獣の花唄")))))
        .put("albums", JSONArray().put(JSONObject().put("chart", "most-played").put("name", "Top Albums").put("data", JSONArray().put(res("albums", "c2", "replica")))))
        .put("playlists", JSONArray()))
    private val artists = data(JSONObject().put("id", "r.V").put("type", "library-artists").put("attributes", JSONObject().put("name", "Vaundy"))
        .put("relationships", JSONObject().put("catalog", data(JSONObject().put("id", "1360").put("type", "artists")
            .put("attributes", JSONObject().put("name", "Vaundy").put("artwork", JSONObject().put("url", "https://is1-ssl.mzstatic.com/v/{w}x{h}cc.{f}")))))))

    @Test fun sectionsFollowTheSpotifyHomesOrderAndSwitches() {
        val f = Fixtures("apple_secs")
        val p = HomePrefs(f.prefs)
        // (as Spotify's home: the five user sections fill their places in Settings' order, by default 최근 재생, 최근·많이 들은 곡,
        // 아티스트, 내 플레이리스트, 차트)
        assertEquals(listOf("recent", "recs", "heard", "artists", "added", "albums", "playlists", "heavy", "charts"), ApplePages.homeSections(p))
        p.set("today", false)
        assertTrue("one of the two picks rows still on: recommendations stay", "recs" in ApplePages.homeSections(p))
        p.set("newforyou", false); p.set("liked", false); p.set("charts", false)
        assertEquals(listOf("recent", "heard", "artists", "albums", "playlists", "heavy"), ApplePages.homeSections(p))
        p.set("charts", true)
        p.setOrder(listOf("charts", "recent", "foryou", "artists", "playlists"))
        assertEquals("the five sections take the order set in Settings", listOf("charts", "recent", "heard", "albums", "artists", "heavy", "playlists"),
            ApplePages.homeSections(p))
        assertEquals("every section has an address", ApplePages.HOME_PATHS.keys, ApplePages.homeSections(HomePrefs(Fixtures("apple_secs2").prefs)).toSet())
    }

    @Test fun answersBecomeRowsAndEmptyOnesAreHidden() {
        val r = ApplePages.homeRows("recs", recs)
        assertEquals("one row per Apple group, empty groups left out", listOf("Made for You", "Recently Played"), r.map { it.title })
        assertEquals(listOf("Favourites Mix", "Chill Mix"), r[0].entries.map { it.item.title })
        val c = ApplePages.homeRows("charts", charts)
        assertEquals(listOf("Top Songs", "Top Albums"), c.map { it.title })
        assertTrue("the songs chart is song columns", c[0].songs && !c[1].songs)
        val a = ApplePages.homeRows("artists", artists).single().entries.single()
        assertEquals("artist", a.item.type)
        assertTrue("artists are round cards", a.item.isArtist)
        assertEquals("the library artist's picture is its catalog artist's", "https://is1-ssl.mzstatic.com/v/300x300cc.jpg", a.item.image)
        assertEquals("/v1/me/library/artists/r.V/albums?limit=100", a.listPath)
        val heard = ApplePages.homeRows("heard", data(song("s1", "踊り子"), res("albums", "x", "not a song"))).single()
        assertTrue(heard.songs)
        assertEquals(listOf("踊り子"), heard.entries.map { it.item.title })
        assertTrue("nothing in it: no row", ApplePages.homeRows("playlists", data()).isEmpty())
        assertTrue("heavy rotation often comes empty: hidden", ApplePages.homeRows("heavy", JSONObject()).isEmpty())
        assertTrue(ApplePages.homeRows("charts", JSONObject().put("results", JSONObject())).isEmpty())
    }

    @Test fun recentTilesLeadWithPlacesTheAppStartedThenApplesHistory() {
        val seen = listOf(
            SeenPlace("lalbum:12", "Other", null),
            SeenPlace("spotify:playlist:x", "a Spotify place", null),
            SeenPlace("apple:album:l.A1", "strobo", "https://is1-ssl.mzstatic.com/l.A1/600x600bb.jpg"),
            SeenPlace("apple:playlist:pl.Q", "Seen list", null),
        )
        val local = BrowseItem(LocalLibrary.TYPE_ALBUM, "lalbum:12", "lalbum:12", "Other")
        val t = ApplePages.recentTiles(seen, recent, { if (it.uri == "lalbum:12") local else null })
        assertEquals("on-device and Apple places the app saw, then Apple's history; strobo once; no Spotify place, no song",
            listOf("Other", "strobo", "Seen list", "Vaundy Essentials", "Vaundy Station"), t.map { it.item.title })
        assertNull("an on-device tile opens through the model", t[0].entry)
        assertEquals("/v1/me/library/albums/l.A1/tracks?limit=100", t[1].entry!!.listPath)
        assertEquals("/v1/catalog/{{storefrontId}}/playlists/pl.Q/tracks?limit=100", t[2].entry!!.listPath)
        assertEquals("station", t[4].entry!!.kind)
        assertEquals("at most eight", 8, ApplePages.recentTiles(List(12) { SeenPlace("apple:album:a$it", "A$it", null) }, recent, { null }).size)
    }

    @Test fun keptAnswersComeBackAfterARestartAndGoOnSignOut() {
        val dir = File(Fixtures("apple_keep").ctx.cacheDir, "keep_test").apply { deleteRecursively() }
        AppleKeep.use(dir)
        AppleKeep.put("/v1/me/library/playlists?limit=100", data(res("library-playlists", "p.1", "Mine")))
        AppleKeep.clear()
        assertNull("signed out: nothing in memory", AppleKeep.memory("/v1/me/library/playlists?limit=100"))
        AppleKeep.put("/v1/me/library/playlists?limit=100", data(res("library-playlists", "p.1", "Mine")))
        // (a new process: only the disk)
        val f = AppleKeep::class.java.getDeclaredField("mem").apply { isAccessible = true }
        (f.get(AppleKeep) as MutableMap<*, *>).clear()
        assertNull(AppleKeep.memory("/v1/me/library/playlists?limit=100"))
        assertEquals("Mine", AppleKeep.saved("/v1/me/library/playlists?limit=100")!!.getJSONArray("data").getJSONObject(0).getJSONObject("attributes").getString("name"))
        assertTrue("then in memory for the first draw", AppleKeep.memory("/v1/me/library/playlists?limit=100") != null)
    }

    @Test fun selfTestSkeletonHasKeysAndCountsButNoValues() {
        val s = ApplePages.skeleton(recs)
        assertTrue(s, s.startsWith("{data:[3 {attributes:{kind,title:{stringForDisplay}}"))
        assertFalse("no titles", s.contains("Made for You"))
        assertFalse("no ids", s.contains("pl.M1"))
        assertEquals(Triple("SKIP", "Apple Music was never used on this phone", ""), ApplePages.selfTest(false))
    }

    @Test fun homeAndLibraryAreDifferentPages() {
        assertEquals("home", ApplePages.root(Tab.HOME))
        assertEquals("library", ApplePages.root(Tab.LIBRARY))
    }

    // ------------------------------------------------------------------ the page drawn from kept answers (H1–H3)

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun shot(act: ComponentActivity, name: String) {
        val v = act.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    /**
     * Apple's web player is not up (no WebView here, as on a phone in the first seconds after start): the home draws its
     * sections from what was kept, with no black group card; the group card's rows are on the library tab.
     */
    @Test fun homeDrawsKeptSectionsAndTheLibraryHasTheRows() {
        val f = Fixtures("apple_page")
        AppleKeep.use(File(f.ctx.cacheDir, "apple_page_keep").apply { deleteRecursively() })
        val p = ApplePages.HOME_PATHS
        AppleKeep.put(p.getValue("recent"), recent)
        AppleKeep.put(p.getValue("recs"), recs)
        AppleKeep.put(p.getValue("heard"), data(song("s1", "踊り子")))
        AppleKeep.put(p.getValue("artists"), artists)
        AppleKeep.put(p.getValue("charts"), charts)
        val m = f.model
        m.notePlaying("apple:playlist:pl.Q", "Seen list", null)
        m.pickSource(Source.APPLE)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt())) }
        fun settle() = repeat(40) { Thread.sleep(10); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun texts() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        settle()
        shot(act, "apple_home")
        val home = texts()
        val s = { id: Int -> f.ctx.getString(id) }
        assertTrue("최근 재생 tiles: $home", home.any { it.contains(s(R.string.home_recent)) } && "Seen list" in home && "strobo" in home)
        assertTrue("Apple's own group title: $home", home.any { it.contains("Made for You") })
        assertTrue("the songs played lately as card columns: $home", "踊り子" in home)
        assertFalse("no waiting message over kept music: $home", s(R.string.apple_loading) in home)
        assertFalse("the group card is not on home: $home", s(R.string.all_songs) in home)
        m.select(Tab.LIBRARY)
        settle()
        shot(act, "apple_library")
        val lib = texts()
        assertTrue("the library tab has the rows: $lib", s(R.string.all_songs) in lib && s(R.string.apple_recent_added) in lib && s(R.string.lib_artists) in lib)
        assertNotEquals(home, lib)
    }
}
