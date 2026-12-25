package com.oneuibook.siren.next.desktop.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.SquircleShape

/** One line to type in, 32 high: [icon] and [hint] in it, [end] at its right. [enter]: the key of that name. [secret]: dots in place of what is typed. */
@Composable
internal fun Field(state: TextFieldState, hint: String, modifier: Modifier = Modifier, icon: BIcon? = null, focus: FocusRequester = remember { FocusRequester() }, action: ImeAction = ImeAction.Default,
                   focused: (Boolean) -> Unit = {}, enter: () -> Unit = {}, secret: Boolean = false, end: @Composable RowScope.() -> Unit = {}) {
    val look = LocalLook.current
    var on by remember { mutableStateOf(false) }
    val style = ink(13.5f, look.text)
    val field = modifier.height(Sizes.CONTROL.dp).focusRequester(focus).onFocusChanged { if (it.isFocused != on) { on = it.isFocused; focused(on) } }.named(hint)
    val decorator = TextFieldDecorator { line ->
        Row(Modifier.fillMaxSize().background(look.field, SquircleShape).border(if (on) 1.5.dp else 1.dp, if (on) look.accent else look.cardRim, SquircleShape).padding(start = 11.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, look.text2, Modifier.padding(end = 8.dp).size(16.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (state.text.isEmpty()) Words(hint, style.copy(color = look.text2))
                line()
            }
            end()
        }
    }
    val keys = KeyboardOptions(imeAction = action)
    if (secret) BasicSecureTextField(state, field, textStyle = style, cursorBrush = SolidColor(look.accent), keyboardOptions = keys.copy(autoCorrectEnabled = false, keyboardType = KeyboardType.Password), onKeyboardAction = { enter() },
        textObfuscationMode = TextObfuscationMode.Hidden, decorator = decorator)
    else BasicTextField(state, field, textStyle = style, lineLimits = TextFieldLineLimits.SingleLine, cursorBrush = SolidColor(look.accent), keyboardOptions = keys, onKeyboardAction = { enter() }, decorator = decorator)
}

/** Several lines to type in, at least [high] dp of them and growing with what is written up to twice that; more goes on inside. */
@Composable
internal fun Area(state: TextFieldState, hint: String, modifier: Modifier = Modifier, high: Int = 140) {
    val look = LocalLook.current
    var on by remember { mutableStateOf(false) }
    val style = ink(13.5f, look.text, line = 1.45f)
    BasicTextField(state, modifier.heightIn(high.dp, (high * 2).dp).onFocusChanged { on = it.isFocused }.named(hint), textStyle = style, lineLimits = TextFieldLineLimits.MultiLine(), cursorBrush = SolidColor(look.accent), decorator = { text ->
        Box(Modifier.fillMaxWidth().heightIn(min = high.dp).background(look.field, SquircleShape).border(if (on) 1.5.dp else 1.dp, if (on) look.accent else look.cardRim, SquircleShape).padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (state.text.isEmpty()) Words(hint, style.copy(color = look.text2), lines = 5)
            text()
        }
    })
}

/** A key's name in a small frame: "Ctrl K". */
@Composable
internal fun KeyName(name: String, ink: Color = LocalLook.current.text2, ground: Color = LocalLook.current.under, modifier: Modifier = Modifier) =
    Words(name, ink(11f, ink), modifier.background(ground, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 1.dp))

/** A few places beside each other of which one is there: the panel's. */
@Composable
internal fun <T> Segments(all: List<Pair<T, String>>, now: T?, modifier: Modifier = Modifier, pick: (T) -> Unit) {
    val look = LocalLook.current
    Row(modifier.fillMaxWidth().height(Sizes.CONTROL.dp).background(look.text.copy(alpha = if (look.dark) 0.10f else 0.06f), SquircleShape).padding(2.dp)) {
        for ((t, name) in all) {
            val on = t == now
            Box(Modifier.weight(1f).fillMaxHeight().hit({ pick(t) }).semantics { selected = on }.then(if (on) Modifier.shadow(1.5.dp, SquircleShape).background(look.raised, SquircleShape) else Modifier), contentAlignment = Alignment.Center) {
                Words(name, ink(13f, if (on) look.text else look.text2, if (on) STRONG else PLAIN))
            }
        }
    }
}

/** A page's parts beside each other, the one that is there underlined. */
@Composable
internal fun <T> Tabs(all: List<Pair<T, String>>, now: T?, modifier: Modifier = Modifier, pick: (T) -> Unit) {
    val look = LocalLook.current
    Row(modifier) {
        for ((t, name) in all) {
            val on = t == now
            Box(Modifier.padding(end = 8.dp).height(34.dp).hit({ pick(t) }, mark = Mark.TABLE).semantics { selected = on }.padding(horizontal = 6.dp)) {
                Words(name, ink(14f, if (on) look.text else look.text2, if (on) STRONG else PLAIN), Modifier.align(Alignment.Center))
                if (on) Box(Modifier.align(Alignment.BottomCenter).size(20.dp, 2.dp).background(look.accent, RoundedCornerShape(1.dp)))
            }
        }
    }
}

/** Something to pick among others, in the row over what it is about. */
@Composable
internal fun Chip(name: String, on: Boolean, modifier: Modifier = Modifier, lead: (@Composable () -> Unit)? = null, end: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val look = LocalLook.current
    Row(modifier.height(28.dp).hit(onClick, mark = Mark.BUTTON).semantics { selected = on }.background(if (on) look.text else look.soft, SquircleShape).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { lead(); Spacer(Modifier.width(6.dp)) }
        Words(name, ink(13f, if (on) look.bg else look.text))
        if (end != null) { Spacer(Modifier.width(5.dp)); end() }
    }
}
