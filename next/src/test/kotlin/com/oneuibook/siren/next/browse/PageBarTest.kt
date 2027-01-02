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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.look.Trial
import com.oneuibook.siren.next.ui.Frames
import com.oneuibook.siren.next.ui.RecordedLayers
import kotlinx.coroutines.runBlocking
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
 * b106 (user 12-13 16:09 "플리 스크롤할때 위에 제목 겹쳐지네", screenshot of a playlist page on the phone): scrolled, the
 * rows showed through the bar's "‹ Title" (the old wash was the theme's colour fading to nothing by the bar's foot, about
 * half clear behind the title). Now the page's own background covers the list solid down to the bar's foot and fades out
 * under it: drawn on a real screen, the title row's band is the page's colour, the rows show again below the fade.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class PageBarTest {
    @Before fun pace() = Frames.pace()

    private val row = Color(0xFFD02020)

    private fun close(a: Int, b: Int, tol: Int = 6): Boolean =
        abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) <= tol && abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) <= tol && abs((a and 0xFF) - (b and 0xFF)) <= tol

    @Test fun scrolledRowsGoUnderTheBarNotThroughIt() {
        val look = Look(dark = false)
        val state = LazyListState()
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            CompositionLocalProvider(LocalLook provides look) {
                PageFrame("JOJO's Bizarre Adventure", PaddingValues(), onBack = {}, state = state) {
                    items(60) { Box(Modifier.fillMaxWidth().height(70.dp).background(row)) }
                }
            }
        }
        Frames.run(100)
        val v = act.window.decorView
        fun shot(): Bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        val d = v.resources.displayMetrics.density
        val bg = look.bg.toArgb()
        // (a point in the title row's band, right of the title's words; and one well under the bar's foot and fade)
        val x = v.width - (8 * d).toInt()
        // at rest the list starts under the bar: the band is the page's colour
        var b = shot()
        val insetTop = IntArray(2).also { v.findViewById<android.view.View>(android.R.id.content).getLocationInWindow(it) }[1]
        val statusTop = androidx.core.view.ViewCompat.getRootWindowInsets(v)
            ?.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars())?.top ?: 0
        val band = insetTop + statusTop + (37 * d).toInt()
        val below = insetTop + statusTop + ((PageBar.SOLID_DP + PageBar.FADE_DP + 30) * d).toInt()
        assertTrue("at rest the band is the page's colour: ${Integer.toHexString(b.getPixel(x, band))}", close(b.getPixel(x, band), bg))
        // scrolled: the rows are under the band, which stays the page's colour; below the fade the rows show
        runBlocking { state.scrollToItem(12, 30) }
        Frames.run(100)
        b = shot()
        assertTrue("scrolled, the title's band is still the page's colour, not the rows': ${Integer.toHexString(b.getPixel(x, band))}", close(b.getPixel(x, band), bg))
        assertTrue("and the status bar's band too: ${Integer.toHexString(b.getPixel(x, insetTop + statusTop / 2 + 2))}", close(b.getPixel(x, insetTop + maxOf(1, statusTop / 2)), bg))
        assertTrue("under the bar the rows show: ${Integer.toHexString(b.getPixel(x, below))}", close(b.getPixel(x, below), row.toArgb()))
    }

    @org.junit.After fun back() = Trial.set(emptySet())

    /**
     * docs/STUTTER_ROUND5_PLAN.md §11-5 F2: the backing was a picture as large as the page, there or not: each page kept under the player
     * held one for a bar at nothing. Nothing of it to see is no picture now, and there it is as tall as it reaches; what is seen
     * is the same to the pixel, on the way there too.
     */
    @Test fun aPictureOnlyOfWhatIsSeen() {
        val wash = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF7A3010), Color(0xFF103A7A), Color(0xFF0A0A0A)))
        for ((name, dark, backdrop) in listOf(Triple("light", false, null), Triple("dark", true, null), Triple("its own background", true, wash)))
            for (density in listOf(2f, 2.55f)) {
                val state = LazyListState()
                val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
                act.setContent {
                    CompositionLocalProvider(LocalLook provides Look(dark = dark), androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density)) {
                        PageFrame("JOJO's Bizarre Adventure", PaddingValues(), onBack = {}, state = state, backdrop = backdrop) {
                            items(60) { Box(Modifier.fillMaxWidth().height(70.dp).background(if (it % 2 == 0) row else Color(0xFF20B0D0))) }
                        }
                    }
                }
                Frames.run(100)
                val v = act.window.decorView
                fun shot(): IntArray = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).let { b -> v.draw(Canvas(b)); IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) } }
                fun as26(on: Boolean) { Trial.set(if (on) setOf(Trial.BAR_BACK) else emptySet()); Frames.run(50) }
                val tall = kotlin.math.ceil((androidx.core.view.ViewCompat.getRootWindowInsets(v)?.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars())?.top ?: 0) + (PageBar.SOLID_DP + PageBar.FADE_DP) * density).toInt() + 1
                for ((at, by) in listOf(0 to 0, 0 to (7 * density).toInt(), 0 to (13 * density).toInt(), 12 to 30)) {
                    val what = "$name, density $density, scrolled $at + $by"
                    runBlocking { state.scrollToItem(at, by) }
                    as26(true)
                    val then = shot(); val had = RecordedLayers.apart(v)
                    assertTrue("$what: 26.1227.1 had one as large as the page: $had", had.any { it.first == v.width && it.second > v.height / 2 })
                    as26(false)
                    val now = shot(); val has = RecordedLayers.apart(v)
                    assertTrue("$what: the same picture, ${now.indices.count { now[it] != then[it] }} pixels are others", now.contentEquals(then))
                    if (at + by == 0) assertTrue("$what: none for a bar that is not there: $has", has.isEmpty())
                    else assertTrue("$what: only as tall as it reaches, $tall: $has", has.size == 1 && has[0].first == v.width && has[0].second in 1..tall)
                }
            }
    }
}
