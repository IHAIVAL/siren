package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * User 12-28, a recording of the Tab S10+ on its side: "전체화면에서 3분할갈때 앨범이미지 덜컹임". With the lyrics beside the
 * whole-window player, the queue opening as the second pane took the cover down 24dp in one frame, and up as it closed: the
 * room over the cover comes all at once where it is 48dp high, and was asked for on every frame of the way.
 */
class TabletSecondPaneWayTest {
    /** The user's tablet as its self test tells it, 12-27. */
    private val his = WindowSpec(1244.4f, 778.7f, Insets(top = 34.2f, bottom = 0f, gesture = 48f), density = 2.25f)
    /** Every window with a tablet's two panes, tall and low ones, with and without a status and a navigation bar. */
    private val windows: List<WindowSpec> = listOf(his, WindowSpec(1400f, 876f, Insets(top = 24f), density = 2f), WindowSpec(1280f, 800f, Insets(top = 24f), density = 2f)) +
        (960..1600 step 80).flatMap { w -> (600..1000 step 40).flatMap { h -> listOf(Insets(), Insets(top = 24f, bottom = 24f)).map { WindowSpec(w.toFloat(), h.toFloat(), it, density = 2.25f) } } }
            .filter { WindowKind.of(it) == WindowKind.TABLET_SPLIT && it.landscape }

    private class Case(val name: String, val strip: StripShow = StripShow.ON, val volume: Boolean = false, val video: VideoPlace.At? = null)
    private val cases = listOf(Case("cover"), Case("strip off", strip = StripShow.OFF), Case("volume bar", volume = true),
        Case("16:9", video = VideoPlace.At(1f)), Case("16:9 on its way in", video = VideoPlace.At(0.5f)), Case("9:16", video = VideoPlace.At(1f, aspect = 9f / 16f)))

    private val firsts = mapOf("the lyrics" to Progress(open = 1f, expand = 1f, lyrics = 1f), "the queue" to Progress(open = 1f, expand = 1f, sheet = 1f))
    /** Each movement of the whole window's player, [0] to [1] of it. */
    private val ways: Map<String, (Float) -> Progress> =
        firsts.map { (n, p) -> "a second pane beside $n" to { k: Float -> p.copy(pane2 = k) } }.toMap() +
        firsts.map { (n, p) -> "$n beside the player" to { k: Float -> p.copy(lyrics = p.lyrics * k, sheet = p.sheet * k) } }.toMap() +
        firsts.map { (n, p) -> "the whole window, $n in it" to { k: Float -> p.copy(expand = k) } }.toMap() +
        firsts.map { (n, p) -> "the whole window with a second pane, $n first" to { k: Float -> p.copy(expand = k, pane2 = 1f) } }.toMap()

    private fun at(win: WindowSpec, c: Case, p: Progress) =
        Layout.compute(win, p, SplitShare.lines(WindowKind.TABLET_SPLIT, win).lastOrNull() ?: SplitShare.default(WindowKind.TABLET_SPLIT, win), stripShow = c.strip, volume = c.volume, video = c.video)

    private fun apart(a: Box, b: Box) = maxOf(abs(a.l - b.l), abs(a.t - b.t), abs(a.r - b.r), abs(a.b - b.b))

    /** What is seen, by name; what shows nothing has no place. */
    private fun seen(l: PlayerLayout, p: Progress): Map<String, Box> = buildMap {
        if (l.coverAlpha * l.thumbK > 0.02f) { put("cover", l.cover); put("picture", l.picture) }
        put("plateau", l.plateau)
        if (l.stripAlpha > 0.02f) put("strip", l.strip)
        if (l.lyricsAlpha > 0.02f) put("lyrics", l.lyrics)
        if (l.queueAlpha > 0.02f) put("queue", l.sheetPanel)
        if (l.pane2Alpha > 0.02f) put("second pane", l.pane2)
        put("more", l.more)
        l.stage?.let { put("stage", it) }
        for ((part, x) in PlateauRows.of(l.plateau.w, p.sheet * l.raise, l.form, l.formTo, l.formK, l.plateauFold, l.plateauCompact, l.plateauNarrow).items)
            if (x.alpha > 0.02f) put("row $part", x.box.offset(l.plateau.l, l.plateau.t))
    }

    /** A critically damped spring from [from] at speed [v] to [to], every frame of it at 120 a second (PlayerMotion.PLAYER_SPRING). */
    private fun spring(from: Float, to: Float, v: Float = 0f, frames: Int = 90, stiffness: Float = 400f): List<Pair<Float, Float>> {
        val w = sqrt(stiffness); val x0 = from - to; val c = v + w * x0
        return (1..frames).map { val t = it / 120f; val e = exp(-w * t); to + (x0 + c * t) * e to (c - w * (x0 + c * t)) * e }
    }
    /** In, out, and turned back half way each way. */
    private val drives: Map<String, List<Float>> = run {
        fun turned(from: Float, to: Float) = spring(from, to, frames = 8).let { a -> listOf(from) + a.map { it.first } + a.last().let { (x, v) -> spring(x, from, v) }.map { it.first } }
        mapOf("in" to listOf(0f) + spring(0f, 1f).map { it.first } + 1f, "out" to listOf(1f) + spring(1f, 0f).map { it.first } + 0f,
            "in and back" to turned(0f, 1f) + 0f, "out and back" to turned(1f, 0f) + 1f)
            .mapValues { (_, d) -> d.map { it.coerceIn(0f, 1f) } }
    }

