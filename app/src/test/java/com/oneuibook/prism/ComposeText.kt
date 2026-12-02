package com.oneuibook.prism

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState

/**
 * Compose screens for the View-walking tests (SettingsCompose pages have no TextViews): the text a composition shows,
 * and a finger tap on a node, found by its text or as the n-th switch.
 */
object ComposeText {
    @JvmStatic fun of(v: View): String {
        if (v !is ViewRootForTest) return ""
        val sb = StringBuilder()
        nodes(v).forEach { n -> n.config.getOrNull(SemanticsProperties.Text)?.forEach { sb.append(it.text).append('\n') } }
        return sb.toString()
    }

    /** The first composition under [v] (a ComposeView's inner view), or null. */
    @JvmStatic fun find(v: View): View? {
        if (v is ViewRootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
        return null
    }

    /** The on/off state of the [index]-th switch in the composition. */
    @JvmStatic fun switchOn(v: View, index: Int): Boolean =
        switches(v)[index].config.getOrNull(SemanticsProperties.ToggleableState) == ToggleableState.On

    /** Taps the [index]-th switch. */
    @JvmStatic fun tapSwitch(v: View, index: Int) = tap(v, switches(v)[index])

    /** Taps the row showing [text]. */
    @JvmStatic fun tapText(v: View, text: String) =
        tap(v, nodes(v).first { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true })

    private fun switches(v: View) = nodes(v).filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Switch }

    private fun nodes(v: View): List<SemanticsNode> {
        val out = ArrayList<SemanticsNode>()
        fun walk(n: SemanticsNode) { out.add(n); n.children.forEach { walk(it) } }
        walk((v as ViewRootForTest).semanticsOwner.unmergedRootSemanticsNode)
        return out
    }

    private fun tap(v: View, n: SemanticsNode) {
        val c = n.boundsInRoot.center
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, c.x, c.y, 0))
        v.dispatchTouchEvent(MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, c.x, c.y, 0))
    }
}
