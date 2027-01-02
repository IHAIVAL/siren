package com.oneuibook.siren.next.layout

import com.oneuibook.siren.next.settings.LyricsPrefs
import com.oneuibook.siren.next.state.Progress

/**
 * Layout = f(window, page, progress values) (docs/APP_REWRITE.md §2.2). Every element's place comes from here; the UI
 * animates only the [Progress] values and draws what this returns. One function, no per-element animators.
 *
 * Elements (dp, window coordinates):
 *  - [pages]: the browse pages (null when the player covers them). They never move while the player expands (§3.5).
 *  - [pane]: the player's area. [band] / [handle]: the boundary beside the pages on split windows.
 *  - [cover]: the original cover, always whole. [sheet]: the cover-plus-four-mirrors canvas (§3.2), the cover scaled up
 *    by a fixed factor around it, so cover and mirror move and resize as one unit.
 *  - [plateau]: the plateau, one form on every page (b67: the lyrics page's compact one is gone), shown by
 *    [plateauAlpha] (the one-column lyrics page's controls float over the lines and leave: Progress.controls).
 *  - [preview]: the lyrics preview over the plateau (zero height: no room); [lyrics]: the lyrics page, shown by
 *    [lyricsAlpha]; [chips]: queue · Aa · Sing row, shown with the lyrics.
 *  - [mini]: the block raised over the sheet's head while the queue / info [sheetPanel] is up (with the plateau background, user
 *    12-05), shown by Progress.sheet.
 *  Every element always has a box, so moving between any two states never jumps.
 *  - [pane2]: the tablet's full window on its side: the second pane beside the first (lyrics, queue, song info).
 *  - [header]: the lyrics page's title row beside the cover's thumbnail (title, artist, ＋; the one ⋮ comes down beside it), shown by [headerAlpha];
 *    [chipsAlpha] shows [chips]; [coverAlpha] the cover.
 *  - [ghosts]: copies that fade in place while the player expands with the lyrics open (§3.5: the header cover and
 *    title fade where they are, queue · Aa · Sing fade out at the bottom and in at the top), never flying across.
 */
data class PlayerLayout(
    val kind: WindowKind,
    val pages: Box?,
    val pane: Box,
    val band: Box?,
    val handle: Box?,
    /**
     * The grip's opacity: below 1 while the player grows out of the music bar, it comes with the band as that opens
     * ([Layout.bandOpen]). The band itself is black at any width.
     */
    val bandAlpha: Float = 1f,
    /**
     * The corners the two panes turn to the band (3.8.0, user 12-22 "가운데 분할선이 걍 직선이네. 라운딩이 없어"): the band
     * opens at its head and foot into this radius (dp, [Layout.bandR]), whole beside the pages: the player's, whose own corners
     * are that round as it grows, turns black behind them [bandCorner] strong; the pages', [bandRL], gets round with the gap.
     */
    val bandR: Float = 0f,
    val bandCorner: Float = 1f,
    val bandRL: Float = bandR,
    /** The player's corners away from the band, dp, as strong as those ([bandCorner]): where the ground goes all round it ([Cards.on]); else 0. */
    val cardR: Float = 0f,
    /** The grip takes no touch until the player is open (it is only drawn on its way in). */
    val handleTouch: Boolean = true,
    val cover: Box,
    val sheet: Box,
    val plateau: Box,
    /** The plateau's opacity: below 1 only on the one-column lyrics page while its controls leave (Progress.controls). */
    val plateauAlpha: Float = 1f,
    /**
     * [preview] is the one-line lyric pill instead of the preview (b83 item 1, user 12-12 "그건 괜찮고"): a phone on its
     * side, where the full card leaves no room for the preview; the raised block's line, a tap opening the lyrics.
     */
    val previewPill: Boolean = false,
    /** 1: the card folded to one row beside the strip (old two-column lyrics on a phone on its side: title, artist, time, ⏯). */
    val plateauFold: Float = 0f,
    /**
     * 1: the small plateau ([PlateauRows.COMPACT_H]): the video over the whole window ([VideoPlace.big]), and the tablet's
     * lyrics page and panes in a window too low or too narrow for the whole card ([Classic.columnCardFits]; user 12-28
     * "축소판 이제 필요없지 않아?": in every one until then, 2.0.0 b68 item 22,
     * "축소 플래토 꺼내쓰자": the cover keeps its column's whole width, the card under it is the smaller one instead; 2.9.2:
     * the raised block's look, title and artist, no output; 2.9.5: that block scaled whole, [PlateauRows.COMPACT_SCALE]).
     */
    val plateauCompact: Float = 0f,
    /** 1: the small plateau in the tablet's 1:1:1, ＋ and ⏯ at the phone's size ([PlateauRows.of]'s narrow). */
    val plateauNarrow: Float = 0f,
    /** How much the mirror shows (old: off on the lyrics page; kept beside the lyrics on two columns). */
    val mirror: Float = 1f,
    /** The phone's lyrics background (old pourCover): the cover page at [pourAt] blurred over the pane, by this much. */
    val pour: Float = 0f,
    val pourAt: Box = Box(0f, 0f, 0f, 0f),
    /** How far the plateau turns into the raised block (the phone's sheet); 0 where the queue opens in a column. */
    val raise: Float = 1f,
    /** The queue / info list's opacity in [sheetPanel] (the right column on two columns). */
    val queueAlpha: Float = 0f,
    /** The old card the full plateau is ([PlateauRows.Form]), moving to [formTo] by [formK] while a split expands. */
    val form: PlateauRows.Form = PlateauRows.Form(),
    val formTo: PlateauRows.Form = form,
    val formK: Float = 0f,
    /** The now-playing strip under the plateau (old actionPill / wideStrip) and ⋮ at the player's top right (old more). */
    val strip: Box = Box(0f, 0f, 0f, 0f),
    val stripAlpha: Float = 0f,
    /** The strip's cover, texts and output icon. */
    val stripContent: Float = 1f,
    /** The strip's look: the phone's sheet head (grabber, two lines) or the wide capsule (one line). */
    val stripWide: Float = 0f,
    val more: Box = Box(0f, 0f, 0f, 0f),
    val moreAlpha: Float = 0f,
    val preview: Box,
    /** The room for the preview's line over its foot once it stands on the raised block, up to just under the status bar (dp). */
    val previewRoom: Float = 0f,
    /** The share of the cover's height, from its foot up, that the preview has where that stands over it: a record and a frame stand above it (look/CoverLook). */
    val coverFoot: Float = 0f,
    /** Where the lyrics' lines run (their text edges). */
    val lyrics: Box,
    val lyricsAlpha: Float,
    /**
     * (docs/LYRICS_CONTROLS_PLAN.md C4) Where the lines are drawn down to, with a 24dp fade over it ([LYRICS_FOOT_FADE]):
     * on one column the lines are laid out to the foot, and this is 8dp over the small plateau while the controls show,
     * the foot once they have gone. Null: down to [lyrics]' foot, no fade (two columns).
     */
    val lyricsFoot: Float? = null,
    /**
     * The lines' look (old LyricsView.setBig): 26sp, 22dp apart, the sung line 22 % down the viewport; beside the cover or
     * in the unfolded split, the pane's width over 22 letters (22–26sp), 24dp apart, 30 % down.
     */
    val lyricsSp: Float = LyricsLook.SP,
    /** The sung line's place below [lyrics]' top (dp); below [lyricsView]'s top when that is set. */
    val lyricsAnchor: Float = 0f,
    /**
     * (0.0.8 b49 feedback 2) Where the lyrics page is laid out when that must not change while [lyrics] (the part shown)
     * does: between the split and the full window the lines keep one box, one size and one sung line, and only their
     * clip moves. Null: laid out in [lyrics].
     */
    val lyricsView: Box? = null,
    /** The cover's corners, dp: the lyrics page's small cover is rounded ([Layout.THUMB_R]); the big one is square. */
    val coverRadius: Float = 0f,
    /** What shows in the cover's place, its width over its height: 1 the cover, more the whole picture it is the middle of ([VideoPlace]). */
    val shape: Float = 1f,
    val chips: Box,
    val mini: Box,
    val sheetPanel: Box,
    /** How far the sheet's head rises (old travel = stripTop − sheetTop), dp; 0 where the queue opens in a column. */
    val sheetTravel: Float = 0f,
    /**
     * The tablet's full window on its side (old tabletFull, user 12-03 16:35): a second pane right of the first, a third
     * of the window (old pane2Rect), shown by [pane2Alpha]. The first is [lyrics] or [sheetPanel].
     */
    val pane2: Box = Box(0f, 0f, 0f, 0f),
    /** The lyrics' buttons where the lyrics are the second pane: on ⋮'s row, as [chips]. */
    val pane2Chips: Box = Box(0f, 0f, 0f, 0f),
    val pane2Alpha: Float = 0f,
    /**
     * How much there is of the top row of [sheetPanel] and of [pane2], the queue's or the lyrics' buttons, while the panel slides
     * in: the row is ⋮'s own and would go by under it, so it comes over the last of the way, where it is clear of it (12-27).
     */
    val panelHead: Float = 1f,
    val pane2Head: Float = 1f,
    /**
     * The lyrics page slides in from the window's right edge with the pane it widens, and out again ([Layout.coming], 12-27): how
     * strongly it is drawn on that way. Null: it comes in as it does elsewhere, late and from below ([LyricsIn]).
     */
    val lyricsSlide: Float? = null,
    /** Where [sheetPanel] and [pane2] rest while they slide in or out: their margins by ⋮ are the ones they have there. */
    val panelAt: Box = sheetPanel,
    val pane2At: Box = pane2,
    /** The lyrics as the second pane, their top and sung line the first pane's: one size, too, while they slide. */
    val pane2Lyrics: Box = Box(pane2.l, lyrics.t, pane2.r, pane2.b),
    val pane2Anchor: Float = lyricsAnchor,
    val header: Box = Box(0f, 0f, 0f, 0f),
    val headerAlpha: Float = 0f,
    val chipsAlpha: Float = 0f,
    val coverAlpha: Float = 1f,
    /**
     * The cover's own strength in the stage (the background and mirrors stay): the lyrics page's small cover leaves as
     * the phone's queue / info sheet comes up, the small plateau taking its place at the top (b105, user 12-13
     * "가사화면에서 스크롤 업 했을때 겹침": the cover, title and ＋ stayed under the small plateau).
     */
    val thumbK: Float = 1f,
    /**
     * How far [cover] stands over its resting place (dp): under the phone's queue / info sheet the cover and its mirror go
     * up as one piece (user 12-23 20:47 KST "이거 올렸을때 미러도 같이 밀려서 앨범만 보여야지"), the cover's middle into the room
     * over the sheet ([Layout.sheetLift]). The stage is drawn as it rests and moved by this ([com.oneuibook.siren.next.ui.CoverStage]'s lift).
     */
    val coverLift: Float = 0f,
    /** The pane's corner radius (dp): round while the player grows out of the music bar, square at rest. */
    val paneR: Float = 0f,
    /** The same for its two left corners: beside the pages they end in the band's corners ([bandR]), not square. */
    val paneRL: Float = 0f,
    /**
     * Opening and closing (b32 item 2, user "재생바 → 플레이어 변하는 전환"; old NowPlaying.dispatchDraw, the rect from
     * miniR to the player's place): [pane] is what shows, grown out of the music bar; the content stays laid out for the
     * pane at rest, [frame], and is drawn [scale] times its size from the pane's top left corner. Null: the pane itself.
     */
    val frame: Box? = null,
    val scale: Float = 1f,
    /** The pane comes in over the music bar it grows out of by this much (the bar is drawn until it is covered). */
    val paneAlpha: Float = 1f,
    /** The music bar's title and artist stay where they were on [bar] and fade out (old drawBarTextFading), by this much. */
    val barText: Float = 0f,
    val bar: BarSpot? = null,
    /**
     * Where the cover and its mirror are drawn (null: the whole pane). With the lyrics open on the unfolded screen upright
     * the left half is the cover screen's player and its mirror stays in that half (b30, user "걍 커버랑 같은 화면을 렌더").
     */
    val stage: Box? = null,
    /**
     * The stage's last stretch (dp) before its right edge, where it melts into the background: on two columns the cover
     * is whole up to its edge and its mirror runs on past it for [Classic.LAND_BLEED_SHARE] of its width, melting out over
     * the other column (old drawLandBleed + edgeFade; user 12-01 "앨범쪽은 가려지는거 없이 5를 모두 사용").
     */
    val stageMelt: Float = 0f,
    val ghosts: List<Ghost> = emptyList(),
) {
    /** Where the pane's content is laid out. */
    val content: Box get() = frame ?: pane

    /**
     * Where a swipe up raises the queue, not the song info: the strip; on the one-column lyrics page, where that is out of
     * the pane, the pane's foot while the controls show ([Layout.QUEUE_FOOT]). Null: nowhere.
     */
    val queueFrom: Box? get() = when {
        stripAlpha > 0.5f -> strip
        headerAlpha > 0.5f && plateauAlpha > 0.5f ->
            Box(content.l, plateau.b + (if (form.spread) Classic.BARE_LIFT else 0f) - Layout.QUEUE_FOOT, content.r, content.b)
        else -> null
    }

    /** Where a video's picture stands: round [cover], its middle square ([VideoPlace]); the cover itself where none shows. */
    val picture: Box get() = VideoPlace.picture(cover, shape)

    /**
     * Where a Canvas clip may stand (2.0.0 b68 V1, user "침범시발 침범"): the stage without its melt. The melt is the
     * cover's mirror's alone; a clip ends at its own column's edge and never runs into the other one.
     */
    val clipStage: Box? get() = stage?.let { Box(it.l, it.t, it.r - stageMelt, it.b) }

    /** Where a box of the content shows in the window (itself at rest; smaller, from the pane's corner, while the player grows). */
    fun shown(b: Box): Box {
        val c = content
        return Box(pane.l + (b.l - c.l) * scale, pane.t + (b.t - c.t) * scale, pane.l + (b.r - c.l) * scale, pane.t + (b.b - c.t) * scale)
    }
}

