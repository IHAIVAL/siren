package com.oneuibook.siren.next.settings

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.core.Core
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** Rust core RC0 (docs/RUST_PC_PLAN.md): the core's version in Settings > 정보, and the output comparison's page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CoreRowsTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    private fun texts(page: String): Pair<ComponentActivity, List<String>> {
        val m = com.oneuibook.siren.next.browse.Fixtures("core_rows").model
        val actions = object : com.oneuibook.siren.next.browse.BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { SettingsPage(m, actions, page, PaddingValues()) }
        repeat(20) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        val t = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode).flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        act.finish()
        ShadowLooper.idleMainLooper()
        return act to t
    }

    @Test fun aboutShowsTheCoresVersion() {
        val (act, t) = texts("about")
        assertTrue("the core is loaded: ${Core.version}", Core.version.matches(Regex("""\d+\.\d+\.\d+""")))
        assertEquals("$t", Core.version, t[t.indexOf(act.getString(R.string.core_version)) + 1])
    }

    @Test fun theOutputComparisonHasBothWaysAndTheOutputs() {
        val (act, t) = texts("output_test")
        for (s in listOf(R.string.output_test, R.string.output_test_aaudio, R.string.output_test_track, R.string.output_test_auto))
            assertTrue("${act.getString(s)} in $t", act.getString(s) in t)
    }

    /** (docs/SOLOIST_PHONE_SIREN_PLAN.md 8.1) A computer's build unpacks no libraries: the row says that the runtime is not there. */
    @Test fun theLinuxCheckHasARowUnderDebug() {
        val (act, t) = texts("")
        val row = act.getString(R.string.linux_check)
        assertTrue("$row in $t", row in t)
        assertEquals("$t", act.getString(R.string.linux_not_in_build), t[t.indexOf(row) + 1])
    }
}
