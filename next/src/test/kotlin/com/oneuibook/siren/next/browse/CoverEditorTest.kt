package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.art.CropBox
import com.oneuibook.siren.next.art.CropMath
import com.oneuibook.siren.next.ui.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 3.3.0 E3 (docs/COVER_EDIT_PLAN.md 2.3, 8 item 4): the edit screen: a frame's shape from its row, the photo moved under
 * the frame and a corner dragged, cropping again from where it was, a square-only job, and the frame drawn with the photo
 * dimmed round it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi")
class CoverEditorTest {
    @Before fun pace() = Frames.pace()

    private lateinit var act: ComponentActivity
    private var done: CropBox? = null
    private var both: Pair<CropBox, CropBox?>? = null
    private var cancelled = false
    private var closed = false

    private fun open(pw: Int = 2000, ph: Int = 1000, start: CropBox? = null, squareOnly: Boolean = false, twoCrops: Boolean = false,
                     startNarrow: CropBox? = null) {
        done = null; both = null; cancelled = false; closed = false
        val photo = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        val job = CoverEditJob(load = { photo }, start = start, squareOnly = squareOnly, done = { done = it }, cancel = { cancelled = true }, picture = photo,
            doneBoth = if (twoCrops) { a, b -> both = a to b } else null, startNarrow = startNarrow)
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { CoverEditor(job) { closed = true } }
        Frames.work()
    }

