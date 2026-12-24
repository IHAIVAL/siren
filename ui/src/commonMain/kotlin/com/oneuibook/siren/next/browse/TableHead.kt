package com.oneuibook.siren.next.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.browse.Press.pressable

internal const val TAG_DESK_HEAD = "desk_head"
internal const val TAG_DESK_STRIP = "desk_strip"
internal const val TAG_DESK_PLAY = "desk_play"
internal const val TAG_DESK_SHUFFLE = "desk_shuffle"
internal const val TAG_DESK_LIKE = "desk_like"
internal const val TAG_DESK_MORE = "desk_more"
internal const val TAG_TABLE_FIND = "table_find"

/**
 * What stands over a table's page once its head is scrolled away ([PageFrame]): the title, ▶ and the find field in a thin
 * row, the columns' names ([names]) under it.
 */
@Stable
internal class TableTop(val t: TrackTable, val title: String, val side: Dp, val onPlay: () -> Unit, val names: @Composable () -> Unit) {
    /** The page has the window's row with ‹ › over it: none of its own. */
    var slim = false
    /** Px from the page's top to the thin row, and to its foot, where the names are pinned. */
    var from = 0f
    var pin = 0f

    fun place(slim: Boolean, from: Float, bar: Float, density: Float) {
        this.slim = slim; this.from = from; pin = from + bar
        t.over = pin + TrackTable.HEAD_DP * density
        t.pinned = ::pinned
        t.folded = { fold() >= 0.5f }
    }

    fun pinned(): Boolean = t.songs.isNotEmpty() && t.headY() <= pin

    /** How much of the thin row is there, 0..1: it comes as the head's last bit goes under it. */
    fun fold(): Float {
        if (t.songs.isEmpty()) return if (t.list.firstVisibleItemIndex > 0) 1f else 0f
        return ((pin + 40f * t.px - t.headY()) / (24f * t.px)).coerceIn(0f, 1f)
    }

    /** Down to where, px, the page's own ground covers the list, and over how much more it fades. */
    fun ground(): Float = if (pinned()) t.over else if (slim) from + (pin - from) * fold() else pin
    fun fade(): Float = if (pinned()) 1f else maxOf(1f, minOf(8f * t.px, t.headY() - pin))

    companion object { const val SLIM_DP = 48f }
}

/** The thin row, with the page's back button and account picture where the window has no row of its own. */
@Composable
internal fun TableStrip(top: TableTop, state: LazyListState, modifier: Modifier, onBack: (() -> Unit)?, avatar: (@Composable () -> Unit)?) {
    val look = LocalLook.current
    val up by remember(top) { computedStateOf { top.fold() > 0f } }
    Row(modifier.then(if (up) Modifier.scrollable(state, Orientation.Vertical, reverseDirection = true) else Modifier), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) Icon(BIcon.BACK, look.text, Modifier.padding(start = 16.dp).size(44.dp)
            .pressable(Press.ICON, onBack, tip = stringResource(R.string.a11y_back)).semantics { contentDescription = "back" }, size = 24f)
        if (up) Row(Modifier.weight(1f).testTag(TAG_DESK_STRIP).graphicsLayer { alpha = top.fold() }.padding(start = if (onBack != null) 6.dp else top.side + 8.dp, end = top.side),
            verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                BasicText(top.title, Modifier.weight(1f, fill = false), style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (top.t.songs.isNotEmpty()) Box(Modifier.padding(horizontal = 12.dp).size(32.dp).pressable(Press.ICON, top.onPlay, tip = stringResource(R.string.play), mark = Mark.ROUND)
                    .background(look.accent, CircleShape), contentAlignment = Alignment.Center) { Icon(BIcon.PLAY_SMALL, look.onAccent, Modifier.size(20.dp), size = 14f) }
            }
            if (top.t.songs.isNotEmpty()) TableFind(top.t, Modifier.width(168.dp), { top.t.folded() })
        } else Spacer(Modifier.weight(1f))
        if (avatar != null) Box(Modifier.testTag(TAG_AVATAR).padding(end = 16.dp)) { avatar() }
    }
}

/** A button of the head beside ▶ and shuffle. */
internal class HeadButton(val icon: BIcon, val label: String, val tag: String = "", val on: Boolean = false, val press: () -> Unit)

/**
 * The head of a table's page: its cover at the left; [kind], [title], who made it ([by]) and [facts] beside it, and
 * under them ▶, shuffle, the page's [buttons] and the find field.
 */
