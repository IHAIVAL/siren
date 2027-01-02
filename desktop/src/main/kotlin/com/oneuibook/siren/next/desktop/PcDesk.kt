package com.oneuibook.siren.next.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.AskButton
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Desk
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.desktop.design.Dialog
import com.oneuibook.siren.next.desktop.design.DIALOG
import com.oneuibook.siren.next.desktop.design.DialogButtons
import com.oneuibook.siren.next.desktop.design.DialogField
import com.oneuibook.siren.next.desktop.design.DialogFound
import com.oneuibook.siren.next.desktop.design.DialogHead
import com.oneuibook.siren.next.desktop.design.DialogLine
import com.oneuibook.siren.next.desktop.design.DialogRow
import com.oneuibook.siren.next.desktop.design.DialogText
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.WIDE_DIALOG
import com.oneuibook.siren.next.desktop.design.NOTCH
import com.oneuibook.siren.next.desktop.design.Over
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.Times
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.wheel
import com.oneuibook.siren.next.ui.Glyph
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** The window's mouse and keyboard, for the shared screens. */
class PcDesk : Desk() {
    /** How many text fields are being typed into: one, or none. */
    private var fields = 0
    val typing: Boolean get() = fields > 0
    override val takes = Takes(over = Times.LIGHT_IN, left = Times.LIGHT_OUT, down = Times.PRESS_IN, up = Times.PRESS_OUT, ring = Times.HOVER)

    /** Around everything with a text field in it: knows when one is typed into. */
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    fun Fields(content: @Composable () -> Unit) = InterceptPlatformTextInput(typed, content)

    @OptIn(ExperimentalComposeUiApi::class)
    private val typed = PlatformTextInputInterceptor { request, next ->
        fields++
        try { next.startInputMethod(request) } finally { fields-- }
    }

    @Composable override fun Bar(list: LazyListState, modifier: Modifier, ink: Color) = Bar(rememberScrollbarAdapter(list), list, modifier, ink)
    @Composable override fun Bar(page: ScrollState, modifier: Modifier, ink: Color) = Bar(rememberScrollbarAdapter(page), page, modifier, ink)

    /** A thin bar, there while the mouse is over its [page] and while that moves, and wider with the mouse at it. (Compose draws none where everything fits.) */
    @OptIn(ExperimentalComposeUiApi::class)
    @Composable
    private fun Bar(of: ScrollbarAdapter, page: ScrollableState, modifier: Modifier, ink: Color) {
        val at = remember { MutableInteractionSource() }
        val near by at.collectIsHoveredAsState()
        val held by at.collectIsDraggedAsState()
        val wide by animateDpAsState(if (near || held) 10.dp else 4.dp, tween(120), label = "bar")
        val scope = rememberCoroutineScope()
        val there by remember(page) { derivedStateOf { page in Over.pages || page.isScrollInProgress } }
        val seen by animateFloatAsState(if (there || near || held) 1f else 0f, tween(if (there) 90 else 240), label = "bar seen")
        Box(modifier.graphicsLayer { alpha = seen }.then(Unasked).width(14.dp).hoverable(at).testTag(TAG_BAR)
            // (it lies over the list, which does not hear the wheel here)
            .onPointerEvent(PointerEventType.Scroll) { e ->
                val by = e.changes.first()
                if (by.isConsumed || by.scrollDelta.y == 0f) return@onPointerEvent
                by.consume()
                scope.launch { of.scrollTo((of.scrollOffset + by.scrollDelta.y * NOTCH.dp.toPx()).coerceIn(0.0, (of.contentSize - of.viewportSize).coerceAtLeast(0.0))) }
            }, contentAlignment = Alignment.CenterEnd) {
            VerticalScrollbar(of, Modifier.fillMaxHeight().padding(end = 2.dp, top = 2.dp, bottom = 2.dp),
                style = ScrollbarStyle(minimalHeight = 36.dp, thickness = wide, shape = RoundedCornerShape(4.dp), hoverDurationMillis = 120,
                    unhoverColor = ink.copy(alpha = 0.28f), hoverColor = ink.copy(alpha = 0.5f)), interactionSource = at)
        }
    }

    override fun wheel(page: ScrollableState): Modifier = Modifier.wheel(page)

