package com.oneuibook.siren.next.layout

/**
 * Where everything sits inside the plateau (§3.1), dp from the plateau's top-left. One function of the plateau's width
 * and the two progress values that change its form, so every frame of a movement has an answer and nothing jumps:
 *  - [compact] 0 → 1: full plateau → the lyrics page's compact plateau (no title; flat bar; quality left, output right;
 *    the five buttons), rows evenly spaced with the same room above and below (user 12-05);
 *  - [sheet] 0 → 1: → the block raised to the top while the queue / song info sheet is up (title with a
 *    small ⏮ ⏯ ⏭ beside it; bar; times), the old phone's block on the plateau's background (user 12-05).
 * An element a form does not show stays in a sensible place there with alpha 0, so it fades where it is.
 *
 * The full card is the old app's, per layout ([classic]); the compact and raised forms are the rewrite plan's (§3.1).
 */
object PlateauRows {
    /**
     * [QUALITY]: the quality on its own row (centred, whole); [QUALITY_NAME]: the quality right after the artist's name,
     * dimmer, shortened first (the raised block and the small plateau, b83 item 1). Two parts, so a movement between the
     * forms fades one out and the other in where each stands (3.6.0, user 12-20 "올릴때 음질표시 좀 튀는거": one part
     * slid across the name and jumped after it in the last frame).
     */
    enum class Part { TITLE, ARTIST, ACTIONS, BAR, ELAPSED, QUALITY, QUALITY_NAME, REMAIN, DEVICE, SHUFFLE, PREV, PLAY, NEXT, REPEAT, QUEUE, /** The one row's: the panel beside the pages, open or shut. */ PANEL,
        /** 3.6.4: the volume bar under the transport (the setting on, the full card only). */
        VOLUME,
        /** The one row's own ([Classic.Form.LINE]): the small cover, ⋮ and the lyrics' button; every other form has them elsewhere. */
        COVER, MORE, WORDS }

    /**
     * [sp]: the text size of a text part (0: none). [laid]: between two forms, the size at the nearer one: the text is
     * laid out at it and only drawn at [sp], or every frame of a movement would lay every line anew
     * (docs/CIDER_MOTION_PLAN.md 6, stage 1); 0: at rest, its own.
     */
    data class Item(val box: Box, val alpha: Float, val sp: Float = 0f, val laid: Float = 0f) {
        /** The size its text is laid out at, and how much larger than that it is drawn. */
        val textSp: Float get() = if (laid > 0f) laid else sp
        val scale: Float get() = if (laid > 0f) sp / laid else 1f
    }

    /**
     * Which old card the full plateau is ([Classic.Rest]): its layout, its height, the rows cut on a short window on its
     * side, and the short cover screen's smaller buttons.
     */
    /**
     * [bare]: the 재생 중 strip is off (now-playing bar §1): the full card shows the queue button left of ＋ ([Part.QUEUE])
     * and the output at the artist's line's right end ([Part.DEVICE]), its right edge the remaining time's.
     */
    /** [spread]: the card's face is off and a phone-shaped card spreads its rows ([Classic.Rest.faceOff], 3.6.2). */
    data class Form(val kind: Classic.Form = Classic.Form.BLEED, val h: Float = FULL_H, val cut: Float = 0f, val cover: Boolean = false,
                    val bare: Boolean = false, val spread: Boolean = false, val volume: Boolean = false, val on: On? = null,
                    /** The one row's: the room of each of its two times, dp: they are never cut. */ val times: Float = LINE_TIMES,
                    /** And which of its three forms it has ([lineOf]). */ val line: Line = Line.LONG) {
        /** This card on its way to another one, [k] of it: a tablet's pane between its two forms, itself going to the full window. */
        data class On(val to: Form, val k: Float)
        /** Its rows, or the ones between the two it is between, by [rows]. */
        internal fun rows(rows: (Form) -> Rows): Rows = if (on == null) rows(this) else mix(rows(copy(on = null)), rows(on.to), on.k)

        companion object {
            fun of(r: Classic.Rest) = Form(r.form, r.card.h, r.cardCut, r.shortCover, !r.stripOn, r.faceOff, r.volume)
        }
    }

    /** §1: the output's room on the artist's line, from this share of the row on to its right end. */
    const val DEVICE_FROM = 0.45f
    /** §1: the output's name on the artist's line (the strip's 13sp). */
    const val DEVICE_SP = 13f

    /** The rows of one frame, plus how strongly the bar's wave shows (full plateau only, §3.1 "물결 없는 진행바"). */
    /** [face]: where the card's background starts under the rows' top (the raised block's lyric line stands above it). */
    data class Rows(val items: Map<Part, Item>, val height: Float, val wave: Float, val face: Float = 0f) {
        operator fun get(p: Part): Item = items.getValue(p)
    }

    /**
     * 3.6.4: the volume bar's line under the card's old foot (the transport's middle + the foot), inside the
     * [Classic.VOL_ROW] the card grew by: its touch band ends [Classic.VOL_ROW] − 16 − [VOL_IN] over the new foot.
     */
    const val VOL_IN = 16f
    const val FULL_H = 222f
    /** The raised block: from 4dp under the status bar to 8dp over the sheet's head (old sheetTop, 156dp under the bar). */
    const val MINI_H = 144f

    /** Content's side padding; the ＋ ♡ ⋮ group's distance from the right edge (its 40dp boxes have their own slack). */
    const val PAD = 16f
    const val ACTIONS_IN = 6f
    /** The bar's touch band around its line. */
    const val BAR_TOUCH = 16f

    /**
     * The buttons' glyphs, dp, whatever their touch boxes are (old Icons.IconView.sizeDp: ⏯ 48 on a phone-shaped card, 42
     * on the cover screen, 44 on the wide cards; ⏮ ⏭ 36; shuffle / repeat 23; ＋ ♡ ⋮ 24). An [Item]'s sp holds its glyph's
     * size. Ally QA 12-06: Next sized them by their boxes, ⏯ a fifth bigger than old on the phone.
     */
    /**
     * 2.0.0 b68 item 29 (user "플래토 재생 다음 이전 버튼만 조금 더 키우기"): ⏯ ⏮ ⏭ a seventh bigger on every form (full
     * card, small plateau, raised block, folded bar); shuffle / repeat and ＋ ♡ ⋮ keep their sizes, the touch boxes too.
     */
    const val TRANSPORT_UP = 1.15f
    const val PLAY_DP = 48f * TRANSPORT_UP
    const val PLAY_COVER_DP = 42f * TRANSPORT_UP
    const val PLAY_WIDE_DP = 44f * TRANSPORT_UP
    const val SKIP_DP = 36f * TRANSPORT_UP
    const val SIDE_DP = 23f
    const val ACTION_DP = 24f
    /** Shuffle / repeat when on: white and slightly larger (§3.1). */
    const val ON_SCALE = 1.12f
    /** Text size over its row's height: title 22sp / 34dp, artist 16.5 / 26, the small labels 12.5 / 20. */
    const val TITLE_SP = 22f / 34f
    const val ARTIST_SP = 16.5f / 26f
    const val LABEL_SP = 12.5f / 20f

