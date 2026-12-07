package com.oneuibook.siren.next.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.layout.Box as LBox
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 2.0.0 b68 C2 (item 1, 1-3: a clip taller than its stage was cut equally at top and foot, the user's rule is "위 기준"):
 * a clip's box taller than the room it is in is laid from its own top; only its foot is cut. The plain [place] still
 * centres, as it always did, for everything else.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp-mdpi")
class PlaceTopTest {
    @Before fun pace() = Frames.pace()

    /** The clip's top-left against its room's. */
    private fun topOf(top: Boolean): Pair<Float, Float> {
        var y = Float.NaN
        var x = Float.NaN
        var ry = Float.NaN
        var rx = Float.NaN
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Box(Modifier.requiredSize(300.dp, 500.dp).onGloballyPositioned { val p = it.positionInRoot(); rx = p.x; ry = p.y }) {
                val b = LBox(40f, 0f, 240f, 700f)
                Box((if (top) Modifier.placeTop(b) else Modifier.place(b)).onGloballyPositioned {
                    val p = it.positionInRoot(); x = p.x; y = p.y
                })
            }
        }
        Frames.run()
        val d = act.resources.displayMetrics.density
        return (x - rx) / d to (y - ry) / d
    }

    @Test fun tallClipIsLaidFromItsTop() {
        val (x, y) = topOf(true)
        assertEquals("from the room's top: only the foot past it", 0f, y, 0.5f)
        assertEquals("its own left", 40f, x, 0.5f)
        val (_, yc) = topOf(false)
        assertEquals("place() centres it (100dp above the room)", -100f, yc, 0.5f)
    }
}
