package com.oneuibook.siren.next.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Press
import com.oneuibook.siren.next.browse.Press.pressable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/*
 * The text fields' one look (docs/SEARCH_FIELD_PLAN.md, user's card 12-23 "나 · 라벨이 안에"): the label stands inside, as
 * large as the text while the field is empty and left alone, small over the line once it is typed in or holds something.
 * The bottom bar's search field draws its own glass and glyphs and takes the label from here; every other field is a
 * [SirenField].
 */

/** Where a field's parts are on their way: the label over the line ([up]), the accent ([on]), the ✕'s ground ([has]); 0..1, read as they are drawn. */
@Stable
class FieldMotion(on: Boolean, has: Boolean) {
    private val upK = Animatable(if (on || has) 1f else 0f)
    private val onK = Animatable(if (on) 1f else 0f)
    private val hasK = Animatable(if (has) 1f else 0f)
    val up: Float get() = upK.value
    val on: Float get() = onK.value
    val has: Float get() = hasK.value

    internal suspend fun follow(on: () -> Boolean, has: () -> Boolean) = kotlinx.coroutines.coroutineScope {
        fun go(k: Animatable<Float, *>, to: () -> Boolean) = launch {
            snapshotFlow(to).collectLatest { t -> (if (t) 1f else 0f).let { if (k.targetValue != it || k.value != it) k.animateTo(it, tween(MS)) } }
        }
        go(upK) { on() || has() }
        go(onK, on)
        go(hasK, has)
    }

    companion object { const val MS = 150 }
}

/** [on]: the field is being typed in; [has]: there is something in it. Neither composes the caller when it changes. */
@Composable
fun rememberFieldMotion(key: Any, on: () -> Boolean, has: () -> Boolean): FieldMotion {
    val m = remember(key) { Snapshot.withoutReadObservation { FieldMotion(on(), has()) } }
    val onNow = rememberUpdatedState(on)
    val hasNow = rememberUpdatedState(has)
    LaunchedEffect(m) { m.follow({ onNow.value() }, { hasNow.value() }) }
    return m
}

/**
 * A field's letters: every line is as tall as one with 한글 in it. Left to the fonts a line of Latin letters is lower, and
 * the label over it would move as the first 한글 is typed.
 */
