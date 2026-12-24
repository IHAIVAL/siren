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
import com.oneuibook.siren.next.spotify.HttpResponse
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

/**
 * 0.0.12 feedback D+ ("플레이리스트 목록 '불러오지 못했어요. 연결을 확인하고 다시 시도해 주세요.' 다시 시도 없음"): a
 * library list that could not load says so with a button to try again, and the button loads it. (Its own JVM, run with
 * the behaviour test: a page's own loading runs only in the first activity a JVM shows under Robolectric.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class ListingRetryTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }

    @Test fun aListThatFailedHasAButtonThatLoadsIt() {
        val f = Fixtures("listing_retry")
        f.answers["/me/playlists?limit=50"] = { HttpResponse(500, "{}") }
        val m = f.model
        m.select(Tab.LIBRARY)
        m.open(Route.Listing("Playlists", "playlists"))
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp), cover = listOf(0xFFD03A4A.toInt(), 0xFF3050C0.toInt())) }
        fun settle() = repeat(80) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        settle()
        val retry = nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_RETRY }
        assertTrue("says it could not load: ${texts()}", texts().any { it == f.ctx.getString(com.oneuibook.siren.next.R.string.load_failed) })
        assertTrue("a button to try again", retry != null)
        f.ok("/me/playlists?limit=50", JSONObject().put("items", JSONArray().put(Fixtures.playlist("p9", "Retried list"))).toString())
        fun clickable(n: SemanticsNode): SemanticsNode? =
            if (n.config.getOrNull(SemanticsActions.OnClick) != null) n else n.children.firstNotNullOfOrNull { clickable(it) }
        clickable(retry!!)!!.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
        assertTrue("loaded after the button: ${texts()}", texts().any { it == "Retried list" })
        val v = act.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        File(File("build/outputs/ui-screens").apply { mkdirs() }, "listing_retry.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