    /**
     * The rows of a plateau [w] wide: the full card [form] (moving to [to] by [k] while the player expands from a split),
     * then [sheet] as above. (b67, user "축소 플래토 안하기로 했잖아": the lyrics page has the whole card too; its
     * compact form is gone)
     */
    fun of(w: Float, sheet: Float, form: Form = Form(), to: Form = form, k: Float = 0f, fold: Float = 0f, compact: Float = 0f, narrow: Float = 0f): Rows {
        val s = sheet.coerceIn(0f, 1f)
        val c = compact.coerceIn(0f, 1f)
        fun full(x: Form) = x.rows { classic(w, it) }
        val f = if (to == form || k <= 0f) full(form) else if (k >= 1f) full(to) else mix(full(form), full(to), k)
        val n = narrow.coerceIn(0f, 1f)
        fun small(form: Form) = form.rows { x -> mix(compactForm(w, x), narrowForm(w, x), n) }
        val cf = if (c <= 0f) f else if (to == form || k <= 0f) small(form) else if (k >= 1f) small(to) else mix(small(form), small(to), k)
        val a = mix(cross(f, cf, c), folded(w), fold.coerceIn(0f, 1f))
        return mix(a, form.rows { mini(w, it) }, s)
    }


    /**
     * The card folded to one row, old FoldBar (the music bar over the folded card on a phone on its side, two-column
     * lyrics): title 14sp from 20dp in, its baseline 2.5dp over the middle; artist 12sp, baseline 13.5 under the middle; the
     * remaining time 12.5sp on that line, ending 26dp before ⏯'s middle; ⏯ 21dp, its middle 34dp from the right; the text
     * ends 4dp before ⏯'s 40dp box. No bar: the time played tints the face from the left. 53.7dp tall (the folded card).
     */
    private fun folded(w: Float): Rows = Builder(w).run {
        val h = FOLD_H
        val cy = h / 2f
        val playCx = w - 14f - 20f
        val textR = playCx - 20f - 4f
        val timeR = playCx - 20f - 6f
        // (a line's middle from its baseline: Roboto's ascent 0.928 and descent 0.244 of the size)
        fun mid(baseline: Float, sp: Float) = baseline - 0.928f * sp + 1.172f * sp / 2f
        val titleCy = mid(cy - 2.5f, 14f); val subCy = mid(cy + 13.5f, 12f); val timeCy = mid(cy + 13.5f, 12.5f)
        put(Part.TITLE, Box(20f, titleCy - 10f, textR, titleCy + 10f), sp = 14f)
        put(Part.ARTIST, Box(20f, subCy - 9f, textR - FOLD_TIME_W, subCy + 9f), sp = 12f)
        put(Part.REMAIN, Box(timeR - FOLD_TIME_W, timeCy - 9f, timeR, timeCy + 9f), sp = 12.5f)
        val right = timeR
        hidden(Part.ELAPSED, Box(20f, timeCy - 9f, 64f, timeCy + 9f))
        hidden(Part.QUALITY, Box(64f, timeCy - 9f, right - 46f, timeCy + 9f))
        hidden(Part.DEVICE, Box(w / 2, timeCy - 9f, right, timeCy + 9f))
        hidden(Part.ACTIONS, Box.square(right - 38f, h / 2 - 19f, 38f))
        bar(h - 2f, 0f)
        put(Part.PLAY, Box.square(playCx - 20f, cy - 20f, 40f), sp = FOLD_PLAY_DP)
        hidden(Part.PREV, Box.square(playCx - 20f, cy - 20f, 40f))
        hidden(Part.NEXT, Box.square(playCx - 20f, cy - 20f, 40f))
        hidden(Part.SHUFFLE, Box.square(20f, h / 2 - 19f, 38f))
        hidden(Part.REPEAT, Box.square(playCx - 20f, cy - 20f, 40f))
        rows(h, 0f)
    }

    /**
     * One row [w] wide (along a tablet's foot, [com.oneuibook.siren.next.ui.PlayBar]), every button's box [LINE_TOUCH] for a finger (user 2027-01-02 "한줄 늘려서
     * 커버 키우고", "재생 버튼류는 크기 안줄이는게 낫겠고 플러스, 삼점을 캐스트 등등이랑 합쳐서 우상단에", "음질 아랫줄로 내리고", "시간 표기 양쪽으로"):
     *  - the cover at its left end over its whole height, and beside it the title, the artist and the quality, one under the other;
     *  - at the right, level with the title, ＋ ⋮ lyrics queue output, [LINE_STEP] from one to the next;
     *  - the five buttons on a line of their own over the seek bar's middle, the volume at the right on that line, its speaker after it;
     *  - under it all the thick seek bar, the time played before it from the letters' left edge, the song's length after it ([times]: the room of each, dp).
     * Edges ("소리랑 기간이랑 끝나는 지점이 안맞는게 별로네"): the volume begins where ⋮ does (＋ until the panel's button came: nothing else was moved or made smaller for that), both bars end on one line, and the output, the speaker and the
     * length have one middle. All but the bars and the three lines is as large in every window; the lines end before the first of the five buttons: a
     * title too long for that flows, an artist's name ends in "…".
     */
    private fun line(w: Float, times: Float): Rows = Builder(w).run {
        val t = LINE_TOUCH
        val l = LINE_COVER + LINE_COVER_GAP
        val c = w - LINE_END
        val till = c - lineReach(times)
        put(Part.COVER, Box.square(0f, (LINE_H - LINE_COVER) / 2f, LINE_COVER))
        val from = l + maxOf(LINE_BAR_IN, times + LINE_TIMES_GAP)
        put(Part.BAR, Box(from, LINE_BAR - BAR_TOUCH, till, LINE_BAR + BAR_TOUCH))
        put(Part.ELAPSED, Box(l, LINE_BAR - 9f, l + times, LINE_BAR + 9f), sp = LINE_TIMES_SP)
        put(Part.REMAIN, Box(c - times / 2f, LINE_BAR - 9f, c + times / 2f, LINE_BAR + 9f), sp = LINE_TIMES_SP)
        for ((i, p) in listOf(Part.DEVICE, Part.PANEL, Part.QUEUE, Part.WORDS, Part.MORE, Part.ACTIONS).withIndex())
            put(p, Box.square(c - i * LINE_STEP - t / 2f, LINE_ROW - t / 2f, t), sp = LINE_GLYPH)
        // (lower than its line by [LINE_VOLUME_UP], clear of the buttons' room over it)
        val loud = c - 4f * LINE_STEP - LINE_PLUS_INK
        val mid = (from + till) / 2f
        // (nearer one another where they would reach the volume: the narrowest windows; in one still held as this under its border the volume begins after them)
        val skip = minOf(LINE_SKIP, loud - mid - 1.5f * t).coerceAtLeast(t)
        put(Part.VOLUME, Box(maxOf(loud, mid + skip + 1.5f * t), LINE_KEYS + LINE_VOLUME_UP - BAR_TOUCH, c + LINE_SPEAKER / 2f, LINE_KEYS + LINE_VOLUME_UP + BAR_TOUCH))
        for ((p, x, sp) in listOf(Triple(Part.SHUFFLE, -skip - t, LINE_SIDE_DP), Triple(Part.PREV, -skip, LINE_SKIP_DP), Triple(Part.PLAY, 0f, LINE_PLAY_DP), Triple(Part.NEXT, skip, LINE_SKIP_DP), Triple(Part.REPEAT, skip + t, LINE_SIDE_DP)))
            put(p, Box.square(mid + x - t / 2f, LINE_KEYS - t / 2f, t), sp = sp)
        val r = mid - skip - 1.5f * t
        // (their boxes as high as the letters with their feet, 1.172 of the size; the player growing out of the row has them where they are: [LINE_LIFT])
        put(Part.TITLE, Box(l, LINE_ROW - 14f, r, LINE_ROW + 14f), sp = LINE_TITLE)
        put(Part.ARTIST, Box(l, LINE_ARTIST - 9f, r, LINE_ARTIST + 9f), sp = LINE_ARTIST_SP)
        put(Part.QUALITY, Box(l, LINE_QUALITY - 9f, r, LINE_QUALITY + 9f), sp = LINE_QUALITY_SP)
        rows(LINE_H, 1f)
    }

