package com.oneuibook.siren.next.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.BIcons
import com.oneuibook.siren.next.browse.BrowseModel
import com.oneuibook.siren.next.browse.SearchScope
import com.oneuibook.siren.next.browse.SearchTrace
import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.ci.FrameStats
import com.oneuibook.siren.next.layout.Box as LBox
import com.oneuibook.siren.next.look.androidCanvas
import com.oneuibook.siren.next.look.frosted
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

/** The most frames the keyboard's way up is watched for (a second at 240 Hz and some). */
private const val RISE_FRAMES = 300
/** How long after them the parts of the last frames have been told ([FrameStats.between]). */
private const val RISE_TOLD_MS = 200L

private fun ink(dark: Boolean) = Color(if (dark) 0xFFFCFCFF else 0xFF010102)
private fun ink2(dark: Boolean) = Color(if (dark) 0xFF99999E else 0xFF77777A)

/**
 * What the search field has wherever it stands (the bottom bar's pill that turns into it, a pill of its own at the pages'
 * foot, the top of the tablet's library column): the finger's and the keyboard's way into it, its glyph and its ✕.
 */
internal class SearchPen(val m: BrowseModel, val typing: FieldFocus, val motion: FieldMotion, val dark: Boolean, private val accent: Color,
                         private val focus: FocusRequester, private val keys: State<SoftwareKeyboardController?>) {
    /** Into the field, with the keyboard. */
    fun write() { typing.back(); runCatching { focus.requestFocus() }; keys.value?.show() }

    /** The finger on its glyph, its ✕ ([x] dp, as [at] is) or beside its letters. */
    fun tap(x: Float, at: LBox) {
        val clear = x >= at.r - Dock.SEARCH_CLOSE_W
        if (clear && m.search.text.isEmpty()) m.closeSearch()
        else {
            if (clear) m.search.type("")
            write()
        }
    }

    /**
     * Search mode, [searchK] of the way in: the glyph at the field's left, ✕ at the pill's right end, old drawTabs' G style;
     * while the field is typed in the glyph takes the accent and the glass is a shade lighter, and the ✕ stands on a soft
     * ground of its own once there is something to take away. [glyph]: how much of the glyph shows, where it stays outside
     * search too.
     */
    fun DrawScope.marks(pill: LBox, searchK: Float, glyph: Float = shown(searchK)) {
        val dp = density
        val sa = shown(searchK)
        val on = motion.on
        val has = motion.has
        if (on > 0f && sa > 0.01f) drawRoundRect(Color.White.copy(alpha = (if (dark) 0.05f else 0.30f) * on * sa), Offset(pill.l * dp, pill.t * dp), Size(pill.w * dp, pill.h * dp), CornerRadius(minOf(pill.h / 2f, Dock.CARD_R) * dp))
        val cx = pill.r - Dock.SEARCH_CLOSE_IN
        if (has > 0f && sa > 0.01f) drawRoundRect(ink(dark).copy(alpha = clearGround(dark) * has * sa), Offset((cx - 16f) * dp, (pill.cy - 16f) * dp), Size(32f * dp, 32f * dp), CornerRadius(11f * dp))
        drawIntoCanvas {
            if (glyph > 0.01f) BIcons.draw(it.androidCanvas, BIcon.SEARCH, (pill.l + 25f) * dp, pill.cy * dp, 20f * dp, lerp(ink2(dark), accent, on).copy(alpha = glyph).toArgb())
            if (sa > 0.01f) BIcons.draw(it.androidCanvas, BIcon.CLOSE, cx * dp, pill.cy * dp, (18f - 3f * has) * dp, lerp(ink2(dark), ink(dark), has).copy(alpha = sa).toArgb())
        }
    }

    private fun shown(searchK: Float) = ((searchK - 0.25f) / 0.75f).coerceIn(0f, 1f)

    /** The letters, in the pill [at]; [k]: how far it is in search mode; [down]: moved down by this much, px. */
    @Composable
    fun Field(at: LBox, k: State<Float>, modifier: Modifier, down: () -> Float) {
        val focusOf = LocalFocusManager.current
        // (a search sent leaves the field: with the focus still in it the system may bring the keyboard up again by itself)
        SearchField(m.search, scopeLabel(m.search.scope(m.mode)), motion, typing, dark, accent, { typing.away(); keys.value?.hide(); focusOf.clearFocus(force = true) }, { com.oneuibook.siren.next.browse.Keys.goHome() },
            modifier.offset((at.l + Dock.SEARCH_FIELD_IN).dp, (at.cy - 24f).dp)
                .requiredSize((at.w - Dock.SEARCH_FIELD_IN - Dock.SEARCH_CLOSE_W).coerceAtLeast(1f).dp, 48.dp)
                .graphicsLayer { translationY = down(); alpha = ((k.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }
                .focusRequester(focus).testTag(Dock.TAG_SEARCH_FIELD))
    }

    /** Its ✕ in the pill [at], for who presses without a finger on it. */
    @Composable
    fun Close(at: LBox) {
        val has by remember(m) { computedStateOf { m.search.text.isNotEmpty() } }
        Box(Modifier.place(LBox(at.r - Dock.SEARCH_CLOSE_W, at.t, at.r, at.b)).testTag(BarParts.TAG).part(stringResource(if (has) R.string.a11y_clear else R.string.close)) { tap(at.r, at) })
    }

    /**
     * The search tab is there ([on]): the field takes the keyboard if it is to be written in
     * ([com.oneuibook.siren.next.browse.SearchState.writing]), and gives it back when search is left, a page is opened from
     * the results, or the player stands over it. [stays]: the field does not go with the search page; gone into over a page
     * of the results, it goes back to them.
     */
    @Composable
    fun Comes(on: Boolean, playing: () -> Boolean, seen: () -> Boolean = { true }, stays: Boolean = false) {
        val hz = LocalView.current.display?.refreshRate?.takeIf { it >= 30f } ?: 60f
        val focusOf = LocalFocusManager.current
        val open = on && m.searching
        val input = LocalInputModeManager.current
        val front = LocalWindowInfo.current
        LaunchedEffect(m, typing) { snapshotFlow { typing.on }.drop(1).collect { m.search.writing = it } }
        // (the keyboard was put away and the window is left, for another app or a menu: the focus goes too, else the
        // system brings the keyboard up as the window is there again)
        LaunchedEffect(typing, front) { snapshotFlow { front.isWindowFocused }.drop(1).collect { if (!it && typing.focused && !typing.on) focusOf.clearFocus(force = true) } }
        if (stays) LaunchedEffect(m, typing, input) { snapshotFlow { typing.focused }.collect {
            if (it && m.tab == Tab.SEARCH && !m.searching && input.inputMode != InputMode.Keyboard) m.show(Tab.SEARCH, emptyList())
        } }
        LaunchedEffect(open, seen) { snapshotFlow(seen).collectLatest { there ->
            if (!there) { if (typing.on) { m.search.writing = false; focusOf.clearFocus(force = true) } }
            else if (open) {
                if (!m.search.writing || typing.on) return@collectLatest
                val where = SearchTrace.Where(SearchTrace.opens(), results = m.search.committed != null, playing = playing())
                withFrameMillis { }; runCatching { focus.requestFocus() }; keys.value?.show()
                // (search speed plan S0: the frames dropped while the keyboard comes up)
                val frames = SearchTrace.Frames((1e9 / hz).toLong())
                var left = RISE_FRAMES
                while (frames.ms < SearchTrace.RISE_MS && left-- > 0) withFrameNanos { frames.frame(it) }
                // (what those frames' time went into is told a moment after they are shown)
                delay(RISE_TOLD_MS)
                val cost = SearchTrace.Cost.of(FrameStats.between(frames.from, frames.to), (1e9 / hz).toLong())
                SearchTrace.rose(frames.result(cost, where))
            } else {
                m.search.writing = false
                if (typing.focused) focusOf.clearFocus(force = true)
                keys.value?.hide()
            }
        } }
    }
}

@Composable
internal fun rememberSearchPen(m: BrowseModel, dark: Boolean, accent: Color): SearchPen {
    val focus = remember { FocusRequester() }
    val keys = rememberUpdatedState(LocalSoftwareKeyboardController.current)
    // (search field plan 4.1: the focus and the letters are read as the bar is drawn, never as it is composed, R10)
    val typing = remember { FieldFocus() }
    typing.Watch()
    val motion = rememberFieldMotion(m.search, { typing.on }, { m.search.text.isNotEmpty() })
    return remember(m, typing, motion, dark, accent) { SearchPen(m, typing, motion, dark, accent, focus, keys) }
}

/**
 * The search field in a glass pill of its own at [at] over the pages' foot, where the tabs are beside the pages: by the bar
 * standing at the right, and by the tablet's icons ([LibrarySide]). [over]: over the keyboard; [down], [gone]: under the
 * player coming over the pages, how far down it is, px, and whether it is out of the window.
 */
@Composable
internal fun SearchPill(pen: SearchPen, at: LBox, k: State<Float>, back: HazeState?, glow: List<Int>?, over: Modifier, down: () -> Float = { 0f }, gone: () -> Boolean = { false }) {
    Box(over.place(at).graphicsLayer { translationY = down(); alpha = if (gone()) 0f else 1f }
        .frosted(back, RoundedCornerShape(minOf(at.h / 2f, Dock.CARD_R).dp), pen.dark, alpha = { k.value }, wash = glow)
        .pointerInput(pen, at) { detectTapGestures { pen.tap(at.l + it.x / density, at) } })
    Canvas(over.fillMaxSize().graphicsLayer { translationY = down(); alpha = if (gone()) 0f else 1f }) { with(pen) { marks(at, k.value) } }
    pen.Field(at, k, over, down)
    val there by remember(k) { computedStateOf { k.value > 0.5f } }
    if (there && !gone()) Box(over) { pen.Close(at) }
}

/**
 * Whether the search field is being typed in ([on]): it has the focus, and its keyboard was not put away since (after a
 * search sent, or by the person; the focus stays then, so a turn or a fold of the phone finds the field as it was).
 */
internal class FieldFocus {
    var focused by mutableStateOf(false)
    private var putAway by mutableStateOf(false)
    val on: Boolean get() = focused && !putAway
    fun away() { putAway = true }
    fun back() { putAway = false }

    @Composable
    fun Watch() {
        val ime = WindowInsets.ime
        val dens = LocalDensity.current
        LaunchedEffect(ime, dens) {
            // (where no keyboard ever shows, a PC or one of keys, nothing is put away)
            snapshotFlow { ime.getBottom(dens) > 0 }.drop(1).collect { up -> putAway = !up }
        }
    }
}

/** What the search field says it is for: where it looks. */
internal fun scopeLabel(s: SearchScope): Int = when (s) {
    SearchScope.ALL -> R.string.search_in_all
    SearchScope.LOCAL -> R.string.search_in_local
    SearchScope.SPOTIFY -> R.string.search_in_spotify
    SearchScope.YTM -> R.string.search_in_ytm
}

/** The search field in the pill. The typed text is read here alone: a letter composes the field, not the bar (search speed plan R10). */
@Composable
internal fun SearchField(s: com.oneuibook.siren.next.browse.SearchState, label: Int, motion: FieldMotion, typing: FieldFocus, dark: Boolean, accent: Color,
                         sent: () -> Unit, /** To what was found, with the keyboard. */ toPage: () -> Unit, modifier: Modifier) {
    val hint = stringResource(R.string.search_hint)
    val name = stringResource(label)
    val style = fieldStyle(ink(dark), 16.sp)
    val empty by remember(s) { computedStateOf { s.text.isEmpty() } }
    val caret by remember(typing, accent) { computedStateOf { SolidColor(if (typing.on) accent else Color.Transparent) } }
    LaunchedEffect(s) { snapshotFlow { s.text }.collect { s.typed() } }
    // (as the PC's: Esc takes the words first; Back is as it was)
    DisposableEffect(s, typing) {
        val clear = { (typing.focused && s.text.isNotEmpty()).also { if (it) s.type("") } }
        com.oneuibook.siren.next.browse.Keys.clears = clear
        onDispose { if (com.oneuibook.siren.next.browse.Keys.clears === clear) com.oneuibook.siren.next.browse.Keys.clears = null }
    }
    BasicTextField(s.field, modifier.onFocusChanged { typing.focused = it.isFocused; typing.back() }
        // (keys of a real keyboard after the one on the screen was put away)
        .onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown && it.key != Key.Back) typing.back()
            val down = it.type == KeyEventType.KeyDown
            when {
                it.key == Key.DirectionDown || it.key == Key.DirectionUp -> { if (down) toPage(); true }
                else -> false
            }
        },
        lineLimits = TextFieldLineLimits.SingleLine, textStyle = style, cursorBrush = caret,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), onKeyboardAction = { s.submit(); sent() },
        decorator = { inner -> FieldLines(name, motion, style, ink2(dark), accent, hint, Color(if (dark) 0x66EBEBF5 else 0x4D3C3C43), { empty }, Modifier.fillMaxSize()) { inner() } })
}
