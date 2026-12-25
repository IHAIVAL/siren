package com.oneuibook.siren.next.settings

import android.app.AlertDialog
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch

/** The update window with 3.15.0's published notes (user 12-24: the marks and the pictures' tags stood in it as text). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w369dp-h905dp-420dpi")
class UpdateOfferTest {
    private val notes = javaClass.getResource("/release-notes/next-v3.15.0.md")!!.readText()
    private val pictures = listOf("split-canvas.jpg", "full-canvas-hero.jpg").map { "https://raw.githubusercontent.com/IHAIVAL/siren/next-v3.15.0/docs/readme/$it" }
    private val fetch = Images.fetch

    @Before fun pace() { Frames.pace(); Frames.fresh(); Images.clearMemory() }
    @After fun back() { Images.fetch = fetch; Images.clearMemory() }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private class Shown(val dialog: AlertDialog, val root: RootForTest) {
        private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
        fun nodes() = all(root.semanticsOwner.unmergedRootSemanticsNode)
        fun texts() = nodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
        fun place(text: String): Rect = nodes().first { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }.let { Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        fun pictures() = nodes().filter { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().isNotEmpty() }
            .map { Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        fun draw(): Bitmap = dialog.window!!.decorView.let { v -> Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) } }
    }

    private fun show(sizes: Map<String, IntSize>): Shown {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        offer(a, Updater.Release("3.15.0", notes, null, null, sizes))
        Frames.run(200)
        val d = ShadowDialog.getLatestDialog() as AlertDialog
        return Shown(d, root(d.window!!.decorView)!!)
    }

    @Test fun theNotesAreDrawnAndTheTextStaysWhereItIsWhenThePicturesCome() {
        val go = CountDownLatch(1)
        val red = ByteArrayOutputStream().also { o ->
            Bitmap.createBitmap(140, 155, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFF0000.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, o)
        }.toByteArray()
        Images.fetch = { go.await(); red }
        val s = show(pictures.associateWith { IntSize(1400, 1551) })
        val texts = s.texts()
        assertTrue("$texts", "3.15.0 새로 바뀐 점" in texts && "통합 모드" in texts)
        for (t in texts) for (mark in listOf("#", "<img", "**", "](")) assertTrue("$mark in $t", mark !in t)
        val heading = s.place("3.15.0 새로 바뀐 점")
        val (left, right) = s.pictures()
        assertEquals("side by side", left.top, right.top, 0.5f)
        assertEquals(left.width, right.width, 1.5f)
        assertEquals("in their own shape", 1551f / 1400f, left.height / left.width, 0.02f)
        assertTrue("above the text", heading.top >= left.bottom && right.left > left.right)
        val red0 = reds(s.draw())
        go.countDown()
        var n = 0
        while (n++ < 100 && reds(s.draw()) == 0) Frames.work(1)
        assertEquals("nothing there before", 0, red0)
        assertTrue("the pictures are drawn", reds(s.draw()) > left.width * left.height / 40)
        assertEquals("the text has not moved", heading, s.place("3.15.0 새로 바뀐 점"))
        // (the window's own title and buttons, on the screen under the notes)
        assertEquals(s.dialog.context.getString(R.string.upd_now), s.dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        val v = IntArray(2); s.dialog.getButton(AlertDialog.BUTTON_POSITIVE).let { b ->
            b.getLocationInWindow(v)
            assertTrue("the buttons are inside the window: ${v[1]} + ${b.height} of ${s.dialog.window!!.decorView.height}", b.height > 0 && v[1] + b.height <= s.dialog.window!!.decorView.height)
        }
        s.dialog.dismiss()
    }

    /** Every 8th pixel each way. */
    private fun reds(b: Bitmap): Int {
        var n = 0
        for (y in 0 until b.height step 8) for (x in 0 until b.width step 8) if (b.getPixel(x, y) == 0xFFFF0000.toInt()) n++
        return n
    }

    @Test fun withoutThePicturesSizesTheTextStandsAlone() {
        Images.fetch = { throw AssertionError("asked for $it") }
        val s = show(emptyMap())
        assertEquals(emptyList<Rect>(), s.pictures())
        assertTrue("from the top", s.place("3.15.0 새로 바뀐 점").top < 40 * 2.625f)
        s.dialog.dismiss()
    }
}
