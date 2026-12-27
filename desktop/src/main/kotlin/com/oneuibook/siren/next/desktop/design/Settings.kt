package com.oneuibook.siren.next.desktop.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.SquircleShape
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import com.oneuibook.siren.next.ui.LocalMenus
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.menuAnchor
import kotlin.math.roundToInt

internal const val TAG_SWITCH = "pc_switch"

/** On or off, 36 by 20. [name]: what it is the switch of. */
@Composable
internal fun Toggle(on: Boolean, name: String, modifier: Modifier = Modifier, change: (Boolean) -> Unit) {
    val look = LocalLook.current
    val at by animateFloatAsState(if (on) 1f else 0f, tween(Times.PAGE), label = "switch")
    val off = look.text.copy(alpha = if (look.dark) 0.28f else 0.22f)
    Box(modifier.height(Sizes.CONTROL.dp).testTag(TAG_SWITCH).hit({ change(!on) }, mark = Mark.BUTTON).semantics { role = Role.Switch; contentDescription = name; toggleableState = ToggleableState(on) }, contentAlignment = Alignment.Center) {
        Spacer(Modifier.size(36.dp, 20.dp).drawBehind {
            drawRoundRect(lerp(off, look.accent, at), cornerRadius = CornerRadius(size.height / 2f))
            val r = 7.dp.toPx()
            drawCircle(Color.White, r, Offset(size.height / 2f + (size.width - size.height) * at, size.height / 2f))
        })
    }
}

/** A part of the settings: its name, then its rows. */
@Composable
internal fun SettingHead(title: String, modifier: Modifier = Modifier) = Words(title, ink(15f, LocalLook.current.text, STRONG), modifier.padding(top = 22.dp, bottom = 6.dp))

/** One thing in the settings: what it is, a line on it under that, and at the right what it is set with. */
@Composable
internal fun SettingRow(name: String, note: String? = null, modifier: Modifier = Modifier, icon: BIcon? = null, glyph: Glyph? = null, line: Boolean = true, end: @Composable RowScope.() -> Unit = {}) {
    val look = LocalLook.current
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(icon, look.text2, Modifier.padding(end = 14.dp).size(18.dp))
            if (glyph != null) GlyphIcon(glyph, look.text2, Modifier.padding(end = 14.dp).size(18.dp))
            Column(Modifier.weight(1f).padding(end = 20.dp)) {
                Words(name, ink(Sizes.BODY, look.text), lines = 2)
                if (!note.isNullOrEmpty()) Words(note, ink(12.5f, look.text2, line = 1.4f), Modifier.padding(top = 1.dp), lines = 12)
            }
            end()
        }
        if (line) Box(Modifier.fillMaxWidth().height(1.dp).background(look.separator))
    }
}

/** One of more than fit beside each other: the picked one's name, and all of them ([of]: key and name) in a menu under it. [id]: its own among those on the page. */
@Composable
internal fun Picker(id: String, of: List<Pair<String, String>>, now: String, strong: Boolean = false, pick: (String) -> Unit) {
    Dropping(id, of.first { it.first == now }.second, strong = strong) { of.map { (k, n) -> MenuEntry(n, checked = k == now, checkable = true) { pick(k) } } }
}

/** [words], and under them on a press a menu of [rows]. [id]: its own among those on the page. */
@Composable
internal fun Dropping(id: String, words: String, modifier: Modifier = Modifier, strong: Boolean = false, rows: () -> List<MenuEntry>) {
    val look = LocalLook.current
    val menus = LocalMenus.current ?: return
    Row(modifier.height(Sizes.CONTROL.dp).menuAnchor(id).hit({ menus.pop(rows(), anchor = menus.anchor(id)) }, mark = Mark.BUTTON)
        .background(look.soft, SquircleShape).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(words, ink(Sizes.BODY, look.text, if (strong) STRONG else PLAIN), Modifier.weight(1f, fill = false))
        Chevron(look.text2, Modifier.padding(start = 8.dp))
    }
}

/**
 * [rows] in an order the user makes: a row is taken up with the mouse or a finger at its grip and put down between others, or moved
 * by one with its ⌃ and ⌄. [end]: what else stands in it, [faint]: it is there but does nothing now.
 */
@Composable
internal fun Ordered(rows: List<String>, name: @Composable (String) -> String, moved: (List<String>) -> Unit, note: @Composable (String) -> String? = { null }, faint: (String) -> Boolean = { false }, end: @Composable RowScope.(String) -> Unit = {}) {
    val look = LocalLook.current
    val one = with(LocalDensity.current) { ORDER.dp.toPx() }
    val ids = remember(rows) { mutableStateListOf<String>().apply { addAll(rows) } }
    val done by rememberUpdatedState(moved)
    var held by remember { mutableStateOf<String?>(null) }
    var y by remember { mutableFloatStateOf(0f) }
    fun put(id: String, to: Int) { val at = ids.indexOf(id); if (at >= 0 && to in ids.indices && to != at) { ids.removeAt(at); ids.add(to, id) } }
    Box(Modifier.fillMaxWidth().height((ORDER * ids.size).dp)) {
        ids.forEachIndexed { i, id ->
            key(id) {
                val mine = held == id
                val top by animateFloatAsState(if (mine) y.coerceIn(0f, (ids.size - 1) * one) else i * one, tween(if (mine) 0 else Times.PAGE), label = "row")
                val label = name(id)
                Row(Modifier.fillMaxWidth().height(ORDER.dp).offset { IntOffset(0, top.roundToInt()) }.background(if (mine) look.raised else Color.Transparent, SquircleShape), verticalAlignment = Alignment.CenterVertically) {
                    val grip = stringResource(R.string.lyrics_order_drag, label)
                    Spacer(Modifier.size(28.dp, ORDER.dp).semantics { contentDescription = grip }.pointerInput(ids, id) {
                        detectVerticalDragGestures({ y = ids.indexOf(id) * one; held = id }, { held = null; done(ids.toList()) }, { held = null; done(ids.toList()) }) { c, by ->
                            c.consume()
                            y += by
                            put(id, (y / one).roundToInt().coerceIn(0, ids.size - 1))
                        }
                    }.drawBehind {
                        for (k in -1..1) { val at = size.height / 2f + k * 4.dp.toPx(); drawLine(look.text3, Offset(6.dp.toPx(), at), Offset(18.dp.toPx(), at), 1.4.dp.toPx(), StrokeCap.Round) }
                    })
                    Words(label, ink(Sizes.BODY, if (faint(id)) look.text2 else look.text), Modifier.padding(start = 4.dp))
                    note(id)?.let { Words(it, ink(12.5f, look.text2), Modifier.padding(start = 8.dp)) }
                    Spacer(Modifier.weight(1f))
                    Step(true, stringResource(R.string.nav_move_up) + ": " + label, i > 0) { put(id, i - 1); done(ids.toList()) }
                    Step(false, stringResource(R.string.nav_move_down) + ": " + label, i < ids.size - 1) { put(id, i + 1); done(ids.toList()) }
                    end(id)
                }
            }
        }
    }
}

@Composable
private fun Step(up: Boolean, name: String, on: Boolean, onClick: () -> Unit) =
    Box(Modifier.width(30.dp).height(Sizes.CONTROL.dp).hit(onClick, on = on).named(name), contentAlignment = Alignment.Center) { Chevron(LocalLook.current.let { if (on) it.text2 else it.text3.copy(alpha = 0.35f) }, up = up) }

private const val ORDER = 36
