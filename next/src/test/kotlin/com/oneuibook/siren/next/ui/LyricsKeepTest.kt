package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.look.Moving
import com.oneuibook.siren.next.lyrics.Lyrics
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * docs/CIDER_MOTION_PLAN.md §7 step 1 (frame record of 3.13.0, 폴드 울트라): each time the lyrics page opened, or the queue
 * came down over it, every line picture of the song up to the sung one and past it was made again (42–45 of a 44-line
 * song, 47–58 MB), one a frame through the whole movement. The real player here, the pictures counted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsKeepTest : PlayerRig() {
    private var count = LyricsHooks.rasterized.get()
    private val said = StringBuilder()

    @After fun unwatch() = watch(false)

    /** The song at rest, its page made ahead of the first opening (user 12-23, "가사 복귀 야니메이션 어색"). How many pictures. */
    private fun atRest(n: Int, at: Long = 99_000, ms: Long = 220_000): Long { open(n, 391f, 960f, 2.5f, at, ms); rest(); return made("at rest") }

    /** Line pictures made since last asked. */
    private fun made(what: String): Long {
        val now = LyricsHooks.rasterized.get()
        val n = if (now >= count) now - count else now
        count = now
        said.append(what).append(": ").append(n).append(" (held ").append(LyricsHooks.heldBytes.get() / 1_000_000).append(" MB)\n")
        File("build/outputs").mkdirs()
        File("build/outputs/lyrics_keep.txt").writeText(said.toString())
        return n
    }

    private fun toggleLyrics(what: String): Long { motion.toggleLyrics(); settle(); return made(what) }
    private fun toggleSheet(what: String): Long { motion.toggleSheet(); settle(); return made(what) }

    /** Times the library went through [what] ("Lyrics.measure", "Lyrics.drawMesh"). */
    private val went = HashMap<String, Int>()
    private fun watch(on: Boolean) { went.clear(); LyricsHooks.begin = if (on) { n -> synchronized(went) { went.merge(n, 1, Int::plus) }; 0L } else null }

    /** Where the lines stand, px from the first at its place; null: no page on screen. */
    private fun place(): Float? = page()?.let { p -> all(p).firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }?.value?.invoke() }

    private fun position(at: Long, playing: Boolean = true) = app.store.update {
        it.copy(playback = it.playback.copy(playing = playing, positionMs = at, reportedAtMs = android.os.SystemClock.elapsedRealtime()))
    }

    /** 폴드 울트라's cover screen, a song of 44 lines (5 s each): opened, shut, and the queue up and down over them. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theLinesAreNotMadeAgain() {
        val ahead = atRest(44)
        val first = toggleLyrics("first open")
        val shut = toggleLyrics("close")
        val again = listOf(toggleLyrics("open 2"), toggleLyrics("close 2"), toggleLyrics("open 3"))
        val over = listOf(toggleSheet("queue up over the lyrics"), toggleSheet("queue down"), toggleSheet("queue up 2"), toggleSheet("queue down 2"))
        assertTrue("the first open and what is made ahead of it are about a screen of lines\n$said", ahead + first in 1..FIRST)
        assertTrue("nor any on the way\n$said", (again + over + shut + first).all { it <= AGAIN })
        // (the song goes on: a line sung is one new line ahead. As published a whole view of lines either side was made
        // each time the lines moved up, 17 here)
        val on = (1..4).map { settle(625); made("a line on") }
        assertTrue("one line on, one more made\n$said", on.all { it <= AGAIN })
    }

    /** The page is there, hidden: the player moves, and nothing of the lyrics is measured, drawn or read out. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun hiddenItTakesNoPart() {
        atRest(44)
        toggleLyrics("open"); toggleLyrics("close")
        // (the song goes back to the line before and stops there: the hidden page looks once a second, and goes back too)
        position(101_000, playing = false)
        settle(150)
        watch(true)
        toggleSheet("queue up"); toggleSheet("queue down")
        motion.run(motion.open, 0f); settle(); motion.run(motion.open, 1f); settle()
        val seen = synchronized(went) { HashMap(went) }
        watch(false)
        assertEquals("measured: $seen", 0, seen["Lyrics.measure"] ?: 0)
        assertNull("not there for anyone", page())
        assertEquals("made", 0L, made("still"))
    }

    /** Shown again it stands at the line sung now, from its first frame to its last: no scroll, nothing to catch up with. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun itComesBackAtTheSungLine() {
        atRest(44)
        toggleLyrics("open")
        val before = place()!!
        toggleLyrics("close")
        settle(2300)
        fun opens(what: String): Float {
            // (in the middle of a line, so that none ends while it opens)
            motion.toggleLyrics()
            val at = ArrayList<Float>()
            repeat(200) { step(); if (it % 10 == 0) Thread.sleep(5); place()?.let { p -> at += p } }
            assertTrue("$what: on screen for most of it, ${at.size}", at.size > 100)
            assertTrue("$what: it stands still while it opens: ${at.distinct()}", at.all { kotlin.math.abs(it - at.last()) <= 1f })
            return at.last()
        }
        position(121_500)
        val later = opens("after a while")
        assertTrue("further on: $before, then $later", later > before + 300f)
        toggleLyrics("close")
        // (a seek while it is hidden, and opened at once)
        position(41_500)
        val back = opens("after a seek")
        assertTrue("back: $later, then $back", back < before - 300f)
    }

    /** What it holds goes with the song, with another letter size or window, and when the system asks. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun itLetsGo() {
        drawn = false
        atRest(44)
        // (what was made ahead goes when the system asks, and is not made again before the lyrics are opened)
        val ahead = held()
        LyricsMemory.letGo()
        settle(60)
        // (what the preview over the plateau holds: the sung line)
        val alone = held()
        assertTrue("made ahead: $ahead, then $alone", ahead > alone + 5_000_000)
        rest()
        assertTrue("left alone after that: ${held()} of $alone", held() < alone + 2_500_000)
        fun opened(what: String) { toggleLyrics("open, $what"); assertTrue("$what: ${held()}\n$said", held() > alone + 5_000_000); toggleLyrics("close") }
        // (looked at while something still moves, so that the page of what is new now is not made ahead yet)
        fun gone(what: String) {
            Moving.begin()
            try { settle(60); assertTrue("$what: ${held()} of $alone\n$said", held() < alone + 2_500_000) } finally { Moving.end() }
        }
        opened("song")
        play(43, 99_000, 220_000)
        gone("another song")
        opened("memory")
        LyricsMemory.letGo()
        gone("the system asks")
        opened("window")
        window.value = WindowSpec(400f, 900f, Insets(top = 30f, bottom = 16f), density = 2.5f)
        gone("another window")
        // (and with the page on screen, some lines sung since: those on it stay, and it goes on)
        toggleLyrics("open")
        settle(1900)
        val on = held()
        LyricsMemory.letGo()
        val kept = held()
        assertTrue("the lines on screen stay: $kept of $on", kept in 4_000_000 until on)
        made("the lines on")
        settle(20)
        assertTrue("those on screen are not made again\n$said", made("after it") <= AGAIN)
        assertTrue("still on screen", place() != null)
    }

    /** A long song to its end: what is held stays within the limit and the lines on screen. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun aLongSongStaysWithinTheLimit() {
        atRest(84, at = 500, ms = 84_000)
        toggleLyrics("open")
        var most = 0L
        repeat(60) { settle(125); most = maxOf(most, held()) }
        made("60 lines on")
        assertTrue("held ${most / 1_000_000} MB\n$said", most in 10_000_000..32_000_000)
    }

    private fun held() = LyricsHooks.heldBytes.get()

    private companion object {
        /** The lines on screen and the warm-up's six ahead of the sung one; the whole song was 42–45 of 44. */
        const val FIRST = 20L
        /** The song has moved on by a line meanwhile: the one ahead, the preview's, and what the springs reach. */
        const val AGAIN = 4L
    }
}