    /**
     * Which form the row of a window [window] dp wide has, from 1000dp on the one with the shorter seek bar (user 2027-01-02, of a tablet's: "너무 길어지나 이거", "그거 규칙을
     * 정해봐"): the one place that says so, by the window's width alone, whatever device it is on, and never by the song: a window does not change its row as the songs go. What is laid
     * out goes by [WindowSpec.line], which holds on to it a little past the border ([WindowKind.settled]).
     */
    fun lineOf(window: Float): Line = if (window >= LINE_SHORT_FROM) Line.SHORT else if (window >= LINE_LONG_FROM) Line.LONG else Line.TIGHT
    /** The one row's three: in the narrowest windows the five buttons in the volume's place ([tightLine]), the seek bar along the whole foot ([line]), and the short seek bar in the widest ([wideLine]). */
    enum class Line { TIGHT, LONG, SHORT }

    /**
     * The narrowest windows' ([LINE_LONG_FROM]): no volume, as on a phone, and the five buttons in its place, each under one of those over them, from ⋮ on. The names have the
     * room that is left beside both, and the seek bar is the long one.
     */
    private fun tightLine(w: Float, times: Float): Rows = Builder(w).run {
        val t = LINE_TOUCH
        val l = LINE_COVER + LINE_COVER_GAP
        val c = w - LINE_END
        put(Part.COVER, Box.square(0f, (LINE_H - LINE_COVER) / 2f, LINE_COVER))
        put(Part.BAR, Box(l + maxOf(LINE_BAR_IN, times + LINE_TIMES_GAP), LINE_BAR - BAR_TOUCH, c - lineReach(times), LINE_BAR + BAR_TOUCH))
        put(Part.ELAPSED, Box(l, LINE_BAR - 9f, l + times, LINE_BAR + 9f), sp = LINE_TIMES_SP)
        put(Part.REMAIN, Box(c - times / 2f, LINE_BAR - 9f, c + times / 2f, LINE_BAR + 9f), sp = LINE_TIMES_SP)
        for ((i, p) in listOf(Part.DEVICE, Part.PANEL, Part.QUEUE, Part.WORDS, Part.MORE, Part.ACTIONS).withIndex())
            put(p, Box.square(c - i * LINE_STEP - t / 2f, LINE_ROW - t / 2f, t), sp = LINE_GLYPH)
        for ((i, k) in listOf(Part.REPEAT to LINE_SIDE_DP, Part.NEXT to LINE_SKIP_DP, Part.PLAY to LINE_PLAY_DP, Part.PREV to LINE_SKIP_DP, Part.SHUFFLE to LINE_SIDE_DP).withIndex())
            put(k.first, Box.square(c - i * LINE_STEP - t / 2f, TIGHT_KEYS - t / 2f, t), sp = k.second)
        val r = c - 5f * LINE_STEP - t / 2f - LINE_TIMES_GAP
        put(Part.TITLE, Box(l, LINE_ROW - 14f, r, LINE_ROW + 14f), sp = LINE_TITLE)
        put(Part.ARTIST, Box(l, LINE_ARTIST - 9f, r, LINE_ARTIST + 9f), sp = LINE_ARTIST_SP)
        put(Part.QUALITY, Box(l, LINE_QUALITY - 9f, r, LINE_QUALITY + 9f), sp = LINE_QUALITY_SP)
        rows(LINE_H, 1f)
    }

    /**
     * The one row where there is width to spare ("태블릿 괜찮네, 사이즈랑 여백 좀 맞춰보고"), in two lines: the five buttons and the group at the right, and under them the seek
     * bar with its times beside it and the volume, both as thick. The five stand where [line] has them, the bar round their middle. The three lines beside the cover stand
     * round its middle, the quality level with the bars, and end before the time played.
     */
    private fun wideLine(w: Float, times: Float): Rows = Builder(w).run {
        val t = LINE_TOUCH
        val l = LINE_COVER + LINE_COVER_GAP
        val c = w - LINE_END
        put(Part.COVER, Box.square(0f, (LINE_H - LINE_COVER) / 2f, LINE_COVER))
        for ((i, p) in listOf(Part.DEVICE, Part.PANEL, Part.QUEUE, Part.WORDS, Part.MORE, Part.ACTIONS).withIndex())
            put(p, Box.square(c - i * LINE_STEP - t / 2f, WIDE_KEYS - t / 2f, t), sp = LINE_GLYPH)
        val loud = c - 4f * LINE_STEP - LINE_PLUS_INK
        put(Part.VOLUME, Box(loud, WIDE_BAR - BAR_TOUCH, c + LINE_SPEAKER / 2f, WIDE_BAR + BAR_TOUCH))
        val mid = (l + LINE_BAR_IN + c - LINE_REACH) / 2f
        val beside = times + LINE_TIMES_GAP
        val half = minOf(w * WIDE_SHARE / 2f, WIDE_MOST / 2f, loud - WIDE_APART - beside - mid)
        put(Part.BAR, Box(mid - half, WIDE_BAR - BAR_TOUCH, mid + half, WIDE_BAR + BAR_TOUCH))
        put(Part.ELAPSED, Box(mid - half - beside, WIDE_BAR - 9f, mid - half - LINE_TIMES_GAP, WIDE_BAR + 9f), sp = LINE_TIMES_SP)
        put(Part.REMAIN, Box(mid + half + LINE_TIMES_GAP, WIDE_BAR - 9f, mid + half + beside, WIDE_BAR + 9f), sp = LINE_TIMES_SP)
        for ((p, x, sp) in listOf(Triple(Part.SHUFFLE, -LINE_SKIP - t, LINE_SIDE_DP), Triple(Part.PREV, -LINE_SKIP, LINE_SKIP_DP), Triple(Part.PLAY, 0f, LINE_PLAY_DP), Triple(Part.NEXT, LINE_SKIP, LINE_SKIP_DP), Triple(Part.REPEAT, LINE_SKIP + t, LINE_SIDE_DP)))
            put(p, Box.square(mid + x - t / 2f, WIDE_KEYS - t / 2f, t), sp = sp)
        val r = mid - half - beside - WIDE_NAMES_GAP
        put(Part.TITLE, Box(l, LINE_ROW + WIDE_DOWN - 14f, r, LINE_ROW + WIDE_DOWN + 14f), sp = LINE_TITLE)
        put(Part.ARTIST, Box(l, LINE_ARTIST + WIDE_DOWN - 9f, r, LINE_ARTIST + WIDE_DOWN + 9f), sp = LINE_ARTIST_SP)
        put(Part.QUALITY, Box(l, LINE_QUALITY + WIDE_DOWN - 9f, r, LINE_QUALITY + WIDE_DOWN + 9f), sp = LINE_QUALITY_SP)
        rows(LINE_H, 1f)
    }

