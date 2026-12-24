package com.oneuibook.siren.next.desktop.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.browse.BIcon
import com.oneuibook.siren.next.browse.LocalLook
import com.oneuibook.siren.next.browse.aheadAlpha
import com.oneuibook.siren.next.browse.aheadOf
import com.oneuibook.siren.next.browse.isAway
import com.oneuibook.siren.next.desktop.design.GlyphButton
import com.oneuibook.siren.next.desktop.design.IconButton
import com.oneuibook.siren.next.desktop.design.Note
import com.oneuibook.siren.next.desktop.design.PageBar
import com.oneuibook.siren.next.desktop.design.STRONG
import com.oneuibook.siren.next.desktop.design.Sizes
import com.oneuibook.siren.next.desktop.design.SmallRow
import com.oneuibook.siren.next.desktop.design.Words
import com.oneuibook.siren.next.desktop.design.clock
import com.oneuibook.siren.next.desktop.design.ink
import com.oneuibook.siren.next.desktop.design.wheel
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.GlyphIcon
import com.oneuibook.siren.next.ui.queueList
import com.oneuibook.siren.next.ytm.YtmFallback.Ahead
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val TAG_QUEUE = "pc_queue"

/** A song of the queue on its way to another place in it. */
private class Carry(val list: LazyListState) {
    var from by mutableIntStateOf(-1)
    /** The pointer, px down the list. */
    var y by mutableFloatStateOf(0f)

    /** The song under [at], of the first [count]; under 0: none. */
    fun at(at: Float, count: Int): Int = list.layoutInfo.visibleItemsInfo.firstOrNull { at >= it.offset && at < it.offset + it.size }?.let { it.index - HEAD }?.takeIf { it in 0 until count } ?: -1

    /** Before which song it would be put down, and where that is, px. */
    fun gap(count: Int): Pair<Int, Float>? {
        val seen = list.layoutInfo.visibleItemsInfo.filter { it.index - HEAD in 0 until count }
        val under = seen.lastOrNull { y >= it.offset + it.size / 2f }
        return if (under != null) (under.index - HEAD + 1) to (under.offset + under.size).toFloat() else seen.firstOrNull()?.let { (it.index - HEAD) to it.offset.toFloat() }
    }

    companion object { const val HEAD = 1 }
}

/**
 * What plays now and what comes after it. A song of the app's own queue is taken with the mouse and put down elsewhere, or by a finger
 * at its grip; ✕ takes it out. Only the rows in sight are made.
 */
@Composable
internal fun QueueView(p: Player, s: PlayerState, modifier: Modifier = Modifier, now: Boolean = true) {
    val app = p.app
    val look = LocalLook.current
    val q = queueList(app, s)
    val own = minOf(q.left, q.rows.size)
    val list = rememberLazyListState()
    val carry = remember(list) { Carry(list) }
    val rows by rememberUpdatedState(q.rows)
    val mine by rememberUpdatedState(own)
    // (at the list's edge it goes on under what is carried)
    if (carry.from >= 0) LaunchedEffect(carry) {
        while (true) withFrameNanos {
            val h = list.layoutInfo.viewportSize.height
            val by = if (carry.y < EDGE) carry.y - EDGE else if (carry.y > h - EDGE) carry.y - h + EDGE else 0f
            if (by != 0f) list.dispatchRawDelta(by / 4f)
        }
    }
    Box(modifier.fillMaxSize().testTag(TAG_QUEUE).wheel(list).pointerInput(carry) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val mouse = down.type == PointerType.Mouse
            if (mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            val i = carry.at(down.position.y, mine)
            if (i < 0 || mine < 2 || !mouse && down.position.x < size.width - GRIP.dp.toPx()) return@awaitEachGesture
            val t = rows[i]
            try {
                while (true) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    if (carry.from < 0 && abs(c.position.y - down.position.y) > (if (mouse) 5.dp else 2.dp).toPx()) carry.from = i
                    if (carry.from >= 0) { carry.y = c.position.y; c.consume() }
                    if (c.changedToUp() || !c.pressed) {
                        val to = carry.gap(mine)?.first
                        if (carry.from >= 0 && to != null) (if (to > i) to - 1 else to).let { if (it != i) app.queueMove(i, t, it) }
                        break
                    }
                }
            } finally { carry.from = -1 }
        }
    }) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
            item(key = "head") {
                Column {
                    if (now) {
                        Words(stringResource(R.string.pc_now), ink(Sizes.SMALL, look.text2, STRONG), Modifier.padding(start = 4.dp, top = 14.dp, bottom = 2.dp))
                        s.track?.let { t -> SmallRow(t.title, t.artist, t.artUrl, now = true) { Words(clock(t.durationMs), ink(Sizes.SMALL, look.text2), Modifier.padding(end = 4.dp)) } }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = if (now) 8.dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
                        val from = q.context.name.ifEmpty { s.track?.album.orEmpty() }
                        Words(if (from.isEmpty()) stringResource(R.string.pc_next_songs) else stringResource(R.string.pc_next_songs_of, from), ink(Sizes.SMALL, look.text2, STRONG), Modifier.weight(1f))
                        var auto by remember(q) { mutableStateOf(q.autoplay) }
                        GlyphButton(Glyph.INFINITY, stringResource(R.string.queue_autoplay), ink = if (auto) look.accent else look.text2, size = 17) {
                            auto = !auto
                            app.browse.prefs.edit().putBoolean("autoplay", auto).apply()
                        }
                    }
                    if (q.rows.isEmpty()) Note(stringResource(R.string.queue_empty), Modifier.padding(start = 4.dp, top = 6.dp))
                }
            }
            items(q.rows.size, key = { i -> "$i:${q.rows[i].id.value}" }) { i -> Next(p, q.rows[i], i, i < own, q.there, carry) }
        }
        if (carry.from >= 0) carry.gap(own)?.let { (_, y) ->
            Box(Modifier.padding(horizontal = 14.dp).offset { IntOffset(0, (y - 1.dp.toPx()).roundToInt()) }.fillMaxWidth().height(2.dp).background(look.accent, RoundedCornerShape(1.dp)))
        }
        PageBar(list)
    }
}

@Composable
private fun Next(p: Player, t: Track, i: Int, own: Boolean, there: Boolean, carry: Carry) {
    val look = LocalLook.current
    val ahead = if (t.id.source == Source.SPOTIFY) aheadOf("spotify:track:" + t.id.local) else Ahead.PLAYS
    val faint = aheadAlpha(if (isAway(t.id.value) || there && own && t.id.source != Source.SPOTIFY) Ahead.CANT else ahead)
    SmallRow(t.title, t.artist, t.artUrl, Modifier.alpha(if (carry.from == i) 0.4f else 1f).testTag("queue_$i"), faint = faint, play = { p.app.playFromQueue(i) }) { over ->
        if (over && own) IconButton(BIcon.CLOSE, stringResource(R.string.pc_queue_out), ink = look.text2, size = 9, box = 28) { p.app.queueRemove(i, t) }
        if (own) GlyphIcon(Glyph.DRAG, look.text3, Modifier.padding(horizontal = 4.dp).size(16.dp)) else Words(clock(t.durationMs), ink(Sizes.SMALL, look.text2), Modifier.padding(end = 4.dp))
    }
}

private const val EDGE = 48f
private const val GRIP = 40