/** Where the player grows out of: the music bar and the cover's picture on it (dp, the window's). */
data class BarSpot(val bar: Box, val art: Box, /** Where the bar's names end; null: 96dp before its right end, as the music bar's do. */ val names: Float? = null,
                   /** The song is named there. */ val words: Boolean = true, /** The corners of the player there; null: half the bar's height. */ val round: Float? = null,
                   /** How much higher than on the music bar the names stand, and how much further apart. */ val lift: Float = 0f, val apart: Float = 0f,
                   /** The title's letters there, sp; null: the music bar's. */ val title: Float? = null,
                   /** From the cover to the names. */ val gap: Float = 10f)

/**
 * The old lyrics view's two looks and its text insets (LyricsView pad / setBig / syncLyricsPlace): the phone's 26sp
 * lines 28dp in; the big look beside the cover (26dp in, panel width / 22 letters); on the unfolded screen (not the
 * tablet's thirds) the lines sit where the full screen has them, the window's right half 8 + 26dp in from each side,
 * in the split too (user 12-03 "가사 고정은 개뿔").
 */
object LyricsLook {
    const val SP = 26f
    /**
     * The page's lines start [EDGE] in from their column's sides, as the preview's (0.0.7 feedback 14, "미리보기에선
     * 한줄인데 전체에서 두줄임"): the lyrics library keeps [LIB_INSET] inside its view, so the view stands [PAD] in. Until
     * 0.0.7 the view stood 28dp in (26 beside the cover, 34 from the unfolded screen's middle), the text 44–50dp in.
     */
    const val EDGE = 24f
    const val LIB_INSET = 16f
    const val PAD = EDGE - LIB_INSET
    const val BIG_PAD = PAD
    /** The lines' own inset inside the lyrics view (ui/LyricsView): their first letter stands this far past the text box. */
    const val LINE_IN = 16f
    /** Where the lyrics' buttons keep ending on one column (the lines' old inset). */
    const val CHIP_PAD = 28f
    const val ANCHOR = 0.22f
    const val BIG_ANCHOR = 0.30f
    /** The unfolded screen's lines: [PAD] in from the window's right half's sides (0.0.7: 34). */
    const val FULL_IN = PAD
    const val FULL_CHIP_IN = 34f

    /**
     * The lines' size in a column beside the cover (old setBig: a 22nd of the pane, 22 … 26sp). b32, user "가로화면에서 가사
     * 열면 여유공간 많으니 글자 크기 조절?": a column at least [ROOMY] wide has them at [ROOMY_SP], where 22sp filled
     * half of a 440dp column.
     */
    fun bigSp(paneW: Float) = if (paneW >= ROOMY) ROOMY_SP else (paneW / 22f).coerceIn(22f, 26f)
    const val ROOMY = 400f
    const val ROOMY_SP = 28f
}

/** An element drawn a second time, in place, fading ([PlayerLayout.ghosts]). */
data class Ghost(val part: Part, val box: Box, val alpha: Float) {
    enum class Part { COVER, CHIPS }
}

/** Parts that leave fade out in the first 40 % of a movement, parts that come fade in over the last 40 % (as the plateau rows). */
internal fun fadeOut(t: Float) = (1f - t / 0.4f).coerceIn(0f, 1f)
internal fun fadeIn(t: Float) = ((t - 0.6f) / 0.4f).coerceIn(0f, 1f)

/** The plateau's raised form's height ([PlateauRows]); the full card's comes from [Classic]. */
data class PlateauMetrics(
    val mini: Float = PlateauRows.MINI_H,
)

object Layout {
    /** The plateau floats this far inside the cover's / column's edges, and above the gesture bar (§3.1). */
    const val FLOAT = 8f
    /** The lyrics page's controls drop this far as they leave (docs/LYRICS_CONTROLS_PLAN.md §1). */
    const val CONTROLS_DROP = 12f
    /**
     * On the one-column lyrics page a swipe up that begins from this far over the strip's foot line down to the pane's
     * foot raises the queue: where the strip's handle stood until 12-27 ([PlayerLayout.queueFrom]).
     */
    const val QUEUE_FOOT = 20f
    /** The lines fade out over this much above [PlayerLayout.lyricsFoot] (plan C4). */
    const val LYRICS_FOOT_FADE = 24f
    /** Free height beside the cover under which nothing goes above it (old TOP_SHARE_MIN_FREE_DP). */
    const val TOP_MIN_FREE = 48f
    /** Splits keep at least this much above the cover once there is free height (old SPLIT_TOP_MIN_DP). */
    const val SPLIT_TOP_MIN = 24f
    /** Phone ratios at least this tall are a foldable's cover screen: free height shared 1:1 above and below. */
    const val COVER_SCREEN_RATIO = 2.3f
    /** The lyrics page's header cover (old artSmall): 64dp, 28dp in, 12dp under the status bar. */
    const val THUMB = 64f
    /** The small cover's corners (b42, user: "좌상단 커버 썸네일 모서리 라운딩"; all squircle). */
    const val THUMB_R = 12f
    const val THUMB_IN = 28f
    /** queue · Aa · Sing row above the compact plateau (old SING_ROW_DP). */
    const val CHIPS_H = 40f
    /** Lyrics preview: at most this tall (three lines all visible, pending bug 1). */
    const val PREVIEW_MAX = 132f
    /** ... and at least this tall wherever it is shown (two lines). */
    const val PREVIEW_MIN = 72f
    /** A phone on its side's lyric pill is left out in less room than this (old phoneSide's preview kept 24dp). */
    const val PILL_MIN = 24f
    /** The preview's line on the raised block keeps this far under the status bar. */
    const val LYRIC_TOP = 4f
    /** The right column's plateau and preview keep this from the column's edges (old LAND_COL_MARGIN_DP). */
    const val COL_MARGIN = 32f
    /** Side panels' and the split's right pane's inner margins (small, user 12-03). */
    const val PANEL_IN = 16f
    /** The 재생 중 strip's cover, this far in from its left edge (ui/Strip). */
    const val STRIP_ART_IN = 12f
    /** The lyrics buttons' row ends this far inside its box (PlayerScreen's Chips padding). */
    const val CHIP_END = 4f
    /** Gap between the lyric buttons' row and ⋮'s drawn dots when they share a row (feedback 6). */
    const val DOTS_GAP = 8f
    /** The left edge of ⋮'s drawn dots: the glyph is half the box wide, its dots 1.9 of 24 either side of the middle. */
    fun dotsLeft(more: Box) = more.cx - more.w * 0.5f * (1.9f / 24f)
    /** The lyrics buttons (old LYRICS_CHIP_H_DP), this far over their row's foot; on ⋮'s row their top is 8dp under the panel's (old LYRICS_CHIP_TOP_DP). */
    const val CHIP_H = 30f
    const val CHIP_FOOT = 2f
    const val CHIP_ROW_UP = 8f + CHIP_H / 2f
    /** The panes' corners at the band (dp) where the device tells none of its screen's: the bottom bar's and the cards' 20. */
    const val SPLIT_R = 20f
    /** At most this (dp), whatever a device tells. */
    const val SPLIT_R_MAX = 60f
    /**
     * The panes' corners at the band (dp): the screen's own, so a pane's four corners are alike (user 12-22 22:29 KST "이거
     * 폰마다 다른데 이게 맞나, 지금 20dp는 폰이랑 엄청 다름"; it was [SPLIT_R] everywhere).
     */
    fun splitR(win: WindowSpec) = if (win.corner > 0.5f) minOf(win.corner, SPLIT_R_MAX) else SPLIT_R
    /**
     * The corners at the band with its left edge at [l], [r] where whole: they close over the last four radii before the
     * window's left edge, none left there.
     */
    fun bandR(l: Float, r: Float) = r * smooth((l / (4f * r)).coerceIn(0f, 1f))
    /**
     * How far the gap between the pages and the player is open, 0 to 1, with the player's edge [far] dp from where it rests
     * beside them (12-28, user "검은 분할선 나타나는 방식도 ... 그냥 쭝 나타나서 같이 늘어나거든"; until then a black line as wide as at
     * rest came with the player, as high as that was). The two touch while the player moves, and come apart as it comes to
     * rest: over the last [BAND_WAY] of its way, whether a finger or a spring takes it, and the other way round as it leaves.
     */
    fun bandOpen(far: Float) = 1f - smooth((far / BAND_WAY).coerceIn(0f, 1f))
    const val BAND_WAY = 72f
    /** The handle's touch strip, centred on the band (old SplitHandle: 24dp wide to touch, the whole height). */
    const val HANDLE_W = 24f
    /**
     * In the full window the handle waits at the left edge, its centre this far in (old MainActivity.PARKED_X_DP), over
     * [HANDLE_PARKED_H] in the middle that the system's back swipe leaves to it.
     */
    const val PARKED_X = 14f
    const val HANDLE_PARKED_H = 200f
    /** Shut, the player is this far under the window's foot. */
    const val RISE_GAP = 8f
    /**
     * The tablet's cover column on its full window, at rest and with one pane open, and the panes' margins. 0.4 (b84,
     * user 12-12 "1:1:1 사라짐, 전체화면 2분할시엔 4:6으로": the full window in two is cover 4 : 6, at rest and with one
     * pane, as the user's 12-03 "4 : 6" (old TABLET_ONE_PANE_STAGE); with two panes a third each, 1:1:1). Was 0.5 in b82
     * and a third (1 : 2) in b83–b84.
     */
    const val TABLET_ONE_PANE = 0.4f
    const val TABLET_PANE_IN = 16f
    /** The cover's right edge beside a panel, on the tablet beside the pages: it melts within its own part over this, dp. */
    const val TABLET_MELT = 10f
    /** On the tablet the queue's row of capsules starts on the line of the letters and covers under it, this far in from [QUEUE_SIDE]. */
    const val QUEUE_LETTERS = 14f
    /** The queue beside the cover starts this far under the status bar (old panelRect.top). */
    const val LIST_TOP = 30f
    /** The queue's row of capsules (shuffle, repeat, ∞, lyrics): its height. */
    const val QUEUE_ROW_H = 36f
    /**
     * Where the queue beside the cover starts (b32, user "다음에 재생 패널 열었을때 삼점메뉴랑 가사버튼 겹침, 정렬 안맞음,
     * 가사 안눌림"): its row of capsules centred on ⋮'s row, as the lyrics' own buttons are, so the two swap in place.
     * (0.20.0 has the row 30dp under the status bar, under ⋮; Next's full window had it 4dp under, half behind ⋮.)
     */
    fun queueTop(more: Box): Float = more.cy - QUEUE_ROW_H / 2f
    /** How far the queue's capsules and rows and the song info's cards stand from their panel's sides: the plateau's float (b42; were 24 / 16). */
    const val QUEUE_SIDE = 8f
    /** The capsules' end inset in [pane]: [QUEUE_SIDE], and 4dp short of ⋮ where ⋮ sits over that pane, so ⋮ never takes their taps. */
    fun queueEnd(pane: Box, more: Box): Float = if (more.l < pane.r && more.r > pane.l) maxOf(QUEUE_SIDE, pane.r - more.l + 4f) else QUEUE_SIDE