    /** From which width of the window on the row is [wideLine], dp: both folds' inner screens lie under it. Its seek bar's share of the row, where there is that much between the times and the volume (from about 1245dp on; at 1000 it is 270dp), and the longest it gets. */
    const val LINE_SHORT_FROM = 1000f
    /** And from which on there is room for the volume beside the five buttons: under it a foldable held upright, and a tablet's small windows ([PcView.ALWAYS]). */
    const val LINE_LONG_FROM = 822f
    /** The middle of the five buttons under that, from the row's top: a finger's room round them (they are drawn last, so it is theirs) ends over the seek bar and begins under what is drawn over them. */
    const val TIGHT_KEYS = 58f
    const val WIDE_SHARE = 0.42f
    const val WIDE_MOST = 640f
    /** The middles of its two lines, each with its own room for a finger, and how much lower than in [line] the names stand: round the cover's middle. */
    const val WIDE_KEYS = 37.5f
    const val WIDE_BAR = 77.5f
    const val WIDE_DOWN = 11.5f
    /** The least from the song's length to the volume, and from the names to the time played. */
    const val WIDE_APART = 40f
    const val WIDE_NAMES_GAP = 20f

    /** Of the one row: from the volume's end to the speaker's middle, how thick it is, how much over its box's middle it is drawn, and how much higher its names stand than on a music bar ([LINE_LIFT]). */
    fun volumeReach(f: Form): Float = if (f.line == Line.SHORT) LINE_REACH else lineReach(f.times)
    fun volumeThick(f: Form): Float = if (f.line == Line.SHORT) LINE_THICK else LINE_VOLUME_THICK
    fun volumeUp(f: Form): Float = if (f.line == Line.SHORT) 0f else LINE_VOLUME_UP
    fun lineLift(f: Form): Float = if (f.line == Line.SHORT) LINE_LIFT - WIDE_DOWN else LINE_LIFT

    /** From where both bars of the row end to the middle of what stands after them. */
    fun lineReach(times: Float): Float = maxOf(LINE_REACH, times / 2f + LINE_TIMES_GAP)

    /** The one row's height (95 until 26.1229.5), and from its top the middles of its lines: the title and the group at the right, the artist, the five buttons and the volume, the quality, the seek bar and the times. */
    const val LINE_H = 109f
    const val LINE_ROW = 24f
    const val LINE_ARTIST = 45f
    const val LINE_KEYS = 56f
    const val LINE_QUALITY = 66f
    const val LINE_BAR = 90f
    /** Its cover, as far from the row's top and foot as from the window's edge ([com.oneuibook.siren.next.ui.PlayBar.SIDE]), and from it to the letters. */
    const val LINE_COVER = 93f
    const val LINE_COVER_GAP = 13f
    /** From the row's right end to the one middle of the output, the speaker and the song's length. */
    const val LINE_END = 38f
    const val LINE_TOUCH = 48f
    /** From one button of the group at the right to the next, their glyphs, and from ＋'s middle to where its ink begins. */
    const val LINE_STEP = 49f
    const val LINE_GLYPH = 22f
    const val LINE_PLUS_INK = (7.5f + 1.1f) * LINE_GLYPH / 24f
    /** From ⏯ to ⏮ and ⏭; shuffle and repeat are [LINE_TOUCH] further. Their glyphs (36, 28 and 21 until 26.1229.5). */
    const val LINE_SKIP = 56f
    const val LINE_PLAY_DP = 46f
    const val LINE_SKIP_DP = 32f
    const val LINE_SIDE_DP = 22f
    /** How thick the seek bar and the volume are, the speaker after that, and how much lower than its line the volume's room for a finger is. */
    const val LINE_THICK = 14.5f
    const val LINE_VOLUME_THICK = 12f
    const val LINE_SPEAKER = 20f
    const val LINE_VOLUME_UP = 8f
    /** The least from the letters' left edge to the seek bar, from both bars' end to [LINE_END]'s middle, and between a time and the bar. */
    const val LINE_BAR_IN = 34f
    const val LINE_REACH = 20.5f
    const val LINE_TIMES_GAP = 7f
    /** A time's room for a song under ten minutes, and its letters. */
    const val LINE_TIMES = 27f
    const val LINE_TIMES_SP = 12f
    const val LINE_TITLE = 22f
    const val LINE_ARTIST_SP = 13f
    const val LINE_QUALITY_SP = 11.5f
    /** How much higher the names stand than on a music bar as high as the row, and how much further apart (a line's middle from its baseline: [folded]). */
    const val LINE_LIFT = LINE_H / 2f - 3f - 0.342f * LINE_TITLE - LINE_ROW
    const val LINE_APART_NAMES = LINE_ARTIST + 0.342f * LINE_ARTIST_SP - (LINE_H / 2f - LINE_LIFT) - 13.5f

    const val FOLD_H = 53.7f
    /** Old FoldBar: the remaining time's room on the artist's line, and ⏯'s glyph (21dp paused, 22 playing). */
    const val FOLD_TIME_W = 58f
    const val FOLD_PLAY_DP = 21.5f * TRANSPORT_UP

    fun height(sheet: Float, form: Form = Form(), compact: Float = 0f, narrow: Float = 0f): Float = lerp(lerp(form.h, compactH(narrow), compact), MINI_H, sheet)

    /**
     * The small plateau's height (the tablet's lyrics page and panes): the raised block from its face down, scaled by
     * [COMPACT_SCALE]. (2.9.5, user 12-14 "이 레이아웃을 사이즈에 맞춰서" with the phone's raised block. Was 2.9.2: the raised
     * block with a larger title and buttons, 115dp; 2.0.0 b68: the card's lower part)
     */
    val COMPACT_H: Float get() = (MINI_H - MINI_FACE) * COMPACT_SCALE
    /** The same in the tablet's narrow column ([narrowForm]): the phone's block at its own size. */
    val NARROW_H: Float get() = MINI_H - MINI_FACE
    /** The small plateau's height on its way from one pane to two ([narrow] 0..1). */
    fun compactH(narrow: Float): Float = lerp(COMPACT_H, NARROW_H, narrow.coerceIn(0f, 1f))
    /**
     * The small plateau against the phone's raised block: the tablet's card one pane open (544dp) over the phone's block
     * (395dp: 411 less the plateau's 8dp sides). Not in the 1:1:1's narrow column, a phone wide: [narrowForm].
     */
    const val COMPACT_SCALE = 1.375f

    /** Old MINI_PLATE_TOP_DP: the small plateau's top above its bar's line. */
    const val MINI_PLATE_TOP = 24f

    /**
     * Half the ＋ glyph's ink (its strokes span 15 of its 24dp, Glyphs PLUS) at the card's [ACTION_DP]. 3.6.0 (user 12-20
     * "플러스 버튼 정렬 안맞는거 아니여?"): ＋'s ink ends on the content's right line, where the bar, the remaining time
     * and the output end; it was placed by its touch box and stood 7.5–8.5dp inside that line.
     */
    const val PLUS_INK_HALF = 7.5f * ACTION_DP / 24f

    /** ＋'s box's distance from the card's right edge so its ink ends [contentIn] dp in (a part may stand past the edge). */
    fun plusRight(contentIn: Float, box: Float): Float = contentIn + PLUS_INK_HALF - box / 2f

    /**
     * With the card's face off, its rows' content line inside the card (3.6.0, user 12-20 "플래토 끄면 좌우폭 더 넓게
     * 써도 되지 않나"): 8dp, the card itself standing [Layout.FLOAT] in, so 16dp from the pane's edge as the pages' rows.
     */
    const val BARE_SIDE = 8f

