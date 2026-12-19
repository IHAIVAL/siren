package com.oneuibook.siren.next.ui

import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoundEffect
import androidx.compose.ui.platform.SoundEffect
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.Press.pressable
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Touch sound off (user card 12-19 17:48 KST, COMPOSE_113_PLAN A): a tap inside [QuietTaps] asks for no click sound,
 * for both kinds of button the app has ([tap] and `pressable`). Without it the same taps do ask, so the test can fail.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class QuietTapsTest {
    @Before fun pace() = Frames.pace()

    private class Counting : SoundEffect {
        var clicks = 0
        override fun playClickSound() { clicks++ }
    }

    /** Two buttons, 100dp tall each: [tap] on top, `pressable` under it. Returns (taps, sounds). */
    private fun run(quiet: Boolean): Pair<Int, Int> {
        val sound = Counting()
        var taps = 0
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val buttons: @Composable () -> Unit = {
            Column {
                Box(Modifier.fillMaxWidth().height(100.dp).tap { taps++ })
                Box(Modifier.fillMaxWidth().height(100.dp).pressable(0.96f, { taps++ }))
            }
        }
        act.setContent {
            CompositionLocalProvider(LocalSoundEffect provides sound) {
                if (quiet) QuietTaps(buttons) else buttons()
            }
        }
        Frames.run(200)
        val d = act.resources.displayMetrics.density
        val root = act.window.decorView
        tap(root, 200f * d, 50f * d)
        Frames.run(400)
        tap(root, 200f * d, 150f * d)
        Frames.run(400)
        return taps to sound.clicks
    }

    @Test fun appTapsMakeNoClickSound() {
        val (taps, clicks) = run(quiet = true)
        assertEquals("both buttons got their tap", 2, taps)
        assertEquals("no click sound asked for", 0, clicks)
    }

    @Test fun withoutQuietTapsTheSameTapsClick() {
        val (taps, clicks) = run(quiet = false)
        assertEquals(2, taps)
        assertEquals("Compose's clickable asks for the click sound on each tap", 2, clicks)
    }

    private fun ev(action: Int, down: Long, x: Float, y: Float) =
        MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0)

    private fun tap(v: android.view.View, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_DOWN, t, x, y))
        Frames.run(48)
        v.dispatchTouchEvent(ev(MotionEvent.ACTION_UP, t, x, y))
    }
}
