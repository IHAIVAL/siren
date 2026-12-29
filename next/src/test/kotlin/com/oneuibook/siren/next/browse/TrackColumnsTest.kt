package com.oneuibook.siren.next.browse

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * 0.0.9 feedback 4 ("최근 들은 곡 카드 크기 계속 바뀜", recording: the 폴드 울트라's "최근·많이 들은 곡" cards 477 px in the
 * split, 501 px in the full window): the cards are laid out in the page beside the player and in the whole window, and
 * are as wide in both; a phone keeps its one card a page wide.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w823dp-h707dp-mdpi")
class TrackColumnsTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    /** (user 12-29 "조금 줄이고 두개가 보여도 될거같은데", "빈공간이 믾을때만") Beside a foldable's sidebar, open or narrow, two stand; in the half page beside the panel the one, as it was. */
    @Test fun twoWhereMuchIsLeftEmpty() {
        for (win in listOf(873f, 933f)) {
            for (side in listOf(264f, 76f)) TrackGrid.grid(win - side - 6f - 2 * PAGE_MARGIN, win).let { g ->
                assertEquals("$win beside $side: $g", 2, g.per); assertTrue("$g", g.colW >= TrackGrid.LEAST)
                assertEquals("they fill it", win - side - 6f - 2 * PAGE_MARGIN, 2 * g.colW + g.gap, 0.1f) }
            val half = (win - com.oneuibook.siren.next.layout.SplitShare.BAND) / 2f - 2 * PAGE_MARGIN
            assertEquals(TrackGrid.Grid(1, half, TrackGrid.GAP), TrackGrid.grid(half, win))
        }
    }

    @Test fun cardsKeepTheirWidthBesideThePlayerAndInTheWholeWindow() {
        val items = (1..12).map { i -> BrowseItem("track", "t$i", "spotify:track:t$i", "Song $i", "Artist") }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        var page by mutableFloatStateOf(823f)
        var winW by mutableFloatStateOf(823f)
        act.setContent {
            CompositionLocalProvider(LocalWin provides Win(winW, 707f)) {
                Box(Modifier.width(page.dp)) { TrackColumns(items, { false }) {} }
            }
        }
        fun cols(): List<Float> {
            ShadowLooper.idleMainLooper()
            val r = root(act.window.decorView)!!
            r.measureAndLayoutForTest()
            return all(r.semanticsOwner.unmergedRootSemanticsNode).filter { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_TRACK_COL }
                .map { it.boundsInRoot.width }
        }
        val full = cols()
        // the page beside the player: half the window less the band between them (5:5 split)
        page = (823f - com.oneuibook.siren.next.layout.SplitShare.BAND) / 2f
        val split = cols()
        assertTrue("cards drawn: $full / $split", full.isNotEmpty() && split.isNotEmpty())
        assertEquals("as wide beside the player as in the whole window: $split vs $full", full.first(), split.first(), 0.5f)
        assertTrue("two across the whole window: $full", full.size >= 2)
        // a phone: one card, the page's width
        winW = 411f; page = 411f
        val phone = cols()
        assertEquals(411f - PAGE_MARGIN * 2, phone.first(), 1.5f)
    }
}