    /** No box goes further from one frame to the next than its share of its whole way, but for the turns some parts take. */
    @Test fun nothingJumpsFromFrameToFrame() {
        val bad = mutableListOf<String>()
        for (win in windows) for (c in cases) for ((name, way) in ways) {
            for ((drive, ks) in drives) {
                if (win !== his && drive != "in") continue
                val frames = ks.map { k -> way(k).let { val l = at(win, c, it); assertEquals("the mirror is the cover's", Layout.sheetOf(l.cover), l.sheet); seen(l, it) } }
                for (part in listOf("cover", "picture", "plateau", "strip", "more", "stage") + PlateauRows.Part.entries.map { "row $it" }) {
                    val seen = frames.mapNotNull { it[part] }
                    // (what comes or goes on the way is asked about where it rests: a row on its way out moves as it fades)
                    if (frames.first()[part] == null || frames.last()[part] == null) continue
                    // (its whole way: as far as it gets from where it was first, a video's picture not always in the last frame;
                    // three times its share: that picture stops growing where its column does, a row takes its turns)
                    val whole = maxOf(seen.maxOf { apart(it, seen.first()) }, 24f)
                    for (i in 1 until frames.size) {
                        val x = frames[i - 1][part] ?: continue; val y = frames[i][part] ?: continue
                        val share = abs(ks[i] - ks[i - 1])
                        if (apart(x, y) > whole * share * 3f + 1f) { bad += "${win.w}x${win.h} ${c.name}, $name, $drive, $part: ${apart(x, y)} of $whole in frame $i, $share of the way: $x to $y"; break }
                    }
                }
            }
        }
        assertTrue("${bad.size}\n" + bad.take(60).joinToString("\n"), bad.isEmpty())
    }

    /** The cover's size and its place are one movement: as much of the one as of the other is done on every frame. */
    @Test fun theCoverGoesStraightToItsPlace() {
        for (win in windows) for (c in cases.filter { it.video == null }) for ((first, p) in firsts) {
            val a = at(win, c, p).cover; val b = at(win, c, p.copy(pane2 = 1f)).cover
            for (i in 0..100) {
                val k = i / 100f; val now = at(win, c, p.copy(pane2 = k)).cover
                assertEquals("${win.w}x${win.h} ${c.name} beside $first, $k of the way: $now between $a and $b", 0f, apart(now, lerp(a, b, k)), 0.05f)
            }
        }
    }

    /** All of the way the cover is in its column, over the small plateau and never under it, and under the status bar. */
    @Test fun theCoverStaysClearOfThePlateau() {
        for (win in windows) for (c in cases.filter { it.video == null }) for ((first, p) in firsts) for (i in 0..50) {
            val l = at(win, c, p.copy(pane2 = i / 50f)); val name = "${win.w}x${win.h} ${c.name} beside $first, ${i / 50f}: ${l.cover} ${l.plateau}"
            val rest = maxOf(at(win, c, p).let { it.cover.b - it.plateau.t }, at(win, c, p.copy(pane2 = 1f)).let { it.cover.b - it.plateau.t })
            assertTrue(name, l.cover.b - l.plateau.t <= rest + 0.05f)
            assertTrue(name, l.cover.l >= -0.05f && l.cover.r <= l.stage!!.r - l.stageMelt + 0.05f)
        }
    }

    /** A moving cover and a Canvas clip stand by the same rests: on their way with the second pane they do not jump either. */
    @Test fun aClipGoesWithTheCover() {
        val clips = listOf(Triple(1080, 1920, 0), Triple(1080, 1080, 0), Triple(1920, 1080, 0), Triple(1080, 1920, 300))
        for (win in windows) for ((first, p) in firsts) for ((w, h, cut) in clips) {
            val c = cases[0]; val kind = WindowKind.of(win)
            fun place(q: Progress) = ClipPlace.place(ClipPlace.restsOf(q, at(win, c, q)) { at(win, c, it) }, w, h, cut, cut, CanvasFit.cropsBands(kind), zoom = CanvasFit.splitZoom(kind)).pic
            val a = place(p); val b = place(p.copy(pane2 = 1f))
            for (i in 0..50) assertEquals("${win.w}x${win.h} beside $first, clip $w x $h, ${i / 50f}", 0f, apart(place(p.copy(pane2 = i / 50f)), lerp(a, b, i / 50f)), 0.1f)
            // (one on the cover itself is the cover's box)
            assertEquals(0f, apart(CanvasFit.onCover(at(win, c, p.copy(pane2 = 0.5f)).cover).pic, at(win, c, p.copy(pane2 = 0.5f)).cover), 0f)
        }
    }

    /** Where the user saw it: how far the cover goes at most from one frame to the next, at 120 a second. */
    @Test fun onHisTablet() {
        val p = firsts.getValue("the lyrics")
        for ((drive, ks) in drives) {
            val covers = ks.map { at(his, cases[0], p.copy(pane2 = it)).cover }
            val most = covers.zipWithNext { a, b -> abs(b.t - a.t) }.max()
            println("MEASURE his tablet, $drive: the cover's top at most $most dp in a frame, ${covers.first()} to ${covers.last()}")
            assertTrue("$drive: $most dp in one frame", most < 6f)
        }
    }
}
