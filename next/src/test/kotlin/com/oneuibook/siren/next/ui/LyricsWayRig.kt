package com.oneuibook.siren.next.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.oneuibook.siren.next.lyrics.Line
import com.oneuibook.siren.next.lyrics.Lyrics

/** The real player on the 폴드 울트라's inner screen, its preview line read off every frame as it goes between the split and the full window (LyricsWay*Test). */
abstract class LyricsWayRig : PlayerRig() {
    /** Line [SHORT] is one row at both ends, line [LONG] is broken elsewhere in the split than in the full window. */
    override fun song(n: Int, ms: Long) = Lyrics(List(n) { i ->
        if (i == LONG) Line(i * EACH, (i + 1) * EACH, "いつまでも終わらない夏の夜の向こうへ駆けていく僕らは歌う", trans = "끝나지 않는 여름밤 너머로")
        else Line(i * EACH, (i + 1) * EACH, if (i == SHORT) "夜の向こうへ" else "まだ知らない歌を", trans = if (i == SHORT) "밤의 저편으로" else "아직 모르는 노래를")
    }, synced = true)

    /** A frame: how far the way is, the letters' pixels of the sung rows and of the translation, how tall the last sung row and the translation are. */
    protected class Seen(val e: Float, val sung: Int, val caption: Int, val sungTall: Int, val captionTall: Int, val cut: Boolean, val made: Long, val picture: IntArray) {
        /** All letters' pixels, those of a line not sung yet or half faded too. */
        val dim = picture.count { Color.red(it) > DIM }
        override fun toString() = "%.4f sung %d (%d px) caption %d (%d px)%s dim %d made %d".format(e, sung, sungTall, caption, captionTall, if (cut) " CUT" else "", dim, made)
    }

    private val d get() = window.value!!.density
    private val band by lazy { Bitmap.createBitmap(bmp.width, (BAND * d).toInt(), Bitmap.Config.ARGB_8888) }

    /** The preview as it is drawn now: the window [BAND] dp up from its box's foot. */
    protected fun look(): Seen {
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

    protected fun frame(): Seen { step(); Thread.sleep(3); return look() }

    /** The song stands still at the end of line [i], all of it lit. */
    protected fun standsAt(i: Int) {
        app.store.update { it.copy(playback = it.playback.copy(playing = false, positionMs = (i + 1) * EACH - 30, reportedAtMs = android.os.SystemClock.elapsedRealtime())) }
        repeat(60) { step(); Thread.sleep(4) }
        rest()
    }

    protected companion object {
        const val DENSITY = 2.5f
        const val EACH = 10_000L
        const val SHORT = 3
        const val LONG = 6
        /** What is looked at, dp up from the foot of the preview's box. */
        const val BAND = 190f
        const val GAP = 3
        /** A pixel this bright in each colour is a letter's: the ground (the test's plain cover) is 128 at most. */
        const val LIT = 165
        /** And this red one of any letter: the ground's red is 64 at most. */
        const val DIM = 90
    }
}