    /**
     * [r] with its content line (the bar's ends, the title's start: 16–24dp in, by card) moved out to [BARE_SIDE] by [k]
     * (1: the face off): the bar, the times, the title and artist rows reach as far; the transport spreads (each button
     * keeps its size, its middle moved as the line); ＋ and the queue button move with the line's right end, ＋'s ink
     * still ending on it, and the title still ends before them. One plateau: only its inner margin changes.
     */
    fun widen(r: Rows, w: Float, k: Float): Rows {
        val bar = r[Part.BAR].box
        val l0 = bar.l
        val r0 = bar.r
        if (k <= 0.001f || r0 - l0 < 1f || (l0 <= BARE_SIDE && r0 >= w - BARE_SIDE)) return r
        val l1 = l0 + (minOf(l0, BARE_SIDE) - l0) * k
        val r1 = r0 + (maxOf(r0, w - BARE_SIDE) - r0) * k
        val s = (r1 - l1) / (r0 - l0)
        val dx = r1 - r0
        fun x(v: Float) = l1 + (v - l0) * s
        val m = r.items.mapValues { (p, it) ->
            val b = it.box
            val nb = when (p) {
                Part.ACTIONS, Part.QUEUE -> b.offset(dx, 0f)
                Part.TITLE, Part.ARTIST -> Box(x(b.l), b.t, b.r + dx, b.b)
                Part.SHUFFLE, Part.PREV, Part.PLAY, Part.NEXT, Part.REPEAT -> b.offset(x(b.cx) - b.cx, 0f)
                else -> Box(x(b.l), b.t, x(b.r), b.b)
            }
            it.copy(box = nb)
        }
        return r.copy(items = m)
    }

    /** The full card's bar line from its top, for [f]. */
    private fun barLine(f: Form): Float = classic(320f, f)[Part.BAR].box.cy

    /** A part going away is gone in the first [FADE] of the movement, one coming in shows in the last [FADE]. */
    const val FADE = 0.4f

    private fun mix(a: Rows, b: Rows, k: Float): Rows = if (k <= 0f) a else if (k >= 1f) b else Rows(
        a.items.mapValues { (p, x) -> val y = b[p]; Item(lerp(x.box, y.box, k), fade(x.alpha, y.alpha, k), lerp(x.sp, y.sp, k), if (k < 0.5f) x.textSp else y.textSp) },
        lerp(a.height, b.height, k), lerp(a.wave, b.wave, k), lerp(a.face, b.face, k),
    )

    /**
     * [mix] of the full card [a] and the small one [b]: a button that stands on another row there does not go across the bar and
     * the times to it (12-27, R4: "never both readable on top of each other"). It goes out where [a] has it, by the card's foot,
     * and comes in where [b] has it, on the title's row.
     */
    private fun cross(a: Rows, b: Rows, k: Float): Rows {
        val m = mix(a, b, k)
        if (k <= 0f || k >= 1f) return m
        return m.copy(items = m.items.mapValues { (p, at) ->
            val x = a[p]; val y = b[p]
            if (p !in KEYS || kotlin.math.abs(x.box.cy - y.box.cy) < x.box.h / 2f) at
            else if (k < 0.5f) x.copy(box = x.box.offset(0f, m.height - a.height), alpha = fade(x.alpha, 0f, k))
            else y.copy(alpha = fade(0f, y.alpha, k))
        })
    }
    private val KEYS = setOf(Part.SHUFFLE, Part.PREV, Part.PLAY, Part.NEXT, Part.REPEAT)

    private fun fade(from: Float, to: Float, k: Float): Float = when {
        to < from -> lerp(from, to, (k / FADE).coerceAtMost(1f))
        to > from -> lerp(from, to, ((k - (1f - FADE)) / FADE).coerceAtLeast(0f))
        else -> from
    }

    private class Builder(val w: Float) {
        val m = LinkedHashMap<Part, Item>()
        fun put(p: Part, b: Box, alpha: Float = 1f, sp: Float = defaultSp(p, b)) { m[p] = Item(b, alpha, sp) }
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

        fun bar(y: Float, alpha: Float = 1f, l: Float = PAD) = put(Part.BAR, Box(l, y - BAR_TOUCH, w - l, y + BAR_TOUCH), alpha)
        /** 3.6.4: the volume bar's line at [y], [l] in from either side (its touch band [BAR_TOUCH] each way). */
        fun volume(y: Float, l: Float) = put(Part.VOLUME, Box(l, y - BAR_TOUCH, w - l, y + BAR_TOUCH))

        /** ＋ alone (old plateau: ♡ and ⋮ are elsewhere, user 12-02), a [size] box at the top right, centred at [cy]. */
        fun actions(cy: Float, size: Float, alpha: Float = 1f, right: Float = ACTIONS_IN) =
            put(Part.ACTIONS, Box(w - right - size, cy - size / 2, w - right, cy + size / 2), alpha)

        fun titleRight(size: Float) = w - ACTIONS_IN - size - 4f

        fun times(cy: Float, alpha: Float, qualityAlpha: Float, quality: Box? = null) {
            val h = 20f
            val t = cy - h / 2
            put(Part.ELAPSED, Box(PAD, t, PAD + 64f, t + h), alpha)
            put(Part.REMAIN, Box(w - PAD - 64f, t, w - PAD, t + h), alpha)
            put(Part.QUALITY, quality ?: Box(PAD + 64f, t, w - PAD - 64f, t + h), qualityAlpha)
        }

        /** The old card's times: 12sp in 16dp rows [inset] from the sides, the quality badge (22dp) between them (U1 3.3). */
        fun times(cy: Float, inset: Float, alpha: Float, qualityAlpha: Float) {
            put(Part.ELAPSED, Box(inset, cy - 8f, inset + 52.2f, cy + 8f), alpha, sp = 12f)
            put(Part.REMAIN, Box(w - inset - 52.2f, cy - 8f, w - inset, cy + 8f), alpha, sp = 12f)
            put(Part.QUALITY, Box(inset + 58f, cy - 11f, w - inset - 58f, cy + 11f), qualityAlpha, sp = 12f)
        }

        fun rows(h: Float, wave: Float, face: Float = 0f): Rows {
            // (§1: a form without the queue button has it hidden left of ＋, so every form names every part)
            if (Part.QUEUE !in m) m[Part.ACTIONS]?.let { a -> hidden(Part.QUEUE, a.box.offset(-a.box.h, 0f)) }
            // (a form without the quality after the artist's name has it hidden on the artist's row)
            if (Part.QUALITY_NAME !in m) m[Part.ARTIST]?.let { a -> put(Part.QUALITY_NAME, a.box, 0f, sp = a.box.h * LABEL_SP) }
            // (3.6.4: a form without the volume bar has it hidden at its foot, the bar's width)
            if (Part.VOLUME !in m) m[Part.BAR]?.let { b -> hidden(Part.VOLUME, Box(b.box.l, h - 2f * BAR_TOUCH, b.box.r, h)) }
            // (the one row's own parts, hidden where they would come from)
            if (Part.COVER !in m) hidden(Part.COVER, Box.square(PAD, h / 2 - 22f, 44f))
            if (Part.MORE !in m) m[Part.ACTIONS]?.let { a -> hidden(Part.MORE, a.box) }
            if (Part.WORDS !in m) m[Part.QUEUE]?.let { q -> hidden(Part.WORDS, q.box) }
            if (Part.PANEL !in m) m[Part.QUEUE]?.let { q -> hidden(Part.PANEL, q.box) }
            return Rows(m, h, wave, face)
        }

        /**
         * §1, the strip off: the queue button a box the size of ＋'s left of it, and the output on the artist's line
         * ([artist]'s top and foot) from [DEVICE_FROM] of the row to [right], where the remaining time ends.
         */
        fun bare(f: Form, artist: Box, right: Float, sp: Float = DEVICE_SP) {
            val a = m.getValue(Part.ACTIONS)
            if (f.bare) put(Part.QUEUE, a.box.offset(-a.box.h, 0f), sp = ACTION_DP) else hidden(Part.QUEUE, a.box.offset(-a.box.h, 0f))
            val dev = Box(artist.l + (right - artist.l) * DEVICE_FROM, artist.t, right, artist.b)
            if (f.bare) put(Part.DEVICE, dev, sp = sp) else hidden(Part.DEVICE, dev)
        }
    }

