package com.oneuibook.siren.next.browse

import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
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
import com.oneuibook.siren.next.keep.ArtistKeep
import com.oneuibook.siren.next.local.PhoneLibrary
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.spotify.SpotifyBrowse
import com.oneuibook.siren.next.ytm.YtmCatalog
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/**
 * An album's and an artist's page while every source is one (UNIFIED_MODE_PLAN U6), on the real pages: a chip opens the
 * same one on another source in the page's place, asked for once and only when tapped; a name in another script is found by
 * its songs and another artist of the same name is not; the device's songs of an artist are a row. (One test, in a JVM of
 * its own: see [ListingRetryTest].)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-xxhdpi")
class UnifiedPlacesTest {
    private lateinit var act: ComponentActivity
    private val originalYtm = YtmPages.catalog
    private val originalFetch = Images.fetch
    private val originalNet = ArtistArt.net

    @After fun back() {
        YtmPages.catalog = originalYtm; YtmPages.clear(); Images.fetch = originalFetch; ArtistArt.net = originalNet; ArtistKeep.use(null); UnifiedPlaces.clear()
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    // (nothing beneath a page that lies under another one: it stays made, but nobody can read or touch it, docs/ALBUM_STUTTER_PLAN.md S3)
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun settle() = repeat(60) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun tap(text: String) {
        var at: SemanticsNode? = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == text } == true }
        while (at != null && at.config.getOrNull(SemanticsActions.OnClick) == null) at = at.parent
        assertTrue("no '$text' to tap in ${texts()}", at != null)
        at!!.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }
    private fun shot(name: String) {
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "places_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ---- YouTube Music, in InnerTube's shape
    private val asked = ArrayList<String>()
    private val searches = HashMap<String, List<String>>()
    private val pages = HashMap<String, String>()
    private fun text(t: String, to: String? = null) = JSONObject().put("text", t).apply {
        if (to != null) put("navigationEndpoint", JSONObject().put("browseEndpoint", JSONObject().put("browseId", to)))
    }
    private fun column(vararg runs: JSONObject) = JSONObject().put("musicResponsiveListItemFlexColumnRenderer", JSONObject().put("text", JSONObject().put("runs", JSONArray(runs.toList()))))
    private fun row(id: String, title: String, vararg line: JSONObject, length: String = "3:21") = JSONObject().put("musicResponsiveListItemRenderer", JSONObject()
        .put("playlistItemData", JSONObject().put("videoId", id)).put("flexColumns", JSONArray().put(column(text(title))).put(column(*line)))
        .put("fixedColumns", JSONArray().put(JSONObject().put("musicResponsiveListItemFixedColumnRenderer", JSONObject().put("text", JSONObject().put("runs", JSONArray().put(text(length)))))))).toString()
    private fun albumRow(id: String, title: String, line: String) = JSONObject().put("musicResponsiveListItemRenderer", JSONObject()
        .put("navigationEndpoint", JSONObject().put("browseEndpoint", JSONObject().put("browseId", id))).put("flexColumns", JSONArray().put(column(text(title))).put(column(text(line))))).toString()
    private fun albumPage(title: String, artist: String, to: String, vararg rows: String) = """{"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
        {"musicResponsiveHeaderRenderer":{"title":{"runs":[${text(title)}]},"subtitle":{"runs":[${text("앨범 • 2024")}]},"straplineTextOne":{"runs":[${text(artist, to)}]}}}]}}}}],
        "secondaryContents":{"sectionListRenderer":{"contents":[{"musicShelfRenderer":{"contents":[${rows.joinToString(",")}]}}]}}}}}"""
    private fun artistPage(name: String, vararg rows: String) = """{"header":{"musicImmersiveHeaderRenderer":{"title":{"runs":[${text(name)}]}}},
        "contents":{"sectionListRenderer":{"contents":[{"musicShelfRenderer":{"title":{"runs":[${text("노래")}]},"contents":[${rows.joinToString(",")}]}}]}}}"""
    private val http = object : Http {
        override fun request(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
            val o = JSONObject(body ?: "{}")
            val q = o.optString("query").ifEmpty { o.optString("browseId") }
            synchronized(asked) { asked += q }
            pages[q]?.let { return HttpResponse(200, it) }
            val rows = searches[q] ?: return HttpResponse(200, "{}")
            return HttpResponse(200, """{"contents":[${rows.joinToString(",")}]}""")
        }
    }
    private fun asks(q: String) = synchronized(asked) { asked.count { it == q } }

    @Test fun anAlbumAndAnArtistAreOnePageOnEverySource() {
        val f = Fixtures("unified_places")
        f.library()
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        ArtistArt.net = ArtistArt.Net { _, _ -> null }
        val keptDir = File(f.ctx.filesDir, "places_keep").also { it.deleteRecursively() }
        ArtistKeep.use(ArtistKeep(File(keptDir, "a"), File(keptDir, "b")))
        UnifiedPlaces.clear()
        YtmPages.clear()
        YtmPages.catalog = { YtmCatalog(http, "ko", "KR") }
        val m = f.model
        val rows = { MatrixCursor(PhoneLibrary.COLUMNS).apply {
            addRow(arrayOf<Any?>(1L, "Phone Song", "IVE", "IVE EP", 10L, 200_000L, 300L, 1, "IVE"))
            addRow(arrayOf<Any?>(2L, "Phone Song 2", "IVE", "IVE EP", 10L, 200_000L, 300L, 2, "IVE"))
        } }
        PhoneLibrary(f.ctx, Executor { it.run() }, f.prefs, rows = rows, permitted = { true }).also { it.load(); m.local = it }

        // (IU on Spotify is 아이유 on YouTube Music, by the same songs)
        val iu = listOf(Fixtures.track("iu1", "Good Day", "IU"), Fixtures.track("iu2", "Palette", "IU"))
        f.ok("/artists/iu", Fixtures.artist("iu", "IU").toString())
        f.ok("/artists/iu/top-tracks?market=from_token", JSONObject().put("tracks", JSONArray(iu)).toString())
        searches["Good Day IU"] = listOf(row("ytm_cover01", "Good Day (Cover)", text("IU", "UCCOVER")), row("ytm_other01", "Good Day", text("Nappy Roots", "UCNAPPY")),
            row("ytm_goodday", "Good Day", text("아이유", "UCIU")))
        pages["UCIU"] = artistPage("아이유", row("ytm_goodday", "Good Day", text("아이유", "UCIU")), row("ytm_celebr1", "Celebrity", text("아이유", "UCIU")))
        // (another IVE, whose songs are others)
        searches["Supernova Love IVE"] = listOf(row("ytm_wrong01", "Supernova Love", text("DJ Someone", "UCDJ")), row("ytm_wrong02", "Mannequin", text("IVE", "UCOTHERIVE")))
        // (the album, among another edition and another artist's)
        searches["Album Supernova Love IVE"] = listOf(albumRow("MPREb_DELUXE", "Album Supernova Love (Deluxe)", "앨범 • IVE • 2024"),
            albumRow("MPREb_OTHER", "Album Supernova Love", "앨범 • Someone • 2020"), albumRow("MPREb_RIGHT", "Album Supernova Love", "앨범 • IVE • 2024"))
        pages["MPREb_RIGHT"] = albumPage("Album Supernova Love", "IVE", "UCIVE", row("ytm_t1xxxxx", "Supernova Love", text("")), row("ytm_t2xxxxx", "YTM Only Song", text("")))
        f.ok("/albums/b2", Fixtures.album("b2", "THE BOOK", "YOASOBI").put("tracks", JSONObject(Fixtures.page(Fixtures.track("t3", "アイドル", "YOASOBI")))).toString())

        m.pickMode(BrowseMode.UNIFIED)
        m.select(Tab.LIBRARY)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val played = ArrayList<String>()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += contextUri }
            override fun playUris(uris: List<String>, index: Int) { played += "$uris" }
            override fun playYtm(songs: List<com.oneuibook.siren.next.ytm.YtmItem>, index: Int, placeUri: String?, placeTitle: String?) { played += "ytm:" + songs[index].id }
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        settle()
        val device = f.ctx.getString(R.string.source_local)

        // ---- an album
        m.openItem(BrowseItem("album", "al_t1", "spotify:album:al_t1", "Album Supernova Love", "IVE", "https://i.scdn.co/image/al_t1"), null); settle()
        shot("1_album_spotify")
        assertTrue("${texts()}", texts().containsAll(listOf("Spotify", "YouTube Music", "밤양갱")))
        assertEquals("nothing is asked before a tap", 0, asks("Album Supernova Love IVE"))
        tap("YouTube Music")
        shot("2_album_ytm")
        assertTrue("YouTube Music's own of the album: ${texts()}", "YTM Only Song" in texts() && "밤양갱" !in texts())
        assertEquals("in the page's place", 1, m.stack().size)
        tap("YTM Only Song")
        assertEquals("ytm:ytm_t2xxxxx", played.last())
        tap("Spotify")
        assertTrue("${texts()}", "밤양갱" in texts())
        tap("YouTube Music")
        assertEquals("found once, known after", 1, asks("Album Supernova Love IVE"))
        assertFalse("nor is Spotify asked for what it was opened from: ${f.sent}", f.sent.any { "/search" in it })
        m.back(); settle()
        assertEquals("Back goes where the album was opened from", 0, m.stack().size)

        // ---- an album that isn't there
        m.openItem(BrowseItem("album", "b2", "spotify:album:b2", "THE BOOK", "YOASOBI"), null); settle()
        tap("YouTube Music")
        assertEquals("${m.menu.notice}", R.string.place_none, m.menu.notice)
        assertTrue("the page stays: ${texts()}", "アイドル" in texts())
        m.back(); settle()

        // ---- an artist by the other script's name, told by a song
        m.openItem(Items.item(Fixtures.artist("iu", "IU"))!!, null); settle()
        assertFalse("no songs of this one on the device: ${texts()}", device in texts())
        tap("YouTube Music")
        shot("3_artist_ytm")
        assertTrue("${texts()}", "Celebrity" in texts() && "Palette" !in texts())
        assertEquals("UCIU", (m.stack().single() as Route.Artist).item.id)
        m.back(); settle()
        UnifiedPlaces.clear()
        m.openItem(Items.item(Fixtures.artist("iu", "IU"))!!, null); settle()
        tap("YouTube Music")
        assertTrue("${texts()}", "Celebrity" in texts())
        assertEquals("kept with the artist's record", 1, asks("Good Day IU"))
        assertEquals("on the disk too", mapOf("spotify" to "iu", "ytm" to "UCIU"), ArtistKeep(File(keptDir, "a"), File(keptDir, "b")).places("UCIU"))
        tap("Spotify")
        assertTrue("and back: ${texts()}", "Palette" in texts())
        m.back(); settle()

        // ---- an artist whose name another has too, with songs on the device
        m.openItem(Items.item(Fixtures.artist("a1", "IVE"))!!, null); settle()
        shot("4_artist_device_row")
        tap("YouTube Music")
        assertEquals("another artist of the name is not taken: ${texts()}", R.string.place_none, m.menu.notice)
        assertEquals("a1", (m.stack().single() as Route.Artist).item.id)
        tap(device)
        assertTrue("${texts()}", "Phone Song 2" in texts())
        shot("5_artist_device")
        assertEquals("the device's songs are a page of their own", 2, m.stack().size)

        // ---- a source alone: as before
        m.pickSource(com.oneuibook.siren.next.state.Source.SPOTIFY)
        m.select(Tab.HOME)
        m.openItem(Items.item(Fixtures.artist("a1", "IVE"))!!, null); settle()
        assertFalse("${texts()}", "YouTube Music" in texts() || device in texts())
    }
}
