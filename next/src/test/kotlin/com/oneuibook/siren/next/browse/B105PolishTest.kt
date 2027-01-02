package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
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

/**
 * b105 round, polish items (12-13): split-view rail cards (item 7), the search's segmented sources (item 9), the
 * quality line's source mark (item 10), and the album rows on the split's way ("곡 줄바꿈이 튐").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class B105PolishTest {
    @Before fun pace() { Frames.pace(); Frames.fresh() }

    // ---- item 7: "스플릿뷰시 앨범 사이즈가 커버화면보다 커서 보이는 정보가 너무 적음"

    /** 폴드 울트라 numbers: inner ~707×823dp, its split half ~351dp; the cover screen ~369×905dp. */
    @Test fun splitHalfCardsAreAboutTheCoverScreensSize() {
        val inner = Win(707f, 823f)
        val cover = Win(369f, 905f)
        assertEquals("the whole inner window keeps its cards", 184, inner.squareDp)
        assertEquals("the whole window: railDp = squareDp", inner.squareDp, inner.railDp(707f))
        assertEquals("unknown page width: squareDp", inner.squareDp, inner.railDp(0f))
        val half = inner.railDp(351f)
        val onCover = cover.squareDp
        assertEquals("cover screen 140dp", 140, onCover)
        assertTrue("half page's cards ($half) about the cover screen's ($onCover), not 184", half in (onCover - 12)..(onCover + 4))
        // (as many across the half page as on the cover screen, ~2.3, against 1.7 before)
        val across = (351f - PAGE_MARGIN) / (half + 12f)
        assertTrue("cards across the half page: $across (1.7 before)", across >= 2.2f)
        // (never bigger than the whole window's)
        for (w in 200..900 step 50) assertTrue(inner.railDp(w.toFloat()) <= inner.squareDp)
        // (a tablet's pages beside the player keep their size: its cap)
        val tab = Win(1280f, 800f)
        assertEquals(tab.squareDp, tab.railDp(853f))
    }

    /** On the split's way the card goes from the whole window's size to the half page's with the player, never a step. */
    @Test fun railCardGoesWithTheSplitMove() {
        val k = mutableFloatStateOf(0f)
        val move = SplitMove({ k.floatValue }, 351f)
        val seen = ArrayList<Float>()
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalWin provides Win(707f, 823f), LocalSplitMove provides move, LocalPageW provides 707f) {
                val dp = rememberRailDp()
                seen += dp.value
                Box(Modifier.width(dp))
            }
        }
        Frames.run(50)
        assertEquals(184f, seen.last(), 0.5f)
        var last = seen.last()
        for (i in 1..20) {
            k.floatValue = i / 20f
            Frames.run(16)
            val now = seen.last()
            assertTrue("step $i: no jump ($last → $now)", kotlin.math.abs(now - last) <= 5f)
            last = now
        }
        assertEquals(Win(707f, 823f).railDp(351f).toFloat(), last, 0.5f)
    }

    // ---- item 10: "재생처 표시 글자로 하지 말고 걍 로고로"

    @Test fun qualityLineHasTheMarkNotTheName() {
        val src = com.oneuibook.siren.next.Sources.file("ui/Plateau.kt").readText()
        val call = src.substringAfter("fun qualitySteps(").substringBefore("OutputChip(")
        // (a remote's line has the playing device's name instead, user 12-23, where nothing else on the player has it, 12-25)
        assertTrue("the line's words without the source's name: $call", call.lineSequence().first().endsWith("else Quality.line(s)"))
        // (01-02: the row's are measured first, where the playing device's name stands after them)
        assertEquals("both places draw those words", 2, call.split("= qualitySteps(", "FitLabel(qualitySteps(").size - 1)
        assertTrue("the row draws the words it measured", call.contains("FitLabel(split?.steps ?: steps,"))
        assertTrue("the mark is drawn from the source", call.contains("logo = Quality.source(s)"))
        // (the marks are the account popup's: the same colours and glyphs)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF1ED760), SourceMark.of(Source.SPOTIFY).bg)
        assertEquals(BIcon.SPOTIFY, SourceMark.of(Source.SPOTIFY).icon)
        assertEquals(BIcon.PLAY_SMALL, SourceMark.of(Source.YTM).icon)
        assertEquals(BIcon.PRISM, SourceMark.of(Source.LOCAL).icon)
        assertEquals(com.oneuibook.siren.next.ui.QualityLogo.size(12f), 13.2f, 0.01f)
    }

    // ---- "곡 줄바꿈이 튐": album rows on the split's way

    @Test fun rowMorphNumbers() {
        assertFalse(RowMorph.moving(0f)); assertFalse(RowMorph.moving(1f))
        assertTrue(RowMorph.moving(0.5f))
        assertEquals(100, RowMorph.height(100, 60, 0f))
        assertEquals(60, RowMorph.height(100, 60, 1f))
        assertEquals(80, RowMorph.height(100, 60, 0.5f))
    }

    /**
     * On a real screen: at either end only one form is there, the half page's laid out at its own width; on the way
     * both, each at its own end's width (the half page's never re-wrapped for the wider page), the row's height between.
     */
    @Test fun albumRowCrossFades() {
        val wideness = mutableFloatStateOf(0f)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Column(Modifier.fillMaxWidth()) {
                Box(Modifier.testTag("row")) {
                    AlbumRowMorph({ wideness.floatValue }, 200f, false) { w ->
                        if (w) BasicText("WIDE", Modifier.testTag("wide").fillMaxWidth().height(40.dp))
                        else BasicText("NARROW", Modifier.testTag("narrow").fillMaxWidth().height(60.dp))
                    }
                }
            }
        }
        Frames.run(50)
        val rt = root(act.window.decorView)!!
        fun look(): Map<String, SemanticsNode> {
            Frames.run(32); rt.measureAndLayoutForTest()
            return all(rt.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
                .mapNotNull { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.let { it to n } }.toMap()
        }
        var n = look()
        assertTrue("narrow end: the half page's form only", "narrow" in n && "wide" !in n)
        assertEquals("laid out at the half page's width", 400f, n.getValue("narrow").size.width.toFloat(), 1f)
        assertEquals(120f, n.getValue("row").size.height.toFloat(), 1f)
        wideness.floatValue = 0.5f
        n = look()
        assertTrue("on the way: both forms", "narrow" in n && "wide" in n)
        assertEquals("the half page's form keeps its width", 400f, n.getValue("narrow").size.width.toFloat(), 1f)
        assertEquals("the wide one the page's", 822f, n.getValue("wide").size.width.toFloat(), 2f)
        assertEquals("height between", 100f, n.getValue("row").size.height.toFloat(), 1.5f)
        wideness.floatValue = 1f
        n = look()
        assertTrue("wide end: the wide form only", "wide" in n && "narrow" !in n)
        assertEquals(80f, n.getValue("row").size.height.toFloat(), 1f)
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
}