    /**
     * Old infoPaneTop: the song info beside the cover starts 8dp under the status bar, and under ⋮ where ⋮ sits over its
     * pane, so the first card never runs under it (user 12-02 "곡정보랑 삼점 겹침").
     */
    fun infoTop(top: Float, pane: Box, more: Box): Float {
        val t = top + 8f
        return if (more.r > pane.l && more.b > t && more.t < t + 64f) more.b + 4f else t
    }
    /** The mirror canvas: the cover plus this many cover sizes on every side (§3.2, one sheet per track). */
    const val SHEET_EXTENT = 1.25f

    /** [share]: the player's share on split windows (SplitShare.resolve). */
    fun compute(
        win: WindowSpec,
        p: Progress,
        share: Float = SplitShare.default(WindowKind.of(win), win),
        m: PlateauMetrics = PlateauMetrics(),
        spot: BarSpot? = null,
        /**
         * Only on a tablet split with no lines ([SplitShare.lines]), where the handle rests anywhere: how far the pane is in its wide form
         * while a finger has the handle and as it goes over to the other form after ([SplitShare.wide]). Null: where the
         * handle is and what is open say it, as on every split with lines.
         */
        wide: Float? = null,
        /** The 재생 중 strip setting (now-playing bar §1); the layout decides it per pane ([StripShow.shows]). */
        stripShow: StripShow = StripShow.ON,
        /** 3.6.2: the plateau's face (Looks.plateauFace); off, the phone-shaped card spreads ([Classic.Rest.faceOff]). */
        face: Boolean = true,
        /** 3.6.4: the volume bar under the buttons (Looks.volumeBar), [Classic.Rest.volume]. */
        volume: Boolean = false,
        /** The player is never beside the pages: shut, or the whole window over them (the PC's layout 3). */
        alone: Boolean = false,
        /** The song's own video shows in the cover's place, or is on its way in or out, or its cover is a wide one ([VideoPlace]); null: the cover. */
        video: VideoPlace.At? = null,
        /** The panel open, or on its way, has widened the tablet's pane with it ([SplitShare.Widened]): [share] is where that has it now. */
        widened: SplitShare.Widened? = null,
    ): PlayerLayout = opening(standing(win, p, share, m, wide, stripShow, face, volume, alone, video, widened), win, p.open, spot ?: com.oneuibook.siren.next.ui.Dock.spot(win), alone)

    /** The player as it stands open, whatever [Progress.open] is: [compute] but for the opening ([opening]). */
    private fun standing(win: WindowSpec, p: Progress, share: Float, m: PlateauMetrics, wide: Float?,
                         stripShow: StripShow, face: Boolean, volume: Boolean, alone: Boolean, video: VideoPlace.At?, widened: SplitShare.Widened?): PlayerLayout {
        val kind = WindowKind.of(win)
        val full = win.box
        // (over the whole window a wide cover stands whole where there is the room, as the song's video does)
        val inWhole = VideoPlace.roomy(video, wholeRoom(WindowKind.whole(win), win, p))
        if (!kind.split) {
            val form = WindowKind.whole(win)
            return content(form, full, win, p, m, inSplit = false, strip = stripShow, face = face, volume = volume, video = inWhole).copy(kind = kind, pages = null)
                .let { if (form == WindowKind.TABLET_WIDE) it.copy(lyricsFoot = it.lyrics.b) else it }
        }
        // (the pages stay as they are under it, as beside it)
        if (alone) return content(kind, full, win, p, m, inSplit = false, strip = stripShow, face = face, volume = volume, video = inWhole).copy(pages = full)
        val span = win.w - SplitShare.BAND
        val paneW = span * share
        val within = Cards.within(win)
        fun beside(w: Float, wide: Boolean, q: Progress = p) =
            content(kind, Box(win.w - w, Cards.top(win), win.w - Cards.side(win), win.h - Cards.side(win)), within, q, m, inSplit = true, wide = wide, strip = stripShow, face = face, volume = volume, video = video)
        // (12-25, user's card "B 폴드 울트라 세로 모양", on "태블릿 전환이 이상하넹": the form of a tablet's pane is where the
        // handle is and nothing that was before. With a panel open its one column in the player's own place, the panel over
        // it, and its wide form from 2/3 on, both as wide as the pane; between them every box between the two, each laid out at
        // its own line, so on a line it is the one that rests there and nothing is left to settle. 12-27 (user "529dp, 가사
        // 폈을때 1대1"): the player alone is in the wide form everywhere, so a panel that widens the pane finds and leaves it in
        // the same one; the one column comes and goes with a panel that opens or closes over it, [over])
        fun tablet(at: Float, q: Progress = p): PlayerLayout {
            val lines = SplitShare.lines(kind, win)
            val on = lines.isNotEmpty(); val w = span * at
            // (its lyrics end at a foot as the one column's do: a page with one is drawn in a layer of its own, its lines
            // plainer, LyricsPage's blendMode, and the lines lit up in one frame as the handle came to its line)
            fun wideForm(w: Float, q: Progress) = beside(w, true, q).let { it.copy(lyricsFoot = it.lyrics.b) }
            val v = wide ?: SplitShare.wide(kind, win, at)
            val k = if (on) maxOf(q.lyrics, q.sheet) else 1f
            if (v >= 1f || k <= 0f) return wideForm(w, q)
            // (a record or a frame is as large under a panel over it as it was alone: drawn once, not anew on the panel's way)
            val foot = if (on) wideForm(minOf(w, span * lines[0]), q.copy(lyrics = 0f, sheet = 0f)).coverFoot else null
            fun open(q: Progress) = between(beside(if (on) minOf(w, span * lines[0]) else w, false, q).let { if (foot != null) it.copy(coverFoot = foot) else it }, wideForm(if (on) maxOf(w, span * lines[1]) else w, q), v, opening = true)
            return if (k >= 1f) open(q) else over(wideForm(w, q.copy(lyrics = 0f, sheet = 0f)), open(q.copy(lyrics = q.lyrics / k, sheet = q.sheet / k)), open(q), k, v, q.sheet * (1f - v))
        }
        // (12-27, user "자동전개할때 너무 팍팍 바뀌는데": a panel that widens the pane has the two rests alone to go between, the
        // player by itself where it stood and with the panel at 2/3, not the forms the handle passes on the way there)
        val k = maxOf(p.lyrics, p.sheet)
        val a = if (kind != WindowKind.TABLET_SPLIT) beside(paneW, false)
            else if (widened == null || !widened.straight || k <= 0f || k >= 1f) tablet(share)
            else coming(tablet(widened.from, p.copy(lyrics = 0f, sheet = 0f)), tablet(widened.to, p.copy(lyrics = p.lyrics / k, sheet = p.sheet / k)), k)
        // beside the pages ↔ the whole window: both ends laid out, everything moves between them (§3.5: nothing teleports,
        // the plateau moves as one block, the pages stay still under the player)
        val e = p.expand
        val whole = content(kind, full, win, p, m, inSplit = false, strip = stripShow, face = face, volume = volume, video = inWhole)
            // (the tablet's lyrics end at a foot there too, as beside the pages: they lit up in the way's last frame)
            .let { if (kind == WindowKind.TABLET_SPLIT) it.copy(lyricsFoot = it.lyrics.b) else it }
        var out = between(a, whole, e)
        if (kind == WindowKind.TABLET_SPLIT && p.pane2 > 0f && e > 0f && e < 1f) out = second(out, a, whole, e)
        val bandBox = Box(win.w - paneW - SplitShare.BAND, 0f, win.w - paneW, win.h)
        // (the player's edge goes from the band to the window's left one, over the pages; the gap closes as it leaves, [bandOpen])
        val edge = bandBox.r * (1f - e)
        val gap = bandOpen(bandBox.r - edge)
        out = out.copy(pages = Box(0f, 0f, bandBox.l, win.h), band = Box(edge - SplitShare.BAND * gap, out.pane.t, edge, out.pane.b))
        // the handle stays on the band, and parked at the window's edge once expanded (§3.5)
        val at0 = bandBox.l * (1f - e)
        val round = bandR(at0, splitR(win)) * gap
        // (b25, user "전체화면일때 핸들 항상 나타나게": a 4dp strip at x 0 was under the back swipe; old: 24dp, centre 14dp)
        val hx = maxOf(at0 + SplitShare.BAND / 2f, PARKED_X)
        val hh = if (at0 + SplitShare.BAND / 2f < PARKED_X) minOf(HANDLE_PARKED_H, win.h) else win.h
        out = out.copy(handle = Box(hx - HANDLE_W / 2f, win.h / 2f - hh / 2f, hx + HANDLE_W / 2f, win.h / 2f + hh / 2f), bandR = round, bandRL = round, cardR = if (Cards.on(win)) round else 0f)
        return out
    }

