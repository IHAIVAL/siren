package com.oneuibook.siren.next.ui

import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.layout.SplitShare
import com.oneuibook.siren.next.selftest.SelfTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer
import java.time.Duration
import kotlin.math.abs

/**
 * The tablet's steps by a tap, with "열 때 전체화면으로" on (user 12-27, a recording of the Tab S10+ on its side: "자동전개할때 너무
 * 팍팍 바뀌는데", "이상하게 닫혀서 말이지"; lyrics, Back, lyrics, 재생 중, Back, Back): each is one movement. The pane had a clock of
 * its own, which ran off in the first two frames, and going back it waited for the panel to be gone, so a close was two
 * movements one after the other. Looked at on every frame, 8 ms each.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ko-w1400dp-h876dp-night-320dpi")
class CiderMotionWidenTest : SmallMotionRig() {
    /** One frame of a step, [ms] after it was asked for. */
    private class Seen(val ms: Long, val share: Float, val panel: Float, val expand: Float, val cover: LBox, val plateau: LBox, val strip: LBox,
                       val page: LBox?, val second: LBox?, val letters: Look)
    private var seen = ArrayList<Seen>()
    private val faults = ArrayList<String>()
    private fun must(ok: Boolean, what: () -> String) { if (!ok) faults += what() }

    private fun lines() = SplitShare.lines(kind(), spec())
    private val span get() = w - SplitShare.BAND

    private fun look(ms: Long) {
        val text = SelfTest.playerNow!!.invoke()
        fun box(part: String) = Regex("(?m)^$part: (-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+),(-?[\\d.]+)").find(text)!!.groupValues.drop(1).map { it.toFloat() }.let { (l, t, r, b) -> LBox(l, t, r, b) }
        val strip = box("strip")
        seen += Seen(ms, (w - box("pane").l) / span, maxOf(motion.lyrics.value, motion.sheet.value), motion.expand.value, box("cover"), box("plateau"), strip,
            placeOf(TAG_PAGE)?.takeIf { it.w > 0f }, placeOf(TAG_PANE2)?.takeIf { it.w > 0f }, 
            // (the name's side of it: the device's at the other end goes with the strip's width, 424dp beside the pages since 12-28)
            look(LBox(strip.l + 60f, strip.cy - 24f, strip.l + 252f, strip.cy + 24f)))
    }

    /** [start], and every frame of what follows for 0.9 s. */
    private fun step(frames: Int = 112, start: () -> Unit) {
        seen = ArrayList(); look(0); start()
        repeat(frames) { frame(); look((it + 1) * FRAME_MS) }
        settle(600)
    }
    private fun goBack() = act.onBackPressedDispatcher.onBackPressed()

    /** How far [at] is on its way from what it was to [to] on each frame, 0 to 1. */
    private fun way(to: Float, at: (Seen) -> Float): List<Float> = seen.map { (at(it) - at(seen.first())) / (to - at(seen.first())) }

    /** One movement: it starts gently, no frame takes a large part of it, it never turns back, and it is over in 0.4 s. */
    private fun oneMove(what: String, k: List<Float>) {
        // (the frame the tap is seen in, and the first the clock runs in)
        val began = k.indexOfFirst { it > 0f }
        must(began in 1..4) { "$what: begins ${began * FRAME_MS} ms after the tap" }
        if (began < 1) return
        must(k[began] <= 0.05f) { "$what: ${k[began]} of the way in the first frame" }
        for (i in 2 until k.size) must(k[i] - k[i - 2] <= 0.13f) { "$what, ${seen[i].ms} ms: ${k[i - 2]} to ${k[i]} in 16 ms" }
        for (i in 1 until k.size) must(k[i] >= k[i - 1] - 0.002f) { "$what, ${seen[i].ms} ms: back from ${k[i - 1]} to ${k[i]}" }
        for (i in k.indices) if (seen[i].ms >= 400L + began * FRAME_MS) must(abs(k[i] - 1f) <= 0.01f) { "$what, ${seen[i].ms} ms: still at ${k[i]}" }
    }

    /** The strip's two forms: what is read in it comes and goes by and by. */
    private fun lettersFade(what: String) {
        fun off(a: Look, b: Look): Float {
            // (the squares that differ most, not the mean of the whole: the letters are a small part of it)
            val cells = HashMap<Int, FloatArray>()
            fun add(p: Look, sign: Int) { val q = IntArray(p.b.width * p.b.height); p.b.getPixels(q, 0, p.b.width, 0, 0, p.b.width, p.b.height)
                for (i in q.indices) { val c = cells.getOrPut(i / p.b.width / CELL * 1000 + i % p.b.width / CELL) { FloatArray(1) }; c[0] += sign * ((q[i] shr 16 and 255) + (q[i] shr 8 and 255) + (q[i] and 255)) / 3f } }
            add(a, 1); add(b, -1)
            return cells.values.maxOf { abs(it[0]) } / (CELL * CELL)
        }
        // (a line coming or going in one frame is 24 to 57, one that moves or fades up to 18)
        val (at, most) = seen.zipWithNext { a, b -> b.ms to off(a.letters, b.letters) }.maxBy { it.second }
        println("$what: the strip's letters $most, at $at ms")
        must(most <= 21f) { "$what: the strip's letters change by $most in one frame, at $at ms" }
    }

    /** A panel beside the player in its own place, or closed again: the pane is as far as the panel on every frame. [lyrics]: that one. */
    private fun aPanel(name: String, opens: Boolean, lyrics: Boolean = true, start: () -> Unit) {
        step(start = start)
        val end = lines()[if (opens) 1 else 0]
        must(abs(end - seen.last().share) <= 1e-3f) { "$name ends at ${seen.last().share}" }
        val share = way(end) { it.share }; val panel = way(if (opens) 1f else 0f) { it.panel }
        oneMove(name, share)
        // (12-27: the cover fills the player's own place and half of the pane at 2/3, so it goes from the one to the other with it)
        val cover = way(seen.last().cover.w) { it.cover.w }
        for ((i, s) in seen.withIndex()) {
            must(abs(share[i] - panel[i]) <= 0.02f) { "$name, ${s.ms} ms: the pane at ${share[i]} of its way, the panel at ${panel[i]}" }
            must(abs(cover[i] - share[i]) <= 0.06f) { "$name, ${s.ms} ms: the cover ${s.cover.w} wide, ${cover[i]} of its way, the pane ${share[i]}" }
            s.page?.let { p -> must(p.l >= maxOf(s.cover.r, s.plateau.r) - 0.6f) { "$name, ${s.ms} ms: the lyrics at ${p.l} over the player, ${s.cover.r}" } }
        }
        if (lyrics) must(seen.any { it.page != null && it.share < lines()[1] - 0.05f }) { "$name: the lyrics are never seen on the way" }
        lettersFade(name)
    }

    /** The queue beside the lyrics in the whole window, or closed again: the window and the second pane are one movement. */
    private fun aSecond(name: String, opens: Boolean, start: () -> Unit) {
        step(start = start)
        must(seen.last().expand == if (opens) 1f else 0f) { "$name ends at ${seen.last().expand}" }
        val k = way(if (opens) 1f else 0f) { it.expand }
        oneMove(name, k)
        val rest = (if (opens) seen.last() else seen.first()).second!!
        for (s in seen) {
            // (its box begins past the window's edge: seen only from there on)
            val want = rest.l + (w - (rest.l - 16f)) * (1f - s.expand)
            if (want < w - 24f) must(s.second != null && abs(s.second.l - want) <= 8f) { "$name, ${s.ms} ms: the window ${s.expand} of its way, the second pane at ${s.second?.l}, not $want" }
            // (12-28: beside the pages the three are equal with the library's column off, 440, in the whole window a third of it, 467: it
            // goes from the one to the other with the window. Both were a third of the window before)
            val cover = seen.first().cover.w + (seen.last().cover.w - seen.first().cover.w) * (if (opens) s.expand else 1f - s.expand)
            must(abs(s.cover.w - cover) <= 1.5f) { "$name, ${s.ms} ms: the cover ${s.cover.w} wide, the window ${s.expand} of its way" }
            val page = s.page
            must(page != null) { "$name, ${s.ms} ms: no lyrics" }
            if (page != null) {
                must(page.l >= maxOf(s.cover.r, s.plateau.r) - 0.6f) { "$name, ${s.ms} ms: the lyrics at ${page.l} over the player, ${s.cover.r}" }
                must(s.second == null || s.second.l >= page.r - 0.6f) { "$name, ${s.ms} ms: the queue at ${s.second?.l} over the lyrics, ${page.r}" }
            }
        }
        lettersFade(name)
    }

    // (one test: a UI test after another in one JVM gets no more frames of its own, next/build.gradle.kts)
    @Test fun eachStepIsOneMovement() {
        boot(1400f, 876f)
        device("tablet", 1400f, 876f)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(FRAME_MS))
        val prefs = app.getSharedPreferences("siren", android.content.Context.MODE_PRIVATE)
        com.oneuibook.siren.next.settings.Looks.setStrip(prefs, com.oneuibook.siren.next.layout.StripShow.AUTO)
        com.oneuibook.siren.next.settings.Looks.set(prefs, com.oneuibook.siren.next.settings.Looks.PANEL_EXPAND, true)
        app.store.update { it.copy(playback = it.playback.copy(playing = false)) }
        at(1f); settle(1500)
        assertEquals("in its own place at first", lines()[0], share(), 1e-3f)
        // (once unseen: what is made the first time is made)
        motion.toggleLyrics(); settle(1500); goBack(); settle(1500)

        aPanel("the lyrics", true) { motion.toggleLyrics() }
        must(abs(share() - lines()[1]) <= 1e-3f) { "remembered at ${share()}, not ${lines()[1]}" }
        aPanel("Back", false) { goBack() }
        must(abs(share() - lines()[0]) <= 1e-3f) { "remembered at ${share()}, not ${lines()[0]}" }

        aPanel("the lyrics again", true) { motion.toggleLyrics() }
        aSecond("the queue", true) { motion.toggleSheet() }
        aSecond("Back from the queue", false) { goBack() }
        aPanel("and Back once more", false) { goBack() }

        // (turned round on its way: from where it is, with the speed it has)
        step(frames = 100) { motion.toggleLyrics(); repeat(12) { frame(); look(0) }; goBack() }
        val on = way(lines()[1]) { it.share }
        must(on.max() in 0.3f..0.8f) { "turned round at ${on.max()}" }
        for (i in 2 until on.size) must(abs(on[i] - on[i - 2]) <= 0.13f) { "turned round: ${on[i - 2]} to ${on[i]} in 16 ms" }
        must(abs(on.last()) <= 0.001f && motion.lyrics.value == 0f) { "turned round it ends at ${on.last()}" }
        // (and the second step)
        motion.toggleLyrics(); settle(1500)
        step(frames = 100) { motion.toggleSheet(); repeat(12) { frame(); look(0) }; goBack() }
        for (i in 2 until seen.size) must(abs(seen[i].expand - seen[i - 2].expand) <= 0.13f) { "the second turned round: ${seen[i - 2].expand} to ${seen[i].expand}" }
        must(seen.last().expand == 0f && motion.lyrics.value == 1f && motion.second == null) { "the second turned round ends at ${seen.last().expand}, ${motion.second}" }
        goBack(); settle(1500)
        must(abs(share() - lines()[0]) <= 1e-3f) { "back at ${share()}" }

        // the queue and the song info first, the same way
        motion.toggleSheet(); settle(1500); goBack(); settle(1500)
        aPanel("the queue alone", true, lyrics = false) { motion.toggleSheet() }
        aPanel("the queue alone, Back", false, lyrics = false) { goBack() }
        motion.openInfo(); settle(1500); goBack(); settle(1500)
        aPanel("the song info", true, lyrics = false) { motion.openInfo() }
        aPanel("the song info, Back", false, lyrics = false) { goBack() }
        must(abs(share() - lines()[0]) <= 1e-3f) { "remembered at ${share()}, not ${lines()[0]}" }
        // and with the setting off
        com.oneuibook.siren.next.settings.Looks.set(prefs, com.oneuibook.siren.next.settings.Looks.PANEL_EXPAND, false); settle(600)
        aPanel("setting off, the lyrics", true) { motion.toggleLyrics() }
        aPanel("setting off, Back", false) { goBack() }
        aPanel("setting off, the queue", true, lyrics = false) { motion.toggleSheet() }
        aPanel("setting off, the queue, Back", false, lyrics = false) { goBack() }

        assertTrue("${faults.size} faults:\n" + faults.take(60).joinToString("\n"), faults.isEmpty())
    }

    private companion object { const val CELL = 16 }
}
