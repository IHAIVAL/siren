package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.Tab
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The phone's own letters at 1.3 and 2 times their size (the user's spec of 2027-01-02, 33.1): home, search, the player and the
 * settings as pictures, and the texts that are cut there and not at the usual size, in build/outputs/access.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-xhdpi")
class AccessLargeTextTest : AccessRig() {
    @After fun usual() = RuntimeEnvironment.setFontScale(1f)

    private fun layout(n: SemanticsNode): TextLayoutResult? = ArrayList<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull()

    /** What of the texts on the screen cannot be read whole: [text] to how. */
    private fun cut(): Map<String, String> = nodes().mapNotNull { n ->
        val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val l = layout(n) ?: return@mapNotNull null
        val short = (0 until l.lineCount).any(l::isLineEllipsized)
        val lower = l.size.height < l.multiParagraph.height - 2f
        val b = n.boundsInRoot
        if (b.width < 1f || b.height < 1f) null
        // (scrolled off, or under the page's edge, is not cut)
        else if (short) t to "말줄임" else if (lower) t to "위아래가 잘림" else if (l.didOverflowWidth) t to "옆이 잘림" else null
    }.toMap()

    @Test fun atLargerLetters() {
        val all = LinkedHashMap<String, LinkedHashMap<Float, Map<String, String>>>()
        for (scale in listOf(1f, 1.3f, 2f)) {
            RuntimeEnvironment.setFontScale(scale)
            boot(411f, 891f); device("phone", 891f, 411f); at(0f)
            assertTrue("the letters are $scale", act.resources.configuration.fontScale == scale)
            fun here(name: String) { settle(900); all.getOrPut(name) { LinkedHashMap() }[scale] = cut(); shoot("text_${name}_${(scale * 10).toInt()}") }
            val m = app.browse
            m.select(Tab.HOME); here("home")
            m.select(Tab.LIBRARY); here("library")
            m.open(Route.Settings("main")); here("settings"); m.back()
            m.open(Route.Settings("lyrics")); here("settings_lyrics"); m.back()
            m.select(Tab.SEARCH); here("search"); m.select(Tab.HOME)
            m.open(Route.Detail(com.oneuibook.siren.next.browse.Items.item(org.json.JSONObject(ALBUM))!!)); here("album"); m.back()
            at(1f); here("player")
            motion.openQueue(); here("queue")
            at(1f); at(0f)
            act.finish()
        }
        File("build/outputs/access/text.tsv").writeText(all.entries.joinToString("\n") { (page, by) -> by.entries.filter { it.key > 1f }.flatMap { (scale, c) -> c.filter { it.key !in by.getValue(1f) }.map { (t, how) -> "$page\t$scale\t$how\t$t" } }.joinToString("\n") })
    }
}
