package com.oneuibook.siren.next.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * User 12-25, two recordings of the 폴드 울트라's inner screen, "전환시 가사 깜빡임, 크기 전환 어색함": the handle dragged between the
 * split and the full window with the lyrics shut. The line over the plateau was gone for a frame or two after every way
 * (its sung row), and its letters took the other size only then, the translation first and the sung row frames later; made
 * narrower, the large row was cut at the screen's edge all of the way. The real player here, its song paused so that only
 * the way changes the picture, every frame drawn (T2 to T6 of LYRICS_FLICKER_BRIEF.md).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsWayTest : LyricsWayRig() {
    /** The way to [to], and 0.8 s after it. */
    private fun way(to: Float): List<Seen> {
        val out = ArrayList<Seen>()
        motion.run(motion.expand, to)
        var after = 0
        while (after < 100 && out.size < 400) { out += frame(); if (out.last().e == to) after++ }
        return out
    }

    private fun checks(what: String, before: Seen, seen: List<Seen>, sizes: Pair<Float, Float>, one: Boolean) {
        val to = seen.last().e
        val end = seen.last()
        val said = "$what\nbefore $before\n" + seen.take(seen.indexOfFirst { it.e == to } + 14).joinToString("\n")
        System.getenv("LW_DUMP")?.let { File(File(it).apply { mkdirs() }, what.replace(' ', '_') + ".txt").writeText(said) }
        val wrong = ArrayList<String>()
        fun need(ok: Boolean, why: () -> String) { if (!ok) wrong += why() }
        // T2: neither row is ever missing or weak
        for ((name, of) in listOf<Pair<String, (Seen) -> Int>>("sung row" to { it.sung }, "translation" to { it.caption })) {
            val least = minOf(of(before), of(end)) * 0.9f
            need(least > 100) { "the $name is there at both ends: ${of(before)} and ${of(end)}" }
            seen.filter { of(it) < least }.let { l -> need(l.isEmpty()) { "T2 the $name is missing or weak on ${l.size} frames, first at ${l.first().e}: ${of(l.first())} of $least" } }
        }
        // T3: from the way's last frame on nothing changes
        val there = seen.filter { it.e == to }
        there.count { !it.picture.contentEquals(there.first().picture) }.let { n -> need(n == 0) { "T3 the line changes after the way: $n of ${there.size} frames are not as its last one" } }
        // T4: the letters are as large as the way is far, both rows by the same
        if (one) {
            fun sp(e: Float) = sizes.first + (sizes.second - sizes.first) * e
            val unit = end.sungTall / sp(to); val ratio = end.sungTall.toFloat() / end.captionTall
            seen.filter { abs(it.sungTall / (unit * sp(it.e)) - 1f) > 0.04f }.let { l -> need(l.isEmpty()) { "T4 the sung row's letters are not of their size on ${l.size} frames, first at ${l.first().e}: ${l.first().sungTall} px of ${unit * sp(l.first().e)}" } }
            seen.filter { abs(it.sungTall.toFloat() / it.captionTall.coerceAtLeast(1) / ratio - 1f) > 0.06f }.let { l -> need(l.isEmpty()) { "T4 the two rows are not of one size on ${l.size} frames, first at ${l.first().e}: ${l.first().sungTall} and ${l.first().captionTall} px" } }
        }
        // T5: nothing at the window's right edge
        seen.filter { it.cut }.let { l -> need(l.isEmpty()) { "T5 the line is cut at the window's edge on ${l.size} frames, from ${l.first().e}" } }
        // T6: nothing is made on the way (the lyrics page, kept ready behind it, takes its other size once it has ended)
        seen.first { it.e == to }.made.let { need(it == before.made) { "T6 ${it - before.made} pictures of lines made on the way" } }
        if (wrong.isNotEmpty()) problems += "$what:\n  " + wrong.joinToString("\n  ")
        println("LyricsWayTest $what: ${seen.indexOfFirst { it.e == to } + 1} frames of way, ${if (wrong.isEmpty()) "all right" else wrong.joinToString("; ")}")
    }
    private val problems = ArrayList<String>()

    private fun bothWays(w: Float, h: Float) {
        drawn = false
        open(20, w, h, DENSITY, at = SHORT * EACH + 500, ms = 20 * EACH)
        for ((line, name) in listOf(SHORT to "short", LONG to "long")) {
            standsAt(line)
            assertEquals("in the split", 0f, motion.expand.value)
            for (to in listOf(1f, 0f)) {
                val before = look()
                checks("${w.toInt()}x${h.toInt()} $name ${if (to > 0f) "to the full window" else "to the split"}", before, way(to), 26f to 32f, one = line == SHORT)
                rest()
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Config(sdk = [35], qualifiers = "ko-w707dp-h823dp-400dpi")
    @Test fun upright() = bothWays(707f, 823f)

    @Config(sdk = [35], qualifiers = "ko-w823dp-h707dp-land-400dpi")
    @Test fun onItsSide() = bothWays(823f, 707f)
}