@Composable
internal fun DeskHead(t: TrackTable, does: TableDoes, kind: String, title: String, facts: String, by: String = "", onBy: (() -> Unit)? = null,
                      buttons: List<HeadButton> = emptyList(), note: String = "", onNote: () -> Unit = {}, cover: @Composable BoxScope.() -> Unit) {
    val look = LocalLook.current
    val w = pageW()
    // (a low window has its room for the songs: a handheld's with the player as a bar shows two more of them)
    val big = w >= TableCols.BIG_FROM && rememberWin().h >= BIG_H
    val side = TableCols.side(w)
    val size = if (big) 208.dp else 132.dp
    val quiet = look.quiet
    Row(Modifier.fillMaxWidth().testTag(TAG_DESK_HEAD).padding(start = side, end = side, top = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.size(size), content = cover)
        Column(Modifier.weight(1f).padding(start = 20.dp)) {
            BasicText(kind, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = quiet), maxLines = 1)
            BasicText(title, Modifier.padding(top = 2.dp), style = TextStyle(fontSize = if (big) 44.sp else 28.sp, fontWeight = FontWeight.Bold, color = look.text, letterSpacing = (-0.02).em),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (by.isNotEmpty() || facts.isNotEmpty()) Row(Modifier.padding(top = 4.dp)) {
                val line = Type.caption
                if (by.isNotEmpty()) BasicText(by, Modifier.weight(1f, fill = false).then(if (onBy != null) Modifier.pressable(Press.ROW, onBy, mark = Mark.BUTTON) else Modifier),
                    style = if (onBy != null) line.copy(color = look.text, fontWeight = FontWeight.SemiBold) else line.copy(color = quiet), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(if (by.isNotEmpty() && facts.isNotEmpty()) " · $facts" else facts, style = line.copy(color = quiet), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (big && note.isNotEmpty()) BasicText(note, Modifier.padding(top = 6.dp).pressable(Press.ROW, onNote, mark = Mark.BUTTON).testTag("album_notes"),
                style = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, color = quiet), maxLines = 1, overflow = TextOverflow.Ellipsis)
            HeadButtons(t, w - side.value * 2 - size.value - 20f, big, { t.playAll(does) }, { t.shuffle(does) }, buttons)
        }
    }
}

/** dp of a window's height from where on a wide page has the large cover. */
private const val BIG_H = 760f

/** dp of the head's buttons with a word on them, as far as the words of the three languages go. */
private const val PLAY_W = 100f
private const val SHUFFLE_W = 122f
private const val FIND_MIN = 120f

/** [room]: dp they have. The find field is a button first where there is none for it. */
@Composable
private fun HeadButtons(t: TrackTable, room: Float, big: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit, buttons: List<HeadButton>) {
    val look = LocalLook.current
    val some = t.songs.isNotEmpty()
    val icons = buttons.size * 40f + 24f
    val word = room - PLAY_W - SHUFFLE_W - icons >= FIND_MIN
    val field = room - PLAY_W - 38f - icons >= FIND_MIN
    var open by remember { mutableStateOf(t.finding) }
    val asked = remember { intArrayOf(t.asked) }
    LaunchedEffect(t.asked) { if (asked[0] != t.asked) { asked[0] = t.asked; if (!t.folded()) open = true } }
    val row = open && !field
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).height(38.dp).graphicsLayer { alpha = if (some) 1f else 0.4f }, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.height(38.dp).testTag(TAG_DESK_PLAY).pressable(Press.BUTTON, { if (some) onPlay() }).background(look.accent, PILL).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(BIcon.PLAY_SMALL, look.onAccent, Modifier.size(18.dp), size = 15f)
            BasicText(stringResource(R.string.play), Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.onAccent), maxLines = 1)
        }
        if (!row) {
            Spacer(Modifier.width(8.dp))
            val label = stringResource(R.string.shuffle)
            Row(Modifier.height(38.dp).testTag(TAG_DESK_SHUFFLE).pressable(Press.BUTTON, { if (some) onShuffle() }, label.takeIf { !word }).background(look.ground, PILL)
                .then(if (word) Modifier.padding(horizontal = 16.dp) else Modifier.width(38.dp)), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.SHUFFLE, look.text, Modifier.size(18.dp), size = 15f)
                if (word) BasicText(label, Modifier.padding(start = 6.dp), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = look.text), maxLines = 1)
            }
            Spacer(Modifier.width(4.dp))
            for (b in buttons) Icon(b.icon, if (b.on) look.accent else look.text, Modifier.padding(start = 2.dp).size(38.dp).testTag(b.tag).pressable(Press.ICON, b.press, tip = b.label), size = 20f)
        }
        Spacer(if (row) Modifier.width(10.dp) else Modifier.weight(1f))
        if (some) when {
            field -> TableFind(t, Modifier.padding(start = 8.dp).width(if (big) 240.dp else minOf(168f, room - PLAY_W - (if (word) SHUFFLE_W else 38f) - icons).dp), { !t.folded() }, hint = big)
            row -> TableFind(t, Modifier.weight(1f), { !t.folded() }, first = true, left = { open = false })
            else -> Icon(BIcon.SEARCH, look.text, Modifier.size(38.dp).testTag(TAG_TABLE_FIND).pressable(Press.ICON, { open = true }, tip = stringResource(R.string.table_find)), size = 19f)
        }
    }
}

