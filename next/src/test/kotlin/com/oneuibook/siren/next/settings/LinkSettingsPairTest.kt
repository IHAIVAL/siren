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
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.core.ffi.Pairing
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
 * 2.10.1 (user 12-14 "코드띄우기 고장", a recording of 기기 추가 tapped again and again with nothing shown): the tap redrew
 * the page (its key(tick)) and the redraw's leaving ended the code it had just made. Tapping 기기 추가 shows the code and
 * it stays.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LinkSettingsPairTest {
    @org.junit.Before fun firstPicture() = com.oneuibook.siren.next.ui.Frames.firstPicture()

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    @Test fun addingADeviceShowsTheCodeAndKeepsIt() {
        val app = RuntimeEnvironment.getApplication() as SirenApp
        val link = app.link
        link.setOn(true)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { LinkSettings(app.browse) } }
        // (a real pause too, as the other page tests do: in the whole suite the page did not redraw on the looper alone)
        fun settle() = repeat(20) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        fun nodes() = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        settle()
        val add = app.getString(R.string.link_add_device)
        assertTrue("the row is there: ${texts()}", texts().contains(add))
        fun clickableWith(n: SemanticsNode, text: String): SemanticsNode? {
            fun has(m: SemanticsNode): Boolean = m.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } || m.children.any { has(it) }
            return if (n.config.getOrNull(SemanticsActions.OnClick) != null && has(n)) n else n.children.firstNotNullOfOrNull { clickableWith(it, text) }
        }
        val row = clickableWith(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode, add)
        assertTrue("a row to tap", row != null)
        row!!.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
        val p = link.pairing.value
        assertTrue("showing a code after the tap: $p", p is Pairing.Showing)
        val code = (p as Pairing.Showing).code
        // (the page redraws on a later frame: CI's slower machine needed more than the first settle)
        var tries = 0
        while (tries++ < 40 && texts().none { it.replace(" ", "") == code }) settle()
        assertTrue("the code on the page: ${texts()}", texts().any { it.replace(" ", "") == code })
        ShadowLooper.idleMainLooper(3000, TimeUnit.MILLISECONDS)
        settle()
        assertTrue("still showing 3 s later: ${link.pairing.value}", link.pairing.value is Pairing.Showing)
        // (the page leaving ends it)
        act.finish()
        Robolectric.buildActivity(ComponentActivity::class.java)
        ShadowLooper.idleMainLooper()
        link.cancelPairing()
        link.setOn(false)
    }
}
