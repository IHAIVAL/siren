package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 12-25 (user, a recording of the Tab S10+ on its side: "태블릿 전환이 이상하넹"): the handle between the pages and the player
 * going from one line to the next. The pane's form was taken from where the handle had rested, so it was squeezed or
 * stretched under the finger and flipped in one frame at the release (282 to 301dp); the strip went in one frame on the way.
 * Now the form is where the handle is: all of the way in small steps, on every page of the player.
 * 12-27 (card "1:1 자리 추가"): three lines, the player alone resting on 1/3 and 1/2, with a panel on 1/3 and 2/3.
 */
class TabletSplitWayTest {
    private val windows = listOf(WindowSpec(1400f, 876f, Insets(top = 24f, bottom = 0f), density = 2f),
        WindowSpec(1244.4f, 777.8f, Insets(top = 24f, bottom = 0f), density = 2.25f), WindowSpec(1280f, 800f, Insets(top = 24f, bottom = 0f), density = 2f))
    private val pages = mapOf("cover" to Progress(open = 1f), "lyrics" to Progress(open = 1f, lyrics = 1f),
        "sheet half up" to Progress(open = 1f, sheet = 0.55f), "sheet" to Progress(open = 1f, sheet = 1f),
        "sheet over the lyrics" to Progress(open = 1f, lyrics = 1f, sheet = 1f))
    private val steps = 200

    /** What is seen of [l], by name: a part that shows nothing has no place. */
    private fun boxes(l: PlayerLayout): Map<String, Box> = buildMap {
        if (l.coverAlpha * l.thumbK > 0.02f) put("cover", l.cover)
        put("plateau", l.plateau)
        if (l.stripAlpha > 0.02f) put("strip", l.strip)
        put("preview", l.preview)
        if (l.lyricsAlpha > 0.02f) put("lyrics", l.lyrics)
        if (l.chipsAlpha > 0.02f) put("chips", l.chips)
        if (l.queueAlpha > 0.02f) put("sheetPanel", l.sheetPanel)
        put("more", l.more)
        put("pane", l.pane)
        for (g in l.ghosts) if (g.alpha > 0.02f) put("ghost ${g.part}", g.box)
    }
    /** The plateau's rows as the screen draws them, in the window. */
    private fun rows(l: PlayerLayout, p: Progress): Map<String, Box> =
        PlateauRows.of(l.plateau.w, p.sheet * l.raise, l.form, l.formTo, l.formK, l.plateauFold, l.plateauCompact, l.plateauNarrow)
            .items.filter { it.value.alpha > 0.02f }.entries.associate { (part, x) -> "row $part" to x.box.offset(l.plateau.l, l.plateau.t) }
    private fun apart(a: Box, b: Box) = maxOf(abs(a.l - b.l), abs(a.t - b.t), abs(a.r - b.r), abs(a.b - b.b))
    private fun strengths(l: PlayerLayout) = mapOf("cover" to l.coverAlpha * l.thumbK, "plateau" to l.plateauAlpha, "strip" to l.stripAlpha,
        "strip's inside" to l.stripContent, "lyrics" to l.lyricsAlpha, "chips" to maxOf(l.chipsAlpha, l.ghosts.filter { it.part == Ghost.Part.CHIPS }.maxOfOrNull { it.alpha } ?: 0f), "mirror" to l.mirror * l.coverAlpha, "pour" to l.pour, "more" to l.moreAlpha, "queue" to l.queueAlpha)

    private fun lines(win: WindowSpec) = SplitShare.lines(WindowKind.TABLET_SPLIT, win.w)
    /** From line [from] to line [to]. */
    private fun way(win: WindowSpec, p: Progress, from: Int, to: Int): List<PlayerLayout> {
        val a = lines(win)[from]; val b = lines(win)[to]
        return (0..steps).map { Layout.compute(win, p, a + (b - a) * it / steps, stripShow = StripShow.AUTO) }
    }
    private val between = listOf(0 to 1, 1 to 2)

    @Test fun nothingJumpsFromLineToLine() {
        for (win in windows) for ((page, p) in pages) for ((from, to) in between) {
            val name = "$page, line $from to $to"
            val way = way(win, p, from, to).map { boxes(it) + rows(it, p) }
            for (part in way.flatMap { it.keys }.toSet()) {
                val seen = way.mapNotNull { it[part] }
                // (its whole way: as far as it gets from where it was first)
                val whole = seen.maxOf { apart(it, seen.first()) }
                for (i in 1..steps) {
                    val a = way[i - 1][part] ?: continue
                    val b = way[i][part] ?: continue
                    assertTrue("${win.w} $name: $part goes ${apart(a, b)} of $whole at step $i: $a to $b", apart(a, b) <= whole / steps * 4f + 1f)
                }
            }
        }
    }