    /**
     * The full card as the old app laid it out (layoutBleed / layoutWide, values from its own layout dump, test resources
     * ref_layout.tsv; PlateauRowsTest checks them):
     *  - phone-shaped panes ([Classic.Form.BLEED], [Classic.Form.BLEED_SIDE]): title 24sp 20dp down (11 beside the
     *    pages), artist 16.5sp, ＋ 48dp at the right; the bar 72dp under the title's top; the times 12sp under it with the
     *    quality between them; shuffle · ⏮ · ⏯ · ⏭ · repeat (44 · 72 · 88 · 72 · 44, the cover screen 64 / 80, beside the
     *    pages 72 / 72), ⏮ ⏭ spaced from ⏯ by min(108, a quarter of the pane), never into shuffle / repeat;
     *  - wide panes ([Classic.Form.TWO_COL], [Classic.Form.PHONE_SIDE], [Classic.Form.V4] at 0.92): title 22sp 18dp down
     *    (13 on v4), ＋ 38dp, the bar 86dp under the title (76 phone on its side, 72 v4), the buttons 40 · 54 · 66 evenly
     *    stepped about the middle.
     */
    /**
     * ⏯ and ⏮ ⏭ on a phone-shaped card [w] wide (old measureBleed / layoutBleed: play 88 (cover screen 80), prev / next
     * 72 (64); a narrow pane takes them in so they keep 8dp beside shuffle / repeat and beside play: play down to 78 (72),
     * prev / next down to 48; diff item 11). Beside the pages the same sizes, and play's box comes in to clear the times
     * row above it (old `clear`: twice the way from the times' foot less 4dp to the row's middle, 72dp there; the glyph
     * keeps its size). Ally QA 12-06, 폴드 울트라 unfolded: prev / next were 72dp where the old pane has 48.
     */
    private fun bleedSizes(w: Float, f: Form, ctrl: Float = bleedCtrl(f)): Pair<Float, Float> {
        val W = w + 2f * Layout.FLOAT
        var play = maxOf(if (f.cover) 72f else 78f, minOf(if (f.cover) 80f else 88f, 2f * (W / 2f - 24f - 112f)))
        val skip = maxOf(48f, minOf(if (f.cover) 64f else 72f, W / 2f - 24f - 64f - play / 2f))
        val clear = 2f * (ctrl - (BLEED_TIMES + 8f - 4f))
        if (play > clear && clear >= PLAY_DP + 12f) play = clear
        return play to skip
    }

    /** The transport's middle under the bar's top on a phone-shaped card (old ctrlY − seekY). */
    private fun bleedCtrl(f: Form) = (if (f.kind == Classic.Form.BLEED_SIDE) 75f else if (f.cover) 90f else Classic.BLEED_TIMES_UP + 28f) +
        (if (f.spread) Classic.BARE_CTRL_GAP else 0f)

    /** The times' middle under the bar's top there (16dp high). */
    private const val BLEED_TIMES = 35f

    private fun classic(w: Float, f: Form): Rows = if (f.kind == Classic.Form.LINE) (when (f.line) { Line.TIGHT -> tightLine(w, f.times); Line.LONG -> line(w, f.times); Line.SHORT -> wideLine(w, f.times) }) else Builder(w).run {
        val k = f.kind
        if (k == Classic.Form.BLEED || k == Classic.Form.BLEED_SIDE) {
            val side = k == Classic.Form.BLEED_SIDE
            val title = Classic.bleedPad(side)
            // (3.6.0: 47dp, so the box whose ink ends on the bar's line (16dp in) stays inside the card; was 48)
            val plus = 47f
            val plusCy = title + 16.7f
            val plusR = plusRight(16f, plus)
            actions(plusCy, plus, right = plusR)
            // (§1, the strip off: the title's row gives the queue button its box left of ＋)
            val tr = w - plusR - plus - 4.2f - (if (f.bare) plus else 0f)
            put(Part.TITLE, Box(16f, title, tr, title + 33.9f), sp = 24f)
            put(Part.ARTIST, Box(16f, title + 33.9f, tr, title + 59.8f), sp = 16.5f)
            bare(f, Box(16f, title + 33.9f, w - 16f, title + 59.8f), w - 16f)
            // (the bar 72dp under the title's top, as 0.20.0; user 12-12 "재생바와 아티스트 사이 간격 복구")
            // (3.6.2: the face off, Classic.BARE_TITLE_GAP more)
            val seek = title + 72f + (if (f.spread) Classic.BARE_TITLE_GAP else 0f)
            // (the old bar's line runs near its view's foot, h − 7dp, the view starting 12dp above seekY: seekY + 14.1;
            // b30 compare: Next's line was 14dp too high)
            bar(seek + BLEED_LINE, l = 16f)
            times(seek + BLEED_TIMES, 16f, 1f, 1f)
            val ctrl = seek + bleedCtrl(f)
            val W = w + 2f * Layout.FLOAT
            val (play, p) = bleedSizes(w, f)
            val sideB = 44.2f
            val maxGap = W / 2f - p / 2f - 24f - sideB - 8f
            val minGap = (p + play) / 2f + 8f
            val gap = maxOf(minGap, minOf(minOf(108f, W / 4f), maxGap))
            val cx = w / 2f
            put(Part.SHUFFLE, Box.square(8f, ctrl - sideB / 2, sideB))
            put(Part.PREV, Box.square(cx - gap - p / 2, ctrl - p / 2, p))
            put(Part.PLAY, Box.square(cx - play / 2, ctrl - play / 2, play), sp = if (f.cover) PLAY_COVER_DP else PLAY_DP)
            put(Part.NEXT, Box.square(cx + gap - p / 2, ctrl - p / 2, p))
            put(Part.REPEAT, Box.square(w - 8f - sideB, ctrl - sideB / 2, sideB))
            // (3.6.4: the volume bar, its line VOL_AT under the transport's middle, the seek bar's ends)
            if (f.volume) volume(ctrl + Classic.bleedFoot(side) + VOL_IN, 16f)
            return@run rows(f.h, 1f)
        }
        if (k == Classic.Form.STAGE) {
            // (old layoutWide stage 3: title 14 down at 16sp, artist 24 under it at 14sp, ＋ 38 at 8 from the right, the
            // bar at 90 (12 in), times 22 under it, the transport at 166, steps as the old card: (seek width − prev) / 4,
            // never under (prev + play) / 2 + 4 nor over 84)
            val ci = 12f
            val plusR = plusRight(ci, 38f)
            actions(6.8f + 19f, 38f, right = plusR)
            val tr = w - plusR - 38f - 12.6f - (if (f.bare) 38f else 0f)
            put(Part.TITLE, Box(ci, 14f, tr, 38f), sp = 16f)
            put(Part.ARTIST, Box(ci, 38f, tr, 58f), sp = 14f)
            bare(f, Box(ci, 38f, w - ci, 58f), w - ci, 12f)
            val seek = 90f
            bar(seek + WIDE_LINE, l = ci)
            times(seek + 22f, ci, 1f, 1f)
            val ctrl = 166f
            val sideB = 40f; val prevB = 54.1f; val playB = 65.9f
            val minStep = (prevB + playB) / 2f + 4f
            val step = minOf(maxOf(84f, minStep), maxOf(minStep, (w - 2f * ci - prevB) / 4f))
            val cx = w / 2f
            put(Part.SHUFFLE, Box.square(cx - 2 * step - sideB / 2, ctrl - sideB / 2, sideB))
            put(Part.PREV, Box.square(cx - step - prevB / 2, ctrl - prevB / 2, prevB))
            put(Part.PLAY, Box.square(cx - playB / 2, ctrl - playB / 2, playB), sp = PLAY_WIDE_DP)
            put(Part.NEXT, Box.square(cx + step - prevB / 2, ctrl - prevB / 2, prevB))
            put(Part.REPEAT, Box.square(cx + 2 * step - sideB / 2, ctrl - sideB / 2, sideB))
            return@run rows(f.h, 1f)
        }
        val v4 = k == Classic.Form.V4
        val sc = if (v4) Classic.V4_SCALE else 1f
        val title = if (v4) 13.4f else 18f
        val plus = 38f * sc
        // (one card wherever it stands: 24dp inside, ＋ 20 from the right. The old card under its cover on two columns was
        // 12 and 8, ref_layout *_lyrics; b42, user "이동하면서 내부 요소 정렬도 바뀜")
        val ci = 24f
        val pr = 20f
        val plusR = plusRight(ci, plus)
        actions(title + (if (v4) 12.9f else 15f), plus, right = plusR)
        // (the title's end follows ＋ by as much as ＋ moved from its old place, pr + 38 (1 − sc) from the right)
        val tr = w - pr - 38f - 11.8f - (if (f.bare) plus else 0f) + (pr + 38f * (1f - sc) - plusR)
        put(Part.TITLE, Box(ci, title, tr, title + 30.1f), sp = 22f * sc)
        put(Part.ARTIST, Box(ci, title + 32f, tr, title + 56f), sp = 16.5f * sc)
        bare(f, Box(ci, title + 32f, w - ci, title + 56f), w - ci, DEVICE_SP * sc)
        val seek = title + (if (v4) 72f else if (k == Classic.Form.PHONE_SIDE) 76f else 86f)
        bar(seek + WIDE_LINE, l = ci)
        times(seek + 22f, ci, 1f, 1f)
        // (0.0.7 feedback 15, "커버 가로에서 음질표기 좀 너무 붙네": on a phone-sized window on its side the transport stood
        // so high its glyphs met the times and quality row; it stands PHONE_SIDE_ROOM lower, the card as much taller)
        val ctrl = seek + (if (v4) 68f else 82f - f.cut - (if (k == Classic.Form.PHONE_SIDE) 6f - PHONE_SIDE_ROOM else 0f))
        val sideB = 40f * sc
        val prevB = 54.1f * sc
        val playB = 65.9f * sc
        val minStep = maxOf(36f, (prevB + playB) / 2f + 2f)
        val step = minOf(maxOf(84f, minStep), maxOf(minStep, (w - 2f * ci - prevB) / 4f))
        val cx = w / 2f
        put(Part.SHUFFLE, Box.square(cx - 2 * step - sideB / 2, ctrl - sideB / 2, sideB))
        put(Part.PREV, Box.square(cx - step - prevB / 2, ctrl - prevB / 2, prevB))
        put(Part.PLAY, Box.square(cx - playB / 2, ctrl - playB / 2, playB), sp = PLAY_WIDE_DP)
        put(Part.NEXT, Box.square(cx + step - prevB / 2, ctrl - prevB / 2, prevB))
        put(Part.REPEAT, Box.square(cx + 2 * step - sideB / 2, ctrl - sideB / 2, sideB))
        // (3.6.4: the volume bar under the transport, as wide as the seek bar; the card's old foot under the transport was 40 (v4) / 44)
        if (f.volume) volume(ctrl + (if (v4) 40f else 44f) + VOL_IN, ci)
        rows(f.h, 1f)
    }

