package com.oneuibook.siren.next.browse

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
import com.oneuibook.siren.next.local.LocalLibrary
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.Http
import com.oneuibook.siren.next.spotify.HttpResponse
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ui.SongInfoRig
import com.oneuibook.siren.next.ytm.YtmCatalog
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * An album's and an artist's page of the phone's own music (3.16.0, UNIFIED_GAPS_PLAN 1 item 6): the heads the services'
 * pages have, over the songs, the sorts and what the files say; the artist's photo and words from YouTube Music, found by
 * the songs, unless the settings keep YouTube Music out. (In a JVM of its own: see [ListingRetryTest].)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-xxhdpi")
class LocalGroupPagesTest {
    private lateinit var act: ComponentActivity
    private val originalYtm = YtmPages.catalog
    private val originalFetch = Images.fetch
    private val rig = SongInfoRig("local_groups")
    private val m get() = rig.m
    private val played = ArrayList<String>()
    private val asked = java.util.Collections.synchronizedList(ArrayList<String>())

    /** (an earlier test's screen, taken down after its end, leaves the dispatcher waiting: [Frames.fresh]) */
    @Before fun fresh() = Frames.fresh()

    @After fun back() {
        // (the page let go: it would ask again when the next test turns the setting on)
        act.setContent {}; ShadowLooper.idleMainLooper(); act.finish()
        rig.close(); YtmPages.catalog = originalYtm; YtmPages.clear(); Images.fetch = originalFetch; ArtistKeep.use(null); UnifiedPlaces.clear()
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun settle() = repeat(60) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
    private fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
    private fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
    private fun says(n: SemanticsNode, what: String) = n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == what } == true ||
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it == what } == true
    private fun tap(what: String) {
        var at: SemanticsNode? = nodes().firstOrNull { says(it, what) }
        while (at != null && at.config.getOrNull(SemanticsActions.OnClick) == null) at = at.parent
        assertTrue("no '$what' to tap in ${texts()}", at != null)
        at!!.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }
    /** The page moved up by [dp]. */
    private fun scroll(dp: Int) {
        nodes().last { it.config.getOrNull(SemanticsActions.ScrollBy) != null && (it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null) }
            .config[SemanticsActions.ScrollBy].action!!.invoke(0f, dp * act.resources.displayMetrics.density)
        settle()
    }
    private fun shot(name: String) {
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "local_group_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun run(text: String, to: String? = null) = """{"text":"$text"${if (to == null) "" else ""","navigationEndpoint":{"browseEndpoint":{"browseId":"$to"}}"""}}"""
    private fun row(id: String, title: String, artist: String, to: String) = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},"flexColumns":[
        {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${run(title)}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${run(artist, to)}]}}}],
        "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"3:45"}]}}}]}}"""

    private fun start() {
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        val dir = File(rig.f.ctx.filesDir, "local_groups").also { it.deleteRecursively() }
        ArtistKeep.use(ArtistKeep(File(dir, "a"), File(dir, "b")))
        UnifiedPlaces.clear(); YtmPages.clear()
        // (another Vaundy first, whose song is not one of these; then the one)
        YtmPages.catalog = { YtmCatalog(Http { _, _, _, body ->
            val o = JSONObject(body ?: "{}")
            val q = o.optString("query").ifEmpty { o.optString("browseId") }
            asked += q
            HttpResponse(200, when {
                q.endsWith(" Vaundy") -> """{"contents":[${row("aaaaaaaaaaa", "Mannequin", "Vaundy", "UCOTHER")},${row("bbbbbbbbbbb", q.removeSuffix(" Vaundy"), "Vaundy", "UCVAUNDY")}]}"""
                q == "UCVAUNDY" -> """{"header":{"musicImmersiveHeaderRenderer":{"title":{"runs":[${run("Vaundy")}]},"description":{"runs":[${run("일본의 싱어송라이터. 2019년 데뷔.")}]},
                    "monthlyListenerCount":{"runs":[${run("월간 청취자 612만명")}]},
                    "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"https://yt3.googleusercontent.com/vaundy=w540-h225","width":540,"height":225}]}}}}},
                    "contents":{"sectionListRenderer":{"contents":[{"musicShelfRenderer":{"title":{"runs":[${run("노래")}]},"contents":[${row("bbbbbbbbbbb", "踊り子", "Vaundy", "UCVAUNDY")}]}}]}}}"""
                else -> "{}"
            })
        }, "ko", "KR") }
        m.local = rig.app.library
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += "context $contextUri" }
            override fun playUris(uris: List<String>, index: Int) { played += "uris $uris" }
            override fun playLocal(ids: List<String>, index: Int, key: String?, title: String?, shuffle: Boolean) { played += "$key '$title' $ids from $index" + if (shuffle) " shuffled" else "" }
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt())) }
        settle()
    }

    @Test fun theAlbumsAndTheArtistsPage() {
        start()
        val album = LocalPages.groups(rig.app.library.songs, true).single { it.title == "strobo" }
        m.openItem(album, null); settle()
        shot("1_album")
        assertTrue("${texts()}", texts().containsAll(listOf("strobo", "Vaundy")))
        assertTrue("what the files say: ${texts()}", texts().any { it.startsWith("J-Pop · 2020 · FLAC · ") && it.endsWith("MB") })
        tap(rig.f.ctx.getString(R.string.play))
        assertEquals("in track order", "${album.uri} 'strobo' [local:1, local:4] from 0", played.last())
        scroll(420)
        shot("2_album_songs")
        val songs = { texts().filter { it == "踊り子" || it == "怪獣の花唄" } }
        assertEquals(listOf("踊り子", "怪獣の花唄"), songs())
        assertTrue("with their numbers, and how many: ${texts()}", texts().containsAll(listOf("1", "9")) && texts().any { it.startsWith(rig.f.ctx.getString(R.string.n_tracks, 2)) })
        tap(rig.f.ctx.getString(R.string.sort_duration))
        tap("怪獣の花唄")
        assertTrue("from the row, as sorted: ${played.last()}", played.last().startsWith("${album.uri} 'strobo' ") && played.last().let { p ->
            p.substringAfter("from ").toInt() == p.substringAfter('[').substringBefore(']').split(", ").indexOf("local:4") })
        assertTrue("an album asks YouTube Music nothing: $asked", asked.isEmpty())
        scroll(-2000)

        // ---- its artist
        tap("Vaundy")
        shot("3_artist")
        assertEquals(Route.Detail::class, m.stack().last()::class)
        assertEquals(LocalLibrary.TYPE_ARTIST, (m.stack().last() as Route.Detail).item.type)
        assertTrue("found by a song, the other of the name left: $asked", asked.any { it.endsWith(" Vaundy") } && "UCVAUNDY" in asked && "UCOTHER" !in asked)
        nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_ARTIST_PLAY }.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
        assertTrue(played.last(), played.last().startsWith((m.stack().last() as Route.Detail).item.uri + " 'Vaundy' "))
        scroll(1500)
        shot("4_artist_about")
        assertTrue("${texts()}", texts().any { "일본의 싱어송라이터" in it })
    }

    @Test fun withoutYouTubeMusicTheArtistIsThePhonesAlone() {
        start()
        Looks.set(m.prefs, Looks.INFO_YTM, false)
        val artist = LocalPages.groups(rig.app.library.songs, false).single { it.title == "Vaundy" }
        m.openItem(artist, null); settle()
        assertTrue("${texts()}", "Vaundy" in texts() && "踊り子" in texts())
        assertTrue("$asked", asked.isEmpty())
        assertFalse(texts().any { "싱어송라이터" in it })
    }
}