    /**
     * The player [e] of the way from the layout [a] to the layout [b]: the split and the whole window, and a tablet's pane
     * in its one column and in its wide form. Every box goes straight from the one to the other; the lyrics' lines stay
     * where they are where both have them in the same column.
     *
     * [opening]: the lyrics come while [e] goes, as a tap on them widens a tablet's pane (b68 item 27). The cover, big at both
     * ends, then stays the big one: only a page that is nearly there has its small cover, and hands it over.
     */
    private fun between(a: PlayerLayout, b: PlayerLayout, e: Float, opening: Boolean = false, /** By then the cover from under the lyrics shows whole. */ cameBy: Float = 0.5f): PlayerLayout {
        // (b67, user "가사에서 전체로 갈때 꺼내지는 아래쪽 미러가 약하네": from the split's lyrics page, which has no mirror and
        // the poured cover, to the whole window, which has the mirror, the two crossed half way and the mirror came up
        // weak all the way; now the end with the mirror has it from the first quarter of the way on, whichever way it goes)
        val mk = if (b.mirror >= a.mirror) (e / MIRROR_WAY).coerceIn(0f, 1f) else (1f - (1f - e) / MIRROR_WAY).coerceIn(0f, 1f)
        // (0.0.8 b49 feedback 2: the lyrics stay put. Split and full window put the lines in the same column (5:5: the
        // window's right half, the same insets) under the same sung line; the page is laid out once in the box covering
        // both ends and only its clip moves, so the library never lays the lines out again on the way. Before, the box
        // changed width every frame and the page drew nothing until it settled, ~0.4 s after the end.)
        val sameColumn = kotlin.math.abs(a.lyrics.l - b.lyrics.l) < 0.5f && kotlin.math.abs(a.lyrics.r - b.lyrics.r) < 0.5f &&
            a.lyrics.h > 1f && b.lyrics.h > 1f
        val lyrics = lerp(a.lyrics, b.lyrics, e)
        val view = if (sameColumn) Box(b.lyrics.l, minOf(a.lyrics.t, b.lyrics.t), b.lyrics.r, maxOf(a.lyrics.b, b.lyrics.b))
            else if (e <= 0f) a.lyricsView else if (e >= 1f) b.lyricsView
            // (12-27: a column as wide at both ends that moves over, the tablet's 2/3 and its 1:1:1: the same, one size all the way)
            else if (kotlin.math.abs(a.lyrics.w - b.lyrics.w) < 0.5f && a.lyrics.h > 1f && b.lyrics.h > 1f) Box(lyrics.l, lyrics.t, lyrics.l + a.lyrics.w, lyrics.t + maxOf(a.lyrics.h, b.lyrics.h))
            else null
        // with the lyrics open the header cover and title fade where they are and the big cover fades in at its place;
        // queue · Aa · Sing fade out at the bottom and in at the top of the lyrics column (§3.5, old rule 12-03)
        // (the hand-over happens as the movement starts: the drawn picture does not move, only which copy draws it)
        // (12-25: only from a page with that small cover. A tablet's pane in its wide form, or on its way there, has the big
        // one beside the lines, which goes to its place as every box does; it lost its mirror in the first frame, faded out,
        // and came back at the other end)
        val leaving = if (e <= 0f || a.formK > 0f || a.form.kind == Classic.Form.V4) 0f
            else if (opening) smooth(((a.lyricsAlpha - 0.5f) / 0.5f).coerceIn(0f, 1f)) else a.lyricsAlpha
        // (0.0.8 b49 feedback 2, user "확장 애니메이션 왜이래, 가사 아래에서 나오라고 했을텐데": the cover's half comes
        // out from under the lyrics, from their column's left edge to its place, as it shows; it faded in where it ends
        // once most of the way was gone)
        // (only where the lyrics keep their column, the window's right half, with the cover's half left of it: 5:5)
        // (12-27, on the tablet that column goes along with the handle: from where it begins)
        val column = (if (opening) a else b).lyrics.l - LyricsLook.FULL_IN
        val slideFrom = b.cover.offset(maxOf(0f, column - b.cover.l), 0f)
        // (12-27: on a tablet's way to its wide form whatever is left of the column. At 1/2 the two overlap, [twoColumn], and it
        // goes on out from under the lines from there)
        val sliding = leaving > 0f && (opening || sameColumn) && (opening || b.cover.r <= column + 1f) && column > b.cover.l + 1f
        // (on the way to its small place in the header, it turns back to the big one)
        val from = if (opening) lerp(a.cover, a.pourAt, smooth(e.coerceIn(0f, 1f)) * a.lyricsAlpha * (1f - leaving)) else a.cover
        val cover = if (e >= 1f) b.cover
            else if (sliding) lerp(lerp(lerp(from, b.cover, e), b.cover, leaving), lerp(slideFrom, b.cover, e), leaving)
            else lerp(lerp(from, b.cover, e), b.cover, leaving)
        // (b84 T1 + T2, user 12-12 "미러-아래미러가 들어갈때 혼자 흐려짐", "들어가기 마지막 단계와 들어간 후 흐림 레벨이
        // 다름"): leaving the lyrics page the cover, its mirror and the poured cover move on one curve [unit]: the mirror is
        // the big cover's own all the way (no schedule of its own) and the poured cover is 1 − unit, drawn under the
        // cover's layer too, so nothing jumps where the movement starts or ends)
        val unit = if (sliding || opening) (e / cameBy).coerceIn(0f, 1f) else fadeIn(e)
        return PlayerLayout(
            kind = b.kind,
            pages = null,
            pane = lerp(a.pane, b.pane, e),
            band = null,
            handle = null,
            cover = cover, coverLift = lerp(a.coverLift, b.coverLift, e),
            // (a video's picture in the cover's place: its shape goes with the cover, to the one it takes over)
            shape = lerp(lerp(a.shape, b.shape, e), b.shape, leaving),
            sheet = sheetOf(cover),
            coverAlpha = if (e >= 1f) b.coverAlpha else lerp(lerp(a.coverAlpha, b.coverAlpha, e), unit, leaving),
            plateau = lerp(a.plateau, b.plateau, e),
            plateauAlpha = lerp(a.plateauAlpha, b.plateauAlpha, e),
            plateauFold = lerp(a.plateauFold, b.plateauFold, e),
            plateauCompact = lerp(a.plateauCompact, b.plateauCompact, e), plateauNarrow = lerp(a.plateauNarrow, b.plateauNarrow, e),
            mirror = lerp(lerp(a.mirror, b.mirror, mk), b.mirror, leaving),
            pour = lerp(lerp(a.pour, b.pour, mk), lerp(a.pour, b.pour, unit), leaving), pourAt = lerp(a.pourAt, b.pourAt, e),
            raise = lerp(a.raise, b.raise, e), queueAlpha = lerp(a.queueAlpha, b.queueAlpha, e),
            // (a pane between its two forms is that, all of the way: the share may still glide as the full window opens or closes)
            form = if (e >= 1f) b.form else if (e <= 0f || a.formK <= 0f) a.form else if (a.formK >= 1f) a.formTo
                else a.form.copy(on = PlateauRows.Form.On(a.formTo, a.formK)), formTo = if (e <= 0f) a.formTo else if (e >= 1f) b.formTo else b.form,
            formK = if (e <= 0f) a.formK else if (e >= 1f) b.formK else e,
            strip = lerp(a.strip, b.strip, e),
            stripAlpha = lerp(a.stripAlpha, b.stripAlpha, e),
            stripContent = lerp(a.stripContent, b.stripContent, e),
            stripWide = lerp(a.stripWide, b.stripWide, e),
            more = lerp(a.more, b.more, e),
            moreAlpha = lerp(a.moreAlpha, b.moreAlpha, e),
            preview = lerp(a.preview, b.preview, e), previewRoom = lerp(a.previewRoom, b.previewRoom, e), coverFoot = lerp(a.coverFoot, b.coverFoot, e), previewPill = if (e >= 0.5f) b.previewPill else a.previewPill,
            lyrics = lyrics,
            lyricsAlpha = lerp(a.lyricsAlpha, b.lyricsAlpha, e),
            lyricsFoot = if (a.lyricsFoot == null && b.lyricsFoot == null) null
                else if (e >= 1f) b.lyricsFoot else if (e <= 0f) a.lyricsFoot
                else lerp(a.lyricsFoot ?: a.lyrics.b, b.lyricsFoot ?: b.lyrics.b, e),
            // (the look snaps at half way, as old setBig did, so the lines are not measured again every frame)
            lyricsSp = if (e >= 0.5f) b.lyricsSp else a.lyricsSp,
            lyricsView = view, lyricsAnchor = lerp(a.sungAt, b.sungAt, e) - (view ?: lyrics).t,
            // (at the end the real header/chips of [b] take over: ghosts are drawn, never touched)
            header = if (e >= 1f) b.header else a.header,
            headerAlpha = if (e >= 1f) b.headerAlpha else a.headerAlpha * fadeOut(e),
            chips = if (e >= 1f) b.chips else a.chips,
            chipsAlpha = if (e >= 1f) b.chipsAlpha else a.chipsAlpha * fadeOut(e),
            ghosts = if (e >= 1f) b.ghosts else a.ghosts.map { it.copy(alpha = it.alpha * fadeOut(e)) } + listOfNotNull(
                // (as strong as the small cover was: it has gone under a queue raised from the lyrics)
                Ghost(Ghost.Part.COVER, a.cover, leaving * fadeOut(e) * a.thumbK).takeIf { it.alpha > 0f },
                Ghost(Ghost.Part.CHIPS, b.chips, b.chipsAlpha * fadeIn(e)).takeIf { it.alpha > 0f },
            ),
            mini = lerp(a.mini, b.mini, e), sheetTravel = lerp(a.sheetTravel, b.sheetTravel, e),
            sheetPanel = lerp(a.sheetPanel, b.sheetPanel, e), panelAt = lerp(a.panelAt, b.panelAt, e), panelHead = lerp(a.panelHead, b.panelHead, e),
            pane2 = b.pane2, pane2Chips = b.pane2Chips, pane2Alpha = if (e >= 1f) b.pane2Alpha else 0f, lyricsSlide = if (e < 1f) a.lyricsSlide else b.lyricsSlide,
            stage = if (a.stage == null && b.stage == null) null else lerp(a.stage ?: a.pane, b.stage ?: b.pane, e),
            stageMelt = lerp(a.stageMelt, b.stageMelt, e),
            thumbK = lerp(a.thumbK, b.thumbK, e),
        )
    }

    /**
     * A panel on its way in beside the player on the tablet, widening the pane with it, or out again (docs/DESIGN.md §9, 12-27):
     * [k] of the way from [alone], the player by itself where it stood, to [open], the pane at 2/3 with the panel in it. The
     * player goes straight from the one to the other. The panel is as it rests all the way, and slides: its left edge is the
     * player's right one, from the window's edge to its place.
     */
    private fun coming(alone: PlayerLayout, open: PlayerLayout, k: Float): PlayerLayout {
        val dx = (alone.pane.r - open.sheetPanel.l) * (1f - k)
        val slide = slideIn(k)
        // (the preview's line goes away over the title it stands on, as wide as it was: nothing of it is broken anew)
        val line = alone.preview.offset((open.plateau.cx - alone.plateau.cx) * k, (open.plateau.t - alone.plateau.t) * k)
        return between(alone, open, k).copy(
            lyrics = open.lyrics.offset(dx, 0f), lyricsFoot = open.lyricsFoot, lyricsSp = open.lyricsSp, lyricsView = null, lyricsAnchor = open.lyricsAnchor,
            lyricsAlpha = open.lyricsAlpha * k, lyricsSlide = LyricsIn.page(open.lyricsAlpha) * slide,
            sheetPanel = open.sheetPanel.offset(dx, 0f), panelAt = open.sheetPanel, sheetTravel = open.sheetTravel, queueAlpha = open.queueAlpha * slide, panelHead = fadeIn(k),
            raise = open.raise, preview = line, previewPill = alone.previewPill, previewRoom = alone.previewRoom,
            // (the lyrics' buttons stand on ⋮'s row, by its dots: they come in there)
            chips = open.chips, chipsAlpha = open.chipsAlpha * fadeIn(k), ghosts = emptyList(),
        )
    }

    /**
     * A panel opening over the player in its own place on the tablet, or closing there, [k] of its way: the player goes straight
     * from its wide form [alone] to where the one column that the panel is a page or a sheet of has it, [open]. The panel, and what
     * comes and goes with it, is as it is that far on its way in that column, [now]. [wide]: how far [open] is in the wide form; [raised]: how far up its plateau is as the sheet's head.
     */
    private fun over(alone: PlayerLayout, open: PlayerLayout, now: PlayerLayout, k: Float, wide: Float, raised: Float): PlayerLayout = between(alone, open, k).copy(
        lyrics = now.lyrics, lyricsFoot = now.lyricsFoot, lyricsSp = now.lyricsSp, lyricsView = now.lyricsView, lyricsAnchor = now.lyricsAnchor,
        lyricsAlpha = now.lyricsAlpha, lyricsSlide = now.lyricsSlide,
        sheetPanel = now.sheetPanel, panelAt = now.panelAt, sheetTravel = now.sheetTravel, queueAlpha = now.queueAlpha, panelHead = now.panelHead, raise = now.raise,
        header = now.header, headerAlpha = now.headerAlpha, thumbK = now.thumbK, coverAlpha = now.coverAlpha, mirror = now.mirror, pour = now.pour, pourAt = now.pourAt,
        chips = now.chips, chipsAlpha = now.chipsAlpha, ghosts = now.ghosts,
        // (the rows go from the one form to the other as the page comes, and straight to the raised block as the sheet does: so
        // that they are as high as the plateau's box on every frame, [raised] of their way up)
        form = now.form, formTo = alone.form, formK = (((k - raised) * wide + 1f - k) / (1f - raised)).coerceIn(0f, 1f),
    )

