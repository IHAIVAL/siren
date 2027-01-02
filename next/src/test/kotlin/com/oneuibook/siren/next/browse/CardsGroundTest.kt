package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.oneuibook.siren.next.look.Glass
import com.oneuibook.siren.next.ui.Frames
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The ground under the pages' and the player's cards ([CardsGround]) is the bars' glass over home's ground, though nothing is blurred for it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w800dp-h600dp-mdpi")
class CardsGroundTest {
    private fun drawn(content: Modifier): Bitmap {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { Box(Modifier.fillMaxSize().then(content)) }
        Frames.run(100)
        val v = act.window.decorView
        return Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)); act.finish() }
    }

    private fun same(dark: Boolean, cols: List<Color>, within: Int) {
        val look = Look(dark); val wash = Wash { cols }
        val page = drawn(Modifier.background(look.bg).albumWash(wash, dark))
        val ground = CardsGround()
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { ground.Tell(wash, look, null); Box(Modifier.fillMaxSize().drawBehind { with(ground) { fill(size.width, size.height) } }) }
        Frames.run(100)
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); act.finish()
        for (kx in listOf(0.02f, 0.3f, 0.65f, 0.99f)) for (ky in listOf(0.02f, 0.25f, 0.5f, 0.75f, 0.98f)) {
            val x = (b.width * kx).toInt(); val y = (b.height * ky).toInt()
            val is_ = b.getPixel(x, y); val glass = Glass.over(Color(page.getPixel(x, y)), dark).toArgb()
            val off = listOf(0, 8, 16).maxOf { abs((is_ shr it and 255) - (glass shr it and 255)) }
            assertTrue("dark $dark at $x,$y: ${Integer.toHexString(is_)}, the glass there ${Integer.toHexString(glass)}", off <= within)
        }
        assertTrue(ground.light != dark)
    }

    private val cover = listOf(0xFF2E8B57.toInt(), 0xFFE08030.toInt(), 0xFF3050C0.toInt())
    // (a channel the glass lifts past white ends there in either, but not at the same mix)
    @Test fun light() = same(false, AlbumWash.three(cover, false), 14)
    @Test fun dark() = same(true, AlbumWash.three(cover, true), 6)
    @Test fun withNoWash() = same(false, List(3) { Color.Transparent }, 2)

    /** User 2027-01-02 "걍 저 선이 색이 바뀌는게 정신없다니까": the split's gap is of the theme, whatever plays. */
    @Test fun theGapKeepsItsColour() {
        for (dark in listOf(false, true)) {
            val ground = CardsGround()
            var song by androidx.compose.runtime.mutableStateOf(cover)
            val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            act.setContent { ground.glow = song; ground.Tell(Wash { AlbumWash.three(song, dark) }, Look(dark), null) }
            Frames.run(100); val first = ground.plain
            song = cover.reversed(); Frames.run(100)
            org.junit.Assert.assertEquals(first, ground.plain)
            org.junit.Assert.assertEquals(if (dark) CardsGround.PLAIN_DARK else CardsGround.PLAIN_LIGHT, first)
            act.finish()
        }
    }
}