internal fun fieldStyle(color: Color, size: TextUnit) = TextStyle(color = color, fontSize = size, lineHeight = 1.45.em,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

/** A field's label and, under its small form, the [line] that is typed ([hint] faint on it while [empty]). Moving, only layers change: no text is laid out again. */
@Composable
internal fun FieldLines(label: String, motion: FieldMotion, style: TextStyle, rest: Color, accent: Color, hint: String, faint: Color,
                        empty: () -> Boolean, modifier: Modifier = Modifier, oneLine: Boolean = true, line: @Composable () -> Unit) {
    val small = TextStyle(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    Layout({
        BasicText(label, style = style.copy(color = rest), maxLines = 1, overflow = TextOverflow.Ellipsis)
        // (the same words again, small and bolder: one fades into the other on the way)
        BasicText(label, Modifier.clearAndSetSemantics { }, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis, color = { lerp(rest, accent, motion.on) })
        Box {
            if (hint.isNotEmpty() && empty()) BasicText(hint, style = style.copy(color = faint), maxLines = if (oneLine) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
            line()
        }
    }, modifier) { (bigM, smallM, lineM), c ->
        val loose = Constraints(maxWidth = c.maxWidth)
        val big = bigM.measure(loose)
        val top = smallM.measure(loose)
        val gap = 1.dp.roundToPx()
        val over = top.height + gap
        val typed = lineM.measure(Constraints(minWidth = c.maxWidth, maxWidth = c.maxWidth,
            maxHeight = if (c.hasBoundedHeight) (c.maxHeight - over).coerceAtLeast(0) else Constraints.Infinity))
        val all = over + typed.height
        val h = c.constrainHeight(maxOf(all, big.height))
        layout(c.maxWidth, h) {
            val y = (h - all) / 2
            val restY = (h - big.height) / 2f
            val less = if (big.height > 0) top.height.toFloat() / big.height else 1f
            fun androidx.compose.ui.graphics.GraphicsLayerScope.at(size: Float) {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = size; scaleY = size
                translationY = restY + (y - restY) * motion.up
            }
            big.placeWithLayer(0, 0) { at(1f + (less - 1f) * motion.up); alpha = 1f - motion.up }
            top.placeWithLayer(0, 0) { at(1f / less + (1f - 1f / less) * motion.up); alpha = motion.up }
            typed.placeWithLayer(0, y + over) { alpha = motion.up }
        }
    }
}

/**
 * A text field of the app's pages and sheets. [state] is the field's; the app reads it, and writes into it only a text
 * that differs (한글 and かな are put together in it, see [com.oneuibook.siren.next.browse.SearchState.field]).
 * One line: 56dp tall, a ✕ while it holds something, or with [secret] dots and, with [eye], one that shows them. [lines] multi:
 * the label stays small over the text, which is [least]..[most] tall and has no ✕ (a long text would be gone at a tap).
 */
@Composable
fun SirenField(
    state: TextFieldState, label: String, modifier: Modifier = Modifier, hint: String = "", secret: Boolean = false, eye: Boolean = true,
    lines: TextFieldLineLimits = TextFieldLineLimits.SingleLine, least: Dp = 0.dp, most: Dp = Dp.Infinity, size: TextUnit = 16.sp,
    keyboard: KeyboardOptions = KeyboardOptions.Default, input: InputTransformation? = null, onEnter: (() -> Unit)? = null,
) {
    val look = LocalLook.current
    val single = lines == TextFieldLineLimits.SingleLine
    val focus = remember { FocusRequester() }
    var focused by remember(state) { mutableStateOf(false) }
    var shown by remember(state) { mutableStateOf(false) }
    val has by remember(state) { computedStateOf { state.text.isNotEmpty() } }
    val motion = rememberFieldMotion(state, { focused }, { !single || has })
    val style = fieldStyle(look.text, size)
    val decorator = TextFieldDecorator { inner ->
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 14.dp, end = if (single) 6.dp else 14.dp, top = if (single) 6.dp else 8.dp, bottom = if (single) 6.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            FieldLines(label, motion, style, look.text2, look.accent, hint, look.text3, { !has }, Modifier.weight(1f), oneLine = single) {
                Box(Modifier.fillMaxWidth().heightIn(least, most), propagateMinConstraints = true) { inner() }
            }
            if (secret && eye) Icon(if (shown) BIcon.EYE else BIcon.EYE_OFF, look.text2, Modifier.size(40.dp)
                .pressable(Press.ICON, { shown = !shown }, label = stringResource(if (shown) R.string.field_hide else R.string.field_show)), size = 20f)
            else if (!secret && single && has) Box(Modifier.size(40.dp).graphicsLayer { alpha = motion.has }
                .pressable(Press.ICON, { state.clearText(); focus.requestFocus() }, label = stringResource(R.string.search_clear)), contentAlignment = Alignment.Center) {
                Icon(BIcon.CLOSE, look.text, Modifier.size(28.dp).background(look.text.copy(alpha = clearGround(look.dark)), RoundedCornerShape(10.dp)), size = 13f)
            }
        }
    }
    val field = modifier.fillMaxWidth().background(look.chip, RoundedCornerShape(14.dp)).focusRequester(focus).onFocusChanged { focused = it.isFocused }
    val enter = onEnter?.let { f -> androidx.compose.foundation.text.input.KeyboardActionHandler { f() } }
    if (secret) BasicSecureTextField(state, field, inputTransformation = input, textStyle = style, cursorBrush = SolidColor(look.accent), onKeyboardAction = enter,
        keyboardOptions = keyboard.copy(autoCorrectEnabled = false, keyboardType = androidx.compose.ui.text.input.KeyboardType.Password),
        textObfuscationMode = if (shown) TextObfuscationMode.Visible else TextObfuscationMode.Hidden, decorator = decorator)
    else BasicTextField(state, field, inputTransformation = input, textStyle = style, cursorBrush = SolidColor(look.accent), onKeyboardAction = enter,
        keyboardOptions = keyboard, lineLimits = lines, decorator = decorator)
}

/** The ink of the soft ground under a field's ✕, by theme. */
internal fun clearGround(dark: Boolean) = if (dark) 0.13f else 0.08f

/**
 * [q] written into this field from outside it, and only when it differs from what is there; the caret goes to its end, or
 * with [end] false to its start (a long text is seen from there).
 */
fun TextFieldState.put(q: String, end: Boolean = true) {
    if (!text.contentEquals(q)) edit { replace(0, length, q); if (end) placeCursorAtEnd() else placeCursorBeforeCharAt(0) }
}

/** [f] after each change of this field's letters (its caret's moves are none); what the field held at first is not told. */
@Composable
fun TextFieldState.onTyped(f: (String) -> Unit) {
    val now = rememberUpdatedState(f)
    LaunchedEffect(this) { snapshotFlow { text.toString() }.drop(1).collect { now.value(it) } }
}

/** At most [max] letters: what goes over is cut off, as from a long text pasted in (the platform's own limit would take none of it). */
class CutAt(private val max: Int) : InputTransformation {
    override fun TextFieldBuffer.transformInput() { if (length > max) replace(max, length, "") }
}