    /** What fades does so over some of the way: the strip went, and came, in one step. */
    @Test fun nothingPopsFromLineToLine() {
        for (win in windows) for ((page, p) in pages) for ((from, to) in between) {
            val name = "$page, line $from to $to"
            val way = way(win, p, from, to).map { strengths(it) }
            for (i in 1..steps) for ((part, v) in way[i]) if (part != "cover" || p.lyrics == 0f)
                assertTrue("${win.w} $name: $part ${way[i - 1][part]} to $v at step $i", abs(v - way[i - 1].getValue(part)) <= 0.12f)
        }
    }

    /** The lines are laid out in one box all of the way from 1/3 to 2/3, past 1/2, so they are measured once and only drawn elsewhere. */
    @Test fun theLyricsKeepTheirBoxFromLineToLine() {
        for (win in windows) {
            val views = way(win, pages.getValue("lyrics"), 0, 2).drop(1).dropLast(1).map { it.lyricsView!! }
            assertEquals("${win.w}", 1, views.map { listOf(it.w, it.h) }.distinctBy { (w, h) -> Math.round(w * 10f) to Math.round(h * 10f) }.size)
        }
    }

    @Test fun eachLineHasItsOwnForm() {
        for (win in windows) {
            val way = way(win, pages.getValue("cover"), 0, 1) + way(win, pages.getValue("cover"), 1, 2)
            assertEquals("a third: one column", Classic.Form.BLEED_SIDE, way.first().form.kind)
            for (wide in listOf(way[steps], way.last())) {
                assertEquals("a half and more: the 폴드 울트라's upright one", Classic.Form.V4, wide.form.kind)
                assertEquals("its cover centred", wide.pane.cx, wide.cover.cx, 0.5f)
                assertTrue("the plateau under it, the strip under that ${wide.cover} ${wide.plateau} ${wide.strip}",
                    wide.plateau.t >= wide.cover.b - 0.5f && wide.strip.t >= wide.plateau.b - 0.5f && wide.strip.b <= win.h)
            }
            // (all of the way the strip shows, as it does at both ends)
            for (l in way) assertEquals(1f, l.stripAlpha, 0f)
        }
    }

    /**
     * User 12-26, the Tab S10+ on its side ("1:2 분할시 전체 플레이어 좌우 버리는게 많아서 별로", "2:1은 괜찮은데"): alone at 2/3 the
     * cover filled 60 % of the pane, 185dp of mirror at each side. Wherever the player rests alone it fills three quarters.
     */
    @Test fun aloneTheCoverFillsThePane() {
        val win = windows[0]
        val rests = SplitShare.snaps(WindowKind.TABLET_SPLIT, win.w, panel = false)
        // (from anywhere the handle can be let go, still or moving)
        val from = (0..100).map { SplitShare.resolve(WindowKind.TABLET_SPLIT, win.w, it / 100f) }
        for (x in from) for (vx in listOf(0f, -2000f, 2000f)) assertTrue(SplitShare.snap(WindowKind.TABLET_SPLIT, win.w, x, vx, panel = false) in rests)
        val fills = rests.map { x -> Layout.compute(win, Progress(open = 1f), x, stripShow = StripShow.AUTO).let { it.cover.w / it.pane.w } }
        assertEquals("a third: all of it", 1f, fills[0], 0.001f)
        assertEquals("a half: four fifths", 0.8f, fills[1], 0.01f)
        assertTrue("$fills", fills.all { it >= 0.75f })
    }

    /** A panel opened at 1/2 widens the pane to 2/3 (12-27): the player's part goes to its third one way, never narrower and wider again. */
    @Test fun aPanelOpenedAtAHalfNarrowsThePlayerOnce() {
        for (win in windows) for (panel in listOf("lyrics", "sheet")) {
            val (_, half, two) = lines(win)
            val way = (0..steps).map { i -> val k = i / steps.toFloat()
                Layout.compute(win, if (panel == "lyrics") Progress(open = 1f, lyrics = k) else Progress(open = 1f, sheet = k), half + (two - half) * k, stripShow = StripShow.AUTO) }
            for ((a, b) in way.zipWithNext()) for ((x, y) in listOf(a.cover to b.cover, a.plateau to b.plateau, a.strip to b.strip))
                assertTrue("${win.w} $panel: $x to $y", y.w <= x.w + 0.1f && y.l <= x.l + 0.1f)
        }
    }

