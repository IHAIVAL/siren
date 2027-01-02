package com.oneuibook.siren.next.browse

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.Frames
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * 12-22 (폴드 울트라 split, home: the cards' names "Imagine Dragons", "Kenshi Yonezu" readable under and beside the
 * floating bottom bar; card "가 · 바 밑만 정리"): the list ends behind the bar's pill. Drawn on a real screen with a list of
 * strongly coloured rows: from a little over the pill's foot down there is only the page's own background, over the pill
 * the rows are untouched, wherever the pill stands.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w1400dp-h900dp-land-mdpi")
class PageFootTest {
    @Before fun pace() = Frames.pace()

    /** A pages' area [w] × [h] in a window [winW] wide over a [nav] navigation inset. */
    private data class Place(val name: String, val w: Float, val h: Float, val winW: Float, val nav: Float, val tablet: Boolean = false, val music: Boolean = false)

    private val row = Color(0xFFD02020)
    private val last = Color(0xFF2020D0)
    private val phone = Place("phone", 411f, 891f, 411f, 24f, music = true)
    private val split = Place("폴드 울트라 split", 373f, 872f, 750f, 0f)
    private val tablet = Place("tablet row", 1400f, 876f, 1400f, 24f, tablet = true, music = true)

    private lateinit var act: ComponentActivity
    private var place by mutableStateOf(phone)
    private var rows by mutableStateOf(true)
    private var wash by mutableStateOf<List<Color>?>(null)
    private var fold by mutableFloatStateOf(0f)
    private var raise by mutableFloatStateOf(0f)
    private var state = LazyListState()
    private val look = Look(dark = false)

    private fun open() {
        act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            val p = place
            val pill = Dock.pillPlace(p.h, p.nav, p.tablet, p.winW, { fold }, { raise })
            CompositionLocalProvider(LocalLook provides look, LocalWash provides wash?.let { w -> Wash { w } }, LocalPillPlace provides pill) {
                Box(Modifier.size(p.w.dp, p.h.dp)) {
                    key(p) {
                        // (the pages' room at the foot as the shell gives it: the whole bar's, the music bar's too)
                        PageFrame("Home", FootPadding { (Dock.chrome(geo(), p.h) + raise).dp }, onBack = {}, state = state) {
                            if (rows) { items(40) { Box(Modifier.fillMaxWidth().height(70.dp).background(row)) }; item { Box(Modifier.fillMaxWidth().height(70.dp).background(last)) } }
                        }
                    }
                }
            }
        }
        Frames.run(100)
    }

    private fun geo(): Dock.Geo = place.let { Dock.geometry(it.w, it.h, it.nav, it.tablet, 4, if (it.music) 1f else 0f, fold, it.winW) }

    private fun shot(): Bitmap {
        Frames.run(64)
        val v = act.window.decorView
        return Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    }

    private fun off(a: Int, b: Int): Int = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))

    /** The rows end behind the pill as it stands now: [bare] is the same page without rows. */
    private fun endsBehindThePill(what: String) {
        rows = false
        val bare = shot()
        // (the page really is without them, at this place: after other UI tests in the same JVM nothing composes again,
        // so this class runs in one of its own, next/build.gradle.kts)
        for (x in listOf(3, place.w.toInt() - 4)) assertTrue("$what: no rows yet", off(bare.getPixel(x, 300), row.toArgb()) > 40)
        assertEquals("$what: the page ends at ${place.w}", Color.White.toArgb(), if (place.w < bare.width) bare.getPixel(place.w.toInt() + 2, 300) else Color.White.toArgb())
        rows = true
        runBlocking { state.scrollToItem(12, 30) }
        val b = shot()
        val pill = geo().pill
        val top = pill.t - raise; val foot = pill.b - raise
        for (x in listOf(3, (place.w / 2).toInt(), place.w.toInt() - 4)) {
            // (from the pill's foot, less 8dp, to the window's: the page's background, whatever is scrolled there)
            for (y in Math.ceil(foot - PageFoot.SOLID_IN + 1.0).toInt() until place.h.toInt())
                assertTrue("$what: at $x,$y under the pill (${top}–$foot) the page's background, not ${Integer.toHexString(b.getPixel(x, y))}", off(b.getPixel(x, y), bare.getPixel(x, y)) <= 3)
            // (over the pill, and behind its first dp: the rows as they are)
            for (y in (top - 40f).toInt()..(top + PageFoot.CLEAR_IN - 1f).toInt())
                assertTrue("$what: at $x,$y over the pill (${top}–$foot) the rows, not ${Integer.toHexString(b.getPixel(x, y))}", off(b.getPixel(x, y), row.toArgb()) <= 3)
            // (between them it goes over evenly)
            val mid = ((top + PageFoot.CLEAR_IN + foot - PageFoot.SOLID_IN) / 2f).toInt()
            val g = b.getPixel(x, mid) shr 8 and 255
            val half = ((row.toArgb() shr 8 and 255) + (bare.getPixel(x, mid) shr 8 and 255)) / 2
            assertTrue("$what: half way at $mid: $g, about $half", abs(g - half) <= 12)
        }
    }

    @Test fun theListEndsBehindThePillWhereverItStands() {
        open()
        endsBehindThePill("phone")
        // the fold on its way and done: the edge goes with the pill
        for (k in listOf(0.25f, 0.5f, 0.75f, 1f)) { fold = k; endsBehindThePill("phone, fold $k") }
        fold = 0f
        // search with the keyboard up: the bar stands over it
        raise = 290f; endsBehindThePill("phone, keyboard"); raise = 0f
        place = split; endsBehindThePill(split.name)
        // (home's wash: the backing is the washed background of that very place)
        wash = listOf(Color(0xFF3050C0), Color(0xFFE08030), Color(0xFF30A060)); endsBehindThePill("${split.name}, washed"); wash = null
        place = tablet; endsBehindThePill(tablet.name)
    }

    @Test fun theLastRowStandsClearOfIt() {
        open()
        for (p in listOf(phone, split, tablet)) for (k in listOf(0f, 1f)) {
            place = p; fold = if (p === phone) k else 0f
            Frames.run(64)
            runBlocking { state.scrollToItem(40) }
            val b = shot()
            val col = (0 until p.h.toInt()).filter { off(b.getPixel(3, it), last.toArgb()) <= 3 }
            assertEquals("${p.name}, fold $k: the whole last row shows", 70, col.size)
            assertTrue("${p.name}, fold $k: over the pill", col.last() < geo().pill.t)
        }
    }

    @Test fun withoutABarNothingIsLaidThere() {
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        a.setContent {
            CompositionLocalProvider(LocalLook provides look) {
                Box(Modifier.size(411.dp, 891.dp)) { PageFrame("Home", PaddingValues(), onBack = {}) { items(40) { Box(Modifier.fillMaxWidth().height(70.dp).background(row)) } } }
            }
        }
        Frames.run(100)
        val v = a.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        assertTrue(off(b.getPixel(200, 891 - 57), row.toArgb()) <= 3)
        // (the list's own soft end, user 2027-01-02: until then its rows were cut at the window's foot)
        val ground = b.getPixel(200, 890); assertTrue("gone at the foot", off(ground, row.toArgb()) > 20)
        assertTrue("half way between", off(b.getPixel(200, 891 - 28), ground) in 8 until off(row.toArgb(), ground) - 8)
    }
}
