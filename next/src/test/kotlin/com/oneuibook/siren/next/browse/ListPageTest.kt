package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.keep.ColourKeep
import org.json.JSONArray
import org.json.JSONObject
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

/** A service's playlist and a show, each class in a JVM of its own as [AlbumPageTest]. */
abstract class ListPageShot : AlbumPageShot() {
    /** A YouTube Music playlist in InnerTube's shape, with a picture of its own or without. */
    private fun ytmList(cover: Boolean): String {
        fun th(name: String, w: Int) = """"thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[{"url":"https://lh3.googleusercontent.com/$name=w$w-h$w","width":$w}]}}}"""
        val rows = (1..3).joinToString(",") { """{"musicResponsiveListItemRenderer":{${th("SONG$it", 60)},"playlistItemData":{"videoId":"vid_vaundy$it"},
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Song $it"}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Vaundy"}]}}}],
            "fixedColumns":[{"musicResponsiveListItemFixedColumnRenderer":{"text":{"runs":[{"text":"3:00"}]}}}]}}""" }
        return """{"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
            {"musicResponsiveHeaderRenderer":{"title":{"runs":[{"text":"Presenting Vaundy"}]},"subtitle":{"runs":[{"text":"재생목록"},{"text":" • "},{"text":"2026"}]}
            ${if (cover) "," + th("LIST", 226) else ""}}}]}}}}],
            "secondaryContents":{"sectionListRenderer":{"contents":[{"musicPlaylistShelfRenderer":{"contents":[$rows]}}]}}}}}"""
    }

    /**
     * User 12-25 "통합에서 앨범 풀스크린 안되는거 꽤 있네": a service's playlist and a show have the album page's look: the
     * cover across the top (wide: left of the names), the page in its colour, share and ⋮ in the bar, ＋ with what the
     * older head's ⋯ had, the count under the songs. Without a picture of its own, its first song's.
     */
    protected fun list(kind: String, wide: Boolean, cover: Boolean = true) {
        val asked = java.util.Collections.synchronizedList(ArrayList<String>())
        val ytm = kind == "ytm"
        if (ytm) YtmPages.catalog = { com.oneuibook.siren.next.ytm.YtmCatalog(object : com.oneuibook.siren.next.spotify.Http {
            override fun request(method: String, url: String, headers: Map<String, String>, body: String?) = com.oneuibook.siren.next.spotify.HttpResponse(200, ytmList(cover))
        }, "ko", "KR") }
        val name = "list_${kind}_${if (wide) "wide" else "narrow"}${if (cover) "" else "_bare"}"
        val f = Fixtures(name)
        f.library()
        Images.fetch = { asked += it; Fixtures.fakeImage(it) }
        Images.dir = null
        ColourKeep.use(ColourKeep(File(f.ctx.filesDir, "$name.json").apply { delete() }))
        val m = f.model
        m.playlists = com.oneuibook.siren.next.playlist.UnifiedPlaylists(File(f.ctx.cacheDir, name).apply { deleteRecursively(); mkdirs() }, { "Liked" })
        val songs = (1..3).map { Fixtures.track("t$it", "Song $it", "Vaundy") }
        f.ok("/playlists/p1", Fixtures.playlist("p1", "Presenting Vaundy", "Dana").put("items", JSONObject().put("total", 3).put("items", JSONArray(songs.map { JSONObject().put("item", it) }))).toString())
        f.ok("/shows/s1/episodes?limit=50", Fixtures.page(*songs.map { it.put("type", "episode") }.toTypedArray()))
        val own = if (cover) "https://i.scdn.co/image/p1" else null
        val item = when (kind) {
            "ytm" -> com.oneuibook.siren.next.ytm.Ytm.item(com.oneuibook.siren.next.ytm.YtmItem(com.oneuibook.siren.next.ytm.YtmKind.PLAYLIST, "VLPLX", "Presenting Vaundy"))
            "show" -> BrowseItem("show", "s1", "spotify:show:s1", "Presenting Vaundy", "Dana", own)
            else -> BrowseItem("playlist", "p1", "spotify:playlist:p1", "Presenting Vaundy", "Dana", own)
        }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        fun settle(n: Int) = repeat(n) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun tag(t: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }?.boundsInRoot
        fun text(s: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text.contains(s) } == true }?.boundsInRoot
        fun str(id: Int, vararg a: Any) = f.ctx.getString(id, *a)
        m.select(Tab.HOME); m.open(Route.Detail(item)); settle(160)
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val w = v.width.toFloat()
        val problems = ArrayList<String>()
        fun check(id: String, ok: Boolean, detail: Any? = "") { if (!ok) problems += "$id: $detail" }
        val hero = tag(TAG_ALBUM_HERO); val play = tag(TAG_ALBUM_PLAY); val title = text("Presenting Vaundy")
        if (hero == null || play == null || title == null) problems += "not the album page's head: cover=$hero play=$play title=$title"
        else if (wide) check("title right of the cover", title.left >= hero.right, "title=$title cover=$hero")
        else {
            check("cover edge to edge", hero.left <= 0.5f && abs(hero.width - w) < 2f && hero.top <= 0.5f, "cover=$hero page=$w")
            check("title under the cover", title.top >= hero.bottom - 2f, "title=$title cover=$hero")
        }
        val px = b.getPixel(v.width / 2, ((play?.bottom ?: 0f) + 40f).toInt().coerceAtMost(v.height - 1)) and 0xFFFFFF
        check("the page in the cover's colour", px != 0x010102 && px != 0, Integer.toHexString(px))
        check("whose it is", text(if (ytm) "2026" else "Dana") != null)
        check("the count", text(str(if (kind == "show") com.oneuibook.siren.next.R.string.n_episodes else com.oneuibook.siren.next.R.string.n_tracks, 3)) != null)
        check("share", nodes().any { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == str(com.oneuibook.siren.next.R.string.share) })
        if (!cover) check("the first song's picture", asked.any { if (ytm) it.contains("SONG1=w1080") else it.endsWith("/al_t1") }, asked)
        if (kind != "show") {
            nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_ALBUM_ADD }?.config
                ?.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action?.invoke()
            settle(40)
            for (row in listOf(com.oneuibook.siren.next.R.string.upl_add_all, com.oneuibook.siren.next.R.string.upl_bring)) check("in the ＋'s sheet", text(str(row)) != null, str(row))
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class ListPageTest : ListPageShot() {
    @Test fun narrow() = list("spotify", wide = false)
    @Test fun withoutAPicture() = list("spotify", wide = false, cover = false)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class ListPageYtmTest : ListPageShot() {
    @Test fun narrow() = list("ytm", wide = false)
    @Test fun withoutAPicture() = list("ytm", wide = false, cover = false)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class ListPageShowTest : ListPageShot() {
    @Test fun narrow() = list("show", wide = false)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w900dp-h1000dp-night-xxhdpi")
class ListPageWideTest : ListPageShot() {
    @Test fun spotify() = list("spotify", wide = true)
    @Test fun ytm() = list("ytm", wide = true)
}
