package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Every text of the screens with its size, weight and line (the user's spec of 2027-01-02, 19: a list to pick from, nothing is
 * changed by it): build/outputs/access/sizes_<device>.tsv, and each page's first screen as a picture, by which the texts are found.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-xhdpi")
class AccessSizesTest : AccessRig() {
    private fun list(device: String, w: Float, h: Float, dw: Float, dh: Float) {
        boot(w, h); device(device, dw, dh); at(0f)
        val out = LinkedHashSet<String>()
        fun look(page: String) {
            for (n in nodes()) {
                val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }?.takeIf { it.isNotBlank() } ?: continue
                val b = n.boundsInRoot; if (b.width < 1f || b.height < 1f) continue
                val l = ArrayList<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: continue
                val s = l.layoutInput.style
                out += listOf(page, t.take(50).replace('\n', ' ').replace('\t', ' '), "%.1f".format(s.fontSize.value), s.fontWeight?.weight ?: 400, if (s.lineHeight.isSp) "%.1f".format(s.lineHeight.value) else "-",
                    b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt(), tags(n)).joinToString("\t")
            }
        }
        // (the first screen only: what is further down is made of the same rows)
        val each = { p: String -> look(p); shoot("${device}_${p.replace('/', '_').replace(' ', '_')}") }
        pages(each); player(each)
        File("build/outputs/access").apply { mkdirs() }.resolve("sizes_$device.tsv").writeText(out.joinToString("\n"))
        assertTrue("$device: ${out.size} texts", out.size > 200)
        act.finish()
    }

    @Test fun phone() = list("phone", 411f, 891f, 891f, 411f)
    @Test fun foldOpen() = list("fold_ultra", 707f, 823f, 823f, 707f)
    @Test fun tabletOnItsSide() = list("tablet", 1400f, 876f, 1400f, 876f)
}
