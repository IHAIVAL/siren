package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.computedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.AppleMotion
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.browse.Press.pressable
import com.oneuibook.siren.next.layout.SidePage

internal const val TAG_ALBUM_HERO = "album_hero"
internal const val TAG_ALBUM_COVER = "album_cover"
internal const val TAG_ALBUM_PLAY = "album_play"
internal const val TAG_ALBUM_SHUFFLE = "album_shuffle"
internal const val TAG_ALBUM_ADD = "album_add"
internal const val TAG_ALBUM_ROW = "album_row"

/**
 * The album page's look (b83, user 12-12 "앨범창 디자인" with Apple Music's album page on a phone and on a 폴드 울트라):
 * the page in the cover's own colour, the text and buttons in whatever reads on it ([ArtistLook], the artist page's
 * rules). A narrow page has the cover across its top edge to edge (the moving cover over it), the round back, share and
 * ⋮ over it, the title, artist and year line centred under it; a wide one (from [ARTIST_WIDE_MIN], the artist page's
 * rule) has the cover on the left and the title, artist, year line, notes and buttons on its right. Both: shuffle · a
 * short wide play · ＋, the editor's notes, a thin line, then the songs with thin lines between them (the artist only
 * where it is not the album's, a wide page's in a column of its own with the length).
 */
object AlbumHead {
    /** The cover's main colour (its first corner colour, as the page wash reads them), kept per picture; null until read. */
    @Composable
    fun coverColour(url: String?): Int? = coverColours(url).firstOrNull()

    /** The cover's three colours, the main one first. */
    @Composable
    internal fun coverColours(url: String?): List<Int> {
        val kept = com.oneuibook.siren.next.keep.ColourKeep.of(LocalContext.current)
        // (a page whose picture changes for a larger one of it keeps its colour until that one's is known)
        val last = remember { arrayOf(emptyList<Int>()) }
        var col by remember(url) { mutableStateOf(url?.let { kept.get(it)?.toList() ?: last[0] }.orEmpty()) }
        last[0] = col
        val life = LocalPageLife.current
        DisposableEffect(url) {
            var live = true
            if (url != null) Images.load(url, 160) { b ->
                if (live && b != null) {
                    val c = com.oneuibook.siren.next.art.CoverPalette.corners(b.asAndroidBitmap()).take(3)
                    // (S4: all of the page changes with it; so once the page stands, not while it grows out of its tile, however long that takes)
                    if (c.isNotEmpty()) { life.land(soon = false) { if (live) col = c }; kept.put(url, c.toIntArray()) }
                }
            }
            onDispose { live = false }
        }
        return col
    }

    /** The wide form's cover side for a page [pageW] dp wide: 40 % of it, at most 380 dp. */
    fun wideSide(pageW: Float): Float = minOf(pageW * 0.4f, 380f)

    /** The second text on the cover's colour: the main text, fainter (Siren's fixed greys read badly on a colour). */
    fun soft(look: Look): Color = look.text.copy(alpha = 0.62f)

    /** "얼터너티브 · 2022": the album's first genre and its year, what of them is known. */
    fun meta(genre: String?, releaseDate: String): String =
        listOfNotNull(genre?.takeIf { it.isNotBlank() }, releaseDate.take(4).takeIf { it.length == 4 && it.all { c -> c.isDigit() } }).joinToString(" · ")

    /** What a head says and does: the names, the picture ([clip]: its moving one), the editor's notes, play and shuffle and what else there is. */
    class Words(val title: String, val artist: String, val meta: String, val cover: String?, val onPlay: () -> Unit, val onShuffle: () -> Unit,
                val onAdd: (() -> Unit)? = null, val clip: Clip? = null, val notes: AppleMotion.Notes? = null, val onNotes: () -> Unit = {},
                val onArtist: (() -> Unit)? = null)

    /** A narrow cover's lowest quarter into the page's colour, no line between them. */
    internal fun melt(bg: Color): Brush = Brush.verticalGradient(0f to bg.copy(alpha = 0f), 0.75f to bg.copy(alpha = 0f), 1f to bg)

    /** The first of the three buttons: its icon, its words ([tip]) and its tag. */
    class Lead(val icon: BIcon, val tip: Int, val tag: String)

    /** Shuffle · play · ＋ as wide as they are together, dp. */
    const val BUTTONS_W = 316f

