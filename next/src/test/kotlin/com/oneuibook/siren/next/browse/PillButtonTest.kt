package com.oneuibook.siren.next.browse

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** The room at a [PillButton]'s ends: there where the button is as wide as it likes, gone before its letters break where it is not. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w391dp-h960dp-xhdpi")
class PillButtonTest {
    private fun root(v: View): RootForTest? = (v as? RootForTest) ?: (v as? ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { root(g.getChildAt(it)) } }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)

    @Test fun theRoomGivesWayBeforeTheLetters() {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        // (half of the top result's card on a narrow phone holds little more than this word)
        act.setContent { Column {
            PillButton(BIcon.SHUFFLE, "シャッフル", false, Modifier.testTag("free").height(46.dp)) {}
            PillButton(BIcon.SHUFFLE, "シャッフル", false, Modifier.testTag("tight").width(112.dp).height(46.dp)) {}
        } }
        ShadowLooper.idleMainLooper()
        val r = root(act.window.decorView)!!.apply { measureAndLayoutForTest() }
        val d = act.resources.displayMetrics.density
        for (tag in listOf("free", "tight")) {
            val button = all(r.semanticsOwner.unmergedRootSemanticsNode).first { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            val label = all(button).first { it.config.getOrNull(SemanticsProperties.Text) != null }
            val said = ArrayList<TextLayoutResult>().also { label.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
            assertEquals("$tag: one line", 1, said.lineCount)
            val left = (label.boundsInRoot.left - button.boundsInRoot.left) / d; val right = (button.boundsInRoot.right - label.boundsInRoot.right) / d
            if (tag == "free") assertTrue("room at the ends: $left, $right", left >= 40f && right >= 20f)
            else assertTrue("within the button: $left, $right", left >= 20f && right >= 0f)
        }
    }
}