    /**
     * [way] of the tablet's pane [from] beside the pages to the whole window [to], [e] of it, with a second panel coming in beside
     * the first one there, or going out ([Progress.pane2]): it slides in from the window's right edge as [coming]'s does, its left
     * edge the first one's right one. The first one's buttons go along with it: they are the same ones at both ends.
     */
    private fun second(way: PlayerLayout, from: PlayerLayout, to: PlayerLayout, e: Float): PlayerLayout {
        val dx = (from.pane.r - (to.pane2.l - TABLET_PANE_IN)) * (1f - e)
        val both = from.chipsAlpha > 0f && to.chipsAlpha > 0f
        return way.copy(
            pane2 = to.pane2.offset(dx, 0f), pane2At = to.pane2, pane2Lyrics = to.pane2Lyrics.offset(dx, 0f), pane2Anchor = to.pane2Anchor,
            pane2Alpha = to.pane2Alpha * slideIn(e), pane2Chips = to.pane2Chips, pane2Head = fadeIn(e),
            chips = if (both) lerp(from.chips, to.chips, e) else way.chips, chipsAlpha = if (both) lerp(from.chipsAlpha, to.chipsAlpha, e) else way.chipsAlpha,
            ghosts = if (both) way.ghosts.filter { it.part != Ghost.Part.CHIPS } else way.ghosts,
        )
    }

    /** How strongly a panel sliding in is drawn [k] of its way in: whole well before it is there, gone as it leaves. */
    private fun slideIn(k: Float) = smooth((k / 0.5f).coerceIn(0f, 1f))

    /** Where the sung line stands in the window (dp from its top). */
    private val PlayerLayout.sungAt: Float get() = (lyricsView ?: lyrics).t + lyricsAnchor

    /**
     * The player standing open ([open]) as it is [k] of the way out of the music bar at [from]. Only the pane, its corners
     * and strength, the size its content is drawn at, the cover, the band and the bar's text go their way; what is in the
     * pane stays as it is laid out there ([PlayerLayout.content]), so the screen reads this where it places and draws and
     * composes nothing for it (docs/CIDER_MOTION_PLAN.md 6, stage 1, 3).
     */
    fun opening(open: PlayerLayout, win: WindowSpec, k: Float, from: BarSpot, alone: Boolean = false): PlayerLayout {
        if (k >= 1f) return open
        val g = grow(open, win, k, from)
        // (over the pages, which keep the whole window under it)
        val gone = open.band
        if (alone || gone == null) return g.copy(pages = win.box)
        // opening: the pages keep the whole window until the pane is there, then make room once (b32 item 2, user 12-06:
        // narrowed with the pane they were laid out again on every frame, the recent tiles resizing, a black gap beside
        // them; old slideInPlayer / setOpenP, user 12-03 19:11 "올릴때 탐색창 전환 애니메이션 그지").
        // (b65 item E, b62 recording `97cec114`: the band and the grip were dropped until the pane was there and then
        // appeared in one frame. Then they came in with the pane, the band as wide as at rest over its height; since 12-28
        // the pages and the player touch until it is nearly there, and the gap opens between them, [bandOpen]. The grip
        // takes no touch before the player is open.)
        val gap = bandOpen(maxOf(g.pane.t - open.pane.t, open.pane.b - g.pane.b))
        val gb = Box(g.pane.l - gone.w * gap, g.pane.t, g.pane.l, g.pane.b)
        val hx = g.pane.l - gone.w / 2f
        val hh = minOf(open.handle?.h ?: gb.h, gb.h)
        return g.copy(
            pages = win.box, band = gb, bandAlpha = gap, handleTouch = false,
            // (the pane's own corners there never go under the band's, so what turns black at the end is only what
            // shows behind them; the pages' side gets round with the gap)
            paneRL = maxOf(g.paneR, open.bandR), paneR = maxOf(g.paneR, open.cardR),
            bandCorner = if (open.bandR <= 0f) 0f else gap, bandRL = open.bandRL * gap,
            handle = Box(hx - HANDLE_W / 2f, gb.cy - hh / 2f, hx + HANDLE_W / 2f, gb.cy + hh / 2f),
        )
    }

    /** Share of the opening by which the bar's text has faded out (old BAR_TEXT_GONE). */
    const val BAR_TEXT_GONE = 0.35f
    /** Share of the opening by which the pane covers the music bar beside the pages, the most it is anywhere ([opaqueAt]). */
    const val GROW_OPAQUE = 0.1f
    /** Over the pages the pane covers the bar once its top is this far up, dp: as far as the finger had to go for it when all of the way was 280dp. */
    const val OPAQUE_DP = 28f

    /** How far the pane's top goes from the bar at [spot] to its place, [top] under the window's top, dp: the finger takes it along (docs/CIDER_MOTION_PLAN.md 8-3). */
    fun openTravel(spot: BarSpot, top: Float = 0f): Float = (spot.bar.t - top).coerceAtLeast(120f)

    /** Share of the opening by which the pane covers the music bar at [spot]. */
    fun opaqueAt(kind: WindowKind, spot: BarSpot): Float =
        if (kind.split) GROW_OPAQUE else minOf(GROW_OPAQUE, OPAQUE_DP / openTravel(spot))

    /**
     * The player [k] of the way open (old NowPlaying.dispatchDraw, value for value): its rect goes from the music bar to
     * its place, the corners from the bar's capsule through 38dp × 1.4 × (1 − k) to square, the content is the resting
     * layout scaled to cover the rect, and the cover flies from the bar's picture to its place a little ahead
     * (k × 1.08). Shut, it is out of the window, under its foot.
     */
    private fun grow(l: PlayerLayout, win: WindowSpec, k: Float, from: BarSpot): PlayerLayout {
        if (k >= 1f) return l
        if (k <= 0f) return l.moved(0f, win.h + RISE_GAP)
        val rest = l.pane
        // (the tablet's music bar is wider than the pane beside the pages and starts left of it: the pane grows out of
        // the part of the bar in its own column, so nothing in it is ever drawn larger than it will be)
        val bar = Box(maxOf(from.bar.l, minOf(rest.l, from.bar.r - 1f)), from.bar.t, minOf(from.bar.r, rest.r), from.bar.b)
        val art = from.art.offset(bar.l - from.bar.l, 0f)
        val pane = lerp(bar, rest, k)
        // (as tall as the rect where that is more: the standing bar's foot is no wider than tall, and the player would end over it)
        val sc = if (rest.w > 0f && rest.h > 0f) maxOf(pane.w / rest.w, pane.h / rest.h) else 1f
        fun shown(b: Box) = Box(pane.l + (b.l - rest.l) * sc, pane.t + (b.t - rest.t) * sc, pane.l + (b.r - rest.l) * sc, pane.t + (b.b - rest.t) * sc)
        fun laid(b: Box) = Box(rest.l + (b.l - pane.l) / sc, rest.t + (b.t - pane.t) / sc, rest.l + (b.r - pane.l) / sc, rest.t + (b.b - pane.t) / sc)
        // (from the bar standing at the right the rect grows to the left, and the cover's column is the player's left one: it
        // goes with the rect's left edge; held at the bar it was behind the other column on the way)
        val away = if (from.words) art else art.offset(pane.l - bar.l, 0f)
        val cover = laid(lerp(away, shown(l.cover), (k * 1.08f).coerceIn(0f, 1f)))
        val r = lerp(from.round ?: (bar.h / 2f), 38f * (1f - k) * 1.4f, (k * 1.2f).coerceIn(0f, 1f))
        return l.copy(
            pane = pane, frame = rest, scale = sc, cover = cover, sheet = sheetOf(cover), shape = lerp(1f, l.shape, k), paneR = if (k >= 0.999f) 0f else r,
            paneRL = if (k >= 0.999f) 0f else r,
            paneAlpha = (k / opaqueAt(WindowKind.of(win), from)).coerceIn(0f, 1f), barText = if (from.words) 1f - smooth((k / BAR_TEXT_GONE).coerceIn(0f, 1f)) else 0f, bar = BarSpot(bar, art, from.names, lift = from.lift, apart = from.apart, title = from.title),
        )
    }

    internal fun smooth(t: Float) = t * t * (3f - 2f * t)

    private fun PlayerLayout.moved(dx: Float, dy: Float) = copy(
        pane = pane.offset(dx, dy), band = band?.offset(dx, dy), handle = handle?.offset(dx, dy),
        cover = cover.offset(dx, dy), sheet = sheet.offset(dx, dy), plateau = plateau.offset(dx, dy),
        preview = preview.offset(dx, dy), lyrics = lyrics.offset(dx, dy), lyricsFoot = lyricsFoot?.plus(dy), lyricsView = lyricsView?.offset(dx, dy), chips = chips.offset(dx, dy),
        mini = mini.offset(dx, dy), sheetPanel = sheetPanel.offset(dx, dy), strip = strip.offset(dx, dy), more = more.offset(dx, dy),
        pane2 = pane2.offset(dx, dy), pane2Chips = pane2Chips.offset(dx, dy), panelAt = panelAt.offset(dx, dy), pane2At = pane2At.offset(dx, dy), pane2Lyrics = pane2Lyrics.offset(dx, dy),
        header = header.offset(dx, dy), ghosts = ghosts.map { it.copy(box = it.box.offset(dx, dy)) },
        stage = stage?.offset(dx, dy),
        // (3.15.0: with its pane; left behind it was another place of the cover's, blurred again as the player went and came)
        pourAt = pourAt.offset(dx, dy),
    )

    /** The player's content in [pane] for the window's arrangement (split pane, full window): the old app's resting layout. */
    private fun content(
        kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, inSplit: Boolean,
        /** A tablet's pane beside the pages in its wide form (12-25): the 폴드 울트라's upright one, [Classic.Form.V4]. */
        wide: Boolean = false,
        strip: StripShow = StripShow.ON, face: Boolean = true, volume: Boolean = false, video: VideoPlace.At? = null,
    ): PlayerLayout {
        // (§1: the strip's setting for this pane: beside the pages, in a shared window or on a short cover screen auto has none)
        val stripOn = strip.shows(kind, inSplit, win.multiWindow, pane, wide = wide)
        val r = rest(kind, pane, win, inSplit, stripOn, face, volume, wide)
        val l = when (r.form) {
            Classic.Form.TWO_COL, Classic.Form.PHONE_SIDE, Classic.Form.V4 -> twoColumn(kind, pane, win, p, m, r, video)
            else -> oneColumn(kind, pane, win, p, m, r, inSplit, video, face)
        }
        return if (inSplit) l else VideoPlace.big(l, win, p, video, face)
    }

    /** [Classic.rest] for [pane], in window coordinates, with the user's two changes to the 와이드 폴드 cover screen. */
    fun rest(kind: WindowKind, pane: Box, win: WindowSpec, inSplit: Boolean, stripOn: Boolean = true, face: Boolean = true,
             volume: Boolean = false, wide: Boolean = false): Classic.Rest {
        val top = if (pane.t <= 0.5f) win.insets.top else 0f
        val r0 = Classic.rest(pane.w, pane.h, top, win.insets.bottom, win.insets.gesture, inSplit, win.density,
            screenW = win.w, screenH = win.h, coverShare = if (kind == WindowKind.SHORT_SIDE && !inSplit) SHORT_SIDE_COVER
                else if (kind.tablet && !inSplit) TABLET_ONE_PANE else 0f, strip = stripOn, face = face, volume = volume, wide = wide)
        var r = r0.copy(cover = r0.cover.offset(pane.l, pane.t), card = r0.card.offset(pane.l, pane.t), strip = r0.strip.offset(pane.l, pane.t),
            preview = r0.preview.offset(pane.l, pane.t), more = r0.more.offset(pane.l, pane.t))
        // the 와이드 폴드 cover screen upright (user 12-05): the cover shrinks just enough that the plateau no longer covers
        // it, the side mirrors filling the gaps
        if (kind == WindowKind.SHORT_COVER && !inSplit && r.cover.b > r.card.t) {
            val s = (r.card.t - r.cover.t).coerceAtLeast(r.cover.w * 0.5f)
            r = r.copy(cover = Box.square(r.cover.cx - s / 2f, r.cover.t, s))
        }
        // (user 12-28 "가사 미리보기 시작점을 제목이랑 같은 열로": with the card's face off its rows reach further out
        // (PlateauRows.widen), and the lyrics' preview with them; it stayed where the card has its title, 8 to 16dp in from it)
        if (!face) r = r.copy(preview = Box(r.card.l + PlateauRows.BARE_SIDE, r.preview.t, r.card.r - PlateauRows.BARE_SIDE, r.preview.b))
        return r
    }

