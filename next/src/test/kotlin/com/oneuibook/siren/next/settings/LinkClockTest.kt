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
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Service
import com.oneuibook.siren.next.link.Link
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * Two devices whose clocks are more than a minute apart do not hear each other. The page says what to do about it, while it is
 * open and not only when it is opened again; any other network problem is shown as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LinkClockTest {
    @org.junit.Before fun firstPicture() = com.oneuibook.siren.next.ui.Frames.firstPicture()

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    @Test fun aClockThatIsTooFarOffIsExplainedOnTheOpenPage() {
        val app = RuntimeEnvironment.getApplication() as SirenApp
        val link = app.link
        link.newGroup()
        try {
            val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            act.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { LinkSettings(app.browse) } }
            fun settle() = repeat(5) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
            fun texts() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
                .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
            /** The page redraws on a later frame, and the core tells from a thread of its own. */
            fun shown(text: String): Boolean {
                repeat(40) { settle(); if (text in texts()) return true }
                return false
            }
            val words = app.getString(R.string.link_problem_clock)
            settle()
            assertFalse("nothing is wrong yet: ${texts()}", words in texts())

            link.core.trouble(Service.SIREN, "look: 3", true)
            assertTrue("another problem as before: ${texts()}", shown(app.getString(R.string.link_problem, "look: 3")))
            assertFalse("and nothing of a clock: ${texts()}", words in texts())

            link.core.trouble(Service.SIREN, "${Link.CLOCK}: 120 s", true)
            assertTrue("what to do about the clock: ${texts()}", shown(words))
            act.finish()
            ShadowLooper.idleMainLooper()
        } finally { link.setOn(false) }
    }
}
