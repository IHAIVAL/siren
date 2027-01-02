package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * The account picture's swipe (user 12-23, recording on 3.10.0: "메뉴 안열어도 계정 스와이프 되게", "열어서 스와이프 할때 옆에서
 * 나타나지도 않고 박스 밖으로 사라짐"), driven by touches on the real pages: the closed picture switches the source without
 * the popup, the popup's card stays inside its box with the next account beside it, and only a finished swipe changes
 * the page. (One test, in a JVM of its own with the behaviour test: animations run in the first activity a JVM shows.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class AccountSwipeTest {
    private lateinit var act: ComponentActivity
    private val d = 3f

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }
    private fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + if (n.config.isClearingSemantics) emptyList() else n.children.flatMap { all(it) }
    private fun nodes(): List<SemanticsNode> {
        val r = root(act.window.decorView)!!
        Frames.run(0); r.measureAndLayoutForTest()
        return all(r.semanticsOwner.unmergedRootSemanticsNode).filter { it.layoutInfo.isPlaced }
    }
    /** Not cut by the box around it (boundsInRoot is). */
    private fun SemanticsNode.box() = Rect(positionInRoot, Size(size.width.toFloat(), size.height.toFloat()))
    private fun tagged(t: String) = nodes().first { it.config.getOrNull(SemanticsProperties.TestTag) == t }
    /** The names on the card, with the middle of each. */
    private fun onCard(): Map<String, Float> = all(tagged(TAG_ACCOUNT_CARD)).mapNotNull { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text?.let { it to n.box().center.x } }.toMap()

    private var t0 = 0L
    private var at = Offset.Zero
    private fun touch(action: Int, p: Offset) {
        val cv = root(act.window.decorView) as View
        val o = IntArray(2).also { cv.getLocationInWindow(it) }
        if (action == MotionEvent.ACTION_DOWN) t0 = SystemClock.uptimeMillis()
        at = p
        val e = MotionEvent.obtain(t0, SystemClock.uptimeMillis(), action, p.x + o[0], p.y + o[1], 0).also { it.source = InputDevice.SOURCE_TOUCHSCREEN }
        act.window.decorView.dispatchTouchEvent(e)
        e.recycle()
    }
    private fun down(p: Offset) = touch(MotionEvent.ACTION_DOWN, p)
    private fun move(dx: Float, dy: Float = 0f, steps: Int = 8) = repeat(steps) {
        Frames.run(16); touch(MotionEvent.ACTION_MOVE, at + Offset(dx * d / steps, dy * d / steps)) }
    /** The finger rests before it lifts, so there is no speed left. */
    private fun rest() = repeat(8) { Frames.run(16); touch(MotionEvent.ACTION_MOVE, at) }
    private fun up() { Frames.run(8); touch(MotionEvent.ACTION_UP, at) }

    private fun shot(name: String? = null): Bitmap {
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        if (name != null) File(File("build/outputs/ui-screens").apply { mkdirs() }, "account_swipe_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return b
    }
    /** Pixels in [r] not the same in both. */
    private fun changed(a: Bitmap, b: Bitmap, r: Rect): Int {
        var n = 0
        for (y in r.top.toInt() until r.bottom.toInt() step 2) for (x in maxOf(0, r.left.toInt()) until minOf(a.width, r.right.toInt()) step 2) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
        return n
    }

    @Test fun thePictureAndThePopupsCardSwipeBetweenTheAccounts() {
        val f = Fixtures("account_swipe", java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "likes").apply { isDaemon = true } })
        Frames.pace()
        f.library()
        Images.fetch = Fixtures::fakeImage
        Images.dir = null
        val m = f.model
        m.loadProfile()
        m.pickSource(Source.LOCAL)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { BrowseHost(m, object : BrowseActions {
            override fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int) {}
            override fun playUris(uris: List<String>, index: Int) {}
            override fun openPlayer() {}
            override fun login() {}
        }, Modifier.fillMaxSize(), PaddingValues(top = 32.dp, bottom = 80.dp)) }
        Frames.run(1000)
        // (home's own first load goes on beside the frames, on real threads: its last question is the liked list's, for the
        // ✓ of the songs heard lately. Unwaited for, it came with the first pull and looked like the pull's own. Drawn as it
        // waits, as on a phone: the row of mixes stands empty until the history is read and then goes, and the rows under it
        // come up, and ask, only when the page is laid out again)
        var left = 200
        while ("GET /me/tracks?limit=50" !in f.sent && left-- > 0) { Frames.work(1); shot() }
        assertTrue("home has loaded: ${f.sent}", "GET /me/tracks?limit=50" in f.sent)
        Frames.work()
        val local = f.ctx.getString(R.string.source_local)
        val ytmIn = f.ctx.getString(R.string.ytm_signin)
        val me = m.profile.value!!.name

        // ---- the closed picture
        val pic = nodes().first { f.ctx.getString(R.string.set_account) in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.box()
        val still = shot("closed_0")
        // a slow swipe a third of the way and let go: the next one looks in from the right, inside the circle, and goes back
        f.sent.clear()
        down(pic.center); move(-16f - 8f); rest()
        val peek = shot("closed_1_peek")
        assertTrue("the picture moved with the finger", m.accountSwipe.at > 1.05f && m.accountSwipe.at < 1.5f)
        assertTrue("and is drawn moved", changed(still, peek, pic) > 100)
        assertEquals("nothing outside its circle's box moved", 0, changed(still, peek, Rect(0f, pic.top, pic.left - 6f, pic.bottom)))
        up(); Frames.run(400)
        assertEquals("a third of the way is not a switch", Source.LOCAL, m.source)
        assertEquals("the picture is back", 0, changed(still, shot(), pic))
        assertFalse(m.accountOpen)
        assertEquals("looking asks Spotify nothing", emptyList<String>(), f.sent)
        // the recording's swipe: quick, left and somewhat down
        val seen = ArrayList<Source>()
        down(pic.center); move(-90f, 45f, 5); seen += m.source
        shot("closed_2_moving")
        up(); seen += m.source
        assertEquals("the page waits for the swipe to finish", listOf(Source.LOCAL, Source.LOCAL), seen)
        Frames.run(600)
        assertEquals("a swipe on the closed picture goes to the next source", Source.SPOTIFY, m.source)
        assertFalse("without opening the popup", m.accountOpen)
        shot("closed_3_done")
        // up and down: not a swipe, whatever its drift
        down(pic.center); move(-30f, 160f); up(); Frames.run(400)
        assertEquals(Source.SPOTIFY, m.source); assertFalse(m.accountOpen)
        // three quick ones to the right and one more past the end, every source as one (U4); then one back
        repeat(4) { down(pic.center); move(60f, 0f, 4); up(); Frames.run(300) }
        assertEquals("the first place is the end", BrowseMode.UNIFIED, m.mode)
        shot("closed_4_unified")
        down(pic.center); move(-60f, 0f, 4); up(); Frames.run(300)
        assertEquals(BrowseMode.LOCAL, m.mode)
        // two quick ones left, the second on the first's heels
        repeat(2) { down(pic.center); move(-60f, 0f, 4); up(); Frames.run(32) }
        assertEquals("not yet", Source.LOCAL, m.source)
        Frames.run(500)
        assertEquals("both count", Source.YTM, m.source)
        // the last one gives a little and comes back
        down(pic.center); move(-80f); assertTrue("gives ${m.accountSwipe.at}", m.accountSwipe.at > 3f && m.accountSwipe.at <= 3.125f); up(); Frames.run(400)
        assertEquals(Source.YTM, m.source); assertEquals(3f, m.accountSwipe.at, 0f)
        // the system takes the touch (Back at the edge): nothing is switched
        down(pic.center); move(60f); touch(MotionEvent.ACTION_CANCEL, at); Frames.run(400)
        assertEquals(Source.YTM, m.source); assertEquals(3f, m.accountSwipe.at, 0f)
        // the page goes away with the finger down: the swipe ends, nothing hangs between two accounts
        down(pic.center); move(20f); assertTrue(m.accountSwipe.at < 3f)
        m.open(Route.Settings("main")); Frames.run(1000); touch(MotionEvent.ACTION_CANCEL, at)
        assertEquals(3f, m.accountSwipe.at, 0f); assertEquals(Source.YTM, m.source)
        m.back(); m.pickSource(Source.LOCAL); Frames.run(1000)

        // ---- the popup's card
        down(pic.center); Frames.run(48); up(); Frames.run(600)
        assertTrue("a tap still opens the popup", m.accountOpen)
        val card = tagged(TAG_ACCOUNT_CARD).box()
        val before = shot("open_0")
        assertEquals(setOf(local), onCard().keys.filter { it == local || it == me || it == ytmIn }.toSet())
        f.sent.clear()
        down(card.center); move(-140f, 20f, 10); rest()
        val mid = shot("open_1_moving")
        val names = onCard()
        assertTrue("the next account is beside the one leaving: $names", local in names && me in names)
        assertEquals("a card's width apart", card.width, names.getValue(me) - names.getValue(local), 2f)
        assertTrue("both partly in the box", names.getValue(local) < card.center.x && names.getValue(me) > card.center.x)
        assertTrue("drawn", changed(before, mid, card) > 500)
        assertEquals("nothing is drawn past the card's left", 0, changed(before, mid, Rect(0f, card.top, card.left, card.bottom)))
        assertEquals("nor past its right", 0, changed(before, mid, Rect(card.right + 1f, card.top, before.width.toFloat(), card.bottom)))
        assertEquals("the page behind waits", Source.LOCAL, m.source)
        // back to where it was before letting go: given up
        move(130f, 0f, 10); rest(); up(); Frames.run(400)
        assertEquals("given up", Source.LOCAL, m.source)
        assertEquals("the card is as it was", 0, changed(before, shot(), card))
        assertEquals("looking asks Spotify nothing", emptyList<String>(), f.sent)
        assertTrue(m.accountOpen)
        // finished: the next account comes the rest of the way in, frame by frame, and stays
        down(card.center); move(-70f); rest(); up()
        var last = onCard().getValue(me)
        var steps = 0
        repeat(30) { Frames.run(16); val x = onCard().getValue(me); assertTrue("only onwards ($last to $x)", x <= last + 0.5f); if (last - x > 1f) steps++; last = x }
        assertTrue("it slid in ($steps frames)", steps >= 5)
        assertTrue("to the middle", abs(last - card.center.x) < 2f)
        assertEquals(Source.SPOTIFY, m.source)
        assertTrue("the popup stays open", m.accountOpen)
        shot("open_2_done")
        // the other way, to every source as one: a line for each, on one card
        down(card.center); move(70f); rest(); up(); Frames.run(400)
        assertEquals(BrowseMode.LOCAL, m.mode)
        down(card.center); move(70f); rest(); up(); Frames.run(400)
        assertEquals(BrowseMode.UNIFIED, m.mode)
        assertTrue("each source has its line: ${onCard()}", listOf(me, ytmIn, local).all { it in onCard() })
        shot("open_3_unified")
        // past the first
        val stood = onCard().getValue(local)
        down(card.center); move(120f); rest()
        val give = onCard().getValue(local) - stood
        assertTrue("the first gives a little ($give)", give > 5f && give <= card.width * 0.125f + 1f)
        up(); Frames.run(400)
        assertEquals(BrowseMode.UNIFIED, m.mode)
        assertEquals("back where it stood", stood, onCard().getValue(local), 2f)
        down(card.center); move(-70f); rest(); up(); Frames.run(400)
        assertEquals(BrowseMode.LOCAL, m.mode)
        // the toggle still switches at once, also while a swipe is on its way
        down(card.center); move(-70f); rest(); up(); Frames.run(48)
        val toggle = card.top - 60f * d
        down(Offset(card.right - 35f * d, toggle)); Frames.run(32); up(); Frames.run(500)
        assertEquals("the toggle's tap wins", Source.YTM, m.source)
        assertTrue(ytmIn in onCard())
    }
}
