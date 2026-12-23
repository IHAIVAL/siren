package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.oneuibook.siren.next.browse.SearchScope
import com.oneuibook.siren.next.browse.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * The search field's four states (user's card 12-23 "나 · 라벨이 안에"): left alone, touched, typed in, searched. The glyph
 * and the label take the accent only while the keyboard is up, and the ✕ has its ground only while there is something
 * to take away. Pictures in build/outputs/ui-screens/field_<theme>_<state>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FieldShotTest : BehaviourRig() {
    override val likedIo = java.util.concurrent.Executor { }
    @Before fun fresh() = Frames.fresh()

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
    @Test fun dark() = states("dark")

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-notnight-400dpi")
    @Test fun light() = states("light")

    private fun field() = nodes().last { it.config.getOrNull(SemanticsProperties.TestTag) == Dock.TAG_SEARCH_FIELD }
    private fun type(q: String) = field().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(q))

    /** How far the keyboard holds the bar up (dp). */
    private var up = 0f

    private fun keyboard(px: Int) {
        up = px / act.resources.displayMetrics.density
        val v = act.window.decorView
        val b = ViewCompat.getRootWindowInsets(v)?.let { WindowInsetsCompat.Builder(it) } ?: WindowInsetsCompat.Builder()
        ViewCompat.dispatchApplyWindowInsets(v, b.setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px)).setVisible(WindowInsetsCompat.Type.ime(), px > 0).build())
        settle(400)
    }

    private fun states(theme: String) {
        boot(391f, 960f)
        val m = app.browse
        m.app.setTheme(theme); m.search.pick(SearchScope.ALL)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        m.select(Tab.SEARCH); settle(800)
        val d = act.resources.displayMetrics.density
        /** The picture, then what of it is the accent's: round the glyph, and over the typed line; and the ✕'s ground against the glass. */
        fun state(name: String): Triple<Boolean, Boolean, Boolean> {
            settle(600)
            val b = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
            File(File("build/outputs/ui-screens").apply { mkdirs() }, "field_${theme}_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val p = Dock.drawn!!.pill
            val cy = p.cy - up
            fun red(l: Float, t: Float, r: Float, bt: Float): Boolean = ((l * d).toInt() until (r * d).toInt()).any { x -> ((t * d).toInt() until (bt * d).toInt()).any { y ->
                b.getPixel(x, y).let { c -> (c shr 16 and 255) > 150 && (c shr 8 and 255) < 110 && (c and 255) < 130 } } }
            // (two spots by the ✕, inside its ground and outside)
            val cx = p.r - Dock.SEARCH_CLOSE_IN
            val on = b.getPixel(((cx - 12f) * d).toInt(), (cy * d).toInt()); val off = b.getPixel(((cx - 20f) * d).toInt(), (cy * d).toInt())
            return Triple(red(p.l + 14f, cy - 11f, p.l + 36f, cy + 11f), red(p.l + Dock.SEARCH_FIELD_IN, cy - 18f, p.l + 130f, cy - 6f),
                abs((on and 255) - (off and 255)) >= 8)
        }
        keyboard(700); keyboard(0)
        assertEquals("left alone", Triple(false, false, false), state("1rest"))
        val g = Dock.drawn!!.pill
        tap(g.cx, g.cy); keyboard(700)
        assertEquals("touched", Triple(true, true, false), state("2focus"))
        type("Vau")
        assertEquals("typed in", Triple(true, true, true), state("3typing"))
        m.search.submit("Vaundy"); keyboard(0)
        assertEquals("searched, the keyboard gone", Triple(false, false, true), state("4sent"))
        assertTrue("the field is where the bar was", Dock.drawn!!.pill.let { abs(it.t - g.t) < 0.5f && it.h == g.h && it.w == g.w })
    }
}
