package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.PlateauRows
import com.oneuibook.siren.next.layout.PlateauRows.Part
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * 12-27, seen in the renders of the Tab S10+ on its side, lyrics and queue beside the cover (1:1:1), the plateau's face off: the
 * upper half of the quality after the artist's name was not drawn. [Shaded] draws what moves by itself only in the band
 * [MovingRows.reach] tells it, and that asked a [Live] which had been let go of: made anew as the names were measured at their
 * new size on the way, the old one said "no quality there" for good, and the band ended half way up the letters.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w466dp-h400dp-xhdpi")
class PlateauBareQualityTest {
    private val state = PlayerState(
        track = Track(TrackId("spotify:abc"), "Take Me to the Beach", "Imagine Dragons", durationMs = 214_000),
        playback = Playback(playing = false, positionMs = 21_000, durationMs = 214_000), output = OutputDevice.THIS_PHONE,
    )
    private val none = object : PlateauActions {
        override fun toggle() {}; override fun next() {}; override fun previous() {}; override fun seek(ms: Long) {}
        override fun shuffle() {}; override fun repeat() {}; override fun add() {}; override fun more() {}
        override fun output() {}
    }

    @Test fun theQualityAfterTheNameIsWholeOnceTheCardHasBecomeTheSmallOne() {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        fun card(k: Float) = PlateauAt(LBox(8f, 8f, 458f, 8f + PlateauRows.FULL_H + (PlateauRows.NARROW_H - PlateauRows.FULL_H) * k), compact = k, narrow = k)
        val at = mutableStateOf(card(0f))
        act.setContent {
            CompositionLocalProvider(LocalLives provides rememberLives()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF202838))) {
                    Plateau(state, { at.value }, OutputLabel("Galaxy Buds3 Pro", Glyph.EARBUDS), none, dark = true, face = false)
                }
            }
        }
        val d = act.resources.displayMetrics.density
        fun shot(): Bitmap {
            Snapshot.sendApplyNotifications(); ShadowLooper.idleMainLooper()
            return Bitmap.createBitmap((466 * d).toInt(), (400 * d).toInt(), Bitmap.Config.ARGB_8888).also { act.window.decorView.draw(Canvas(it)) }
        }
        shot().recycle()
        for (i in 1..20) { at.value = card(i / 20f); shot().recycle() }
        val b = shot()
        // (the service's round mark before the words, in its green: as tall as it is wide)
        val item = at.value.rows(bare = true)[Part.QUALITY_NAME]
        val row = item.box.offset(8f, 8f); val mark = QualityLogo.size(item.textSp) * d
        fun green(x: Int, y: Int): Boolean { val c = b.getPixel(x, y); val g = c shr 8 and 255; return g > 150 && g > (c shr 16 and 255) + 80 && g > (c and 255) + 60 }
        val ys = ((row.t - 6f) * d).toInt()..((row.b + 6f) * d).toInt()
        val l = ((row.l * d).toInt()..(row.r * d).toInt()).first { x -> ys.any { green(x, it) } }
        val tall = ys.count { y -> (l..(l + mark).toInt()).any { green(it, y) } }
        assertTrue("the mark whole: $mark px, $tall of it drawn", tall >= mark * 0.9f)
    }
}