    /**
     * The old bar's line below seekY: its Seek view's line is 7dp over the view's foot; the full-bleed card puts the view
     * 12dp above seekY (33.1dp tall), the wide card its foot 10dp under seekY.
     */
    const val BLEED_LINE = 14.1f
    /**
     * The phone-on-its-side card's room between the times row and the transport, over 0.20.0's (0.0.7 feedback 15); 4dp
     * more with ⏯'s bigger glyph (b68 item 29), so its top stays 2dp under the times there.
     */
    const val PHONE_SIDE_ROOM = 12f
    const val WIDE_LINE = 3f

    /** A text part's size from its row's height (the compact and raised forms; the full card names its sizes). */
    private fun defaultSp(p: Part, b: Box): Float = when (p) {
        Part.TITLE -> b.h * TITLE_SP
        Part.ARTIST -> b.h * ARTIST_SP
        Part.ELAPSED, Part.REMAIN, Part.QUALITY, Part.QUALITY_NAME, Part.DEVICE -> b.h * LABEL_SP
        Part.PLAY -> PLAY_DP
        Part.PREV, Part.NEXT -> SKIP_DP
        Part.SHUFFLE, Part.REPEAT -> SIDE_DP
        Part.ACTIONS, Part.QUEUE -> ACTION_DP
        else -> 0f
    }

    /**
     * The small plateau (the video over the whole window; the tablet's lyrics page and panes in a window too small for the
     * whole card, 12-28): the phone's raised block ([raised], its face at the top, no
     * lyric line over it) laid out [w] / [COMPACT_SCALE] wide and scaled whole, sizes too, by [COMPACT_SCALE] (2.9.5, user 12-14 "이 레이아웃을
     * 사이즈에 맞춰서" with a picture of the phone's raised block: title, artist with the source and quality, ⏮ ⏯ ⏭ at the
     * right, the bar at the foot; earlier "태블릿 축소 플래토 정보 표시 잘못됨. 제목, 아티스트 보여줘야지 재생 기기는 중복중임").
     * Was 2.9.2: the raised block at the full width with only its title and buttons larger; 2.0.0 b68: the card's lower
     * part, the quality and the output on one row over the five buttons.
     */
    private fun compactForm(w: Float, f: Form = Form()): Rows {
        val k = COMPACT_SCALE
        val base = raised(w / k, f, faceTop = true, skips = true)
        fun big(b: Box): Box = Box(b.l * k, b.t * k, b.r * k, b.b * k)
        // (the glyph sizes of the parts it hides stay as they are: shuffle / repeat come and go at their own size)
        return Rows(base.items.mapValues { (_, x) -> Item(big(x.box), x.alpha, if (x.alpha > 0f) x.sp * k else x.sp) },
            base.height * k, base.wave, base.face * k)
    }

    /**
     * (12-28: only in a window too small for the whole card, [Classic.columnCardFits].)
     * The small plateau in the tablet's 1:1:1, whose column is about a phone wide: the phone's raised block itself, ＋ and
     * ⏯ alone and the title at its own size (user 12-23 on the Tab S10+ "이거 이전곡 다음곡 빼고 플러스 라님? 제목 너무 큼":
     * [compactForm]'s ⏮ ⏯ ⏭ took half the row and the larger title had to scroll). A swipe on the cover changes the song.
     */
    private fun narrowForm(w: Float, f: Form): Rows = raised(w, f, faceTop = true, skips = false)

    /**
     * The raised block (sheet up), as the old phone's (user 12-05 screenshot, "이거에 배경만 넣어"), now on the plateau's
     * background, the live lyric line standing over it (the preview itself, not a part of the plateau); title /
     * artist at 0.8 of their size on the left of one row, a small ⏮ ⏯ ⏭ (0.62 of their size) at its right; the flat progress bar; the times under it with the quality
     * between them (user 12-05). Shuffle, repeat, ＋ ♡ ⋮ and the output fade where they go.
     */
    private fun mini(w: Float, f: Form): Rows = raised(w, f, faceTop = false, skips = false)