    private fun root(v: View): RootForTest? {
        if (v is RootForTest) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) root(v.getChildAt(i))?.let { return it }
        return null
    }

    private fun nodes(): List<SemanticsNode> {
        val out = ArrayList<SemanticsNode>()
        fun walk(n: SemanticsNode) { out += n; n.children.forEach(::walk) }
        root(act.window.decorView)?.let { it.measureAndLayoutForTest(); it.updateSemanticsForTest(); walk(it.semanticsOwner.unmergedRootSemanticsNode) }
        return out
    }

    /** [t]'s box in the window (the compose root's own place added). */
    private fun tagged(t: String): androidx.compose.ui.geometry.Rect? {
        val b = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }?.boundsInRoot ?: return null
        val at = IntArray(2)
        (root(act.window.decorView) as View).getLocationInWindow(at)
        return b.translate(at[0].toFloat(), at[1].toFloat())
    }

    private fun ev(action: Int, down: Long, x: Float, y: Float) = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)

    /**
     * [tag]'s click, through its own click action: a chip of the row can lie outside the screen's width where the font is
     * wider (CI run 143: the 9:16 chip's touch landed on nothing), and what is tested is what the click does.
     */
    private fun tap(tag: String) {
        val n = nodes().lastOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag } ?: error("no $tag")
        val click = n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.action
        if (click != null) { click(); Frames.run(300); return }
        touch(tag)
    }

    private fun touch(tag: String) {
        val b = tagged(tag) ?: error("no $tag")
        val t = SystemClock.uptimeMillis()
        act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, b.center.x, b.center.y))
        Frames.run(48)
        act.window.decorView.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, b.center.x, b.center.y))
        Frames.run(300)
    }

    private fun drag(x0: Float, y0: Float, x1: Float, y1: Float, steps: Int = 12) {
        val v = act.window.decorView
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x0, y0))
        for (i in 1..steps) {
            Frames.run(16)
            v.dispatchTouchEvent(ev(MotionEvent.ACTION_MOVE, t, x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps))
        }
        Frames.run(16)
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, x1, y1))
        Frames.run(300)
    }

    private fun near(a: Float, b: Float, tol: Float = 0.01f) = assertTrue("$a vs $b", kotlin.math.abs(a - b) < tol)

    private fun aFrameFromTheRowIsTheCrop() {
        open()
        tap("$TAG_COVER_EDIT_SHAPE:tall_9_16")
        tap(TAG_COVER_EDIT_DONE)
        val b = done!!
        near(b.w(2000) / b.h(1000), 9f / 16f)
        near(b.h(1000), 1000f, 1f)
        assertTrue(closed)
        open()
        tap("$TAG_COVER_EDIT_SHAPE:wide")
        tap(TAG_COVER_EDIT_DONE)
        near(done!!.w(2000) / done!!.h(1000), 16f / 9f)
    }

    private fun movingThePhotoMovesTheCropTheOtherWay() {
        open()
        val v = tagged(TAG_COVER_EDITOR)!!
        // (the square starts in the middle: l = 0.25)
        drag(v.center.x, v.center.y, v.center.x - 100f, v.center.y)
        tap(TAG_COVER_EDIT_DONE)
        val b = done!!
        assertTrue("moved right: ${b.l}", b.l > 0.26f)
        near(b.w(2000), 1000f, 1f)
    }

    private fun aCornerDraggedChangesTheShape() {
        open()
        val c = tagged("cover_edit_corner:br")!!
        // (far enough that a touch slop taken off the start still leaves a clearly wider frame; CI 148: 80 px gave 1.019)
        drag(c.center.x, c.center.y, c.center.x + 160f, c.center.y)
        tap(TAG_COVER_EDIT_DONE)
        val b = done!!
        // (how far the frame follows depends on how many of the moves land before the touch slop is passed: 1.04 on
        // CI 149, more on a faster machine; what is checked is that the corner made it wider and not square any more)
        assertTrue("wider than square: ${b.w(2000) / b.h(1000)}", b.w(2000) / b.h(1000) > 1.02f)
        near(b.l, 0.25f, 0.002f)
    }

    private fun croppingAgainStartsWhereItWas() {
        val start = CropMath.fit(2000, 1000, 3f / 4f, cx = 0.3f)
        open(start = start)
        tap(TAG_COVER_EDIT_DONE)
        assertEquals(start, done)
    }

    private fun aSquareOnlyJobOffersTheSquareAlone() {
        open(squareOnly = true)
        assertNotNull(tagged("$TAG_COVER_EDIT_SHAPE:square"))
        assertNull(tagged("$TAG_COVER_EDIT_SHAPE:wide"))
        assertNull(tagged("$TAG_COVER_EDIT_SHAPE:tall_9_16"))
    }

    private fun theFrameIsClearAndTheRestDimmed() {
        open(1000, 2000)
        val v = tagged(TAG_COVER_EDITOR)!!
        val shot = Bitmap.createBitmap(act.window.decorView.width, act.window.decorView.height, Bitmap.Config.ARGB_8888)
        act.window.decorView.draw(Canvas(shot))
        fun lum(x: Float, y: Float) = shot.getPixel(x.toInt(), y.toInt()).let { (android.graphics.Color.red(it) + android.graphics.Color.green(it) + android.graphics.Color.blue(it)) / 3 }
        // (the white photo, tall: whole in the square frame in the middle, dimmed above it where the photo runs on)
        val corner = tagged("cover_edit_corner:tl")!!
        val top = corner.center.y
        val x = v.center.x
        assertTrue("inside: ${lum(x, top + 60f)}", lum(x, top + 60f) > 230)
        assertTrue("above: ${lum(x, top - 20f)}", lum(x, top - 20f) in 60..140)
        tap(TAG_COVER_EDIT_DONE)
        assertTrue(!cancelled)
    }

    /**
     * One test for all of them: in one class run, touches after the first test's stopped reaching the screen (the test
     * clock's frames, not the editor: each passes on its own).
     */
    @Test fun editScreen() {
        aFrameFromTheRowIsTheCrop()
        movingThePhotoMovesTheCropTheOtherWay()
        aCornerDraggedChangesTheShape()
        croppingAgainStartsWhereItWas()
        aSquareOnlyJobOffersTheSquareAlone()
        theFrameIsClearAndTheRestDimmed()
    }

    /**
     * 3.6.1 (user 12-20 "폴드 메인에선 3:4가, 커버에선 9:16이 더 잘받는데 이거까지 모두 고려한 커팅"): a tall crop shows the two
     * screens' tabs; untouched, the narrow screens get 9:16 round the main crop's middle; that tab's own frame and moves are
     * its own; a square crop has no tabs and no second crop; cropping again starts from both.
     */
    @Test fun aTallCropHasACropForTheNarrowScreens() {
        open(pw = 1800, ph = 3600, twoCrops = true)
        assertNull("no tabs for a square", tagged("$TAG_COVER_EDIT_SCREEN:narrow"))
        tap("$TAG_COVER_EDIT_SHAPE:tall_3_4")
        assertNotNull("tabs for a tall crop", tagged("$TAG_COVER_EDIT_SCREEN:narrow"))
        tap(TAG_COVER_EDIT_DONE)
        val (main, alt) = both!!
        assertNull(done)
        near(main.w(1800) / main.h(3600), 3f / 4f)
        near(alt!!.w(1800) / alt.h(3600), 9f / 16f)
        near((alt.t + alt.b) / 2f, (main.t + main.b) / 2f, 0.02f)

        open(pw = 1800, ph = 3600, twoCrops = true)
        tap("$TAG_COVER_EDIT_SHAPE:tall_3_4")
        tap("$TAG_COVER_EDIT_SCREEN:narrow")
        tap("$TAG_COVER_EDIT_SHAPE:tall_3_4")
        tap("$TAG_COVER_EDIT_SCREEN:main")
        tap("$TAG_COVER_EDIT_SHAPE:tall_9_16")
        tap(TAG_COVER_EDIT_DONE)
        val (m2, a2) = both!!
        near(m2.w(1800) / m2.h(3600), 9f / 16f)
        near(a2!!.w(1800) / a2.h(3600), 3f / 4f)

        open(pw = 1800, ph = 3600, twoCrops = true)
        tap(TAG_COVER_EDIT_DONE)
        assertNull("a square: no second crop", both!!.second)

        val start = CropMath.fit(1800, 3600, 3f / 4f)
        val startN = CropMath.fit(1800, 3600, 9f / 16f, cy = 0.3f)
        open(pw = 1800, ph = 3600, start = start, twoCrops = true, startNarrow = startN)
        tap(TAG_COVER_EDIT_DONE)
        assertEquals(startN, both!!.second)
    }
}
