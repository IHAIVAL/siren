package com.oneuibook.siren.next.desktop.design

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.browse.Art
import com.oneuibook.siren.next.browse.DeskBar
import com.oneuibook.siren.next.browse.Icon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.Mark
import com.oneuibook.siren.next.browse.rightPress
import com.oneuibook.siren.next.look.softEdges
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import com.oneuibook.siren.next.ui.MenuEntry
import com.oneuibook.siren.next.ui.MenuHost

internal const val TAG_MENU = "pc_menu"
internal const val TAG_MENU_ROW = "pc_menu_row"

/** Over a part of a menu: what the rows under it are. Not one to press. */
internal fun menuHead(text: String) = MenuEntry(text, kind = MenuEntry.Kind.HEAD)
/** Something said in a menu, not to press either. */
internal fun menuNote(text: String) = MenuEntry(text, kind = MenuEntry.Kind.NOTE)

/** The ground, rim and shadow of what stands over the page: a menu, a dialog, a panel that floats. */
@Composable
internal fun Modifier.floating(radius: Int = 12, shadow: Int = 20): Modifier {
    val look = LocalLook.current
    val shape = RoundedCornerShape(radius.dp)
    return this.shadow(shadow.dp, shape).clip(shape).background(look.raised).border(1.dp, look.cardRim, shape)
}

/**
 * The window's menus ([MenuHost], which the shared pages open theirs in too): rows of 32 beside what was pressed, at the
 * pointer for the mouse's right button. What a phone has as a sheet from below is one here as well, with its song on top.
 */
@Composable
internal fun Menus(host: MenuHost) {
    BackHandler(enabled = host.shown != null) { host.dismiss(); if (host.shown is MenuHost.BottomSheet) host.gone(host.key) }
    when (val s = host.shown) {
        is MenuHost.Pop -> MenuCard(host, s.anchor, s.pointed, s.heading, null, s.entries, s.minWDp)
        is MenuHost.BottomSheet -> MenuCard(host, host.anchor(), true, s.title, s, s.entries, 0f)
        null -> {}
    }
}

