package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.ci.LyricsProbe
import com.oneuibook.siren.next.look.Without
import com.oneuibook.siren.next.settings.Looks
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * docs/PLAYER_STUTTER_PLAN.md §11.3: the frames of the player standing open are a line of their own in the frame record, one for
 * the plateau with its face and one for it without; on its way, shut, or with its lyrics or queue up, they are not.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-night-400dpi")
class CiderMotionFramePageTest : SmallMotionRig() {
    @After fun clean() { Looks.set(app.browse.prefs, Looks.PLATEAU_FACE, Looks.PLATEAU_FACE_DEFAULT); FrameStats.page(null); FrameStats.report(true) }

    /** Frame by frame until [a] has come to rest at [to]: the name each frame's went under on the way. */
    private fun names(a: androidx.compose.animation.core.Animatable<Float, *>, to: Float): Set<String?> {
        val seen = LinkedHashSet<String?>()
        var n = 0
        do { frame(); if (a.value != a.targetValue && a.value in 0.01f..0.99f) seen += FrameStats.pageName(); n++ } while (a.value != to && n < 400)
        assertEquals(to, a.value, 0f)
        frame(3)
        return seen
    }

    // (one case: only the first window of a JVM is given frames)
    @Test fun thePlayerStandingIsALineOfItsOwnAndEachPictureHasItsSwitch() {
        start(); settle(1500)
        standing(); switches()
    }

    private fun standing() {
        assertNull("shut", FrameStats.pageName())
        for ((face, what) in listOf(true to "player standing, face on", false to "player standing, face off")) {
            Looks.set(app.browse.prefs, Looks.PLATEAU_FACE, face)
            motion.run(motion.open, 1f)
            assertEquals("on its way", setOf<String?>(null), names(motion.open, 1f))
            assertEquals(what, FrameStats.pageName())
            motion.toggleSheet()
            assertEquals("the queue comes up", setOf<String?>(null), names(motion.sheet, 1f))
            assertNull("the queue is up", FrameStats.pageName())
            motion.toggleSheet(); names(motion.sheet, 0f)
            assertEquals("the queue down again", what, FrameStats.pageName())
            motion.run(motion.open, 0f)
            assertEquals("on its way back", setOf<String?>(null), names(motion.open, 0f))
            assertNull("shut", FrameStats.pageName())
        }
        // (switched while it stands)
        motion.run(motion.open, 1f); names(motion.open, 1f)
        Looks.set(app.browse.prefs, Looks.PLATEAU_FACE, true); frame(3)
        assertEquals("player standing, face on", FrameStats.pageName())
        motion.run(motion.open, 0f); names(motion.open, 0f)
    }

    /** T0-g: each picture of the way can be left out of a record by itself, the others staying. */
    private fun switches() {
        Looks.set(app.browse.prefs, Looks.PLATEAU_FACE, true); settle(300)
        // (the plateau by its elapsed time: home shows the song's title too)
        val time = Regex("""\d+:\d\d""")
        val queue = str(R.string.strip_playing_from)
        fun now() = listOf(pictured { it.endsWith("오늘의 추천") }, pictured { time.matches(it) }, pictured { it.startsWith(queue) })
        val all = listOf(Without.PAGE_PICTURE, Without.PLATEAU_PICTURE, Without.STRIP_PICTURE)
        try {
            for (out in listOf(null) + all) {
                out?.let { LyricsProbe.without(it, true) }
                motion.run(motion.open, 1f)
                var n = 0
                while (motion.open.value < 0.3f && n++ < 60) frame()
                assertEquals("without ${out?.note}", all.map { it != out }, now())
                names(motion.open, 1f)
                assertEquals("at rest", listOf(false, false), now().drop(1))
                motion.run(motion.open, 0f); names(motion.open, 0f)
                LyricsProbe.withAll()
            }
        } finally { LyricsProbe.withAll() }
    }
}
