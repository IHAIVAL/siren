package com.oneuibook.siren.next.settings

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Group
import com.oneuibook.siren.next.browse.GroupRow
import com.oneuibook.siren.next.browse.Icon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * 3.11.0 (user 12-23, Settings > 저장 공간 관리 > 내 커버, "여기 칸 늘리고 줄바꿈으로 배치"): "mp3 · 알 수 없는 아티스트" stood in a
 * third of the row, in three lines, beside "앨범 · 사진, 세로 · 623 KB". The name has the row up to the ✕, the details are
 * a line of their own under it, on a narrow cover screen and with large letters too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w368dp-h1800dp-420dpi")
class GroupRowTest {
    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }

    @Test fun theDetailsStandUnderTheNameBesideACross() {
        val name = "mp3 · 알 수 없는 아티스트"
        val long = "그대가 이렇게 내 맘에 들어오는 아주 긴 노래 제목 (feat. 누군가) · 이름이 긴 아티스트"
        val details = "앨범 · 사진, 세로 · 623 KB"
        val scales = listOf(1f, 1.3f, 2f)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Column(Modifier.background(Color.Black)) {
                for (s in scales) CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, s)) {
                    Group(null) {
                        for (n in listOf(name, long)) GroupRow(n, BIcon.ALBUM, details, trailing = { Icon(BIcon.CLOSE, Color.Gray, Modifier.size(40.dp).testTag("x"), size = 16f) })
                        GroupRow("합계", BIcon.STORAGE, "1.3 MB")
                    }
                }
            }
        }
        repeat(20) { Thread.sleep(15); ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS); root(act.window.decorView)?.measureAndLayoutForTest() }
        val nodes = all(root(act.window.decorView)!!.semanticsOwner.unmergedRootSemanticsNode)
        fun texts(t: String) = nodes.filter { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == t } }.map { it.boundsInRoot }
        val crosses = nodes.filter { it.config.getOrNull(SemanticsProperties.TestTag) == "x" }.map { it.boundsInRoot }
        val names = texts(name); val longs = texts(long); val under = texts(details); val totals = texts("합계"); val sums = texts("1.3 MB")
        assertEquals(listOf(3, 3, 6, 6), listOf(names.size, longs.size, under.size, crosses.size))
        val d = act.resources.displayMetrics.density
        scales.forEachIndexed { i, s ->
            for ((j, n) in listOf(names[i], longs[i]).withIndex()) {
                val u = under[i * 2 + j]; val x = crosses[i * 2 + j]
                assertTrue("under the name ($s): $n $u", u.top >= n.bottom && u.left == n.left)
                assertTrue("nothing under the cross ($s): $n $u $x", n.right <= x.left && u.right <= x.left)
                assertTrue("the cross in the middle ($s)", kotlin.math.abs(x.center.y - (n.top + u.bottom) / 2) <= 2 * d)
            }
            // (one line at the normal size, two with larger letters; it was three in the user's picture)
            assertTrue("lines of the name ($s): ${names[i].height / d}", names[i].height / d < 16.5f * s * (if (s == 1f) 1.9f else 3.2f))
            // (a row without a button keeps its value at the right)
            assertTrue(sums[i].left > totals[i].right && kotlin.math.abs(sums[i].center.y - totals[i].center.y) <= 2 * d)
        }
        System.getenv("SHOT_DIR")?.let { dir ->
            val v = act.window.decorView
            val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(b))
            java.io.File(dir, "group_row.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        act.finish()
        ShadowLooper.idleMainLooper()
    }
}
