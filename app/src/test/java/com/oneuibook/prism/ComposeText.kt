package com.oneuibook.prism

import android.view.View
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull

/**
 * Text a Compose screen shows, for the tests that read a page's words from its TextViews (SettingsCompose pages
 * have none): every Text in the composition, in order, one per line, like the TextView walk.
 */
object ComposeText {
    @JvmStatic fun of(v: View): String {
        if (v !is ViewRootForTest) return ""
        val sb = StringBuilder()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { sb.append(it.text).append('\n') }
            n.children.forEach { walk(it) }
        }
        walk(v.semanticsOwner.unmergedRootSemanticsNode)
        return sb.toString()
    }
}