    /** The whole window has two columns: a video in the cover's has the 크게 button beside it, for the window's whole room. */
    fun wideStage(win: WindowSpec): Boolean =
        win.w > win.h && rest(WindowKind.of(win), win.box, win, inSplit = false).form == Classic.Form.TWO_COL

    /**
     * A foldable's inner screen held upright, the player over all of it: there a cover that is the middle square of a wider picture
     * stands whole (user 12-28 "좌우 충분하면 16:9 다 보여주게", "ㅇㅇ" to the unfolded screen). Its square alone, the picture's
     * sides beside it, was as large as the window let it be and lost a tenth of the picture at each side.
     */
    fun wholeCovers(win: WindowSpec): Boolean = win.w <= win.h && win.w >= WindowKind.WIDE_MIN_W && win.h >= WindowKind.WIDE_MIN_H &&
        win.nearSquare

    /** How much room for a whole wide cover ([VideoPlace.roomy]) the player over the window [win] has: none in the half that is left of it beside the lyrics or the queue. */
    private fun wholeRoom(kind: WindowKind, win: WindowSpec, p: Progress): Float =
        if (!wholeCovers(win)) 0f else if (kind == WindowKind.UPRIGHT_SINGLE) 1f else 1f - maxOf(p.lyrics, p.sheet)

    /** The share of the split ↔ whole-window way over which the mirror comes in full (b67). */
    const val MIRROR_WAY = 0.25f

    /** A phone on its side: the cover's column, of the window (old stageShare there). */
    const val PHONE_SIDE_COL = 0.4f

    /** The 와이드 폴드 cover screen on its side: the cover's column (user 12-05, 4:6). */
    const val SHORT_SIDE_COVER = 0.4f

    /**
     * [PlayerLayout.coverFoot] of a cover at rest with the preview's place at [preview]. In a narrow pane, where a long line in its
     * letters ([main]: the main screen's, LyricsPrefs) breaks into three, that goes up over its place: as far as those are high.
     * (12-27: by the letters alone, not by how high the place is: [Classic.Form.V4]'s is two small rows, and the line goes up past it.
     * On the tablet at 1:1 its letters began 30dp over the foot of the paper and the record)
     */
    private fun footOf(cover: Box, preview: Box, main: Boolean): Float {
        if (preview.h <= 1f || preview.l >= cover.r || preview.r <= cover.l || cover.h <= 0f) return 0f
        val letter = if (main) LyricsPrefs.MAIN_PREVIEW_SP else LyricsPrefs.Size.COVER_PREVIEW.baseSp
        val two = Classic.lineRoom()
        val high = lerp(two, maxOf(two, LINES_HIGH * letter), ((LINES_WIDE + 2f - preview.w / letter) / 2f).coerceIn(0f, 1f))
        return ((cover.b - preview.b + high) / cover.h).coerceIn(0f, 0.5f)
    }

    /** Three rows of the preview's line, and the pane they are broken by, in its letters' height. */
    private const val LINES_HIGH = 4.1f
    private const val LINES_WIDE = 14f

    /**
     * How far up [pic], the cover or a clip at rest, goes under the raised queue / info sheet (dp): until its middle is in the middle
     * of what is seen of it, from the pane's top [top] to the title's face in the raised block [mini] (user 2027-01-02 "앨범아트가
     * 전체가 보이는건 아니잖아? 근데 위부터 보이니까 어색해서": it stopped with its own top at the pane's, so the sheet left the top
     * third of it to see). Never so far that its mirror comes up over the sheet's head, and a picture with no more than that to
     * give goes to the pane's top as it did, so that only the picture is over the sheet (user 12-23).
     */
    fun sheetLift(pic: Box, top: Float, mini: Box): Float {
        val middle = pic.cy - (top + mini.t + PlateauRows.MINI_FACE) / 2f
        val most = pic.b - (mini.b + FLOAT + BEHIND_HEAD)
        return maxOf(0f, pic.t - top, minOf(middle, most))
    }

    /** A picture under the raised sheet reaches this far behind its head: past its round corners. */
    private const val BEHIND_HEAD = 30f

    private fun oneColumn(kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, r: Classic.Rest, inSplit: Boolean = false,
                          video: VideoPlace.At? = null, face: Boolean = true): PlayerLayout {
        val top = pane.t + win.insets.top
        val bottom = pane.b - win.insets.bottom - FLOAT
        val plateauFull = r.card
        // (the video's whole picture in the cover's place; the blurred cover page behind the lyrics stays the cover's)
        val big = VideoPlace.place(r.cover, pane, video)
        val coverBig = big.cover
        val thumb = Box.square(pane.l + THUMB_IN, top + 12f, THUMB)
        val l = p.lyrics
        // one ⋮ at the player's top right that never fades for the lyrics: on the lyrics page it comes down to the small
        // cover's middle and ＋ sits just left of it (old NowPlaying moreDy / plusDx; b27 user "삼점메뉴도 사라졌다 나타나게")
        val more = r.more.offset(0f, l * (thumb.cy - r.more.cy))
        // (user 12-23 20:47 KST "이거 올렸을때 미러도 같이 밀려서 앨범만 보여야지": under the coming sheet the cover goes up with
        // its mirror, the mirror over it out past the pane's top; the lyrics page's small cover stays and fades, thumbK)
        // the queue / info sheet over the lower two thirds, the strip at its head, the list under that; the player's block
        // stands right over the head, the cover or the clip above it (docs/CIDER_MOTION_PLAN.md 4; was: the block at the top)
        val head = maxOf(top + PlateauRows.SHEET_TOP, pane.t + PlateauRows.SHEET_SHARE * pane.h)
        val mini = Box(pane.l + FLOAT, head - FLOAT - m.mini, pane.r - FLOAT, head - FLOAT)
        val lift = p.sheet * (1f - l) * sheetLift(coverBig, pane.t, mini)
        val cover = lerp(coverBig, thumb, l).offset(0f, -lift)
        // (docs/LYRICS_CONTROLS_PLAN.md C1-C3, user 12-07 "영상처럼 띄웠다가 가사만": on the lyrics page the small plateau and
        // the buttons' row float over the lines and leave a while after the last touch, fading and dropping 12dp; the
        // queue raised from the lyrics always has its block)
        val hide = l * (1f - p.controls) * (1f - p.sheet)
        // (user 12-27 "플레이어 걍 좀 더 아래로 붙이자 핸들 치우고", on the lyrics page: the strip goes down out of the pane,
        // its handle with it, and the plateau comes down to the strip's foot line, where it stands with the strip off
        // (Classic.stripOff); the lines show that much further down. Was, 2.0.0 b68 P1-P2: the strip's top 20dp stayed)
        val drop = if (r.stripOn) maxOf(0f, r.strip.b - r.card.b - (if (r.faceOff) Classic.BARE_LIFT else 0f)) * l else 0f
        val stripDrop = if (r.stripOn) maxOf(0f, pane.b - r.strip.t) * l else 0f
        // (b67, user "축소 플래토 안하기로 했잖아": the lyrics page keeps the whole plateau, title rows and all, the one
        // plateau of every page; it still floats over the lines and leaves with the controls)
        val plateauLy = plateauFull.offset(0f, drop)
        val plateau = plateauLy.offset(0f, CONTROLS_DROP * hide)
        // the lines: 28dp in (old pad); in the unfolded split, where the full screen has them, in the big look (diff
        // items 26-27)
        val likeFull = inSplit && kind == WindowKind.FOLD_SPLIT
        val textL = if (likeFull) win.w / 2f + LyricsLook.FULL_IN else pane.l + LyricsLook.PAD
        val textR0 = if (likeFull) win.w - LyricsLook.FULL_IN else pane.r - LyricsLook.PAD
        // (12-27: over the tablet's player the lines are no wider than beside it, half of that pane: laid out once for
        // both, they only go along with the handle between the two)
        val textR = if (!inSplit) textR0 else SplitShare.panel(kind, win)?.let { minOf(textR0, textL + it - 2f * LyricsLook.PAD) } ?: textR0
        // queue · Aa · Sing: their foot 10dp over the small plateau, their right end max(12, the lines' left inset + 1)
        // in from the pane's edge (old drawSing0: t = viewport foot − 2 − h, viewport foot = miniTop − 8; r = w − max(12, pad + 1))
        val chipsR = pane.r - maxOf(12f, (if (likeFull) win.w / 2f + LyricsLook.FULL_CHIP_IN else pane.l + LyricsLook.CHIP_PAD) - pane.l + 1f) + CHIP_END
        // (2.5.0 round LB1, user 12-09: with the controls gone the buttons stay, down at the pane's foot; was: they left
        // with the plateau)
        val chipsUp = Box(pane.l + FLOAT, plateauLy.t - 8f - CHIPS_H, chipsR, plateauLy.t - 8f)
        val chipsDown = Box(pane.l + FLOAT, bottom - CHIPS_H, chipsR, bottom)
        val chips = lerp(chipsUp, chipsDown, hide)
        // (b42, user "가사 aa버튼 있는 열까지?": the lines show down to the buttons' own foot, 8dp over the small plateau,
        // the buttons floating over them at the right; they ended above the buttons' row)
        // (plan C4: laid out down to the foot whatever the controls do, so the lines are never laid out again; drawn down
        // to 8dp over the small plateau while it shows, to the foot once it has gone, lyricsFoot)
        val lyricsBox = Box(textL, thumb.b + 14f, textR, bottom)
        // (LB1: with the controls gone the lines end over the buttons' row, at the foot)
        val lyricsFoot = lerp(plateauLy.t - 8f, chipsDown.t - 4f, hide)
        // the sung line where the old viewport (to 8dp over the small plateau) had it, 22 % down (30 % big; on the
        // unfolded screen 30 % of the window under the status bar)
        val anchorY = if (likeFull) win.insets.top + LyricsLook.BIG_ANCHOR * (win.h - win.insets.top - win.insets.bottom)
            else lyricsBox.t + (plateauLy.t - 8f - lyricsBox.t) * LyricsLook.ANCHOR
        val s = p.sheet
        // (user 12-23 on the picture of the sheet, "이라믄 가사 작아질필요 없지 않나": the preview itself goes up with the block,
        // as large as it is and as wide, its text on the title's edge; was: it faded, a small one-line copy in the block)
        val raised = r.preview.offset(mini.l + (if (face) PlateauRows.PAD else PlateauRows.BARE_SIDE) - r.preview.l, mini.t + PlateauRows.MINI_LYRIC - r.preview.b)
        val stripUp = r.strip.offset(0f, head - r.strip.t)
        // (the queue raised from the lyrics page rises from the pane's foot)
        val stripLy = r.strip.offset(0f, stripDrop)
        val strip = lerp(stripLy, stripUp, s)
        // (docs/CIDER_MOTION_PLAN.md 6: one size all the way, hanging from the sheet's head, so the list is laid out once and only moved.
        // Was: from the pane's foot up, growing, laid out again on every frame)
        val sheetPanel = Box(pane.l, strip.b, pane.r, strip.b + pane.b - stripUp.b)
        return PlayerLayout(
            kind = kind, pages = null, pane = pane, band = null, handle = null,
            // (the small cover beside the title is a square again)
            cover = cover, coverLift = lift, sheet = sheetOf(cover), shape = lerp(big.shape, 1f, l),
            plateau = lerp(plateau, mini, s), plateauAlpha = 1f - hide, form = PlateauRows.Form.of(r),
            preview = lerp(r.preview, raised, s), previewRoom = raised.b - top - LYRIC_TOP,
            coverFoot = footOf(r.cover, r.preview, LyricsPrefs.mainSizes(win.w, win.h, kind == WindowKind.FOLD_SPLIT, !inSplit)),
            lyrics = lyricsBox, lyricsAlpha = l, lyricsFoot = lyricsFoot,
            lyricsSp = if (likeFull) LyricsLook.bigSp(win.w / 2f - 16f) else LyricsLook.SP,
            lyricsAnchor = anchorY - lyricsBox.t, coverRadius = THUMB_R * l,
            chips = chips, mini = mini, sheetPanel = sheetPanel, sheetTravel = stripLy.t - stripUp.t,
            // (b105, "가사화면에서 스크롤 업 했을때 겹침": the small plateau goes up to where the header row is, so the
            // header and the small cover leave with the sheet coming up, as ⋮ does)
            header = Box(thumb.r + 14f, thumb.t, more.l - 2f, thumb.b), headerAlpha = fadeIn(l) * (1f - s), chipsAlpha = fadeIn(l),
            thumbK = 1f - l * s,
            // (the strip fades with the lyrics as it goes down, what is inside it too; the queue's head shows it again)
            // (§1: with the strip off it shows only as the queue sheet's head, coming up from under the plateau with it)
            strip = strip, stripAlpha = if (r.stripOn) lerp(1f - l, 1f, s) else s, stripContent = 1f - l * (1f - s), stripWide = if (r.form == Classic.Form.V4) 1f else 0f, mirror = 1f - l,
            pour = l, pourAt = r.cover, queueAlpha = s,
            more = more, moreAlpha = 1f - s,
        )
    }

