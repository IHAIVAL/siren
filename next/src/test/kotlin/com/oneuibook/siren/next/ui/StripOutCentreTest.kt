package com.oneuibook.siren.next.ui

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Now-playing bar §5 (user 12-20 02:55 KST "근데 이리 보니까 재생 기기 중앙 정렬 아니지 않냐?" → "ㅇㅇ"): on the phone's
 * strip the output's name and icon stand on the strip's middle, as its cover does; they sat on the playlist's lower line,
 * ~7dp under it, and the icon's touch box was shortened to keep its foot.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w420dp-h900dp-xhdpi")
class StripOutCentreTest {
    @Before fun pace() = Frames.pace()

    @Test fun theOutputsNameAndIconStandOnTheStripsMiddle() {
        val w = 395f; val h = 72f
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            // (a short playlist and a short name: the two share the lower line, oneLine, where the name used to sit low)
            NowStrip(LBox(0f, 0f, w, h), alpha = 1f, wide = 0f, sheet = 0f, art = null, from = "Playing from", name = "Mix",
                output = OutputLabel("Buds", Glyph.EARBUDS), dark = true, onTap = {}, onOutput = {})
        }
        Frames.run(50)
        val rt = root(act.window.decorView)!!
        rt.measureAndLayoutForTest()
        val n = all(rt.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
            .mapNotNull { x -> x.config.getOrNull(SemanticsProperties.TestTag)?.let { it to x } }.toMap()
        val d = act.resources.displayMetrics.density
        fun cy(tag: String) = n.getValue(tag).boundsInRoot.let { (it.top + it.bottom) / 2f / d }
        assertEquals("the icon's box on the strip's middle", h / 2f, cy(TAG_STRIP_ICON), 0.6f)
        assertEquals("its touch box whole", StripOut.TOUCH, n.getValue(TAG_STRIP_ICON).boundsInRoot.height / d, 0.6f)
        assertEquals("the output's name on the same middle", h / 2f, cy(TAG_STRIP_OUT), 0.6f)
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
}
