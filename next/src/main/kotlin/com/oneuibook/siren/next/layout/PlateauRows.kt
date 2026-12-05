package com.oneuibook.siren.next.layout

/**
 * Where everything sits inside the plateau (§3.1), dp from the plateau's top-left. One function of the plateau's width
 * and the two progress values that change its form, so every frame of a movement has an answer and nothing jumps:
 *  - [compact] 0 → 1: full plateau → the lyrics page's compact plateau (no title; flat bar; quality left, output right;
 *    the five buttons), rows evenly spaced with the same room above and below (user 12-05);
 *  - [sheet] 0 → 1: → the block raised to the top while the queue / song info sheet is up (lyric pill; title with a
 *    small ⏮ ⏯ ⏭ beside it; bar; times), the old phone's block on the plateau's background (user 12-05).
 * An element a form does not show stays in a sensible place there with alpha 0, so it fades where it is.
 *
 * Sizes come from the old plateau (phone portrait, u1 shots 7da2c71): title 22sp in a 34dp row, artist 16.5sp in 26dp,
 * ＋ ♡ ⋮ 40dp at the top right, bar line 108dp down, times 12.5sp at 130dp, buttons 60dp (play 68dp) centred at 194dp.
 */
object PlateauRows {
    enum class Part { TITLE, ARTIST, ACTIONS, BAR, ELAPSED, QUALITY, REMAIN, DEVICE, SHUFFLE, PREV, PLAY, NEXT, REPEAT, LYRIC }

    data class Item(val box: Box, val alpha: Float)

    /** The rows of one frame, plus how strongly the bar's wave shows (full plateau only, §3.1 "물결 없는 진행바"). */
    data class Rows(val items: Map<Part, Item>, val height: Float, val wave: Float) {
        operator fun get(p: Part): Item = items.getValue(p)
    }

    const val FULL_H = 236f
    const val COMPACT_H = 150f
    const val MINI_H = 156f
    /** Short window on its side (two columns, [short] 1): title → bar closes up by 30, bar → buttons by 16 (old values). */
    const val SHORT_CUT_TITLE = 30f
    const val SHORT_CUT_BUTTONS = 16f
    const val SHORT_CUT = SHORT_CUT_TITLE + SHORT_CUT_BUTTONS

    /** The compact plateau's visible room above its bar line and under its play glyph (the same, user 12-05). */
    const val COMPACT_PAD = 22f
    /** Content's side padding; the ＋ ♡ ⋮ group's distance from the right edge (its 40dp boxes have their own slack). */
    const val PAD = 16f
    const val ACTIONS_IN = 6f
    /** The bar's touch band around its line. */
    const val BAR_TOUCH = 16f

    /** Glyph size inside a button box, by kind (old icon sizes over their boxes). */
    const val PLAY_GLYPH = 0.65f
    const val SKIP_GLYPH = 0.5f
    const val SIDE_GLYPH = 0.46f
    const val ACTION_GLYPH = 0.55f
    /** Shuffle / repeat when on: white and slightly larger (§3.1). */
    const val ON_SCALE = 1.12f
    /** Text size over its row's height: title 22sp / 34dp, artist 16.5 / 26, the small labels 12.5 / 20, the lyric pill 15.3 / 37 (old 17sp line at 0.9). */
    const val TITLE_SP = 22f / 34f
    const val ARTIST_SP = 16.5f / 26f
    const val LABEL_SP = 12.5f / 20f
    const val LYRIC_SP = 15.3f / 37f

    fun of(w: Float, compact: Float, sheet: Float, short: Float = 0f): Rows {
        val c = compact.coerceIn(0f, 1f)
        val s = sheet.coerceIn(0f, 1f)
        val a = mix(full(w, short), compactForm(w), c)
        return mix(a, mini(w), s)
    }

    fun height(compact: Float, sheet: Float, short: Float = 0f): Float =
        lerp(lerp(FULL_H - SHORT_CUT * short, COMPACT_H, compact), MINI_H, sheet)

