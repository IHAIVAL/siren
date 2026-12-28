package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.browse.BrowseItem
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.browse.TAG_ALBUM_HERO
import com.oneuibook.siren.next.browse.TAG_ALBUM_PLAY
import com.oneuibook.siren.next.browse.TAG_ARTIST_PHOTO_LAYER
import com.oneuibook.siren.next.browse.TAG_COVER_MIRROR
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
 * The covers of a page and of the player beside it start on one line, under the status bar, each with its mirror over it (user 12-28
 * "상단바 영역 들어가는것도 다르지"); with the queue beside them the three are as wide as each other, and its buttons in its own.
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
        com.oneuibook.siren.next.settings.Looks.set(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), com.oneuibook.siren.next.settings.Looks.PANEL_EXPAND, true)
        at(1f); settle(900)
        val b = com.oneuibook.siren.next.browse.Fixtures
        m.openItem(com.oneuibook.siren.next.browse.Items.item(b.album("a1", "Album", "IVE"))!!, null); settle(1800)
        motion.run(motion.sheet, 1f); settle(1800)
        assertEquals("the queue beside it", lines()[1], share(), 1e-3f)
        val hero = box(tagged(TAG_ALBUM_HERO).last()); val mine = lay().cover
        assertEquals("the page's cover and the player's from one line: $hero $mine", mine.t, hero.t, 1f)
        assertEquals("under the status bar", top, hero.t, 1f)
        val third = SplitShare.third(w)
        assertEquals("the page's cover from edge to edge", third, hero.w, 1.5f)
        assertEquals("the player's part is as wide", third, lay().pane.w - lay().sheetPanel.w, 1f)
        val strip = box(tagged(TAG_COVER_MIRROR).last())
        assertTrue("its mirror from the page's top to it: $strip", kotlin.math.abs(strip.t) < 1f && kotlin.math.abs(strip.b - hero.t) < 1f && kotlin.math.abs(strip.w - hero.w) < 1.5f)
        assertTrue("play under it", box(tagged(TAG_ALBUM_PLAY).last()).t > hero.b)
        // the queue's buttons start on the line of its letters, in the queue's part
        val buttons = box(tagged(TAG_QUEUE_LYRICS).last()); val left = lay().sheetPanel.l
        assertTrue("in the queue's part: $buttons past $left", buttons.l > left && lay().stage!!.r <= left + 0.5f)
        m.back(); settle(1200); motion.run(motion.sheet, 0f); settle(1500)
        // (opened over the page in two columns, the player finds the page's cover on that line too: until 12-28 the page stood scrolled there)
        at(0f); m.openItem(com.oneuibook.siren.next.browse.Items.item(b.album("a1", "Album", "IVE"))!!, null); settle(1800)
        motion.run(motion.open, 1f); settle(1800)
        assertEquals("up over the page's two columns: ${box(tagged(TAG_ALBUM_HERO).last())}", lay().cover.t, box(tagged(TAG_ALBUM_HERO).last()).t, 1f)
        m.back(); settle(1200)
        // an artist's photo the same, whatever the window
        m.open(Route.Artist(BrowseItem("artist", "ar1", "spotify:artist:ar1", "IVE", image = "https://example.invalid/ar1.png", bigImage = "https://example.invalid/ar1.png"))); settle(1800)
        val photo = tagged(TAG_ARTIST_PHOTO_LAYER).lastOrNull()?.let(::box)
        assertTrue("the photo $photo", photo != null && kotlin.math.abs(photo.l - LibraryColumn.NAMED_W) < 1f)
        assertTrue("its mirror ${boxes(TAG_COVER_MIRROR)}", boxes(TAG_COVER_MIRROR).any { kotlin.math.abs(it.h - top) < 1f && kotlin.math.abs(it.t) < 1f })
        done()
    }
}
