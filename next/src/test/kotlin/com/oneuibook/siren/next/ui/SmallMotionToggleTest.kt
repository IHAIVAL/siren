package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.AccountSizes
import com.oneuibook.siren.next.browse.TAG_AVATAR
import com.oneuibook.siren.next.browse.TAG_SOURCE_TOGGLE
import com.oneuibook.siren.next.browse.Tab
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The account popup's source toggle on the real pages (docs/SMALL_MOTION_PLAN.md). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class SmallMotionToggleTest : SmallMotionRig() {
    private val b get() = app.browse
    private val chosen get() = b.modes.indexOf(b.mode)

    /** The popup opened with place [i] chosen. */
    private fun open(i: Int) {
        if (b.accountOpen) { back(); settle(600) }
        b.accountSwipe.drop(); b.pickMode(b.modes[i]); settle(900)
        val av = placeOf(TAG_AVATAR)!!
        press(av.cx - 8f to av.cy); settle(900)
    }
    /** The middle of place [i]'s button. */
    private fun spot(i: Float): Pair<Float, Float> {
        val t = placeOf(TAG_SOURCE_TOGGLE)!!
        val pad = 26f + AccountSizes.BTN_DP / 2f
        return (t.l + pad + i * (t.w - 2 * pad) / (b.modes.size - 1)) to (t.t + 10f + AccountSizes.BTN_DP / 2f)
    }

    @Test fun theToggle() {
        start()
        at(0f); b.select(Tab.HOME); settle(900)
        // the place that was chosen when the popup opened takes a tap again once another was picked (found 12-23 on the
        // film: nothing happened until the popup was opened anew)
        open(1)
        press(spot(2f)); settle(700)
        assertEquals("another place", 2, chosen)
        press(spot(1f)); settle(700)
        assertEquals("and back to the first", 1, chosen)
    }
}
