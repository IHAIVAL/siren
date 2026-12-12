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
    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }
    private val originalFetch = Images.fetch

    @After fun back() { Images.fetch = originalFetch; ColourKeep.use(null) }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    protected fun run(name: String, wide: Boolean) {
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
        m.open(Route.Detail(BrowseItem("album", "al_t1", "spotify:album:al_t1", "Album Supernova Love", "IVE", "https://i.scdn.co/image/al_t1")))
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
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class AlbumPageTest : AlbumPageShot() {
    @Test fun narrowAlbumPage() = run("narrow", wide = false)
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w900dp-h1000dp-night-xxhdpi")
class AlbumPageWideTest : AlbumPageShot() {
    @Test fun wideAlbumPage() = run("wide", wide = true)
}