    /**
     * Cover column | plateau column: the old landStage. Lyrics open (old values, ref_layout.tsv *_lyrics):
     *  - wide ([Classic.Form.TWO_COL]): the cover at the top left at half the window, the whole card under it (user
     *    item 8: the plateau stays whole and the mirror on), the lyrics on the right above the strip at the right's foot;
     *  - phone on its side ([Classic.Form.PHONE_SIDE]): the cover stays, the card folds to one row at the cover's foot
     *    beside the strip, which stays; the lyrics fill the right above them.
     */
    private fun twoColumn(kind: WindowKind, pane: Box, win: WindowSpec, p: Progress, m: PlateauMetrics, r: Classic.Rest,
                          video: VideoPlace.At? = null): PlayerLayout {
        val top = pane.t + win.insets.top
        // (old panelRect.top with the buttons on ⋮'s row: 23dp over ⋮'s middle (the buttons' 8dp + half their 30), at most
        // 30dp under the status bar; the lines show from 40dp under it (old chipBand: 8 + 30 + 2), just under the buttons;
        // on a short window (old shortWindow, under 480dp: a phone on its side) from the panel's own top, the lines
        // reaching up beside the buttons. Ally QA 12-06: Next's lines started 7dp lower, 47 on a phone on its side)
        val panelTop = minOf(top + 30f, r.more.cy - CHIP_ROW_UP)
        // (2.5.0 round Q2, user 12-09: on a short window too the first line starts under the list / Aa / Sing row; it
        // ran up beside them, under the buttons)
        val lyricsTop = panelTop + CHIP_ROW_UP + CHIP_H / 2f + CHIP_FOOT
        // (the queue / info open in the right column as the lyrics do: old panelRect, no sheet on two columns)
        val l = maxOf(p.lyrics, p.sheet)
        val cover: Box
        val card: Box
        val strip: Box
        val lyricsBox: Box
        var formTo = PlateauRows.Form.of(r)
        var stage: Box? = null
        var melt = 0f
        var pane2 = Box(0f, 0f, 0f, 0f)
        // (the tablet's full window; its pane beside the pages never stands in two columns, 12-25)
        val tablet = kind.tablet && r.form == Classic.Form.TWO_COL
        // (the tablet's cover column's right edge: the mirror fills it beside a cover made smaller, b68 Z3)
        var tabletCol = Float.NaN
        var tabletVis = 0f
        // (its column holds only the small plateau, [Classic.columnCardFits])
        var small = false
        if (r.form == Classic.Form.V4) {
            // (b30, user "5:5도 안맞잖아" / "이 상황에서는 걍 커버랑 같은 화면을 렌더하면 되는건데": the left half is the cover
            // screen's player, the same one-column composition the split's pane shows, laid out for that half; the lyrics
            // or the queue take the right half; the mirror stays in the left half)
            // (b68 Y1–Y2, 12-25: a tablet's wide pane beside the pages the same way, half player and half panel (user
            // 12-27 "가사 폈을때 1대1"). On its way there from the player's own place too, where it is narrower than the two: the
            // lyrics keep the window's last third, and the player's half goes on out from under them. Halves of such a
            // pane had the lines laid out again for another width on every step, and the plateau narrower and wider again)
            val half = maxOf(pane.w * 0.5f, SplitShare.panel(kind, win) ?: 0f)
            val left = Box(pane.l, pane.t, pane.l + half, pane.b)
            val h = rest(kind, left, win, inSplit = true, stripOn = r.stripOn, volume = r.volume)
            cover = h.cover
            // (0.0.7 feedback 8, "전체화면 플래토 축소시 새로고침되고 요소 크기 바뀜": one plateau, the full window's card,
            // that only moves and narrows into the left half; its rows keep their sizes. Until 0.0.7 it crossfaded into the
            // split pane's card, other sizes and rows, on the way)
            card = Box(h.card.l, h.card.b - r.card.h, h.card.r, h.card.b)
            strip = h.strip
            // (beside the pages three stand side by side, and the cover ends where the player's part does: it melted out over
            // the queue's first button. User 12-28 "랜범버튼이 침범중이네")
            val bleed = if (kind.tablet) 0f else h.cover.w * Classic.LAND_BLEED_SHARE
            melt = (if (kind.tablet) TABLET_MELT else bleed) * l
            stage = Box(pane.l, pane.t, lerp(pane.r, left.r + bleed, l), pane.b)
            lyricsBox = Box(pane.r - half, lyricsTop, pane.r, pane.b - win.insets.bottom - 20f)
        } else if (r.form == Classic.Form.TWO_COL) {
            // (old stageShare: half and half; on the tablet's full window, old tabletFull, user 12-03 16:35 "두개 띄워서
            // 1:1:1": a third each with two panes open; with one, TABLET_ONE_PANE (4 : 6, b84))
            val half = pane.w * if (tablet) lerp(TABLET_ONE_PANE, 1f / 3f, p.pane2) else 0.5f
            val stripB = pane.b - win.insets.bottom - 20f
            if (tablet) {
                // (2.0.0 b68 item 22 Z1–Z3, user "탭 3분할, 플래토 삐져나옴" / "위에 플래토 크기랑 재생바 크기 안맞는것도": one
                // rule with the other two-column screens: the card 8dp in from the column's sides, never over the melt; the
                // strip right under it, its sides the card's; the cover over them, never covered. Was old tabletFull: the
                // card 26 … cover + 20, the strip under the right panes at the rest's place and width)
                // (user "축소 플래토 꺼내쓰자": the cover keeps the column's whole width; the card is the small plateau (no
                // title rows) to make the room. Only a window too short even for that still stands the cover smaller,
                // centred, the mirror at its sides)
                // (user 12-28 "여기 플레이어 디자인 축소판 이제 필요없지 않아?": the whole card, the one that stands under the cover
                // beside the pages ([Classic.Form.V4]), with one pane and with two, the cover as large as the room over it;
                // the small plateau only in a window that has no room for it)
                val vis = half * Classic.LAND_BLEED_SHARE
                val cardX = pane.l + FLOAT
                val cardW = half - 2f * FLOAT
                // (§1: the strip off, the card's foot on its line, the strip's box under it, hidden)
                val dock = if (r.stripOn) r.strip.h + Classic.STRIP_DOCK_GAP else 0f
                small = !Classic.columnCardFits(pane.w * TABLET_ONE_PANE, pane.w / 3f - 2f * FLOAT, stripB - dock - top, r.volume)
                fun cardHAt(two: Float) = if (small) PlateauRows.compactH(two) else Classic.v4CardH(r.volume)
                val cardH = cardHAt(p.pane2)
                if (!small) formTo = PlateauRows.Form(Classic.Form.V4, cardH, bare = !r.stripOn, volume = r.volume)
                card = Box(cardX, stripB - dock - cardH, cardX + cardW, stripB - dock)
                strip = Box(cardX, card.b + Classic.STRIP_DOCK_GAP, cardX + cardW, card.b + Classic.STRIP_DOCK_GAP + r.strip.h)
                // (user 12-28 "전체화면에서 3분할갈때 앨범이미지 덜컹임": the room over the cover comes all at once, none under
                // [Classic.TOP_SHARE_MIN_FREE] of it and half from there on, and was asked for on every frame, so with the column
                // on its way to a third the cover went down 24dp in one of them. Asked for where it rests, with one pane and with
                // two; between them the cover goes straight from the one to the other, its size and its place as one)
                fun coverAt(two: Float): Box {
                    val col = pane.w * lerp(TABLET_ONE_PANE, 1f / 3f, two)
                    val cardT = card.b - cardHAt(two)
                    val room = cardT - Classic.STAGE_CARD_GAP - top
                    val size = minOf(col, maxOf(col * 0.5f, room))
                    val band = Classic.floorPx(Classic.autoTopBand(maxOf(0f, room - size), 0.5f, 0f, Classic.TOP_SHARE_MIN_FREE), win.density)
                    return Box.square(pane.l + (col - size) / 2f, if (band > 0f) top + band else maxOf(pane.t, minOf(top, cardT - Classic.STAGE_CARD_GAP - size)), size)
                }
                cover = if (p.pane2 <= 0f) coverAt(0f) else if (p.pane2 >= 1f) coverAt(1f) else lerp(coverAt(0f), coverAt(1f), p.pane2)
                // (old tabletPanes: the first pane from past the column's melt (at least 16dp in) to the second's edge, 16dp
                // short of it; the second a third of the window, 16dp in on both sides, coming in from the right edge; both
                // down to where the strip's foot is, the strip being under the cover now)
                // (12-27: beside a second pane the first is as wide as beside the pages, from its column's own edge as there,
                // so that its lines and rows are never laid out for another width as the second one comes or goes; it was 46dp
                // narrower, the 8dp past the melt and the 16 before the second)
                val inset = lerp(maxOf(TABLET_PANE_IN, vis + 8f), 0f, p.pane2)
                val edge = lerp(pane.r, pane.l + half + (pane.w - half) / 2f, p.pane2)
                val first = SplitShare.panel(kind, win) ?: ((pane.w - SplitShare.BAND) / 3f)
                lyricsBox = Box(pane.l + half + inset, lyricsTop, edge - lerp(TABLET_PANE_IN, pane.w / 3f - first, p.pane2), stripB)
                // (old pane2Rect: from the first's top, the lyrics' or the list's)
                pane2 = Box(edge + TABLET_PANE_IN, lerp(top + LIST_TOP, panelTop, p.lyrics), edge + pane.w / 3f - TABLET_PANE_IN, stripB)
                tabletCol = pane.l + half
                tabletVis = vis
            } else {
                // (under the status bar, never onto the card; where the column has height to spare over the card, half of
                // it above the cover: old landStage band, topShare 1:1)
                val band = Classic.floorPx(Classic.autoTopBand(maxOf(0f, stripB - r.card.h - Classic.STAGE_CARD_GAP - top - half), 0.5f, 0f,
                    Classic.TOP_SHARE_MIN_FREE), win.density)
                val c = Box.square(pane.l, if (band > 0f) top + band else maxOf(pane.t, minOf(top, stripB - r.card.h - half)), half)
                strip = Box(pane.l + half + Classic.TWO_COL_M, stripB - r.strip.h, pane.r - Classic.TWO_COL_M, stripB)
                // (b42, user "플래토 좌우 사이즈가 다른데...? 이동하면서 내부 요소 정렬도 바뀜": half and half, the card under
                // the cover is the right column's own card, its width and its rows, moved: in the middle of the left half,
                // Classic.TWO_COL_M in on each side as the strip and the card at rest, 2.5.0 round Q1)
                val cardW = r.card.w
                val cardX = pane.l + (half - cardW) / 2f
                card = Box(cardX, stripB - r.card.h, cardX + cardW, stripB)
                cover = c
                lyricsBox = Box(pane.l + half, lyricsTop, pane.r, if (r.stripOn) strip.t - 8f else stripB)
            }
        } else {
            cover = r.cover
            // (2.5.0 round Q2, user 12-09, a bar phone on its side with the lyrics: the folded card in the left half and the
            // strip in the right, the same width, Classic.TWO_COL_M from the window's edge and from its middle each.
            // Was old phoneSide: the card at most the cover's column (0.4) less 48dp, the strip up to 420dp centred in
            // the right, so the two differed in width and in margins)
            val mid = pane.l + pane.w / 2f
            val m2 = Classic.TWO_COL_M
            // (user 12-12 "하단바는 앨범 크기만!": the folded card as wide as the cover over it, under it; it ran from the
            // window's edge to the middle, wider than the cover on both sides. Q2's same width as the strip is undone)
            // (at least TWO_COL_M from the window's edge where the cover reaches it)
            // (§1: the strip off, the folded card's foot on the card's foot line, the bottom)
            val foldT = if (r.stripOn) r.strip.t else r.card.b - PlateauRows.FOLD_H
            card = Box(maxOf(cover.l, pane.l + m2), foldT, cover.r, foldT + PlateauRows.FOLD_H)
            // (2.9.4, user 12-14 "지금 재생중 정렬" and "ㅇㅇ" to the mockup: the strip starts 2 × TWO_COL_M after the card,
            // no empty middle between them; its right end as before. Was 2.5.0 Q2: from the middle + TWO_COL_M)
            val rightCol = mid + m2
            strip = Box(minOf(card.r + 2f * m2, rightCol), r.strip.t, pane.r - m2, r.strip.b)
            // (old paneInset on a phone's side: the panel 16dp outside the strip's edges, which stand in the right column
            // (at most PHONE_STRIP_MAX wide); tied to the window's right edge it came 14dp further right than old on
            // 폴드 울트라's cover screen, and Aa / Sing with it: Ally QA 12-06. 2.10.2, user 12-14 "이제 가로 가사칸 먹는게
            // 이상한데" (2.9.4 had kept the lines in the right half, an empty band between the cover and them): the lines
            // take the strip's width, their first letter (LINE_IN into the text box) where the strip's own cover is, STRIP_ART_IN in)
            lyricsBox = Box(strip.l + STRIP_ART_IN - LyricsLook.LINE_IN - LyricsLook.BIG_PAD, lyricsTop, strip.r + PANEL_IN, if (r.stripOn) strip.t - 8f else r.card.b)
        }
        // (old wide lyrics: ≡ Aa Sing in one row with the player's ⋮, ending just left of its dots, on its middle;
        // diff item 25: Sing ran under ⋮)
        // (lyricsBox so far is the right column's panel; the lines run 26dp inside it, the big look, or on the unfolded
        // screen where its full screen has them: diff items 26-27)
        val panel = lyricsBox
        val unfolded = kind == WindowKind.FOLD_SPLIT
        // (0.0.8 b49 feedback 2: on the unfolded screen the lines start where the split's do, FULL_IN past the window's
        // middle; 16dp past the panel's edge they came 8dp further in, so the lines were laid out again on every expand)
        val textL = if (unfolded) win.w / 2f + LyricsLook.FULL_IN else panel.l + LyricsLook.BIG_PAD
        val textR = if (unfolded) win.w - LyricsLook.FULL_IN else panel.r - LyricsLook.BIG_PAD
        val text = Box(textL, panel.t, textR, panel.b)
        // (0.0.8 b49 feedback 6, user "aa, sing 버튼 삼점메뉴 가까이로": the row ends DOTS_GAP left of ⋮'s drawn dots in
        // every layout where they share ⋮'s row; it ended at the panel's inner pad, ~45dp short of the dots)
        // (2.0.0 b68 Z4, the tablet's 1:1:1: with a second pane the first one's buttons end at their own pane's edge, not by
        // ⋮ over the second pane, where the queue's or the second lyrics' buttons are; they move along as the second comes)
        val byDots = dotsLeft(r.more) - DOTS_GAP + CHIP_END
        val chipsR = if (tablet) lerp(byDots, minOf(byDots, panel.r), p.pane2) else byDots
        // (the buttons themselves on ⋮'s middle: they stand CHIP_FOOT over their row's foot. Ally QA 12-06: the row was
        // centred there, the buttons 3dp under it)
        val chipsB = r.more.cy + CHIP_H / 2f + CHIP_FOOT
        val chipsTop = Box(text.l, chipsB - CHIPS_H, chipsR, chipsB)
        // (the lyrics as the second pane, user 12-23 "가사쪽 버튼이 한줄 아래고": their buttons on the same row, by ⋮, which is
        // over that pane; they come in with it. They stood at the pane's own top, a row under ⋮)
        val chips2R = byDots + pane2.r - (pane.r - TABLET_PANE_IN)
        val pane2Chips = if (tablet) Box(pane2.l, chipsB - CHIPS_H, chips2R, chipsB) else pane2
        // (old anchorY: 0.30 of the panel from its own top, the buttons' band included)
        val anchorY = if (unfolded) win.insets.top + LyricsLook.BIG_ANCHOR * (win.h - win.insets.top - win.insets.bottom)
            else panelTop + (panel.b - panelTop) * LyricsLook.BIG_ANCHOR
        val fold = if (r.form == Classic.Form.PHONE_SIDE) l else 0f
        val form = PlateauRows.Form.of(r)
        // (b83 item 1, user's card 12-12 "미리보기 빼고 전체 플래토": a phone on its side (and the 와이드 폴드 cover screen on
        // its side) rests on the ordinary full card, as before 2.5.0 round P2, and draws no lyrics preview: the room above
        // the card was too small for it. P2's small plateau there is gone)
        val side = r.form == Classic.Form.PHONE_SIDE
        val restCard = r.card
        // (the user's card said lyrics need a sign there, "이럼 가사가 있다는걸 알려줄 방법이 필요해": the raised block's
        // one-line pill, MINI_LINE_GAP over the card, never over the status bar + 4dp: shorter there (its line drawn
        // smaller, as the raised block's), left out under PILL_MIN (폴드 울트라's cover screen on its side has 31dp)
        // 2.10.3, user 12-14 "요건 글자 너무 작네ㅡ 이것도 조절기능?": the line has its own size now (Settings > 가사,
        // 26sp at first), so the box takes the whole room up to the status bar + 4dp, its line at its foot; it was one
        // raised-block row tall, 37dp, the line shrunk into it)
        val pillB = r.card.t - PlateauRows.MINI_LINE_GAP
        val pillT = top + 4f
        val restPreview = if (!side) r.preview
            else if (pillB - pillT < PILL_MIN) Box(r.preview.l, pillB, r.preview.r, pillB)
            else Box(r.preview.l, pillT, r.preview.r, pillB)
        val coverNow = lerp(r.cover, cover, l)
        // (old landStage, outBleed: the whole cover up to its right edge; past it its mirror for a twentieth of its width,
        // melting out over the right column, which is the background alone from there. Ally QA 12-06, a phone on its side
        // with a cover of plain blocks: Next ran the side mirror over the whole right column, darker than old and the
        // cover's shapes behind the lyrics; on the wider two columns it cut the mirror off hard at the cover's edge)
        if (stage == null && !tabletCol.isNaN()) {
            // (b68 Z3: the column's own edge, the cover maybe narrower in its middle; its melt past it)
            val colR = maxOf(coverNow.r, lerp(r.cover.r, tabletCol, l))
            melt = lerp(r.cover.w * Classic.LAND_BLEED_SHARE, tabletVis, l)
            stage = Box(pane.l, pane.t, colR + melt, pane.b)
        } else if (stage == null) {
            // (Q1: on two columns the melt ends before the card, Classic.TWO_COL_MELT)
            melt = coverNow.w * Classic.LAND_BLEED_SHARE
            if (r.form == Classic.Form.TWO_COL) melt = minOf(melt, Classic.TWO_COL_MELT)
            stage = Box(pane.l, pane.t, coverNow.r + melt, pane.b)
        }
        // (the video's whole picture in the cover's column, which stays as wide as the cover makes it)
        val picture = VideoPlace.place(coverNow, Box(stage.l, stage.t, stage.r - melt, stage.b), video)
        return PlayerLayout(
            kind = kind, pages = null, pane = pane, band = null, handle = null,
            cover = picture.cover, sheet = sheetOf(picture.cover), shape = picture.shape,
            plateau = lerp(restCard, card, l), plateauFold = fold, plateauCompact = if (small) l else 0f, plateauNarrow = if (small) p.pane2 else 0f,
            form = if (l >= 1f) formTo else form, formTo = formTo, formK = if (l >= 1f) 0f else l,
            // (b30, user "가사창 계속 재생창 위 버튼 전부 겹쳐짐": the queue opened from the lyrics takes their place in the right
            // column, as old setPanel(2) did; the lyrics and their buttons go while it comes, and come back as it goes)
            preview = restPreview, coverFoot = if (side) 0f else footOf(r.cover, r.preview, LyricsPrefs.mainScreen(win.w, win.h)) * (1f - l), previewPill = side, lyrics = text, lyricsAlpha = p.lyrics * (1f - p.sheet),
            // (old setBig: the pane's own width on the tablet)
            lyricsSp = LyricsLook.bigSp(if (unfolded) win.w / 2f - 16f else if (tablet) panel.w else panel.w + 2f * PANEL_IN),
            lyricsAnchor = (anchorY - text.t).coerceIn(0f, text.h),
            chips = chipsTop, chipsAlpha = fadeIn(p.lyrics) * (1f - p.sheet),
            mini = Box(panel.l + PANEL_IN, top + FLOAT, panel.r - PANEL_IN, top + FLOAT + m.mini),
            // (the queue beside the cover: its buttons on ⋮'s row, see queueTop)
            // (0.0.7 feedback 6, "중침": beside the cover the queue and the song info keep PANEL_IN from the window's middle,
            // as 0.20.0, their outer side QUEUE_SIDE as the plateau's; until 0.0.7 they came QUEUE_SIDE from the middle)
            sheetPanel = Box(panel.l + (if (r.form == Classic.Form.TWO_COL && !tablet) PANEL_IN - QUEUE_SIDE else 0f), queueTop(r.more), panel.r, panel.b), queueAlpha = p.sheet, raise = 0f,
            strip = lerp(r.strip, strip, l), stripAlpha = if (r.stripOn) 1f else 0f, stripWide = 1f,
            more = r.more, moreAlpha = 1f,
            stage = stage, stageMelt = melt,
            // (old pane2Alpha: the second pane fades in over the last 70 % of its way in)
            pane2 = pane2, pane2Chips = pane2Chips, pane2Alpha = ((p.pane2 - 0.3f) / 0.7f).coerceIn(0f, 1f),
        )
    }

    /** The mirror canvas around a cover: the same factor everywhere, so it is never rebuilt for a new size. */
    fun sheetOf(cover: Box): Box {
        val e = cover.w * SHEET_EXTENT
        return Box(cover.l - e, cover.t - e, cover.r + e, cover.b + e)
    }
}
