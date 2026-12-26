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
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.keep.ColourKeep
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * b83 album page (user 12-12 "앨범창 디자인", Apple Music's album page): drawn from what is shown. Narrow: the cover
 * across the page's top edge to edge, the title centred under it, shuffle · play · ＋ centred and not stretched across
 * the page, the page in the cover's colour, songs by their own artist only where it is not the album's. Wide (the
 * second class, its own JVM): the cover left, the title right of it, play not stretched (screenshot 4 of 12-12: 재생
 * and 셔플 ran across the whole width).
 */
abstract class AlbumPageShot {
    /** What a YouTube Music page asked to play: the songs' ids, the index, the place. */
    private var ytmPlayed: Triple<List<String>, Int, String?>? = null
    protected val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun playYtm(songs: List<com.oneuibook.siren.next.ytm.YtmItem>, index: Int, placeUri: String?, placeTitle: String?) {
            ytmPlayed = Triple(songs.map { it.id }, index, placeUri)
        }
        override fun openPlayer() {}
        override fun login() {}
    }
    private val originalFetch = Images.fetch
    private val originalYtm = YtmPages.catalog

    @After fun back() { Images.fetch = originalFetch; ColourKeep.use(null); YtmPages.catalog = originalYtm; YtmPages.clear() }

    protected fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    protected fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }

    /** A YouTube Music album in InnerTube's shape: the same songs as the Spotify one above (IVE, a guest on the second). */
    private fun ytmAlbum(): String {
        fun row(id: String, title: String, artist: String, len: String) = """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"$id"},
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$artist"}]}}}],
            "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"$len"}]}}}]}}"""
        return """{"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicResponsiveHeaderRenderer":{"title":{"runs":[{"text":"Album Supernova Love"}]},
             "subtitle":{"runs":[{"text":"앨범"},{"text":" • "},{"text":"2024"}]},
             "straplineTextOne":{"runs":[{"text":"IVE","navigationEndpoint":{"browseEndpoint":{"browseId":"UCIVE"}}}]},
             "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"https://lh3.googleusercontent.com/SUPERNOVA=w226-h226","width":226}]}}}}}]}}}}],
            "secondaryContents":{"sectionListRenderer":{"contents":[{"musicShelfRenderer":{"contents":[
            ${row("ytm_t1", "Supernova Love", "", "3:01")},${row("ytm_t2", "Guest Song", "Someone", "2:58")},
            ${row("ytm_t3", "Third", "", "3:10")},${row("ytm_t4", "Fourth", "", "3:20")}]}}]}}}}}"""
    }

    protected fun run(name: String, wide: Boolean, ytm: Boolean = false) {
        ytmPlayed = null
        if (ytm) YtmPages.catalog = { com.oneuibook.siren.next.ytm.YtmCatalog(object : com.oneuibook.siren.next.spotify.Http {
            override fun request(method: String, url: String, headers: Map<String, String>, body: String?) =
                com.oneuibook.siren.next.spotify.HttpResponse(200, ytmAlbum())
        }, "ko", "KR") }
        val f = Fixtures("album_$name")
        f.library()
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        ColourKeep.use(ColourKeep(File(f.ctx.filesDir, "album_colours_$name.json").apply { delete() }))
        // (a song with a guest: its artist line shows; the album's own artist's songs show none)
        val tracks = listOf(Fixtures.track("t1", "Supernova Love", "IVE"), Fixtures.track("t2", "Guest Song", "Someone"),
            Fixtures.track("t3", "Third", "IVE"), Fixtures.track("t4", "Fourth", "IVE"))
        f.ok("/albums/al_t1", Fixtures.album("al_t1", "Album Supernova Love", "IVE").put("genres", JSONArray().put("K-Pop"))
            .put("tracks", JSONObject(Fixtures.page(*tracks.toTypedArray()))).toString())
        val m = f.model
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        fun settle(n: Int = 80) = repeat(n) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun tag(t: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }?.boundsInRoot
        fun text(s: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == s } == true }?.boundsInRoot
        m.select(Tab.HOME)
        if (ytm) {
            // (YTM mode: the same album page, read from YouTube Music; the card that opened it had only the title)
            m.open(Route.Detail(com.oneuibook.siren.next.ytm.Ytm.item(com.oneuibook.siren.next.ytm.YtmItem(
                com.oneuibook.siren.next.ytm.YtmKind.ALBUM, "MPREb_SUPERNOVA", "Album Supernova Love"))))
        } else m.open(Route.Detail(BrowseItem("album", "al_t1", "spotify:album:al_t1", "Album Supernova Love", "IVE", "https://i.scdn.co/image/al_t1")))
        settle(160)
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "album_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val w = v.width.toFloat()
        val problems = ArrayList<String>()
        fun check(id: String, ok: Boolean, detail: String) { if (!ok) problems += "$id: $detail" }
        val hero = tag(TAG_ALBUM_HERO); val play = tag(TAG_ALBUM_PLAY); val shuffle = tag(TAG_ALBUM_SHUFFLE); val title = text("Album Supernova Love")
        check("hero", hero != null, "no cover")
        // (12-24: at a page about 600 wide the ＋ was cut off at the page's edge)
        val add = tag(TAG_ALBUM_ADD)
        if (!ytm) check("all of the ＋", add != null && play != null && add.left >= play.right && abs(add.width - add.height) < 2f && w - add.right > 0.02f * w, "＋=$add play=$play page=$w")
        check("play not stretched", play != null && play.width < w * 0.5f, "play=$play page=$w")
        check("shuffle beside play", shuffle != null && play != null && shuffle.right <= play.left && abs(shuffle.center.y - play.center.y) < 2f, "shuffle=$shuffle play=$play")
        if (hero != null && title != null) {
            if (wide) check("title right of the cover", title.left >= hero.right, "title=$title cover=$hero")
            else {
                check("cover edge to edge", hero.left <= 0.5f && abs(hero.width - w) < 2f && hero.top <= 0.5f, "cover=$hero page=$w")
                check("title under the cover, centred", title.top >= hero.bottom - 2f, "title=$title cover=$hero")
                check("play centred", play != null && abs(play.center.x - w / 2) < w * 0.06f, "play=$play")
            }
        } else problems += "title or cover not drawn: $title $hero"
        check("guest artist shown", text("Someone") != null, "no artist line for the guest's song")
        // (the page in the cover's colour: the area right under the names is not the theme's own black)
        val px = b.getPixel(v.width / 2, minOf(v.height - 1, ((play?.bottom ?: 0f) + 40f).toInt()))
        check("cover colour", (px and 0xFFFFFF) != 0x010102 && (px and 0xFFFFFF) != 0, "pixel ${Integer.toHexString(px)}")
        if (ytm) {
            // (play: the album's songs from YouTube Music, from the first, the album named as the place)
            check("artist from the header", text("IVE") != null, "no album artist")
            val tap = root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode.let { r -> all(r) }
                .firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_ALBUM_PLAY }
            tap?.config?.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke()
            settle(4)
            check("play", ytmPlayed == Triple(listOf("ytm_t1", "ytm_t2", "ytm_t3", "ytm_t4"), 0, "ytm:MPREb_SUPERNOVA"), "played $ytmPlayed")
        }
        if (!ytm) {
            // (2.10.2, user 12-14 "플러스 눌렀을때 스포티에 좋아요 넣는건 어디가고": ＋ likes the album on Spotify)
            f.ok("PUT /me/library?uris=spotify%3Aalbum%3Aal_t1", "{}")
            fun tapNode(pick: (SemanticsNode) -> Boolean) = nodes().firstOrNull { pick(it) && it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick) != null }
                ?.config?.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke()
            tapNode { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_ALBUM_ADD }
            settle(40)
            val like = f.ctx.getString(com.oneuibook.siren.next.R.string.album_like)
            fun has(n: SemanticsNode, t: String): Boolean = n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == t } == true || n.children.any { has(it, t) }
            check("like row in the ＋ sheet", text(like) != null, "texts: " + nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } })
            // (no shared playlists here: ＋ is there for the like alone)
            tapNode { has(it, like) }
            settle(20)
            check("liked on Spotify", f.sent.any { it == "PUT /me/library?uris=spotify%3Aalbum%3Aal_t1" }, "sent ${f.sent.takeLast(5)}")
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class AlbumPageTest : AlbumPageShot() {
    @Test fun narrowAlbumPage() = run("narrow", wide = false)
    @Test fun narrowYtmAlbumPage() = run("ytm_narrow", wide = false, ytm = true)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w900dp-h1000dp-night-xxhdpi")
class AlbumPageWideTest : AlbumPageShot() {
    @Test fun wideAlbumPage() = run("wide", wide = true)
    @Config(sdk = [35], qualifiers = "w600dp-h960dp-night-xxhdpi")
    @Test fun narrowestWideAlbumPage() = run("wide_600", wide = true)
    @Test fun wideYtmAlbumPage() = run("ytm_wide", wide = true, ytm = true)
}
