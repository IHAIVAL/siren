package com.oneuibook.siren.next.ui

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * b106 (user 12-13 "이 화면들에서 재생기기가 왼쪽으로 붙는것, 폰트 바뀌는것 수정", 폴드 울트라 full screen, split lyrics and
 * landscape: "괴  승원의 Buds4 Pro" all at the left): on the wide strip the output's name was laid straight after a short
 * playlist name (two fill = false weights in a row), and drawn 14sp regular where the phone strip's is 13sp semibold. Now, as the old
 * measureWide: the playlist at the left, the output's name right-aligned at the row's end by its icon, in the phone strip's own styles; the
 * playlist is never cut for it, the name takes what is left or folds away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w900dp-h1000dp-xhdpi")
class StripWideTest {
    @Before fun pace() = Frames.pace()

    @Test fun bothFitTheOutputKeepsItsWholeWidth() {
        val f = StripWide.fit(40f, 120f, 500f)
        assertEquals(40f, f.name, 0.01f)
        assertEquals(120f, f.out, 0.01f)
    }

    @Test fun thePlaylistIsNeverCutForTheOutput() {
        val f = StripWide.fit(300f, 200f, 420f)
        assertEquals("the playlist whole", 300f, f.name, 0.01f)
        assertEquals("the output takes what is left", 420f - 300f - StripWide.GAP, f.out, 0.01f)
        val folded = StripWide.fit(380f, 200f, 420f)
        assertEquals("too little left: the name folds away", 0f, folded.out, 0.01f)
        assertEquals(380f, folded.name, 0.01f)
        assertEquals("a playlist wider than the row ends at it", 420f, StripWide.fit(900f, 0f, 420f).name, 0.01f)
    }

    @Test fun theOutputSitsAtTheRightByItsIconInThePhoneStripsWeight() {
        val w = 600f; val h = 64f
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            NowStrip(LBox(0f, 0f, w, h), alpha = 1f, wide = 1f, sheet = 0f, art = null, from = "Playing from", name = "괴",
                output = OutputLabel("승원의 Buds4 Pro", Glyph.EARBUDS), dark = true, onTap = {}, onOutput = {})
        }
        Frames.run(50)
        val rt = root(act.window.decorView)!!
        rt.measureAndLayoutForTest()
        val n = all(rt.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
            .mapNotNull { x -> x.config.getOrNull(SemanticsProperties.TestTag)?.let { it to x } }.toMap()
        val d = act.resources.displayMetrics.density
        val name = n.getValue(TAG_STRIP_NAME); val out = n.getValue(TAG_STRIP_OUT)
        val nameL = name.boundsInRoot.left / d
        val outR = out.boundsInRoot.right / d
        val iconL = w - 2f - 44f   // (the output icon's 44dp box, 2dp from the wide strip's end)
        assertEquals("the playlist starts after the cover", 12f + 40f + 12f, nameL, 1f)
        assertEquals("the output's name ends a little into its icon's box", iconL + 8f, outR, 1.5f)
        assertTrue("…far from the short playlist", out.boundsInRoot.left / d - name.boundsInRoot.right / d > 200f)
        assertEquals("semibold, as the phone strip", FontWeight.SemiBold, weight(out))
        assertEquals(FontWeight.SemiBold, weight(name))
        assertEquals("the phone strip's output size", 13f, style(out)!!.fontSize.value, 0.01f)
        assertEquals("the phone strip's playlist size", 16f, style(name)!!.fontSize.value, 0.01f)
    }


    private fun style(n: SemanticsNode): TextStyle? {
        val out = mutableListOf<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        return out.firstOrNull()?.layoutInput?.style
    }

    private fun weight(n: SemanticsNode): FontWeight? = style(n)?.fontWeight

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
}
