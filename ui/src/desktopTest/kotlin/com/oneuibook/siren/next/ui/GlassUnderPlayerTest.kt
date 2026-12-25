package com.oneuibook.siren.next.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Density
import com.oneuibook.siren.next.Pages
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.layout.WindowKind
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.state.Playback
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import dev.chrisbanes.haze.HazeLogger
import org.jetbrains.skiko.MainUIDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream

/**
 * What stands under the player rests on its way (docs/PLAYER_STUTTER_PLAN.md T3, user's record of 3.17.0): with home beneath,
 * its glass tiles and the bars' glass were told a new place and drawn anew on every frame of the way, 7 to 8 pieces a frame.
 * Now only the tabs' own glass is, as long as they are on their way out. Counted by what the glass says of itself.
 */
class GlassUnderPlayerTest : PcRig() {
    /** What the glass did in one frame. */
    private class Work(val drawn: Int, val placed: Int)

    @Test fun homesGlassRestsOnTheWay() {
        val w = 391; val h = 960
        val t = Track(TrackId("spotify:t1"), "Supernova Love", "IVE", album = "Album", durationMs = 201_000, artUrl = "https://i.scdn.co/image/al_t1")
        app.store.update { it.copy(track = t, playback = Playback(playing = true, positionMs = 61_000, durationMs = 201_000)) }
        app.art.follow(app.store.value); app.browse.select(Tab.HOME)
        val win = WindowSpec(w.toFloat(), h.toFloat(), displayLong = h.toFloat(), displayShort = w.toFloat(), statusBar = false)
        lateinit var m: PlayerMotion
        val scene = onWindow { ImageComposeScene(w, h, Density(1f), coroutineContext = MainUIDispatcher) {
            CompositionLocalProvider(LocalContext provides app) {
                val scope = rememberCoroutineScope()
                val motion = remember { PlayerMotion(scope).also { m = it } }
                val folded = remember { mutableStateOf(false) }
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    PlayerScreen(app, win, motion, object : PlayerHost { override fun output() {} }, none, keepPages = true) { mod, _ ->
                        Pages(app, mod, win, WindowKind.of(win), pages, false, folded, { motion.open.value >= 0.03f }, {}, {}, null, under = { motion.open.value }, ready = { motion.ahead }) {}
                    }
                }
            }
        } }
        var ns = 0L
        fun step(by: Long) = onWindow { Snapshot.sendApplyNotifications(); ns += by; scene.render(ns); Unit }
        fun listened(by: Long): Work {
            val was = System.out; val said = ByteArrayOutputStream()
            System.setOut(PrintStream(said, true)); HazeLogger.enabled = true
            try { step(by) } finally { HazeLogger.enabled = false; System.setOut(was) }
            val lines = said.toString().lines()
            return Work(lines.count { "HazeEffect" in it && "-> start draw()" in it }, lines.count { "onGloballyPositioned: position" in it })
        }
        try {
            // (its covers and rows come from other threads; what the glass says is listened to as home is put there)
            var drawn = 0; var placed = 0
            repeat(25) { listened(100_000_000L).let { drawn += it.drawn; placed += it.placed }; Thread.sleep(60) }
            assertTrue("home's glass was heard: $drawn drawn, $placed placed", drawn >= 6 && placed >= 6)
            for (to in listOf(1f, 0f, 1f, 0f)) {
                onWindow { m.run(m.open, to) }
                var moving = 0; var still = 0
                for (n in 0 until 300) {
                    val from = m.open.value
                    val did = listened(8_333_333L)
                    val now = m.open.value
                    // (the first step from either end is left out: home is seen again on it as the player leaves, and drawn once;
                    // on a phone that is done while the player waits for its pictures, [PlayerMotion.ahead])
                    if (now != from && from != 0f && from != 1f && now != to) {
                        moving++
                        val what = "to $to, from $from to $now"
                        // (the tabs' pill; the music bar's too where the player does not cover it yet, or no more)
                        val seen = if (minOf(from, now) < 0.035f) 2 else 1
                        assertTrue("$what: ${did.drawn} pieces of glass drawn", did.drawn <= seen)
                        assertTrue("$what: ${did.placed} told their place", did.placed <= seen)
                        // (the tabs are out of the window before half of the way)
                        if (minOf(from, now) > 0.5f) { still++; assertEquals("$what: glass drawn", 0, did.drawn); assertEquals("$what: told their place", 0, did.placed) }
                    }
                    if (now == to && n > 5) break
                }
                assertEquals(to, m.open.value, 0f)
                assertTrue("frames on the way: $moving, $still of them past the tabs", moving > 15 && still > 5)
                repeat(3) { step(300_000_000L) }
            }
        } finally { onWindow { scene.close() } }
    }
}
