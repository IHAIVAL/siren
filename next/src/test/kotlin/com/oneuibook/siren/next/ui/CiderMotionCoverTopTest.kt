package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_ALBUM_HERO
import com.oneuibook.siren.next.browse.TAG_ALBUM_PLAY
import com.oneuibook.siren.next.browse.TAG_ARTIST_PHOTO_LAYER
import com.oneuibook.siren.next.layout.LibraryColumn
import com.oneuibook.siren.next.layout.SplitShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A page's cover and what plays beside it start on one line, where the page's card does, under the status bar (user 12-28
 * "상단바 영역 들어가는것도 다르지", "상단바 영역 비우면 더 좋을지도"), with the panel open and shut.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h1400dp-night-mdpi")
class CiderMotionCoverTopTest : TabletRig() {
    private val top = 34f
    private fun statusBar() {
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(act.window, false)
        val bars = android.view.WindowInsets.Type.statusBars()
        act.window.decorView.dispatchApplyWindowInsets(android.view.WindowInsets.Builder().setInsets(bars, android.graphics.Insets.of(0, Math.round(top * dd), 0, 0)).setVisible(bars, true).build())
        settle(600)
    }

    @Test fun onOneLine() {
        tablet(); statusBar()
        at(0f); settle(900)
        val b = com.oneuibook.siren.next.browse.Fixtures
        m.openItem(com.oneuibook.siren.next.browse.Items.item(b.album("a1", "Album", "IVE"))!!, null); settle(1800)
        for (open in listOf(false, true)) {
            if (open) { motion.openAside(SideTab.NOW); settle(1800) }
            val hero = box(tagged(TAG_ALBUM_HERO).last())
            if (open) assertEquals("the panel from the same line: $hero", top, box(tagged(SidePane.TAG).last()).t, 1f)
            assertTrue("under the status bar, open $open: $hero", hero.t >= top - 1f)
            // (over them the ground alone, from the window's one side to the other)
            val seen = look(whole)
            for (x in 1 until (w / 8f).toInt() - 1) assertTrue("over the cards at ${x * 8}", apart(seen.at(x * 8f, top / 2f), seen.at(x * 8f + 8f, top / 2f)) <= 6)
        }
        motion.shutAside(); m.back(); settle(1200)
        // an artist's photo the same, whatever the window
        m.open(Route.Artist(BrowseItem("artist", "ar1", "spotify:artist:ar1", "IVE", image = "https://example.invalid/ar1.png", bigImage = "https://example.invalid/ar1.png"))); settle(1800)
        val photo = tagged(TAG_ARTIST_PHOTO_LAYER).lastOrNull()?.let(::box)
        assertTrue("the photo $photo", photo != null && kotlin.math.abs(photo.l - LibraryColumn.NAMED_W) < 1f)
        assertEquals("it too under the status bar", top, photo!!.t, 1f)
        done()
    }
}