private val PILL = RoundedCornerShape(19.dp)

/**
 * "목록에서 찾기": the table shows what has its words. [mine]: Ctrl+F is for this one of the page's two; [first]: it has
 * the keyboard from the start; [left]: it is empty and the keyboard is elsewhere.
 */
@Composable
internal fun TableFind(t: TrackTable, modifier: Modifier, mine: () -> Boolean, hint: Boolean = false, first: Boolean = false, left: () -> Unit = {}) {
    val look = LocalLook.current
    val quiet = look.quiet
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val asked = remember { intArrayOf(if (first) t.asked - 1 else t.asked) }
    val had = remember { booleanArrayOf(false) }
    LaunchedEffect(t.asked) {
        if (asked[0] == t.asked) return@LaunchedEffect
        asked[0] = t.asked
        if (mine()) { runCatching { focus.requestFocus() }; t.field.edit { selectAll() } }
    }
    val label = stringResource(R.string.table_find)
    val text = TextStyle(fontSize = 13.sp, color = look.text)
    BasicTextField(t.field, modifier.height(34.dp).focusRequester(focus).testTag(TAG_TABLE_FIND).semantics { contentDescription = label }
        .onFocusChanged { if (it.isFocused) had[0] = true else if (had[0]) { had[0] = false; if (!t.finding) left() } }
        .onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when (e.key) {
                Key.Escape -> { if (t.field.text.isEmpty()) manager.clearFocus() else t.clear(); true }
                // (on into the list: its first song, and Enter again plays it)
                Key.DirectionDown, Key.Enter, Key.NumPadEnter -> { manager.clearFocus(); t.pickFirst(); true }
                else -> false
            }
        },
        textStyle = text, lineLimits = TextFieldLineLimits.SingleLine, cursorBrush = SolidColor(look.accent),
        decorator = TextFieldDecorator { line ->
            Row(Modifier.fillMaxSize().background(look.ground, RoundedCornerShape(17.dp)).padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(BIcon.SEARCH, quiet, Modifier.size(15.dp))
                Box(Modifier.weight(1f).padding(start = 8.dp)) {
                    if (t.field.text.isEmpty()) BasicText(label, style = text.copy(color = quiet), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    line()
                }
                if (t.field.text.isNotEmpty()) Icon(BIcon.CLOSE, quiet, Modifier.size(26.dp).pressable(Press.ICON, { t.clear() }, tip = stringResource(R.string.search_clear)), size = 11f)
                else if (hint) BasicText("Ctrl F", Modifier.padding(end = 8.dp), style = TextStyle(fontSize = 11.sp, color = look.text3), maxLines = 1)
                else Spacer(Modifier.width(8.dp))
            }
        })
}

/** The head's cover: [url] with the album's moving cover over it. */
@Composable
internal fun BoxScope.HeadCover(url: String?, clip: Clip? = null) {
    val shape = RoundedCornerShape(14.dp)
    Art(url, Modifier.matchParentSize().testTag(TAG_ALBUM_COVER), shape, px = 640, rim = true)
    if (clip != null) AlbumMotion.Layer(clip, Modifier.matchParentSize().clip(shape))
}

/** The same for a list that has no cover: its glyph over the accent. */
@Composable
internal fun BoxScope.HeadTile(icon: BIcon) {
    val c = LocalLook.current.accent
    Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(lerp(c, Color.White, 0.22f), lerp(c, Color.Black, 0.18f))), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, Color.White, Modifier.fillMaxSize(0.4f))
    }
}

/** "24곡 · 1시간 32분". */
@Composable
internal fun songsLine(songs: List<BrowseItem>, episodes: Boolean = false): String {
    if (songs.isEmpty()) return ""
    return listOf(stringResource(if (episodes) R.string.n_episodes else R.string.n_tracks, songs.size), lengthLine(songs)).filter { it.isNotEmpty() }.joinToString(" · ")
}

/** "1시간 32분". */
@Composable
internal fun lengthLine(songs: List<BrowseItem>): String {
    val mins = (songs.sumOf { it.durationMs } / 60000).toInt()
    return if (mins >= 60) stringResource(R.string.np_mine_hm, mins / 60, mins % 60) else if (mins > 0) stringResource(R.string.n_minutes, mins) else ""
}

/** What is written on the accent. */
internal val Look.onAccent: Color get() = if (page != null && accent.luminance() > 0.6f) Color.Black else Color.White
