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
import com.oneuibook.siren.next.ui.Frames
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
}
