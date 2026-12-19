package com.oneuibook.siren.next.settings

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * 3.1.0 (plan F, the user's pick "크기 + 색 + 모양 전부", 12-19): Settings > 화면 > 홈 화면 위젯 shows the widget drawn by the
 * widget's own code at the size picked, and has the widget's lyric size (moved from Settings > Lyrics).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class WidgetSettingsPageTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    /** (by hand: the views a launcher host holds inside Compose's AndroidView are not found by findViewById here) */
    private fun find(v: View, id: Int): View? {
        if (v.id == id) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), id)?.let { return it }
        return null
    }

    private fun dump(v: View): String = v.javaClass.simpleName + (if (v is ViewGroup) (0 until v.childCount).joinToString(",", "[", "]") { dump(v.getChildAt(it)) } else "")

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    @Test fun thePageShowsTheWidgetAtTheSizePickedAndItsLyricSize() {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { WidgetSettings() } }
        fun settle() = repeat(20) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        settle()
        // (the two-row look first: the lyric line's area is in the picture)
        var tries = 0
        while (tries++ < 20 && find(act.window.decorView, R.id.widget_line_area) == null) settle()
        assertNotNull("the 4×2 picture first: ${dump(act.window.decorView)}", find(act.window.decorView, R.id.widget_line_area))
        assertTrue("the lyric size row: ${texts()}", texts().contains(act.getString(R.string.widget_lyric_size)))
        assertTrue("its slider", nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == "lyrics_size_widget" })
        // (2×2 picked: the cover look in its place)
        val chip = nodes().first { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains("widget_size:2×2") }
        chip.config[SemanticsActions.OnClick].action!!.invoke()
        tries = 0
        while (tries++ < 20 && find(act.window.decorView, R.id.widget_square_shade) == null) settle()
        assertNotNull("the 2×2 picture", find(act.window.decorView, R.id.widget_square_shade))
        assertNull("the 4×2 picture gone", find(act.window.decorView, R.id.widget_line_area))
        act.finish()
        ShadowLooper.idleMainLooper()
    }
}
