package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.ui.ArtChange.Style
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.random.Random

/**
 * User 12-13 "곡 전환 애니메이션 랜덤모드 추가(토글로 넣고 빼기)" and "애니메이션 데모 추가": random as a choice in both
 * settings, taking one style of a pool the user fills with a switch per style, and the styles played on sample covers.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class ArtChangeRandomTest {
    @Before fun pace() = Frames.pace()

    @Test fun randomIsOfferedInBothSettings() {
        assertTrue(Style.RANDOM in ArtChange.AUTO)
        assertTrue(Style.RANDOM in ArtChange.BUTTON)
        assertEquals(Style.RANDOM, Style.of("random", ArtChange.AUTO_DEFAULT, ArtChange.AUTO))
        assertEquals(Style.RANDOM, Style.of("random", ArtChange.BUTTON_DEFAULT, ArtChange.BUTTON))
        // (the defaults stay as they were)
        assertEquals(Style.BLOTCH, ArtChange.AUTO_DEFAULT)
        assertEquals(Style.SLIDE, ArtChange.BUTTON_DEFAULT)
        // (never run as itself)
        assertEquals(ArtChange.Run(Style.NONE, 0), ArtChange.effective(Style.RANDOM, 35, false))
    }

    @Test fun randomTakesFromThePoolNeverTheSameTwiceRunning() {
        val rnd = Random(7)
        var last: Style? = null
        val seen = HashSet<Style>()
        repeat(200) {
            val s = ArtChange.resolve(Style.RANDOM, ArtChange.POOL.toSet(), last, rnd)
            assertTrue("one of the pool: $s", s in ArtChange.POOL)
            assertNotEquals("not the last one again", last, s)
            seen += s; last = s
        }
        assertEquals("every style comes up", ArtChange.POOL.toSet(), seen)
        // a pool of two alternates; a pool of one is that one
        val two = setOf(Style.FADE, Style.IRIS)
        last = null
        repeat(20) { val s = ArtChange.resolve(Style.RANDOM, two, last, rnd); assertTrue(s in two); assertNotEquals(last, s); last = s }
        assertEquals(Style.WIPE, ArtChange.resolve(Style.RANDOM, setOf(Style.WIPE), Style.WIPE, rnd))
        // any other style is itself
        assertEquals(Style.ZOOM, ArtChange.resolve(Style.ZOOM, two, null, rnd))
    }

    @Test fun poolIsKeptAndNeverEmpty() {
        assertEquals("all in at first", ArtChange.POOL.toSet(), ArtChange.poolOf(null))
        assertEquals(ArtChange.POOL.toSet(), ArtChange.poolOf(""))
        val p = ArtChange.toggled(ArtChange.toggled(ArtChange.POOL.toSet(), Style.BLOTCH, false), Style.PUSH, false)
        assertFalse(Style.BLOTCH in p); assertFalse(Style.PUSH in p)
        assertEquals("kept across starts", p, ArtChange.poolOf(ArtChange.poolKeys(p)))
        // the last one cannot be taken out
        var one = setOf(Style.FADE)
        one = ArtChange.toggled(one, Style.FADE, false)
        assertEquals(setOf(Style.FADE), one)
        // only the pool's styles have switches
        assertEquals(p, ArtChange.toggled(p, Style.NONE, true))
        assertFalse(Style.NONE in ArtChange.POOL || Style.SLIDE in ArtChange.POOL || Style.RANDOM in ArtChange.POOL)
    }

    @Test fun demoShowsTheStyleItWillRun() {
        assertEquals(Style.PUSH, ArtChangeDemo.shown(Style.SLIDE, ArtChange.POOL.toSet(), null))
        assertEquals(Style.IRIS, ArtChangeDemo.shown(Style.IRIS, ArtChange.POOL.toSet(), null))
        assertTrue(ArtChangeDemo.shown(Style.RANDOM, setOf(Style.ZOOM, Style.WIPE), null) in setOf(Style.ZOOM, Style.WIPE))
        assertEquals(0, ArtChangeDemo.ms(Style.NONE))
        assertEquals(Style.FADE.ms, ArtChangeDemo.ms(Style.FADE))
    }
}

/**
 * The demo on a real screen (user 12-13 "애니메이션 데모 추가"). Its animation runs on the frame clock, which under
 * Robolectric moves only in the first activity a JVM shows: so this runs in the behaviour test's JVM of its own.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class ArtChangeDemoTest {
    @Before fun pace() = Frames.pace()

    /** The demo on a real screen: a play swaps the sample covers over the style's length, the leaving one fading out. */
    @Test fun demoPlaysTheChange() {
        val play = mutableIntStateOf(0)
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent { ArtChangeDemoStage(Style.FADE, ArtChange.POOL.toSet(), play.intValue, side = 160.dp) }
        Frames.run(100)
        val v = act.window.decorView
        val d = v.resources.displayMetrics.density
        val at = IntArray(2).also { v.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) }
        fun px(): Int { val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); return b.getPixel(at[0] + (12 * d).toInt(), at[1] + (12 * d).toInt()) }
        fun red(c: Int) = c shr 16 and 0xFF
        val first = px()
        assertTrue("the first sample (red corner): ${Integer.toHexString(first)}", red(first) > 200)
        play.intValue = 1
        Frames.run(Style.FADE.ms / 2L)
        val mid = px()
        assertTrue("halfway both show: ${Integer.toHexString(mid)}", red(mid) in 60..200)
        Frames.run(Style.FADE.ms.toLong() + 200)
        val end = px()
        assertTrue("the second sample (teal corner): ${Integer.toHexString(end)}", red(end) < 60)
        assertTrue(abs(red(end) - 0x12) < 40)
    }
}
