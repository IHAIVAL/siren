package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics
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
 * the way changes the picture, every frame drawn (T2 to T7 of LYRICS_FLICKER_BRIEF.md).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LyricsWayTest : PlayerRig() {
    /** Line [SHORT] is one row at both ends, line [LONG] is broken elsewhere in the split than in the full window. */
    override fun song(n: Int, ms: Long) = Lyrics(List(n) { i ->
        if (i == LONG) Line(i * EACH, (i + 1) * EACH, "いつまでも終わらない夏の夜の向こうへ駆けていく僕らは歌う", trans = "끝나지 않는 여름밤 너머로")
        else Line(i * EACH, (i + 1) * EACH, if (i == SHORT) "夜の向こうへ" else "まだ知らない歌を", trans = if (i == SHORT) "밤의 저편으로" else "아직 모르는 노래를")
    }, synced = true)

    /** A frame: how far the way is, the letters' pixels of the sung rows and of the translation, how tall the last sung row and the translation are. */
    private class Seen(val e: Float, val sung: Int, val caption: Int, val sungTall: Int, val captionTall: Int, val cut: Boolean, val made: Long, val picture: IntArray) {
        override fun toString() = "%.4f sung %d (%d px) caption %d (%d px)%s made %d".format(e, sung, sungTall, caption, captionTall, if (cut) " CUT" else "", made)
    }

    private val d get() = window.value!!.density
    private val band by lazy { Bitmap.createBitmap(bmp.width, (BAND * d).toInt(), Bitmap.Config.ARGB_8888) }

    /** The preview as it is drawn now: the window [BAND] dp up from its box's foot. */
    private fun look(): Seen {
        val box = all(root(act.window.decorView)!!.semanticsOwner.rootSemanticsNode).first { it.config.getOrNull(SemanticsProperties.TestTag) == TAG_PREVIEW }.boundsInRoot
        val top = Math.round(box.bottom) - band.height
        band.eraseColor(0)
        Canvas(band).let { c -> c.translate(0f, -top.toFloat()); act.window.decorView.draw(c) }
        val px = IntArray(band.width * band.height)
        band.getPixels(px, 0, band.width, 0, 0, band.width, band.height)
        fun lit(p: Int) = minOf(Color.red(p), Color.green(p), Color.blue(p)) > LIT
        val from = (box.left - 4 * d).toInt().coerceAtLeast(0)
        val rows = IntArray(band.height) { y -> var n = 0; for (x in from until band.width) if (lit(px[y * band.width + x])) n++; n }
        // the rows of letters, top to bottom (a gap of [GAP] rows of pixels at least between two)
        val runs = ArrayList<IntRange>()
        var a = -1; var last = -1
        for (y in rows.indices) if (rows[y] > 0) { if (a >= 0 && y - last > GAP) { runs += a..last; a = y } else if (a < 0) a = y; last = y }
        if (a >= 0) runs += a..last
        val low = runs.lastOrNull(); val over = runs.getOrNull(runs.size - 2)
        fun tall(r: IntRange?) = if (r == null) 0 else r.last - r.first + 1
        return Seen(motion.expand.value, runs.dropLast(1).sumOf { r -> r.sumOf { rows[it] } }, low?.sumOf { rows[it] } ?: 0, tall(over), tall(low),
            rows.indices.any { y -> lit(px[y * band.width + band.width - 1]) || lit(px[y * band.width + band.width - 2]) }, LyricsHooks.rasterized.get(), px)
    }

    private fun frame(): Seen { step(); Thread.sleep(3); return look() }

    /** The song stands still at the end of line [i], all of it lit. */
    private fun standsAt(i: Int) {
        app.store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = (i + 1) * EACH - 30, reportedAtMs = android.os.SystemClock.elapsedRealtime())) }
        repeat(60) { step(); Thread.sleep(4) }
        rest()
    }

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

    private companion object {
        const val DENSITY = 2.5f
        const val EACH = 10_000L
        const val SHORT = 3
        const val LONG = 6
        /** What is looked at, dp up from the foot of the preview's box. */
        const val BAND = 190f
        const val GAP = 3
        /** A pixel this bright in each colour is a letter's: the ground (the test's plain cover) is 128 at most. */
        const val LIT = 165
    }
}
