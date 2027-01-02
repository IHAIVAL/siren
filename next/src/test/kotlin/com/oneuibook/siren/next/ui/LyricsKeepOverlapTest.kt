package com.oneuibook.siren.next.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.layout.Insets
import com.oneuibook.siren.next.layout.WindowSpec
import com.oneuibook.siren.next.lyrics.Lyrics
import com.oneuibook.siren.next.lyrics.Word
import com.oneuibook.siren.next.settings.Looks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * docs/FULL_SPEC_PLAN.md stage G1 (the user's spec 5.3, 6.1, 6.2, 6.3, 7.2): things that happen while the player or the lyrics are
 * still on their way. The song changes, it is sought, the window changes, one after another; whatever comes between, each way
 * goes on without a step back and ends where it would have ended, the sung line at its place. The real player, frame by frame.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsKeepOverlapTest : PlayerRig() {
    /** Word by word. */
    private var worded = false

    override fun song(n: Int, ms: Long): Lyrics = if (!worded) super.song(n, ms) else Lyrics(super.song(n, ms).lines.map { l ->
        val each = (l.endMs - l.startMs) / l.text.length
        l.copy(words = l.text.mapIndexed { i, c -> Word(l.startMs + i * each, each, c.toString()) })
    }, synced = true)

    /** The song stands at [at] of itself from now on, or goes on from there. */
    private fun seek(at: Long, playing: Boolean = false) = app.store.update {
        it.copy(playback = it.playback.copy(playing = playing, positionMs = at, reportedAtMs = android.os.SystemClock.elapsedRealtime()))
    }

    /** (the covers' other ways of changing need a GPU) */
    private fun plainly() { for (wide in listOf(false, true)) Looks.setArtChange(app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE), wide, ArtChange.Style.FADE) }

    /** Another song of [n] lines, at [at], as a skip has it: the song first, its lyrics when they are found. */
    private fun another(n: Int, at: Long) {
        app.store.update { s -> s.copy(track = track(n, MS), playback = s.playback.copy(playing = false, positionMs = at, durationMs = MS, reportedAtMs = android.os.SystemClock.elapsedRealtime())) }
        app.art.follow(app.store.value); app.lyrics.follow(app.store.value)
    }

    /** The lines on screen: the item's number, its top from the page's own, px. */
    private fun lines(): Map<Int, Float> = page()?.let { p ->
        all(p).mapNotNull { n -> n.config.getOrNull(SemanticsProperties.CollectionItemInfo)?.let { it.rowIndex to n.positionInRoot.y - p.positionInRoot.y } }.toMap()
    } ?: emptyMap()

    /** Where the sung line of a song of [n] lines at [at] stands. (the page's header is in the first line's item) */
    private fun sung(n: Int, at: Long): Float? = lines()[(at / (MS / n)).toInt()]

    /** The lyrics made from nothing in the window as it is now, the song at [at]: where its sung line is meant to stand. */
    private fun meant(n: Int, at: Long): Float {
        if (motion.lyrics.targetValue > 0.5f) { motion.toggleLyrics(); settle(150) }
        com.oneuibook.siren.next.ui.LyricsMemory.letGo()
        seek(at); settle(150)
        motion.toggleLyrics(); settle(250)
        return sung(n, at) ?: throw AssertionError("no line $at of $n: ${lines()}")
    }

    /** [frames] frames of a way that goes up to 1, [now] read off each: it never steps back. */
    private fun way(what: String, now: () -> Float, frames: Int = 250, at: Map<Int, () -> Unit> = emptyMap()) {
        var last = now(); val seen = ArrayList<Float>()
        repeat(frames) { f ->
            at[f]?.invoke()
            step(); Thread.sleep(3); if (f % 12 == 0) draw()
            val v = now(); seen += v
            assertTrue("$what: back from $last to $v at frame $f: $seen", v >= last - 0.002f)
            last = v
        }
        assertEquals("$what: it got there", 1f, last, 0.001f)
    }

    private fun stands(what: String, n: Int, at: Long, meant: Float) {
        val s = sung(n, at)
        assertTrue("$what: the sung line at $s, meant $meant; on screen ${lines()}", s != null && abs(s - meant) < 2f)
    }

    /** The player comes up and the song changes on its way, its lyrics shut, then open. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun theSongChangesWhileThePlayerOpens() {
        open(44, 391f, 960f, 2.5f); plainly(); seek(102_500); rest()
        val at = 153_000L
        another(45, at); settle(200)
        val meant = meant(45, at)
        another(44, 102_500); settle(200)
        for (words in listOf(true, false)) {
            if ((motion.lyrics.targetValue > 0.5f) != words) { motion.toggleLyrics(); settle(200) }
            another(44, 102_500); settle(200)
            motion.run(motion.open, 0f); settle(200)
            motion.run(motion.open, 1f)
            way("the player, lyrics $words", { motion.open.value }, at = mapOf(8 to { another(45, at) }))
            assertEquals("the lyrics as they were", if (words) 1f else 0f, motion.lyrics.value, 0.001f)
            if (!words) { motion.toggleLyrics(); settle(250) }
            stands("lyrics $words", 45, at, meant)
        }
    }

    /** Sought on and back while the lyrics come in, and again while they still run. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun soughtWhileTheLyricsOpen() {
        open(44, 391f, 960f, 2.5f); plainly(); seek(102_500); rest()
        for (to in listOf(162_500L, 32_500L, 107_500L)) {
            val meant = meant(44, to)
            motion.toggleLyrics(); settle(150); seek(102_500); rest()
            motion.toggleLyrics()
            way("sought to $to", { motion.lyrics.value }, 400, mapOf(8 to { seek(to) }))
            stands("sought to $to", 44, to, meant)
            motion.toggleLyrics(); settle(150); seek(102_500); rest()
            motion.toggleLyrics()
            way("twice to $to", { motion.lyrics.value }, 400, mapOf(6 to { seek(200_500) }, 14 to { seek(to) }))
            stands("twice to $to", 44, to, meant)
        }
    }

    /** Folded, unfolded, and the handle drawn to the whole window while the lyrics come in: they stay open, at the sung line of the new window. */
    @Config(sdk = [35], qualifiers = "ko-w933dp-h704dp-320dpi")
    @Test fun theWindowChangesWhileTheLyricsOpen() {
        drawn = false
        val inner = WindowSpec(933f, 704f, Insets(top = 30f, bottom = 16f), density = 2f)
        val cover = WindowSpec(391f, 704f, Insets(top = 30f, bottom = 16f), density = 2f)
        open(44, 933f, 704f, 2f); seek(102_500); rest()
        fun to(w: WindowSpec, expand: Float) { window.value = w; settle(50); motion.run(motion.expand, expand); settle(200) }
        to(cover, 0f); val onCover = meant(44, 102_500)
        to(inner, 0f); val inSplit = meant(44, 102_500)
        to(inner, 1f); val inWhole = meant(44, 102_500)
        fun shut() { if (motion.lyrics.targetValue > 0.5f) motion.toggleLyrics(); settle(150) }
        shut(); to(inner, 0f); rest()
        motion.toggleLyrics(); way("folded", { motion.lyrics.value }, at = mapOf(8 to { window.value = cover })); stands("folded", 44, 102_500, onCover)
        shut(); rest()
        motion.toggleLyrics(); way("unfolded", { motion.lyrics.value }, at = mapOf(8 to { window.value = inner })); stands("unfolded", 44, 102_500, inSplit)
        shut(); rest()
        motion.toggleLyrics(); way("widened", { motion.lyrics.value }, at = mapOf(8 to { motion.run(motion.expand, 1f) })); stands("widened", 44, 102_500, inWhole)
        shut(); rest()
        motion.toggleLyrics(); way("narrowed", { motion.lyrics.value }, at = mapOf(8 to { motion.run(motion.expand, 0f) })); stands("narrowed", 44, 102_500, inSplit)
        // (there and back before the first has ended)
        shut(); rest()
        motion.toggleLyrics(); way("folded and unfolded", { motion.lyrics.value }, at = mapOf(6 to { window.value = cover }, 16 to { window.value = inner })); stands("folded and unfolded", 44, 102_500, inSplit)
        assertEquals("the song as it was", 102_500L, app.store.value.playback.positionMs)
    }

    /** Opened, shut, scrolled, sought, skipped, the queue and the player up and down, each a few frames after the one before: at the end all is as if only the last had been. */
    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun oneAfterAnother() {
        open(44, 391f, 960f, 2.5f); plainly(); seek(102_500); rest()
        val meant = mapOf(44 to meant(44, 102_500), 45 to run { another(45, 102_500); settle(200); meant(45, 102_500) })
        for (seed in 1..4) {
            val r = java.util.Random(seed.toLong()); val did = ArrayList<String>()
            var n = 45; another(45, 102_500)
            repeat(40) {
                when (r.nextInt(7)) {
                    0, 1 -> { motion.toggleLyrics(); did += "lyrics" }
                    2 -> { motion.toggleSheet(); did += "queue" }
                    3 -> { val up = motion.open.targetValue < 0.5f; motion.run(motion.open, if (up) 1f else 0f); did += if (up) "up" else "down" }
                    4 -> { val at = 2_500L + 5_000L * r.nextInt(40); seek(at, playing = r.nextBoolean()); did += "seek $at" }
                    5 -> { n = if (n == 45) 44 else 45; another(n, 2_500L + 5_000L * r.nextInt(40)); did += "song $n" }
                    6 -> { page()?.let { p -> all(p).firstNotNullOfOrNull { it.config.getOrNull(SemanticsActions.ScrollBy) }?.action?.invoke(0f, (r.nextInt(3000) - 1500).toFloat()) }; did += "scroll" }
                }
                repeat(1 + r.nextInt(25)) { step(); Thread.sleep(1) }
                draw()
                for (w in listOf(motion.open, motion.lyrics, motion.sheet)) assertTrue("$did: ${w.value}", w.value in -0.01f..1.01f)
            }
            motion.run(motion.open, 1f)
            if (motion.sheet.targetValue > 0.5f) motion.run(motion.sheet, 0f)
            settle(200)
            if (motion.lyrics.targetValue < 0.5f) motion.toggleLyrics()
            // (a list a finger moved comes back after a moment)
            seek(102_500); settle(900)
            assertEquals("$did", listOf(1f, 1f, 0f), listOf(motion.open.value, motion.lyrics.value, motion.sheet.value))
            val t = app.store.value.track!!.title
            assertEquals("$did", "곡 $n", t)
            stands("seed $seed $did", n, 102_500, meant[n]!!)
        }
    }

    /**
     * User 12-29 23:2x KST, the tablet's lyrics beside the cover: now and then the translation of the line being sung stayed half
     * dim where it was sung ([CaptionLitTest.aCaptionThatWaitedDimIsAsBrightAsOneThatDidNot]).
     */
    @Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-land-xhdpi")
    @Test fun theSungTranslationIsWhite() {
        open(44, 1400f, 876f, 2f); plainly(); seek(97_500); rest()
        motion.toggleLyrics(); settle(250)
        // (three lines on, each seen dim before it is sung)
        for (at in listOf(102_500L, 107_500L, 112_500L)) {
            seek(at); settle(250); draw()
            val n = (at / 5000).toInt()
            /** The brightest of the first letters of line [i]'s translation, the lowest row of its item. */
            fun bright(i: Int): Int {
                val b = all(page()!!).first { it.config.getOrNull(SemanticsProperties.CollectionItemInfo)?.rowIndex == i }.boundsInRoot
                var most = 0
                for (y in (b.bottom - b.height * 0.25f).toInt() until b.bottom.toInt()) for (x in b.left.toInt() until (b.left + 90 * 2).toInt())
                    bmp.getPixel(x, y).let { c -> most = maxOf(most, minOf(android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c))) }
                return most
            }
            val (now, due) = listOf(bright(n), bright(n + 1))
            assertTrue("at $at: the sung line $now, the next $due", now > 235 && due < 150)
        }
    }

    /** 300 lines, and every letter timed: two pictures for a line sung, what is held within its limit, scrolled from end to end. */
    private fun long(word: Boolean) {
        drawn = false
        worded = word
        open(300, 391f, 960f, 2.5f, at = 500, ms = LONG)
        rest()
        motion.toggleLyrics(); settle(250)
        val said = StringBuilder()
        var most = LyricsHooks.heldBytes.get()
        fun made(run: () -> Unit): Long { val a = LyricsHooks.rasterized.get(); run(); most = maxOf(most, LyricsHooks.heldBytes.get()); return LyricsHooks.rasterized.get() - a }
        fun frames(n: Int) = repeat(n) { step(); Thread.sleep(2); if (it % 20 == 0) { draw(); most = maxOf(most, LyricsHooks.heldBytes.get()) } }
        val on = (1..12).map { made { frames(125) } }
        said.append("a line on: $on\n")
        // (a second a line: 125 frames)
        val seeks = (1..5).map { i -> made { seek(i * 50_000L + 500, playing = true); frames(250) } }
        said.append("sought 50 lines on: $seeks\n")
        // (the lines gone by on the way are made as they pass, one a frame at most: it grows with the way's time, not with the song)
        val ways = listOf(10, 100, 250).map { d -> seek(1_500); frames(400); made { seek(1_500L + d * 1000); frames(250) } }
        said.append("sought 10, 100 and 250 lines on: $ways\n")
        val scroll = all(page()!!).firstNotNullOf { it.config.getOrNull(SemanticsActions.ScrollToIndex) }.action!!
        val by = all(page()!!).firstNotNullOf { it.config.getOrNull(SemanticsActions.ScrollBy) }.action!!
        seek(150_500)
        frames(250)
        val jumps = listOf(0, 299, 20, 280).map { i -> made { scroll(i); frames(60) } }
        said.append("list to either end: $jumps\n")
        val far = made { scroll(0); frames(60); repeat(40) { by(0f, 2000f); frames(12) } }
        said.append("80000 px by hand: $far\n")
        frames(900)
        said.append("held at most ${most / 1_000_000} MB, now ${LyricsHooks.heldBytes.get() / 1_000_000}\n")
        println("LyricsKeepOverlapTest long word=$word\n$said")
        // (the page's next one and the line over the plateau's, which has pictures of its own)
        assertTrue("one line on, two made\n$said", on.all { it <= 4 } && on.sum() in 6..30)
        assertTrue("a seek makes no more than what passes\n$said", seeks.all { it in 1..65 } && ways.all { it <= 130 })
        assertTrue("so does a jump of the list\n$said", jumps.all { it <= 30 })
        assertTrue("held within the limit\n$said", most in 5_000_000..32_000_000)
        assertTrue("and it is back at the sung line: ${lines()}", 150 in lines())
    }

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun threeHundredLines() = long(false)

    @Config(sdk = [35], qualifiers = "ko-w391dp-h960dp-400dpi")
    @Test fun threeHundredLinesWordByWord() = long(true)

    private companion object { const val MS = 220_000L; const val LONG = 300_000L }
}
