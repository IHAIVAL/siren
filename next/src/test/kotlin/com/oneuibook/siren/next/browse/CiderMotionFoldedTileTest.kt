package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.playlist.UnifiedPlaylists
import com.oneuibook.siren.next.ui.Frames
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.math.abs

/**
 * On the unified home a card with a source's mark, narrowed at its row's right edge (12-24), is tapped: its page grows out
 * of the card as narrow as it stands and Back takes it into it again, as from any tile ([TileGrow]); the row is as it was.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w411dp-h891dp-night-mdpi")
class CiderMotionFoldedTileTest {
    private lateinit var rig: UnifiedHomeRig
    private lateinit var act: ComponentActivity
    private val wide = 411f
    @Before fun pace() { Frames.pace(); Images.fetch = Fixtures::fakeImage; Images.dir = null }
    @After fun close() { act.setContent {}; shadowOf(Looper.getMainLooper()).idle(); act.finish(); rig.close() }

    private val actions = object : BrowseActions {
        override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
        override fun playUris(uris: List<String>, index: Int) {}
        override fun playSongs(songs: List<UnifiedPlaylists.Entry>, index: Int, uri: String, title: String, shuffle: Boolean) {}
        override fun openPlayer() {}
        override fun login() {}
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun nodes() = root(act.window.decorView)!!.let { it.measureAndLayoutForTest(); all(it.semanticsOwner.unmergedRootSemanticsNode).filter { n -> n.layoutInfo.isPlaced } }
    private fun box(n: SemanticsNode) = Rect(n.positionInRoot, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat()))
    private fun tagged(tag: String) = nodes().filter { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    /** The cards of the page's only row, left to right. */
    private fun cards() = nodes().first { it.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null }.let { r -> all(r).filter { it.layoutInfo.isPlaced && it.config.getOrNull(SemanticsActions.OnClick) != null } }
        .map(::box).filter { it.left < wide }.sortedBy { it.left }
    private fun frame(n: Int = 1) = repeat(n) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
    private fun settle() { repeat(3) { Frames.run(300); Frames.work(6) } }
    private fun touch(action: Int, down: Long, x: Float, y: Float) {
        val at = IntArray(2).also { (root(act.window.decorView) as View).getLocationInWindow(it) }
        val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x + at[0], y + at[1], 0).also { it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
        act.window.decorView.dispatchTouchEvent(e); e.recycle()
    }
    /** The page on its way, as wide as what is seen of it; null when none is. */
    private fun moving(): Rect? = rig.m.grow.move?.let { tagged(TAG_BAR_BACK).map { it.boundsInRoot }.filter { abs(it.width - wide) > 0.01f || abs(it.left) > 0.01f }.minByOrNull { it.width } }

    @Test fun aNarrowedCardsPageGrowsOutOfItAndGoesBackIntoIt() {
        rig = UnifiedHomeRig("folded_tile")
        val m = rig.m
        for (row in UnifiedRow.entries) m.unifiedHome.set(row, row == UnifiedRow.NEW_MUSIC)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { CompositionLocalProvider(LocalPageW provides wide) { BrowseHost(m, actions, Modifier.fillMaxSize(), PaddingValues(bottom = 80.dp)) } }
        settle()
        repeat(20) { if (tagged(TAG_CARD_MARK).isEmpty()) settle() }
        settle()
        val before = cards()
        val card = before.last { it.center.x < wide }
        assertTrue("a narrowed card: $before", card.width < 0.8f * before.first().width && card.height == before.first().height)
        val marks = tagged(TAG_CARD_MARK).map(::box)

        val t = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, t, card.center.x, card.center.y); frame(3); touch(MotionEvent.ACTION_UP, t, card.center.x, card.center.y)
        var n = 0
        while (moving() == null) { frame(); assertTrue("it opens", n++ < 40) }
        assertEquals("its page", 1, m.stack().size)
        val spot = m.grow.move!!.spot
        // (the card runs on past the page's right edge, as at rest: its page's right side comes in from there)
        // (the card is held a little smaller by the finger as it is tapped: its place is that of the whole tile)
        for ((a, b) in listOf(spot.at.left to card.left, spot.at.top to card.top, spot.at.right to card.right, spot.at.bottom to card.bottom)) assertEquals("out of the card as it stands: ${spot.at} of $card", b, a, 1f)
        act.window.decorView.let { v -> v.draw(Canvas(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888))) }
        assertNotNull("with its picture", spot.tile?.picture)
        assertEquals("as narrow as the card", card.width, spot.tile!!.picture!!.size.width.toFloat(), 1f)
        var last = moving()!!
        n = 0
        while (true) { frame(); val p = moving() ?: break; assertTrue("one way only: $p after $last", p.left <= last.left + 0.05f && abs(p.right - wide) <= abs(last.right - wide) + 0.05f); last = p; assertTrue("it ends", n++ < 90) }
        settle()
        assertNull(m.grow.move)

        act.onBackPressedDispatcher.onBackPressed()
        n = 0
        while (moving() == null) { frame(); assertTrue("it goes back", n++ < 40) }
        last = moving()!!
        n = 0
        while (true) {
            frame(); val p = moving() ?: break
            assertEquals("not aside: the card is there", false, m.grow.move?.spot?.lost)
            assertTrue("one way back: $p after $last", p.left >= last.left - 0.05f && p.top >= last.top - 0.05f); last = p; assertTrue("it ends", n++ < 90)
        }
        assertTrue("into the card: $last of $card", abs(last.left - card.left) < 1.5f && abs(last.top - card.top) < 1.5f)
        settle()
        assertEquals(0, m.stack().size)
        assertEquals("the row as it was", before, cards())
        assertEquals("and its marks", marks, tagged(TAG_CARD_MARK).map(::box))
    }
}