    /**
     * The raised block's rows; [faceTop]: the small plateau's, its face at the top (no lyric line over it); [skips]: ⏮ ⏯ ⏭
     * ([compactForm]), else ⏯ and ＋.
     */
    private fun raised(w: Float, f: Form, faceTop: Boolean, skips: Boolean): Rows = Builder(w).run {
        // (old layoutMini under `top`: the line's pill ends 50dp down, the row's middle at 82, the bar's line 38 under it,
        // the times 14 under the line, the sheet at 156; the block starts MINI_TOP under `top`. Ally QA 12-06: the block's
        // content sat 8.5dp lower than the old one)
        val up = if (faceTop) MINI_FACE else 0f
        val titleH = MINI_TITLE_H
        val tScale = MINI_TRANSPORT_SCALE
        val row = MINI_ROW - up
        // (b83 item 1, user 12-12 "제목 텍스트 좀 키워주기" / "시간 없애고 음질은 아티스트 옆으로": the title at the full
        // card's 34dp row (was 0.8 of it), the artist's 21dp row under it, the two centred on the buttons' row; no times
        // row; the quality right after the artist's name on its row (Plateau draws it there, dimmer, shortened first);
        // the bar's line 130dp down, 14 over the block's foot. Was: 0.8, the times and the quality 14dp under the bar)
        val half = (titleH + MINI_ARTIST_H) / 2
        val (playFull, skipFull) = bleedSizes(w, f, if (f.kind == Classic.Form.BLEED_SIDE) 75f else if (f.cover) 90f else 94f)
        val play = (if (f.cover) 64f else 68f) * tScale
        val ts = play / playFull
        // (3.6.1, user 12-20 "올린 플레이어에서 플러스, 재생 버튼만 나오게": the raised block holds ＋ and ⏯ alone, ＋'s ink
        // ending on the bar's right end, ⏯ one transport step (44dp) left of it; the title's room ends 8dp before ⏯. The
        // small plateau ([skips]) keeps ⏮ ⏯ ⏭ and no ＋, the title's room ending at their 3 × 44dp)
        val plusR = plusRight(PAD, MINI_PLUS)
        val playCx = if (skips) w - 82f else w - plusR - MINI_PLUS / 2 - 44f
        val right = if (skips) minOf(w - PAD - 3 * 44f, PAD + (w - 76f) * MINI_TITLE_SCALE)
            else minOf(playCx - play / 2 - 8f, PAD + (w - 76f) * MINI_TITLE_SCALE)
        put(Part.TITLE, Box(PAD, row - half, right, row - half + titleH))
        val artist = Box(PAD, row - half + titleH, right, row + half)
        put(Part.ARTIST, artist)
        put(Part.QUALITY_NAME, artist, sp = artist.h * LABEL_SP)
        if (skips) actions(row, 40f, 0f) else actions(row, MINI_PLUS, right = plusR)
        val line = MINI_LINE - up
        bar(line)
        hidden(Part.ELAPSED, Box(PAD, line + 4f, PAD + 64f, line + 24f))
        // (the quality's own row is not in the raised block: hidden where the times are, as they are)
        put(Part.QUALITY, Box(PAD + 64f, line + 4f, w - PAD - 64f, line + 24f), 0f, sp = 20f * LABEL_SP)
        hidden(Part.REMAIN, Box(w - PAD - 64f, line + 4f, w - PAD, line + 24f))
        hidden(Part.DEVICE, Box(w / 2, line + 4f, w - PAD, line + 24f))
        fun at(p: Part, cx: Float, size: Float, glyph: Float) = put(p, Box.square(cx - size / 2, row - size / 2, size), sp = glyph)
        // (old: ⏯ comes to 68dp × 0.62 (the cover screen 64), ⏮ ⏭ shrink by the same share of their own size, the
        // glyphs with their buttons)
        // (the old card's own sizes, its transport 94dp under the bar: the raised block is the old block whatever the
        // full card's rows are now)
        at(Part.PLAY, playCx, play, (if (f.cover) PLAY_COVER_DP else PLAY_DP) * ts)
        val skip = skipFull * ts
        if (skips) {
            at(Part.NEXT, w - 38f, skip, SKIP_DP * ts)
            at(Part.PREV, w - 126f, skip, SKIP_DP * ts)
        } else {
            // (⏮ ⏭ fade out one step either side of ⏯, under ＋ and the title's end)
            put(Part.NEXT, Box.square(playCx + 44f - skip / 2, row - skip / 2, skip), 0f, SKIP_DP * ts)
            put(Part.PREV, Box.square(playCx - 44f - skip / 2, row - skip / 2, skip), 0f, SKIP_DP * ts)
        }
        hidden(Part.SHUFFLE, Box.square(PAD + 4f, row - 24f, 48f))
        hidden(Part.REPEAT, Box.square(w - PAD - 52f, row - 24f, 48f))
        // (b32, user "곡 정보, 다음재생 띄울때 가사를 플래토 안에 놓지 말것(.20.0 참조)": the background from the title's row
        // to the times, the lyric line above it on its own, as the old block's line stood on the cover)
        rows(MINI_H - up, 0f, MINI_FACE - up)
    }

    /** b83 item 1: the gap after the artist's name and the least room the quality is drawn in (dp). */
    const val QUALITY_GAP = 8f
    const val QUALITY_MIN = 36f
    /**
     * On a remote (user 12-23 "리모컨인건 구분 가능해야해") a long artist's name leaves the quality this much of its row (at
     * most [QUALITY_REMOTE_SHARE] of it): its remote mark and a word always show.
     */
    const val QUALITY_REMOTE = 64f
    const val QUALITY_REMOTE_SHARE = 0.4f

    /** The raised block's own top line (old layoutMini's `top`), over its box by this much. */
    const val MINI_TOP = 4f
    /**
     * The sheet's head (the strip) stands this share of the pane down (docs/CIDER_MOTION_PLAN.md 4, user's card 12-23
     * "Cider처럼, Siren 줄 그대로": the sheet covers the lower two thirds), and never less than [SHEET_TOP] under the status
     * bar, so the block always has its room over it (old sheetTop, where it always was).
     */
    const val SHEET_SHARE = 0.32f
    const val SHEET_TOP = 156f
    /** The row's middle in the raised block (old cRowCy = top + 82). */
    const val MINI_ROW = 82f - MINI_TOP
    /**
     * The raised block's background starts 53dp under the status bar (old: 3dp under the lyric line's pill, which ended
     * 50dp down, cLineTop + 42); the line's own box ends [MINI_LINE_GAP] over it (b42, user "가사랑 플래토 너무 붙어있음").
     */
    const val MINI_FACE = 53f - MINI_TOP
    const val MINI_LINE_GAP = 12f
    /** Where the lyric line's foot stands in the raised block: the line is the preview itself, come up with it (PlayerLayout.preview). */
    const val MINI_LYRIC = MINI_FACE - MINI_LINE_GAP
    /** b83 item 1: the title at the full card's size in the raised block (was 0.8). */
    const val MINI_TITLE_SCALE = 1f
    const val MINI_TITLE_H = 34f
    const val MINI_ARTIST_H = 21f
    /** b83 item 1: the raised block's bar line (its times row is gone). */
    const val MINI_LINE = 130f
    const val MINI_TRANSPORT_SCALE = 0.62f
    /** 3.6.1: ＋'s box in the raised block, on the row of ⏯. */
    const val MINI_PLUS = 40f
}
