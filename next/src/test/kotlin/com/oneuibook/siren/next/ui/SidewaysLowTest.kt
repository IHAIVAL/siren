package com.oneuibook.siren.next.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** An album in a low window that has the library's column. (A class of its own: what the last case left open is there as the next one starts.) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1000dp-night-mdpi")
class SidewaysLowTest : SidewaysPages() {
    /** A pop-up 860 × 500 (2027-01-02): an album was nothing but its cover until it was scrolled; the names and ▶ stand over the play bar now, beside a panel too. */
    @Test fun aLowPopUp() {
        begin(); device("tablet", 1400f, 876f); resize(860f, 500f); at(0f); openAlbum(); settle(600)
        fun seen(what: String) { val p = parts(); val foot = PlayBar.box(spec()).t
            assertTrue("$what: $p over $foot", p["play"]!!.b <= foot - 8f && p["play"]!!.t > p["cover"]!!.b && p["cover"]!!.w >= 180f) }
        seen("alone"); motion.openAside(SideTab.LYRICS); settle(1400); seen("beside the lyrics"); motion.shutAside(); settle(1200); seen("alone again")
    }
}