    /** The parts of an album's head beside its songs ([SidePageFrame]). */
    internal fun parts(w: Words, pad: Float, tag: String?) = HeadParts(pad, true, w.onAdd != null, tag,
        cover = { seen ->
            Art(w.cover, Modifier.matchParentSize().testTag(TAG_ALBUM_COVER), RectangleShape, px = 1000, keep = true)
            if (seen) w.clip?.let { AlbumMotion.Layer(it, Modifier.matchParentSize()) }
        },
        names = { align, lines, told -> Names(w.title, w.artist, w.meta, w.onArtist, align, lines, told) },
        line = { ShortNames(w.title, w.artist, w.meta, w.onArtist) },
        buttons = { play, gap, slot -> Buttons(w.onPlay, w.onShuffle, w.onAdd, gap, slot, word = play == null || play >= SidePage.LOW_PLAY_WORD) },
        notes = w.notes?.let { n -> { AlbumNotesView.Lines(n, w.onNotes) } })

    /** The names in one row with the buttons (a low page): the title, under it the artist and the year, a line each. */
    @Composable
    private fun ShortNames(title: String, artist: String, meta: String, onArtist: (() -> Unit)?) {
        val look = LocalLook.current
        // (of an album's line only the year has room by its artist)
        val by = if (artist.isEmpty()) meta else meta.split(" · ").firstOrNull { it.length == 4 && it.all { c -> c.isDigit() } }.orEmpty()
        Column {
            BasicText(title, style = TextStyle(fontSize = 24.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            // (the year where all of the artist's name has room by it: the name is not cut short for it)
            Layout({
                if (artist.isNotEmpty()) BasicText(artist, if (onArtist != null) Modifier.pressable(Press.ROW, onArtist) else Modifier,
                    style = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (by.isNotEmpty()) BasicText(by, Modifier.padding(start = if (artist.isNotEmpty()) 8.dp else 0.dp),
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = soft(look)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }) { ms, c ->
                val shown = if (ms.size < 2 || ms[0].maxIntrinsicWidth(c.maxHeight) + ms[1].maxIntrinsicWidth(c.maxHeight) <= c.maxWidth) ms.size else 1
                val ps = ms.take(shown).reversed().fold(emptyList<Placeable>()) { made, m -> listOf(m.measure(Constraints(maxWidth = (c.maxWidth - made.sumOf { it.width }).coerceAtLeast(0)))) + made }
                val line = ps.maxOfOrNull { it[FirstBaseline] } ?: 0
                layout(ps.sumOf { it.width }, ps.maxOfOrNull { line - it[FirstBaseline] + it.height } ?: 0) {
                    var x = 0
                    for (p in ps) { p.place(x, line - p[FirstBaseline]); x += p.width }
                }
            }
        }
    }

    /**
     * The head, the narrow and the wide one in one ([wideness] 0 narrow, 1 wide, read while laying out and drawing): on
     * the split's way open or shut a page that is wide in the whole window and narrow beside the player runs from the one
     * into the other with the move (b92, user 12-12 "앨범 펼쳐지는 애니메이션 고장났다": the narrow head was kept to the
     * end, its edge-to-edge cover grew as wide as the window, then the wide head took its place). Narrow: the cover across
     * the top edge to edge, the names centred under it, then shuffle · play · ＋, then the notes. Wide: the cover on the
     * left, [wideSide] (its side in the wide form, dp, read while laying out; [wideSide] of the page's width), the names, notes and buttons on its right. The
     * narrow form is laid out for [narrowW] (the page's width beside the player; null: the page's own), so the cover only
     * ever grows or shrinks one way on the move; the wide form's buttons for [wideW] (the page's in the whole window; null:
     * the page's own), so play doesn't get narrower and wide again on it.
     */
    @Composable
    fun Head(words: Words, wideSide: () -> Float, narrowW: Dp?, wideW: Dp?, wideness: () -> Float) {
        val notes = words.notes
        val look = LocalLook.current
        val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + LocalPageHead.current.room
        val f = { wideness().coerceIn(0f, 1f) }
        // (the lines of the names from centred under each other to under the first one's start)
        val lines = remember(wideness) { object : Alignment.Horizontal {
            override fun align(size: Int, space: Int, layoutDirection: LayoutDirection): Int = ((space - size) / 2f * (1f - f())).roundToInt()
        } }
        val centred by remember(wideness) { computedStateOf { f() < 0.5f } }
        // (the narrow form's in a low window, [SidePage.OverCover]: told as it is laid out, read as it is drawn)
        val win = LocalWin.current?.takeIf { it.sides }
        val room = win?.let { it.h - LocalBarRoom.current }
        val small = remember { mutableFloatStateOf(0f) }
        Layout(content = {
            Box(Modifier.testTag(TAG_ALBUM_HERO).graphicsLayer {
                val w = maxOf(f(), small.floatValue)
                shape = RoundedCornerShape((14f * w).dp)
                this.clip = true
                shadowElevation = 12.dp.toPx() * w
            }) {
                Art(words.cover, Modifier.matchParentSize().testTag(TAG_ALBUM_COVER), RectangleShape, px = 1000, keep = true)
                words.clip?.let { AlbumMotion.Layer(it, Modifier.matchParentSize()) }
                Box(Modifier.matchParentSize().graphicsLayer { alpha = (1f - f()) * (1f - small.floatValue) }.melts(look, LocalVeil.current))
            }
            Names(words.title, words.artist, words.meta, words.onArtist, if (centred) TextAlign.Center else TextAlign.Start, lines)
            Buttons(words.onPlay, words.onShuffle, words.onAdd)
            if (notes != null) AlbumNotesView.Lines(notes, words.onNotes)
            Line(Modifier)
        }) { ms, c ->
            val w = f()
            fun mix(a: Float, b: Float) = a + (b - a) * w
            val W = c.maxWidth.toFloat()
            val N = narrowW?.toPx()?.coerceAtMost(W) ?: W
            val dp = density
            val side = wideSide() * dp
            val wideX = 32f * dp + side + 32f * dp
            val topW = top.toPx() + 72f * dp
            val textW = mix(N - 48f * dp, W - wideX - 32f * dp).roundToInt().coerceAtLeast(1)
            val names = ms[0 + 1].measure(Constraints(maxWidth = textW))
            // (no wider than what the wide form's cover leaves of the page, 12-24: at a page about 600 wide the ＋ was cut off)
            val buttons = ms[2].measure(Constraints(maxWidth = mix(N - 2 * BUTTONS_IN * dp, (wideW?.toPx() ?: W) - wideX - 16f * dp).roundToInt().coerceAtLeast(1)))
            val note = if (notes != null) ms[3].measure(Constraints.fixedWidth(mix(N, W - 12f * dp - wideX).roundToInt().coerceAtLeast(1))) else null
            val lineH = (0.7f * dp).roundToInt().coerceAtLeast(1)
            val line = ms.last().measure(Constraints.fixed(mix(N - 40f * dp, W - 64f * dp).roundToInt().coerceAtLeast(1), lineH))
            val noteH = note?.height?.toFloat() ?: 0f
            // narrow
            val over = SidePage.OverCover(N / dp, names.height / dp, room, top.value)
            small.floatValue = over.small
            val nNamesY = over.under * dp
            val nButtonsY = nNamesY + names.height + 16f * dp
            val nNotesY = nButtonsY + buttons.height + 10f * dp
            val nLineY = nNotesY + noteH + 4f * dp
            // wide
            val block = names.height + (if (note != null) 14f * dp + noteH else 0f) + 18f * dp + buttons.height
            val row = maxOf(side, block)
            val wCoverY = topW + (row - side) / 2f
            val wNamesY = topW + (row - block) / 2f
            val wNotesY = wNamesY + names.height + 14f * dp
            val wButtonsY = wNamesY + names.height + (if (note != null) 14f * dp + noteH else 0f) + 18f * dp
            val wLineY = topW + row + 26f * dp
            val size = mix(over.side * dp, side).roundToInt().coerceAtLeast(1)
            val hero = ms[0].measure(Constraints.fixed(size, size))
            val h = mix(nLineY + lineH + 6f * dp, wLineY + lineH + 6f * dp).roundToInt()
            layout(c.maxWidth, h) {
                hero.place(mix((N - over.side * dp) / 2f, 32f * dp).roundToInt(), mix(over.y * dp, wCoverY).roundToInt())
                names.place(mix((N - names.width) / 2f, wideX).roundToInt(), mix(nNamesY, wNamesY).roundToInt())
                buttons.place(mix((N - buttons.width) / 2f, wideX).roundToInt(), mix(nButtonsY, wButtonsY).roundToInt())
                note?.place(mix(0f, wideX - 20f * dp).roundToInt(), mix(nNotesY, wNotesY).roundToInt())
                line.place(mix(20f * dp, 32f * dp).roundToInt(), mix(nLineY, wLineY).roundToInt())
            }
        }
    }

    @Composable
    private fun Names(title: String, artist: String, meta: String, onArtist: (() -> Unit)?, align: TextAlign, lines: Alignment.Horizontal, told: ((Int) -> Unit)? = null) {
        val look = LocalLook.current
        Column(horizontalAlignment = lines) {
            BasicText(title, style = TextStyle(fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, color = look.text, textAlign = align),
                maxLines = 2, overflow = TextOverflow.Ellipsis, onTextLayout = told?.let { t -> { r -> t(r.lineCount) } })
            if (artist.isNotEmpty()) BasicText(artist, Modifier.padding(top = 2.dp).then(if (onArtist != null) Modifier.pressable(Press.ROW, onArtist) else Modifier),
                style = TextStyle(fontSize = 21.sp, lineHeight = 26.sp, color = look.text, textAlign = align), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta.isNotEmpty()) BasicText(meta, Modifier.padding(top = 4.dp),
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = soft(look), textAlign = align), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    /** Over the songs they keep as far from a narrow page's edges as its rows do, dp (only there: beside the songs, in a low page and in the previews they have the room they are given). */
    internal const val BUTTONS_IN = 16

    /**
     * Shuffle · play · ＋ (the ＋ puts the songs in a shared playlist, the page's old ⋯), squircles like the artist page's:
     * [BUTTONS_W] together, or as wide as they are told to be, play giving way or filling up; [gap] dp between them.
     * Where there is no ＋, [slot] of its place is kept (all of it: play stays in the middle of the narrow head's row).
     * [word]: play has its word by the glyph. [lead]: what stands where shuffle is, and [adds] what ＋ says there (a song of
     * the preview feed: ♡, and one song to add).
     */
    @Composable
    internal fun Buttons(onPlay: () -> Unit, onShuffle: () -> Unit, onAdd: (() -> Unit)?, gap: () -> Float = { SidePage.OVER_GAP }, slot: () -> Float = { 1f }, word: Boolean = true,
                         lead: Lead = Lead(BIcon.SHUFFLE, R.string.shuffle, TAG_ALBUM_SHUFFLE), adds: Int = R.string.upl_add_all) {
        val look = LocalLook.current
        val round = look.text.copy(alpha = 0.14f)
        Layout({
            Box(Modifier.testTag(lead.tag).pressable(Press.ICON, onShuffle, stringResource(lead.tip)).background(round, SquircleShape),
                contentAlignment = Alignment.Center) { Icon(lead.icon, look.text, Modifier.size(22.dp)) }
            val on = if (ArtistLook.contrast(0xFFFFFFFF.toInt(), look.accent.toArgbInt()) >= ArtistLook.contrast(0xFF000000.toInt(), look.accent.toArgbInt())) Color.White else Color.Black
            Row(Modifier.testTag(TAG_ALBUM_PLAY).pressable(Press.BUTTON, onPlay, if (word) null else stringResource(R.string.play)).background(look.accent, SquircleShape),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.PLAY_SMALL, on, Modifier.size(20.dp), size = 17f)
                if (word) BasicText(stringResource(R.string.play), Modifier.padding(start = 6.dp), style = TextStyle(fontSize = Type.BUTTON, fontWeight = FontWeight.SemiBold, color = on), maxLines = 1)
            }
            if (onAdd != null) Box(Modifier.testTag(TAG_ALBUM_ADD).pressable(Press.ICON, onAdd, stringResource(adds)).background(round, SquircleShape),
                contentAlignment = Alignment.Center) { Icon(BIcon.PLUS, look.text, Modifier.size(22.dp)) }
        }) { ms, c ->
            val one = 52.dp.roundToPx()
            val g = gap().dp.roundToPx()
            val w = if (c.hasFixedWidth) c.maxWidth else minOf(2 * one + 2 * g + 176.dp.roundToPx(), c.maxWidth)
            val end = if (ms.size > 2) one + g else ((one + g) * slot()).roundToInt()
            val play = (w - one - g - end).coerceAtLeast(0)
            val s = ms[0].measure(Constraints.fixed(one, one))
            val p = ms[1].measure(Constraints.fixed(play, one))
            val a = ms.getOrNull(2)?.measure(Constraints.fixed(one, one))
            layout(w, one) {
                s.place(0, 0)
                p.place(one + g, 0)
                a?.place(one + g + play + g, 0)
            }
        }
    }

    @Composable
    fun Line(modifier: Modifier) {
        val look = LocalLook.current
        Box(modifier.fillMaxWidth().height(0.7.dp).background(look.text.copy(alpha = 0.16f)))
    }

    /**
     * A song of the album: its number, its name (the artists under it only where they are not the album's own; on a
     * wide page in a column of their own, then the length), the ✓, ⋮; a thin line under it from the name on. [timed]: the
     * length in a row that isn't wide too (the songs beside the cover, [SidePageFrame]).
     */
    @Composable
    fun Song(t: BrowseItem, n: Int, liked: Boolean, albumArtist: String, wide: Boolean, timed: Boolean = false, onClick: () -> Unit) {
        val look = LocalLook.current
        val menu = LocalItemMenu.current
        val more = if (menu != null && (t.isTrack || ItemMenu.isYtmSong(t))) ({ menu(t) }) else null
        val own = remember(t.subtitle, albumArtist) { ByLine.same(t.subtitle, albumArtist) }
        val way = LocalRowWay.current
        Column(Modifier.fillMaxWidth().then(way?.width ?: Modifier).testTag(TAG_ALBUM_ROW)) {
            Row(Modifier.fillMaxWidth().pressable(Press.ROW, onClick, onLong = more).padding(start = if (wide) 28.dp else 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                // (12-12 item 2: the player's song's number becomes the playing bars, its title in the accent)
                val now = LocalNowPlaying.current
                val active = now?.matches(t) == true
                val ahead = if (t.isTrack) aheadOf(t.uri) else com.oneuibook.siren.next.ytm.YtmFallback.Ahead.PLAYS
                val faint = aheadAlpha(ahead)
                Box(Modifier.width(34.dp), contentAlignment = Alignment.CenterStart) {
                    if (active) PlayingBars(now!!.playing, look.accent, Modifier.size(18.dp, 22.dp))
                    else BasicText("$n", style = TextStyle(fontSize = 16.sp, color = soft(look)))
                }
                Column(Modifier.weight(if (wide) 0.55f else 1f).padding(end = 8.dp).graphicsLayer { alpha = faint }) {
                    BasicText(t.title, style = TextStyle(fontSize = 17.sp, color = if (active) look.accent else look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!wide && !own) BasicText(t.subtitle, Modifier.padding(top = 2.dp), style = Type.rowSub.copy(color = soft(look)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (wide) {
                    BasicText(if (own) "" else t.subtitle, Modifier.weight(0.45f).padding(end = 12.dp), style = TextStyle(fontSize = 16.sp, color = soft(look)),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (t.durationMs > 0) BasicText(length(t.durationMs), Modifier.padding(end = 8.dp), style = TextStyle(fontSize = Type.LENGTH, color = soft(look)))
                }
                RowTail {
                    if (timed && !wide && t.durationMs > 0) BasicText(length(t.durationMs), (way?.length ?: Modifier).padding(end = 8.dp),
                        style = TextStyle(fontSize = Type.LENGTH, color = soft(look)), maxLines = 1)
                    AheadMark(ahead, soft(look))
                    if (liked) Icon(BIcon.CHECK, look.accent, Modifier.size(24.dp), size = 16f)
                    if (more != null) Icon(BIcon.MORE_V, soft(look), Modifier.size(40.dp).pressable(Press.ICON, more, tip = stringResource(R.string.a11y_more)), size = 18f)
                    else Spacer(Modifier.width(14.dp))
                }
            }
            Line(Modifier.padding(start = if (wide) 62.dp else 50.dp, end = if (wide) 28.dp else 16.dp).then(way?.line ?: Modifier))
        }
    }

    fun length(ms: Long): String { val s = ms / 1000; return "${s / 60}:" + (s % 60).toString().padStart(2, '0') }

    private fun Color.toArgbInt(): Int = ((alpha * 255 + 0.5f).toInt() shl 24) or ((red * 255 + 0.5f).toInt() shl 16) or
        ((green * 255 + 0.5f).toInt() shl 8) or (blue * 255 + 0.5f).toInt()
}
