package com.oneuibook.siren.next.ui

import android.os.SystemClock
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.oneuibook.siren.next.browse.Route
import com.oneuibook.siren.next.ci.LyricsProbe
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.Without
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * docs/PLAYER_STUTTER_PLAN.md T1 (3.17.0's frame record: the player missed 23 to 25 % of its frames, up to 9 in a row): the
 * player's way out of the music bar and back starts once what goes with it is a picture and a frame has come on time, not
 * while those pictures still hold the frames up. A finger that pulls it does not wait.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionReadyTest : SmallMotionRig() {
    private val window = LBox(0f, 0f, 391f, 960f)
    private val m get() = app.browse
    private lateinit var bar: Pair<Float, Float>
    private fun open() = motion.open.value
    private fun goBack() = act.onBackPressedDispatcher.onBackPressed()
    /** The next frame comes [ms] late: something held the thread up. */
    private fun late(ms: Long) { ShadowSystemClock.advanceBy(Duration.ofMillis(ms)); frame() }

    /** Whether the pages are one picture now: a layer round home's own heading is drawn apart; not where they are not drawn at all. */
    private fun pictured(): Boolean {
        fun apart(layer: Any): Boolean = layer.javaClass.declaredFields.filter { it.type == GraphicsLayer::class.java }
            .any { it.isAccessible = true; (it.get(layer) as GraphicsLayer?)?.compositingStrategy == CompositingStrategy.Offscreen }
        var at: LayoutInfo? = nodes().firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.endsWith("오늘의 추천") } == true }?.layoutInfo
        while (at != null) { if (at.getModifierInfo().any { i -> i.extra?.let(::apart) == true }) return true; at = at.parentInfo }
        return false
    }

    private class Step(val open: Float, val pictured: Boolean, val ahead: Boolean)
    /** Frame by frame until the player has left [from], the [slow]th of them 60 ms late. */
    private fun leaves(from: Float, slow: Int = 0): List<Step> {
        val seen = ArrayList<Step>()
        do {
            if (seen.size + 1 == slow) late(60) else frame()
            seen += Step(open(), pictured(), motion.ahead)
            assertTrue("it never starts", seen.size < 30)
        } while (open() == from)
        return seen
    }

    @Test fun theWayStartsWhenItsPicturesAreMade() {
        start(); settle(1500)
        motion.clock = { SystemClock.uptimeNanos() }
        // (home's slowly breathing glow, the clip, the wave and the clock stand still for the pictures)
        m.prefs.edit().putBoolean(com.oneuibook.siren.next.browse.AlbumWash.PREF, false).commit()
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }; settle(1500)
        look(window)
        bar = Dock.drawn!!.mini!!.let { it.cx to it.cy }
        bothWays(); neverInTime(); nothingIsSeenOfTheWait(); turnedBack(); aSecondTap(); backTwice(); aFinger(); leftOut()
    }

    private fun bothWays() {
        for (slow in 0..3) for (to in listOf(1f, 0f)) {
            if (to == 1f) press(bar) else goBack()
            val way = leaves(1f - to, slow)
            val said = "to $to, frame $slow late: " + way.joinToString { "${it.open}${if (it.pictured) " picture" else ""}${if (it.ahead) " ahead" else ""}" }
            val waited = way.dropLast(1)
            // (after a late one the next comes in the same step)
            assertTrue("$said: made and drawn before it", waited.size >= (if (slow in 1..2) 2 else 3) && waited.takeLast(2).all { it.pictured && it.ahead })
            assertTrue("$said: and there on it", way.last().pictured && !way.last().ahead)
            assertTrue("$said: seen from its start", kotlin.math.abs(way.last().open - (1f - to)) <= 0.02f)
            assertTrue("$said: soon", waited.size <= 5)
            settle(900); assertEquals(to, open(), 0f)
            assertFalse("pages of their own again", to == 0f && pictured())
        }
    }

    // the frames stay late: it goes a tenth of a second after the tap
    private fun neverInTime() {
        for (to in listOf(1f, 0f)) {
            if (to == 1f) press(bar) else goBack()
            val t = SystemClock.uptimeMillis()
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(40))
            var n = 0
            while (open() == 1f - to) { frame(5); assertTrue("it never starts", n++ < 30) }
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
            assertTrue("to $to after ${SystemClock.uptimeMillis() - t} ms", SystemClock.uptimeMillis() - t in 100..205)
            settle(900); assertEquals(to, open(), 0f)
        }
    }

    private fun nothingIsSeenOfTheWait() {
        fun waits(what: String, before: Look, most: Int, ask: () -> Unit) {
            ask()
            repeat(3) {
                frame(); assertTrue(what, motion.ahead)
                var off = 0; look(window).each { x, y, c -> if (SmallMotionRig.apart(c, before.at(x, y)) > most) off++ }
                assertEquals("$what: px that differ", 0, off)
            }
            settle(900)
        }
        // (the shut player is there at one step of 255)
        waits("shut", look(window), 3) { motion.run(motion.open, 1f) }
        // (the plateau and the strip are pictures of their own as on the way: laid over the rest, their half-clear pixels round
        // up or down by a step or two of 255 a colour)
        waits("open", look(window), 10) { motion.run(motion.open, 0f) }
    }

    // Back before it opens: it stays shut, and opens as ever after
    private fun turnedBack() {
        val before = look(window)
        press(bar); frame(2)
        assertEquals("it opens, for whoever asks", 1f, motion.open.targetValue, 0f); assertTrue(motion.open.isRunning)
        goBack()
        repeat(40) { frame(); assertEquals(0f, open(), 0f) }
        assertFalse(motion.ahead); assertFalse(motion.open.isRunning); assertFalse(act.isFinishing)
        settle(300); assertEquals("the window as before", 0f, look(window).off(before), 0.02f)
        // (and asked to stay open before it shuts)
        press(bar); settle(900); goBack(); frame(2); motion.run(motion.open, 1f)
        repeat(40) { frame(); assertEquals(1f, open(), 0f) }
        assertFalse(motion.ahead)
        goBack(); settle(900); assertEquals(0f, open(), 0f)
    }

    // the player lies unseen over the music bar in the wait: a second tap is not for what it has there
    private fun aSecondTap() {
        press(bar); settle(900)
        val strip = lay().strip; val play = nodes().last { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == str(com.oneuibook.siren.next.R.string.play) } }.boundsInRoot
        goBack(); settle(900)
        for (at in listOf(bar, strip.cx to strip.cy, play.center.x / dd to play.center.y / dd)) {
            press(bar); frame()
            assertTrue(motion.ahead)
            val playing = app.store.value.playback.playing
            down(at); ShadowSystemClock.advanceBy(Duration.ofMillis(20)); up()
            settle(900)
            assertEquals(1f, open(), 0f); assertEquals("$at", 0f, motion.sheet.targetValue, 0f); assertEquals(0f, motion.lyrics.targetValue, 0f)
            assertEquals("$at", playing, app.store.value.playback.playing)
            goBack(); settle(900)
        }
    }

    // Back once more as it is about to shut goes to the page under it, as it does on the way
    private fun backTwice() {
        m.open(Route.Settings("main")); settle(1500)
        press(bar); settle(900); assertEquals(1f, open(), 0f)
        goBack(); frame(2); assertEquals(1f, open(), 0f); assertEquals(1, m.stack().size)
        goBack(); assertEquals(0, m.stack().size)
        settle(1500); assertEquals(0f, open(), 0f)
    }

    // a finger has it at once, and takes it out of the wait
    private fun aFinger() {
        press(bar); settle(900)
        motion.drag(motion.open, -0.1f); frame(); assertEquals(0.9f, open(), 1e-3f)
        motion.release(motion.open, -3f); frame(2); assertTrue("let go it goes on", open() < 0.9f); settle(900); assertEquals(0f, open(), 0f)
        press(bar); frame(); motion.drag(motion.open, 0.3f); frame(2)
        assertEquals(0.3f, open(), 1e-3f); assertFalse(motion.ahead)
        motion.release(motion.open, 0f); settle(900); assertEquals(0f, open(), 0f)
    }

    private fun leftOut() {
        try {
            LyricsProbe.without(Without.AHEAD, true)
            for (to in listOf(1f, 0f)) {
                motion.run(motion.open, to); val way = leaves(1f - to)
                assertTrue("at once", way.size <= 3 && way.none { it.ahead }); settle(900)
            }
        } finally { LyricsProbe.withAll() }
    }
}
