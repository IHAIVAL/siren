package com.example.foldable.split

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.foldable.R
import com.example.foldable.player.ArtworkState
import com.example.foldable.player.PlayerUiState
import com.example.foldable.player.Track
import com.example.foldable.ui.ArtworkView
import com.example.foldable.ui.BlurredBackdrop
import com.example.foldable.ui.ControlIcon
import com.example.foldable.ui.drawControlIcon

private val Surface = Color(0xFF17171D)

/** Demo home page: settings chips for the comparison, then a grid of albums (made-up). */
@Composable
fun HomePage(
    state: LazyGridState,
    tracks: List<Track>,
    controller: ShellController,
    status: String,
    onAlbum: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        state = state,
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.tab_home), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(status, color = Color.White.copy(alpha = 0.5f), fontSize = 11.sp, maxLines = 1)
                ChipRow(stringResource(R.string.setting_entry), PanelEntry.entries, controller.entry, { it.label }) { controller.entry = it }
                ChipRow(stringResource(R.string.setting_home), HomeMotion.entries, controller.homeMotion, { it.label }) { controller.homeMotion = it }
                ChipRow(stringResource(R.string.setting_speed), Speed.entries, controller.speed, { it.label }) { controller.speed = it }
            }
        }
        items(ALBUMS) { i ->
            val t = tracks[i % tracks.size]
            Column(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onAlbum(i % tracks.size) },
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Brush.linearGradient(listOf(Color(t.colorA), Color(t.colorB)), Offset.Zero, Offset(300f + i * 7f, 300f))),
                )
                Text(
                    "${t.album} ${i + 1}", color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(t.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

private val ALBUMS = (0 until 24).toList()

@Composable
private fun <T> ChipRow(label: String, values: List<T>, selected: T, text: (T) -> Int, onPick: (T) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(end = 4.dp))
        values.forEach { v ->
            val on = v == selected
            Text(
                stringResource(text(v)),
                color = if (on) Color.Black else Color.White,
                fontSize = 13.sp,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (on) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.12f))
                    .clickable { onPick(v) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** Tablet side menu (menu 3 : home 7 while the player is closed). */
@Composable
fun SideMenu(modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(Surface)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.app_name), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        listOf(R.string.tab_home, R.string.tab_search, R.string.tab_library).forEachIndexed { i, s ->
            Text(stringResource(s), color = if (i == 0) Color.White else Color.White.copy(alpha = 0.65f), fontSize = 17.sp)
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.menu_playlists), color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
        listOf("Night Drive", "Focus", "Open Angles", "Weekend").forEach {
            Text(it, color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, maxLines = 1)
        }
    }
}

/** Bottom tabs (left half when unfolded, under home on a tablet split). */
@Composable
fun TabsBar(modifier: Modifier = Modifier) {
    Row(
        modifier.background(Surface),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(R.string.tab_home, R.string.tab_search, R.string.tab_library).forEachIndexed { i, s ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (i == 0) Color.White else Color.Transparent),
                )
                Text(stringResource(s), color = if (i == 0) Color.White else Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
        }
    }
}

/** The music bar card, used by every entry style except MORPH (where the panel itself starts as the bar). */
@Composable
fun MiniBarCard(art: ArtworkState, ui: PlayerUiState, lowEnd: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(14.dp))) {
        BlurredBackdrop(art.blurred, art.dominant, lowEnd, { Offset(0.5f, 0.5f) }, Modifier.fillMaxSize())
        Row(Modifier.fillMaxSize().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtworkView(art.image, RoundedCornerShape(8.dp), Modifier.fillMaxHeight().aspectRatio(1f))
            Column(Modifier.weight(1f).padding(start = 12.dp, end = SplitLayouts.BAR_BUTTONS.dp)) {
                Text(ui.current.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ui.current.artist, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        // thin progress line
        Canvas(Modifier.fillMaxSize()) {
            val y = size.height - 1.5.dp.toPx()
            drawLine(Color.White.copy(alpha = 0.25f), Offset(12.dp.toPx(), y), Offset(size.width - 12.dp.toPx(), y), 2.dp.toPx(), StrokeCap.Round)
            drawLine(Color.White, Offset(12.dp.toPx(), y), Offset(12.dp.toPx() + (size.width - 24.dp.toPx()) * ui.progress, y), 2.dp.toPx(), StrokeCap.Round)
        }
    }
}

/** Play/pause and next on the music bar. */
@Composable
fun MiniBarButtons(ui: PlayerUiState, onPlayPause: () -> Unit, onNext: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
        SmallButton(if (ui.isPlaying) ControlIcon.PAUSE else ControlIcon.PLAY, stringResource(if (ui.isPlaying) R.string.cd_pause else R.string.cd_play), onPlayPause)
        SmallButton(ControlIcon.NEXT, stringResource(R.string.cd_next), onNext)
    }
}

@Composable
private fun SmallButton(icon: ControlIcon, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(15.dp),
    ) {
        Canvas(Modifier.fillMaxSize()) { drawControlIcon(icon, Color.White) }
    }
}

/** Top-left of the panel: close (one step back) and full screen / back to split. */
@Composable
fun PanelButtons(full: Boolean, canExpand: Boolean, onClose: () -> Unit, onExpand: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundIcon(stringResource(R.string.cd_close), onClose) { c ->
            val w = size.width
            val h = size.height
            drawLine(c, Offset(w * 0.2f, h * 0.38f), Offset(w * 0.5f, h * 0.66f), w * 0.1f, StrokeCap.Round)
            drawLine(c, Offset(w * 0.8f, h * 0.38f), Offset(w * 0.5f, h * 0.66f), w * 0.1f, StrokeCap.Round)
        }
        if (canExpand) {
            RoundIcon(stringResource(if (full) R.string.cd_restore else R.string.cd_expand), onExpand) { c ->
                val w = size.width
                val h = size.height
                val st = w * 0.09f
                if (full) {
                    // two corners pointing in
                    drawLine(c, Offset(w * 0.42f, h * 0.18f), Offset(w * 0.42f, h * 0.42f), st, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.18f, h * 0.42f), Offset(w * 0.42f, h * 0.42f), st, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.58f, h * 0.82f), Offset(w * 0.58f, h * 0.58f), st, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.82f, h * 0.58f), Offset(w * 0.58f, h * 0.58f), st, StrokeCap.Round)
                } else {
                    // two corners pointing out
                    drawLine(c, Offset(w * 0.18f, h * 0.18f), Offset(w * 0.18f, h * 0.42f), st, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.18f, h * 0.18f), Offset(w * 0.42f, h * 0.18f), st, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.82f, h * 0.82f), Offset(w * 0.82f, h * 0.58f), st, StrokeCap.Round)
                    drawLine(c, Offset(w * 0.82f, h * 0.82f), Offset(w * 0.58f, h * 0.82f), st, StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun RoundIcon(label: String, onClick: () -> Unit, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.25f))
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(12.dp),
    ) {
        Canvas(Modifier.fillMaxSize()) { draw(Color.White) }
    }
}