@Composable
private fun MenuCard(host: MenuHost, anchor: Rect, pointed: Boolean, heading: String?, song: MenuHost.BottomSheet?, entries: List<MenuEntry>, least: Float) {
    val key = host.key
    val seen = remember(key) { Animatable(0f) }
    LaunchedEffect(key, host.closing) {
        if (host.closing) { seen.animateTo(0f, tween(70)); host.gone(key) } else seen.animateTo(1f, tween(90))
    }
    fun close() { if (host.shown is MenuHost.Pop) host.dismiss() else host.gone(key) }
    var card by remember(key) { mutableStateOf(Rect.Zero) }
    // (a press beside it closes it, and goes no further)
    if (!host.closing) Box(Modifier.fillMaxSize().pointerInput(key) {
        awaitEachGesture {
            val d = awaitFirstDown(requireUnconsumed = false)
            if (!card.contains(d.position)) { d.consume(); close() }
        }
    }.rightPress { if (!card.contains(it)) close() })
    val look = LocalLook.current
    Layout(content = {
        val scroll = rememberScrollState()
        Box(Modifier.testTag(TAG_MENU).graphicsLayer { alpha = seen.value; translationY = (1f - seen.value) * -4.dp.toPx() }.floating()) {
            Column(Modifier.softEdges(scroll).verticalScroll(scroll).padding(5.dp)) {
                if (song != null) Row(Modifier.fillMaxWidth().padding(start = 7.dp, end = 10.dp, top = 5.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (song.art != null) Art(song.art, Modifier.padding(end = 10.dp).size(36.dp), RoundedCornerShape(6.dp), px = 160)
                    Column { Words(song.title, ink(13.5f, look.text, STRONG)); if (song.subtitle.isNotEmpty()) Words(song.subtitle, ink(12f, look.text2)) }
                } else if (heading != null) Words(heading, ink(12f, look.text2, STRONG), Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp))
                // (a step on one row says something else in its pair too: every row reads its words again)
                var tick by remember(key) { mutableIntStateOf(0) }
                val checks = entries.any { it.checked || it.checkable }
                val icons = entries.any { it.icon != null || it.glyph != null }
                for (e in entries) if (e.kind == MenuEntry.Kind.HEAD) {
                    if (e !== entries.first()) Box(Modifier.padding(horizontal = 10.dp, vertical = 5.dp).fillMaxWidth().height(1.dp).background(look.separator))
                    Words(e.title, ink(Sizes.SMALL, look.text2, STRONG), Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 4.dp))
                } else if (e.kind == MenuEntry.Kind.NOTE) Words(e.title, ink(12.5f, look.text2, line = 1.4f), Modifier.widthIn(max = 300.dp).padding(start = 10.dp, end = 12.dp, top = 4.dp, bottom = 8.dp), lines = 4)
                else MenuRow(if (tick == 0) e.title else e.retitle?.invoke() ?: e.title, e, checks, icons, !host.closing) { if (e.stays) { e.run(); tick++ } else { close(); e.run() } }
            }
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) { DeskBar(scroll, Modifier.fillMaxHeight().padding(vertical = 8.dp)) }
        }
    }) { l, c ->
        val edge = 8.dp.toPx()
        val gap = if (pointed) 0f else 6.dp.toPx()
        val m = l.first()
        val w = m.maxIntrinsicWidth(Constraints.Infinity).toFloat().coerceIn(maxOf(least, 180f).dp.toPx(), maxOf(least, 340f).dp.toPx()).coerceAtMost(c.maxWidth - 2 * edge)
        val under = c.maxHeight - edge - (anchor.bottom + gap)
        val over = anchor.top - gap - edge
        val h = minOf(m.maxIntrinsicHeight(w.toInt()).toFloat(), maxOf(under, over, c.maxHeight * 0.5f))
        val down = h <= under || under >= over
        val p = m.measure(Constraints.fixed(w.toInt(), h.toInt()))
        // (at the pointer to its right; under a button from the button's own side)
        val x = when { pointed -> if (anchor.left + w > c.maxWidth - edge) anchor.left - w else anchor.left; anchor.center.x > c.maxWidth * 0.6f -> anchor.right - w; else -> anchor.left }
            .coerceIn(edge, maxOf(edge, c.maxWidth - w - edge))
        val y = (if (down) anchor.bottom + gap else anchor.top - gap - h).coerceIn(edge, maxOf(edge, c.maxHeight - h - edge))
        val r = Rect(x, y, x + w, y + h)
        if (r != card) card = r
        layout(c.maxWidth, c.maxHeight) { p.place(x.toInt(), y.toInt()) }
    }
}

@Composable
private fun MenuRow(title: String, e: MenuEntry, checks: Boolean, icons: Boolean, live: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    // (the one picked is told by its ground, weight and check: in the accent alone it looked switched off where that is a grey)
    val color = look.text
    Row(Modifier.fillMaxWidth().heightIn(min = Sizes.CONTROL.dp).testTag(TAG_MENU_ROW).alpha(if (e.dim) 0.4f else 1f).then(if (e.checked) Modifier.background(look.under, RoundedCornerShape(10.dp)) else Modifier).then(if (live) Modifier.hit(onClick, mark = Mark.TABLE) else Modifier).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icons) Box(Modifier.padding(end = 10.dp).size(18.dp), contentAlignment = Alignment.Center) {
            e.glyph?.let { GlyphIcon(it, color, Modifier.size(18.dp)) } ?: e.icon?.let { Icon(it, color, Modifier.size(16.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Words(title, if (e.checked) ink(13.5f, color, STRONG) else ink(13.5f, color), lines = if (e.under == null) 2 else 1)
            if (e.under != null) Words(e.under!!, ink(12f, look.text2))
        }
        if (checks) Box(Modifier.padding(start = 12.dp).size(16.dp)) { if (e.checked) GlyphIcon(Glyph.CHECK, color, Modifier.size(15.dp)) }
    }
}