    /** A part going away is gone in the first [FADE] of the movement, one coming in shows in the last [FADE]. */
    const val FADE = 0.4f

    private fun mix(a: Rows, b: Rows, k: Float): Rows = if (k <= 0f) a else if (k >= 1f) b else Rows(
        a.items.mapValues { (p, x) -> val y = b[p]; Item(lerp(x.box, y.box, k), fade(x.alpha, y.alpha, k)) },
        lerp(a.height, b.height, k), lerp(a.wave, b.wave, k),
    )

    private fun fade(from: Float, to: Float, k: Float): Float = when {
        to < from -> lerp(from, to, (k / FADE).coerceAtMost(1f))
        to > from -> lerp(from, to, ((k - (1f - FADE)) / FADE).coerceAtLeast(0f))
        else -> from
    }

    private class Builder(val w: Float) {
        val m = LinkedHashMap<Part, Item>()
        fun put(p: Part, b: Box, alpha: Float = 1f) { m[p] = Item(b, alpha) }
        fun hidden(p: Part, b: Box) = put(p, b, 0f)

        /**
         * The five buttons evenly spaced on one row centred at [cy], shuffle and repeat at the content's ends: play [play]dp,
         * ⏮⏭ [skip]dp, shuffle / repeat [side]dp boxes (a box never wider than the spacing, so none overlap).
         */
        fun transport(cy: Float, play: Float, skip: Float, side: Float) {
            val left = PAD + side / 2
            val step = (w - PAD - side / 2 - left) / 4
            fun at(p: Part, i: Int, size: Float) { val z = minOf(size, step); put(p, Box.square(left + i * step - z / 2, cy - z / 2, z)) }
            at(Part.SHUFFLE, 0, side); at(Part.PREV, 1, skip); at(Part.PLAY, 2, play); at(Part.NEXT, 3, skip); at(Part.REPEAT, 4, side)
        }

        fun bar(y: Float, alpha: Float = 1f) = put(Part.BAR, Box(PAD, y - BAR_TOUCH, w - PAD, y + BAR_TOUCH), alpha)

        /** ＋ ♡ ⋮ boxes of [size] at the top right, centred at [cy]. */
        fun actions(cy: Float, size: Float, alpha: Float = 1f) =
            put(Part.ACTIONS, Box(w - ACTIONS_IN - 3 * size, cy - size / 2, w - ACTIONS_IN, cy + size / 2), alpha)

        fun titleRight(size: Float) = w - ACTIONS_IN - 3 * size - 4f

        fun times(cy: Float, alpha: Float, qualityAlpha: Float, quality: Box? = null) {
            val h = 20f
            val t = cy - h / 2
            put(Part.ELAPSED, Box(PAD, t, PAD + 64f, t + h), alpha)
            put(Part.REMAIN, Box(w - PAD - 64f, t, w - PAD, t + h), alpha)
            put(Part.QUALITY, quality ?: Box(PAD + 64f, t, w - PAD - 64f, t + h), qualityAlpha)
        }

        fun rows(h: Float, wave: Float) = Rows(m, h, wave)
    }

    private fun full(w: Float, short: Float): Rows = Builder(w).run {
        val cutT = SHORT_CUT_TITLE * short
        val cutB = SHORT_CUT_BUTTONS * short
        val right = titleRight(40f)
        put(Part.TITLE, Box(PAD, 18f, right, 52f))
        put(Part.ARTIST, Box(PAD, 52f, right, 78f))
        actions(35f, 40f)
        val line = 108f - cutT
        bar(line)
        times(line + 22f, 1f, 1f)
        // the output's name comes in where the remaining time was (old mini plate), so it fades in place
        hidden(Part.DEVICE, Box(w / 2, line + 12f, w - PAD, line + 32f))
        transport(194f - cutT - cutB, 68f, 60f, 48f)
        hidden(Part.LYRIC, Box(PAD, -MINI_PILL_H, w - PAD, 0f))
        rows(FULL_H - cutT - cutB, 1f)
    }