    @Composable override fun Ask(key: String, title: String, subtitle: String, art: String?, onClose: () -> Unit, wide: Boolean, lines: Int, rows: @Composable ((dismiss: () -> Unit) -> Unit)) =
        Dialog(key, title, subtitle, art, onClose, if (wide) WIDE_DIALOG else DIALOG, lines = maxOf(2, lines)) { rows(it) }
    @Composable override fun AskRow(title: String, icon: BIcon, art: String?, color: Color?, glyph: Glyph?, onClick: () -> Unit) = DialogRow(title, icon, art, color, glyph, onClick)
    @Composable override fun AskHead(text: String) = DialogHead(text)
    @Composable override fun AskLine(text: String, modifier: Modifier, faint: Boolean) = DialogLine(text, modifier, faint)
    @Composable override fun AskFound(title: String, about: String, modifier: Modifier, onClick: () -> Unit) = DialogFound(title, about, modifier, onClick)
    @Composable override fun AskField(state: TextFieldState, label: String, action: String, modifier: Modifier, icon: BIcon?, hint: String, multi: Boolean, done: () -> Unit) =
        DialogField(state, label, action, modifier, icon, hint, multi, done)
    @Composable override fun AskText(state: TextFieldState, label: String, hint: String, modifier: Modifier, done: () -> Unit) = DialogText(state, label, hint, modifier, done)
    @Composable override fun AskButtons(all: List<AskButton>, foot: Boolean) = DialogButtons(all, foot)

    /** The words of the button the mouse rests on, or the song it goes to, under it (over it at the window's foot, and where the tip is to be over it). */
    @Composable
    fun Tips() {
        val now = tip
        // (they fade out as they were)
        var last by remember { mutableStateOf<Tip?>(null) }
        if (now != null) last = now
        val seen = remember { Animatable(0f) }
        LaunchedEffect(now != null) { seen.animateTo(if (now != null) 1f else 0f, tween(if (now != null) 90 else 70)); if (now == null) last = null }
        val t = last ?: return
        val look = LocalLook.current
        val shape = RoundedCornerShape(9.dp)
        val box = Modifier.layout { m, c ->
            val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
            val edge = 8.dp.roundToPx()
            layout(c.maxWidth, c.maxHeight) {
                val x = (t.at.center.x - p.width / 2f).roundToInt().coerceIn(edge, maxOf(edge, c.maxWidth - p.width - edge))
                val under = t.at.bottom.roundToInt() + 6.dp.roundToPx()
                val over = t.at.top.roundToInt() - 6.dp.roundToPx() - p.height
                // (a low small window has room for some at neither side: those are not shown)
                if (!t.over && under + p.height + edge <= c.maxHeight) p.place(x, under) else if (over >= 0) p.place(x, over)
            }
        }.graphicsLayer { alpha = seen.value }.testTag(TAG_TIP).shadow(6.dp, shape).background(if (look.dark) Color(0xFF2C2C2E) else Color.White, shape)
            .border(0.8.dp, look.cardRim, shape)
        val song = t.song
        if (song == null) BasicText(t.text, box.padding(horizontal = 10.dp, vertical = 6.dp), style = TextStyle(fontSize = 12.sp, color = look.text), maxLines = 1)
        else Row(box.padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Art(song.art, Modifier.size(36.dp), RoundedCornerShape(6.dp), px = 160)
            Column(Modifier.padding(start = 10.dp).widthIn(max = 240.dp)) {
                Words(song.word, ink(11f, look.text2, line = 1.25f))
                Words(song.title, ink(13f, look.text, STRONG, line = 1.25f))
                if (song.artist.isNotEmpty()) Words(song.artist, ink(Sizes.SMALL, look.text2, line = 1.25f))
            }
        }
    }

    /** What the mouse carries, beside the pointer. */
    @Composable
    fun Load() {
        val c = carried ?: return
        val look = LocalLook.current
        val shape = RoundedCornerShape(11.dp)
        Row(Modifier.offset { IntOffset((c.at.x + 14.dp.toPx()).roundToInt(), (c.at.y + 10.dp.toPx()).roundToInt()) }.testTag(TAG_LOAD).shadow(10.dp, shape)
            .background(if (look.dark) Color(0xFF2C2C2E) else Color.White, shape).border(0.8.dp, look.cardRim, shape).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (c.count > 1) BasicText(c.count.toString(), Modifier.padding(end = 8.dp).background(look.accent, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 1.dp),
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White))
            BasicText(c.text, Modifier.widthIn(max = 220.dp), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    /** A bar asks for no height of its own: what stands beside it (a menu) is asked how high it would be, and Compose's bar has no answer. */
    private object Unasked : LayoutModifier {
        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val p = measurable.measure(constraints)
            return layout(p.width, p.height) { p.place(0, 0) }
        }
        override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = 0
        override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = 0
        override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = 0
        override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = 0
    }

    companion object {
        const val TAG_BAR = "desk_bar"
        const val TAG_TIP = "desk_tip"
        const val TAG_LOAD = "desk_load"
    }
}
