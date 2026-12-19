package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * 2.11.1 (user 12-15 "최근재생 8개도 꽤 적은거 같은데 모두 보기 창 넣어서 더 많이 볼수있게", mockup picked "이대로"): home's
 * 최근 재생 keeps eight; its "›" page shows them all, up to [RECENT_ALL], as the same tiles.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class RecentAllPageTest {
    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    @Test fun thePageShowsMoreThanHomesEight() {
        val f = Fixtures("recent_all_page")
        f.library()
        f.ok(HomeRows.RECENT, "{\"items\":[]}")
        val m = f.model
        for (i in 14 downTo 1) m.notePlaying("spotify:album:al$i", "Album $i", "https://i.scdn.co/image/al$i")
        assertEquals("all fourteen kept", 14, m.seen().size)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { CompositionLocalProvider(LocalLook provides Look(dark = true)) { Page(m, actions, Route.Recent, PaddingValues()) } }
        repeat(30) { Thread.sleep(10); ShadowLooper.idleMainLooper(30, java.util.concurrent.TimeUnit.MILLISECONDS) }
        val r = root(act.window.decorView)!!
        r.measureAndLayoutForTest()
        val nodes = all(r.semanticsOwner.unmergedRootSemanticsNode)
        val tiles = nodes.count { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_RECENT }
        assertTrue("more than home's eight: $tiles", tiles > RECENT_HOME)
        assertEquals("all fourteen", 14, tiles)
    }
}