    /** What stands only at the resting places (a clip, [ClipPlace]) goes from each line to the next one, all of the way, and is there on each. */
    @Test fun aClipGoesFromLineToLine() {
        for (win in windows) for (name in listOf("cover", "lyrics")) for ((cw, ch) in listOf(1080 to 1920, 1000 to 1000)) {
            val p = pages.getValue(name)
            fun lay(q: Progress, e: SplitShare.End) = Layout.compute(win, q, e.share, stripShow = StripShow.AUTO, wide = e.wide)
            val l = lines(win)
            val at = (0..2 * steps).map { l[0] + (l[2] - l[0]) * it / (2 * steps) } + l[1]
            val way = at.sorted().map { x ->
                val ends = SplitShare.ends(WindowKind.TABLET_SPLIT, win.w, x)
                assertEquals("$x: all of it somewhere", 1f, ends.sumOf { it.weight.toDouble() }.toFloat(), 1e-4f)
                if (l.any { it == x }) assertEquals("on a line only that", listOf(x), ends.map { it.share })
                val now = Layout.compute(win, p, x, stripShow = StripShow.AUTO)
                ClipPlace.place(ClipPlace.restsOf(p, now, true, false, ends, ::lay), cw, ch, 0, 0, CanvasFit.cropsBands(WindowKind.TABLET_SPLIT)).pic
            }
            val whole = way.maxOf { apart(it, way.first()) }
            for ((a, b) in way.zipWithNext()) assertTrue("${win.w} $name $cw x $ch: $a to $b", apart(a, b) <= whole / (2 * steps) * 6f + 1f)
        }
    }

    /** Past 2/3, and into the full window, the pane goes on from that same form. */
    @Test fun pastTheLastLineAndIntoTheFullWindow() {
        for (win in windows) for ((name, p) in pages) {
            val line = lines(win).last()
            val end = SplitShare.max(win.w)
            val way = (0..steps).map { Layout.compute(win, p, line + (end - line) * it / steps, stripShow = StripShow.AUTO) } +
                (1..steps).map { Layout.compute(win, p.copy(expand = it / steps.toFloat()), end, stripShow = StripShow.AUTO) }
            for (i in 1 until way.size) for (part in listOf("plateau", "strip", "more", "sheetPanel")) {
                val a = boxes(way[i - 1])[part] ?: continue
                val b = boxes(way[i])[part] ?: continue
                assertTrue("${win.w} $name: $part goes ${apart(a, b)} at step $i", apart(a, b) <= win.w / steps * 4f + 1f)
            }
        }
    }

    /**
     * The full window opened while the pane is anywhere between the lines (the share gliding as the player goes to the full window
     * or comes back): the way there starts from what stands, the cover beside the lyrics too, which faded out and in again.
     */
    @Test fun theWayToTheFullWindowStartsWhereThePaneStands() {
        for (win in windows) for ((name, p) in pages) for (at in listOf(0f, 0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f)) {
            val lines = lines(win); val i0 = minOf(at.toInt(), 1)
            fun lay(e: Float) = Layout.compute(win, p.copy(expand = e), lines[i0] + (lines[i0 + 1] - lines[i0]) * (at - i0), stripShow = StripShow.AUTO)
            val way = (0..steps).map { lay(it / steps.toFloat()) }
            val here = boxes(way[0]) + rows(way[0], p); val next = lay(0.0005f).let { boxes(it) + rows(it, p) }
            for ((part, b) in here) if (part != "cover" || at > 0f || p.lyrics == 0f) next[part]?.let { assertTrue("${win.w} $name from $at: $part $b to $it", apart(b, it) < 2f) }
            if (at < 1f) continue
            for (i in 1..steps) {
                val a = strengths(way[i - 1]); val b = strengths(way[i])
                for (part in listOf("cover", "mirror", "plateau", "strip")) assertTrue("${win.w} $name: $part ${a[part]} to ${b[part]} at step $i", abs(a.getValue(part) - b.getValue(part)) <= 0.12f)
                assertTrue("${win.w} $name: the cover stays ${b["cover"]} at step $i", b.getValue("cover") > 0.98f || p.sheet > 0f)
            }
        }
    }

    /** A window with no lines: its form goes over at the release ([Layout.compute]'s wide), both ends as wide as it is. */
    @Test fun withNoLinesTheFormGoesOverWhereThePaneStands() {
        val win = WindowSpec(1190f, 780f, Insets(top = 24f, bottom = 0f), density = 2f)
        val share = SplitShare.max(win.w)
        assertEquals(1f, SplitShare.wide(WindowKind.TABLET_SPLIT, win.w, share), 0f)
        for ((name, p) in pages) {
            val way = (0..steps).map { Layout.compute(win, p, share, wide = it / steps.toFloat(), stripShow = StripShow.AUTO) }
            assertEquals(Layout.compute(win, p, share, stripShow = StripShow.AUTO).cover, way.last().cover)
            for (i in 1..steps) {
                val a = boxes(way[i - 1]); val b = boxes(way[i])
                for (part in listOf("plateau", "preview", "more")) assertTrue("$name: $part at step $i", apart(a.getValue(part), b.getValue(part)) <= win.w / steps * 4f + 1f)
                assertEquals(way[0].pane, way[i].pane)
            }
        }
    }
}
