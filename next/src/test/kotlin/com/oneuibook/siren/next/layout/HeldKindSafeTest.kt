package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.state.Progress
import com.oneuibook.siren.next.ui.Dock
import com.oneuibook.siren.next.ui.PlayBar
import com.oneuibook.siren.next.ui.SidePane
import org.junit.Assert.assertTrue
import org.junit.Test

/** A window held as what it was a little past the border of that ([WindowKind.settled]) is laid out as soundly as one well within it. */
class HeldKindSafeTest {
    private val inset = Insets(top = 24f, bottom = 15f, gesture = 24f)
    private fun on(w: Float, h: Float, which: Int) = when (which) {
        0 -> WindowSpec(w, h, inset, 1400f, 876f, 2f, sideForms = true)
        1 -> WindowSpec(w, h, inset, 1100f, 900f, 2f, sideForms = true, pcView = PcView.OFF)
        2 -> WindowSpec(w, h, inset, 1100f, 900f, 2f, sideForms = true)
        3 -> WindowSpec(w, h, inset, 1400f, 876f, 2f, sideForms = true, pcView = PcView.OFF)
        else -> WindowSpec(w, h, inset, 1100f, 900f, 2f, sideForms = true, pcView = PcView.ALWAYS)
    }

    /** What is wrong with the window [win] as it is decided: which box, and how. */
    private fun faults(win: WindowSpec): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        fun box(name: String, b: Box?, inside: Boolean = true) {
            if (b == null) return
            val all = floatArrayOf(b.l, b.t, b.r, b.b)
            when {
                all.any { !it.isFinite() } -> out["$name not a number"] = "$b"
                b.w <= 0f || b.h <= 0f -> out["$name no size"] = "$b"
                inside && !win.box.contains(b, 0.6f) -> out["$name outside"] = "$b"
            }
        }
        for (open in listOf(0f, 1f)) for (expand in listOf(0f, 1f)) for (lyrics in listOf(0f, 1f)) for (sheet in listOf(0f, 1f)) {
            val at = "o$open e$expand l$lyrics s$sheet"
            val l = Layout.compute(win, Progress(open = open, expand = expand, lyrics = lyrics, sheet = sheet), volume = true)
            val shown = open == 1f
            box("pane $at", l.pane); box("pages $at", l.pages); box("band $at", l.band, inside = expand == 0f); box("handle $at", l.handle, inside = false)
            if (!shown) continue
            if (l.coverAlpha > 0f) box("cover $at", l.cover, inside = false)
            if (l.plateauAlpha > 0f) box("plateau $at", l.plateau)
            if (l.stripAlpha > 0f) box("strip $at", l.strip)
            if (l.moreAlpha > 0f) box("more $at", l.more)
            if (l.lyricsAlpha > 0f) box("lyrics $at", l.lyrics)
            if (l.chipsAlpha > 0f) box("chips $at", l.chips)
            if (l.queueAlpha > 0f) box("queue $at", l.sheetPanel)
        }
        val dock = Dock.geometry(win.w, win.h, inset.bottom, Classic.tabletDock(win.w, win.h), 5, 1f, 0f, win.w, stand = win.insets.takeIf { Dock.stands(win) })
        box("tabs", dock.pill); box("music", dock.mini); box("spot", Dock.spot(win).bar)
        if (PlayBar.on(win)) { box("row", PlayBar.box(win)); box("panel", SidePane.box(win)); box("page", Box(LibraryColumn.RAIL_W, Cards.top(win), win.w - SidePane.room(win), PlayBar.box(win).t)) }
        return out
    }

    private fun name(win: WindowSpec) = "${WindowKind.of(win)}" + if (LibraryColumn.leaves(win)) ", a rail" else ""

    @Test fun nothingIsBrokenInTheMargin() {
        val m = WindowKind.MARGIN; val bad = LinkedHashMap<String, MutableList<String>>(); var held = 0
        val known = HashMap<WindowSpec, Set<String>>()
        for (which in 0..4) for (wi in 320..1500 step 12) for (hi in 320..1500 step 12) {
            val win = on(wi.toFloat(), hi.toFloat(), which); val now = name(win); val done = HashSet<String>()
            for (dw in listOf(-m, 0f, m)) for (dh in listOf(-m, 0f, m)) {
                val from = win.copy(w = win.w + dw, h = win.h + dh); val was = name(from); val stays = WindowKind.settled(win, WindowKind.Held(from))
                if (was == now || name(stays) != was || !done.add(was)) continue
                held++
                // (what a window of that kind has anyway, the one it was held from, is not the margin's doing)
                val own = known.getOrPut(from) { faults(from).keys } + known.getOrPut(win) { faults(win).keys }
                for ((f, b) in faults(stays)) if (f !in own) bad.getOrPut("$was for $now: $f") { ArrayList() }.add("${win.w} x ${win.h} ($which) $b")
            }
        }
        assertTrue("held $held", held > 500)
        assertTrue("held $held, broken:\n" + bad.entries.joinToString("\n") { (k, v) -> "$k: ${v.size}, ${v.first()} .. ${v.last()}" }, bad.isEmpty())
    }
}