    /**
     * The compact plateau: the bar's line [COMPACT_PAD] from the top and the play glyph's foot [COMPACT_PAD] from the
     * bottom (the same room above and below), the label row halfway between the bar and the buttons' glyphs.
     */
    private fun compactForm(w: Float): Rows = Builder(w).run {
        val lift = FULL_H - COMPACT_H
        val right = titleRight(40f)
        hidden(Part.TITLE, Box(PAD, 18f - lift, right, 52f - lift))
        hidden(Part.ARTIST, Box(PAD, 52f - lift, right, 78f - lift))
        actions(35f - lift, 40f, 0f)
        val line = COMPACT_PAD
        bar(line)
        val glyph = 56f * PLAY_GLYPH
        val buttonsCy = COMPACT_H - COMPACT_PAD - glyph / 2
        val glyphTop = buttonsCy - glyph / 2
        val labelCy = (line + glyphTop) / 2
        times(labelCy, 0f, 1f, quality = Box(PAD, labelCy - 10f, w / 2, labelCy + 10f))
        put(Part.DEVICE, Box(w / 2, labelCy - 10f, w - PAD, labelCy + 10f))
        transport(buttonsCy, 56f, 52f, 44f)
        hidden(Part.LYRIC, Box(PAD, -MINI_PILL_H - lift, w - PAD, -lift))
        rows(COMPACT_H, 0f)
    }

    /**
     * The raised block (sheet up), as the old phone's (user 12-05 screenshot, "이거에 배경만 넣어"), now on the plateau's
     * background: the live lyric line as a pill centred on top; title / artist at 0.8 of their size on the left of one
     * row, a small ⏮ ⏯ ⏭ (0.62 of their size) at its right; the flat progress bar; the times under it with the quality
     * between them (user 12-05). Shuffle, repeat, ＋ ♡ ⋮ and the output fade where they go.
     */
    private fun mini(w: Float): Rows = Builder(w).run {
        put(Part.LYRIC, Box(PAD, MINI_PILL_TOP, w - PAD, MINI_PILL_TOP + MINI_PILL_H))
        val pill = MINI_PILL_TOP + MINI_PILL_H / 2
        val row = pill + 54f
        val half = (34f + 26f) * MINI_TITLE_SCALE / 2
        val right = w - PAD - 3 * 44f - 8f
        put(Part.TITLE, Box(PAD, row - half, right, row - half + 34f * MINI_TITLE_SCALE))
        put(Part.ARTIST, Box(PAD, row - half + 34f * MINI_TITLE_SCALE, right, row + half))
        actions(row, 40f, 0f)
        val line = row + 39f
        bar(line)
        times(line + 15f, 1f, 1f)   // the quality between the times too (user 12-05)
        hidden(Part.DEVICE, Box(w / 2, line + 5f, w - PAD, line + 25f))
        fun at(p: Part, cx: Float, size: Float) = put(p, Box.square(cx - size / 2, row - size / 2, size))
        val skip = 60f * MINI_TRANSPORT_SCALE
        at(Part.NEXT, w - 38f, skip)
        at(Part.PLAY, w - 82f, 68f * MINI_TRANSPORT_SCALE)
        at(Part.PREV, w - 126f, skip)
        hidden(Part.SHUFFLE, Box.square(PAD + 4f, row - 24f, 48f))
        hidden(Part.REPEAT, Box.square(w - PAD - 52f, row - 24f, 48f))
        rows(MINI_H, 0f)
    }

    /** The raised block's lyric pill, title scale and transport scale (old compact block: SHEET_TITLE_SCALE, SHEET_TRANSPORT_SCALE). */
    const val MINI_PILL_TOP = 10f
    const val MINI_PILL_H = 37f
    const val MINI_TITLE_SCALE = 0.8f
    const val MINI_TRANSPORT_SCALE = 0.62f
}
