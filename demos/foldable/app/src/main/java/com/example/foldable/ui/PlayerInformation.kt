package com.example.foldable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.foldable.R
import com.example.foldable.player.PlayerUiState
import com.example.foldable.transition.NavTab
import kotlin.math.roundToInt

/**
 * Lays its children out top to bottom and places each one horizontally by [bias] (0 centre, -1 start, 1 end).
 * The bias is read during placement only, so animating it moves the text without recomposing it.
 */
@Composable
fun BiasColumn(bias: () -> Float, modifier: Modifier = Modifier, spacing: Dp = 0.dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val gap = spacing.roundToPx()
        val height = constraints.maxHeight.takeIf { it != Constraints.Infinity }
            ?: (placeables.sumOf { it.height } + gap * (placeables.size - 1).coerceAtLeast(0))
        layout(constraints.maxWidth, height) {
            val b = bias()
            var y = 0
            placeables.forEach { p ->
                p.placeRelative(((constraints.maxWidth - p.width) * (1f + b) / 2f).roundToInt(), y)
                y += p.height + gap
            }
        }
    }
}

/** Title and artist. In the compact layout they are centred; on a big screen they slide to the start. */
@Composable
fun PlayerInformation(state: PlayerUiState, bias: () -> Float, modifier: Modifier = Modifier) {
    BiasColumn(bias, modifier, spacing = 4.dp) {
        Text(
            state.current.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            state.current.artist + " · " + state.current.album, color = Color.White.copy(alpha = 0.72f), fontSize = 16.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun time(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** Progress bar with elapsed and total time. Tap or drag to seek. */
@Composable
fun PlayerProgress(state: PlayerUiState, onSeek: (Float) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .size(height = 14.dp, width = 0.dp)
                .pointerInput(Unit) { detectTapGestures { onSeek(it.x / size.width) } }
                .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onSeek(change.position.x / size.width) } },
        ) {
            val h = 4.dp.toPx()
            val y = (size.height - h) / 2
            drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
            val w = size.width * state.progress
            drawRoundRect(Color.White, Offset(0f, y), Size(w, h), CornerRadius(h / 2))
            drawCircle(Color.White, 6.dp.toPx(), Offset(w, size.height / 2))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(time(state.positionMs), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            Text(time(state.current.durationMs), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        }
    }
}

/** Side panel: the queue ("Up next") or the library list, from the same tracks. */
@Composable
fun SidePanelContent(tab: NavTab, state: PlayerUiState, onPlay: (Int) -> Unit, solid: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (solid) Color(0xF2141418) else Color.Black.copy(alpha = 0.35f))
            .padding(16.dp),
    ) {
        val title = if (tab == NavTab.LIBRARY) R.string.tab_library else R.string.up_next
        Text(stringResource(title), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
            stringResource(R.string.playlist_info, state.current.album, state.tracks.size),
            color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp),
        )
        val rows = if (tab == NavTab.LIBRARY) state.tracks.withIndex().sortedBy { it.value.title }.toList()
        else (1..state.tracks.size).map { (state.index + it) % state.tracks.size }.map { IndexedValue(it, state.tracks[it]) }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(rows, key = { _, r -> r.value.id }) { _, r ->
                val playing = r.index == state.index
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlay(r.index) }
                        .padding(vertical = 8.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(r.value.colorA)),
                    )
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(
                            r.value.title, color = if (playing) Color(0xFF8AB4FF) else Color.White, fontSize = 15.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(r.value.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
