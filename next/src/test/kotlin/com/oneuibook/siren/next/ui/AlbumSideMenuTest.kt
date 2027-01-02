package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.TAG_SHEET_HEAD
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import com.oneuibook.siren.next.layout.Box as LBox

/**
 * User 2027-01-02, a picture of the album's songs in the cover's place: the player's ⋮ stood right over the album's own
 * menu. One menu button at a time, in every window, by touch on the whole app. One class a window (a JVM each).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class AlbumSideMenu : SmallMotionRig() {
    private fun on(tag: String) = nodes().any { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
    private fun turnOver() { val c = lay().cover; hold(c.cx, c.t + c.h * 0.4f); settle(1500) }

    protected fun oneMenu(name: String, w: Float, h: Float, expand: Float) {
        boot(w, h)
        device(name, maxOf(w, h), minOf(w, h))
        at(1f, expand = expand); settle(900)
        assertTrue("the player's ⋮ over its cover", on(TAG_PLAYER_MORE) && !on(TAG_BACK_MORE))
        turnOver()
        picture(name, w, h)
        assertTrue("the album's own", on(TAG_BACK_MORE))
        assertFalse("and no second one over it", on(TAG_PLAYER_MORE))

        // the album's opens its menu
        val own = placeOf(TAG_BACK_MORE)!!
        press(own.cx to own.cy); settle(900)
        assertTrue("its menu", on(TAG_SHEET_HEAD))
        back(); settle(900)
        assertTrue("the songs still there", on(TAG_BACK_MORE) && !on(TAG_SHEET_HEAD))

        // where the player's stood there is nothing of it to touch: the empty head brings the cover back, and ⋮ with it
        val was = lay().more
        press(was.cx to was.cy)
        val seen = ArrayList<Boolean>(); repeat(120) { frame(); seen += on(TAG_PLAYER_MORE) }
        assertFalse("no menu of the player's", on(TAG_SHEET_HEAD))
        assertTrue("⋮ back with the cover, and once", seen.last() && seen.zipWithNext().count { (a, b) -> a != b } <= 1)
        assertFalse(on(TAG_BACK_MORE))

        // the lyrics over the album's songs: their ⋮ is the player's
        turnOver()
        assertFalse(on(TAG_PLAYER_MORE))
        at(1f, expand = expand, lyrics = 1f); settle(900)
        assertTrue("⋮ with the lyrics", on(TAG_PLAYER_MORE) && !on(TAG_BACK_MORE))
        at(1f, expand = expand); settle(900)

        // an album that cannot be read has no menu: the player's stays
        app.store.update { it.copy(track = Track(TrackId("spotify:gone"), "Gone", "Nobody", "Nowhere", 200_000)) }; settle(1500)
        turnOver()
        assertTrue("the album side", on(TAG_BACK_THUMB))
        assertTrue("one menu still", on(TAG_PLAYER_MORE) && !on(TAG_BACK_MORE))
    }

    protected fun noSide(name: String, w: Float, h: Float) {
        boot(w, h)
        device(name, maxOf(w, h), minOf(w, h))
        at(1f, expand = 1f); settle(900)
        turnOver()
        assertTrue("one ⋮, no album side", on(TAG_PLAYER_MORE) && !on(TAG_BACK_MORE) && !on(TAG_BACK_THUMB))
    }

    private fun picture(name: String, w: Float, h: Float) {
        val dir = File("build/outputs/ui-screens").apply { mkdirs() }
        File(dir, "album_menu_$name.png").outputStream().use { look(LBox(0f, 0f, w, h)).b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

class AlbumSideMenuCoverTest : AlbumSideMenu() {
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi") @Test fun onThePhone() = oneMenu("cover", 391f, 960f, 0f)
}

class AlbumSideMenuSplitTest : AlbumSideMenu() {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-night-xhdpi") @Test fun besideThePages() = oneMenu("split", 750f, 872f, 0f)
}

class AlbumSideMenuTabletTest : AlbumSideMenu() {
    @Config(sdk = [35], qualifiers = "ko-w800dp-h1280dp-night-hdpi") @Test fun onTheTabletHeldUpright() = oneMenu("tablet", 800f, 1280f, 0f)
}

/** Two columns have no long press and so no album side: held or not, ⋮ is the only menu. */
class AlbumSideMenuFoldTest : AlbumSideMenu() {
    @Config(sdk = [35], qualifiers = "ko-w750dp-h872dp-night-xhdpi") @Test fun noneInTheWholeFold() = noSide("fold", 750f, 872f)
}

class AlbumSideMenuWideTest : AlbumSideMenu() {
    @Config(sdk = [35], qualifiers = "ko-w1280dp-h800dp-land-night-mdpi") @Test fun noneInTheWholeTablet() = noSide("wide", 1280f, 800f)
}
