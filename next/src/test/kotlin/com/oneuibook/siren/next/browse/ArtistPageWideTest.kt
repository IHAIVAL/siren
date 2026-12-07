package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.keep.ArtistKeep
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
 * G12 12-2, the artist page's wide arrangement, in a JVM of its own (a second page shot in one class stayed on the first
 * screen under Robolectric). The rest as ArtistPageTest's: ARTIST_PAGE_PLAN A3–A6, checked on what is drawn (one activity, its own JVM, as ListingRetryTest): Apple's photo and
 * logo on the artist page with its colour as the page's; shuffle · play · follow centred under it and doing what they
 * did; the name in big letters where Apple has no logo; a light page's dark text and dark accent (3:1 rule); the head
 * centred at the split's width; a kept record drawing the page's colour on the first frame with nothing asked of
 * Apple; the kept colours of a picture laying an album page's wash before its picture is read.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class ArtistPageWideTest {
    private val played = ArrayList<String>()
    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) { played += "ctx:$contextUri" }
        override fun playUris(uris: List<String>, index: Int) { played += "uris:" + uris.size }
        override fun openPlayer() {}
        override fun login() {}
    }
    private val asked = ArrayList<String>()
    private var page = "page_vaundy.html"
    private val original = ArtistArt.net
    private val originalFetch = Images.fetch

    @After fun back() { ArtistArt.net = original; Images.fetch = originalFetch; ArtistKeep.use(null); ColourKeep.use(null) }

    private fun res(n: String) = javaClass.classLoader!!.getResourceAsStream("apple-artist/$n")!!.readBytes()

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    /**
     * (G12 12-2) The wide arrangement on a page at least 600dp wide: the newest release and the popular songs side by
     * side under the head (their titles at the same height, the fourth song at the first one's height in the next
     * card), the releases in rails of their own with no chip row, and the arrangement going by the width the page is
     * going to while the player opens beside it — once, not twice.
     */
    @Test
    @Config(sdk = [35], qualifiers = "w800dp-h2000dp-night-xxhdpi")
    fun wideArtistPage() {
        val f = Fixtures("artist_wide")
        f.library()
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        val keep = ArtistKeep(File(f.ctx.filesDir, "aw_keep").apply { deleteRecursively() }, File(f.ctx.cacheDir, "aw_keep").apply { deleteRecursively() })
        ArtistKeep.use(keep)
        // (Apple is not part of this check: the head draws Spotify's photo)
        ArtistArt.net = ArtistArt.Net { url, _ -> asked += url; ArtistArt.Got(404, null) }
        val m = f.model
        var k by mutableStateOf(0f)
        val split = SplitMove({ k }, 420f)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalSplitMove provides split) {
                BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp))
            }
        }
        fun settle(n: Int = 80) = repeat(n) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun tag(t: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }
        // where a text is laid, unclipped: the songs' next card sits mostly past the row's edge, where boundsInRoot is empty
        fun text(s: String) = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text == s } == true }
            ?.let { androidx.compose.ui.geometry.Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        val problems = ArrayList<String>()
        fun check(id: String, ok: Boolean, detail: String) { if (!ok) problems += "$id: $detail" }
        val ar = Items.of(JSONArray().put(JSONObject(f.answers.getValue("/artists/a1")().body))).first()
        m.select(Tab.HOME)
        m.open(Route.Artist(ar))
        settle(160)
        run {
            val v = act.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "artist_wide.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val latestHead = tag(TAG_ARTIST_LATEST_HEAD)?.boundsInRoot
        val topHead = tag(TAG_ARTIST_TOP_HEAD)?.boundsInRoot
        check("12-2 two columns", latestHead != null && topHead != null, "both column titles there ($latestHead, $topHead)")
        if (latestHead != null && topHead != null) {
            check("12-2 same height", abs(latestHead.top - topHead.top) < 1.5f, "titles at ${latestHead.top} and ${topHead.top}")
            check("12-2 sides", latestHead.left < topHead.left, "the newest release at the left of the popular songs")
        }
        check("12-2 release card", tag(TAG_ARTIST_LATEST) != null, "the newest release's card is there")
        // the popular songs: ten in cards of three, paged sideways — the fourth row sits at the first row's height
        val row1 = text("Supernova Love")
        val row4 = text("Shooting Star")
        check("12-2 paged songs", row1 != null && row4 != null && abs(row1.top - row4.top) < 2f && row4.left > row1.right,
            "song 1 at $row1, song 4 at $row4 (the next card, same height)")
        // the releases in rails of their own, no chip row
        check("12-2 rails", text(f.ctx.getString(R.string.albums)) != null && text(f.ctx.getString(R.string.singles_eps)) != null,
            "Albums and Singles & EPs rails")
        check("12-2 no chips", nodes().none { it.config.getOrNull(SemanticsProperties.Text)?.any { t -> t.text.startsWith(f.ctx.getString(R.string.discography)) } == true },
            "no discography chip row in the wide arrangement")
        // (12-2 rule 1) the split's way open: the arrangement takes the width the page is going to, and changes once
        k = 0.4f
        settle(20)
        val mid = tag(TAG_ARTIST_LATEST_HEAD) == null
        k = 1f
        settle(20)
        val end = tag(TAG_ARTIST_LATEST_HEAD) == null
        check("12-2 split once", mid && end, "the narrow arrangement from the first moved frame on (mid $mid, end $end)")
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
