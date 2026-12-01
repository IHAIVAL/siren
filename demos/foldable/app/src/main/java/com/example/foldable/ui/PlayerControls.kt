package com.example.foldable.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.foldable.R
import com.example.foldable.player.PlayerUiState
import com.example.foldable.player.RepeatMode

enum class ControlIcon { SHUFFLE, PREVIOUS, PLAY, PAUSE, NEXT, REPEAT, REPEAT_ONE }

/**
 * Shuffle, previous, play/pause, next, repeat. The row keeps its size; [bias] moves it from the centre (compact) to
 * the start (side-by-side layouts) during the morph.
 */
@Composable
fun PlayerControls(
    state: PlayerUiState,
    bias: () -> Float,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BiasColumn(bias, modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ControlButton(ControlIcon.SHUFFLE, stringResource(R.string.cd_shuffle), 48.dp, onShuffle, active = state.shuffle)
            ControlButton(ControlIcon.PREVIOUS, stringResource(R.string.cd_previous), 52.dp, onPrevious)
            ControlButton(
                if (state.isPlaying) ControlIcon.PAUSE else ControlIcon.PLAY,
                stringResource(if (state.isPlaying) R.string.cd_pause else R.string.cd_play),
                72.dp, onPlayPause, filled = true,
            )
            ControlButton(ControlIcon.NEXT, stringResource(R.string.cd_next), 52.dp, onNext)
            ControlButton(
                if (state.repeat == RepeatMode.ONE) ControlIcon.REPEAT_ONE else ControlIcon.REPEAT,
                stringResource(R.string.cd_repeat), 48.dp, onRepeat, active = state.repeat != RepeatMode.OFF,
            )
        }
    }
}

@Composable
private fun ControlButton(
    icon: ControlIcon,
    label: String,
    size: Dp,
    onClick: () -> Unit,
    active: Boolean = true,
    filled: Boolean = false,
) {
    val fg = if (filled) Color.Black else if (active) Color.White else Color.White.copy(alpha = 0.45f)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .then(if (filled) Modifier.background(Color.White) else Modifier)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label }
            .padding(size * 0.28f),
    ) {
        Canvas(Modifier.matchParentSize()) { drawControlIcon(icon, fg) }
    }
}

fun DrawScope.drawControlIcon(icon: ControlIcon, color: Color) {
    val w = size.width
    val h = size.height
    val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
    fun tri(l: Float, r: Float, pointRight: Boolean) = Path().apply {
        if (pointRight) { moveTo(l, 0f); lineTo(r, h / 2); lineTo(l, h) } else { moveTo(r, 0f); lineTo(l, h / 2); lineTo(r, h) }
        close()
    }
    when (icon) {
        ControlIcon.PLAY -> drawPath(tri(w * 0.12f, w, true), color)
        ControlIcon.PAUSE -> {
            drawRect(color, Offset(w * 0.12f, 0f), Size(w * 0.26f, h))
            drawRect(color, Offset(w * 0.62f, 0f), Size(w * 0.26f, h))
        }
        ControlIcon.NEXT -> {
            drawPath(tri(0f, w * 0.8f, true), color)
            drawRect(color, Offset(w * 0.82f, 0f), Size(w * 0.16f, h))
        }
        ControlIcon.PREVIOUS -> {
            drawPath(tri(w * 0.2f, w, false), color)
            drawRect(color, Offset(w * 0.02f, 0f), Size(w * 0.16f, h))
        }
        ControlIcon.SHUFFLE -> {
            drawLine(color, Offset(0f, h * 0.2f), Offset(w, h * 0.8f), stroke.width, StrokeCap.Round)
            drawLine(color, Offset(0f, h * 0.8f), Offset(w, h * 0.2f), stroke.width, StrokeCap.Round)
        }
        ControlIcon.REPEAT, ControlIcon.REPEAT_ONE -> {
            drawRoundRect(color, Offset(w * 0.05f, h * 0.2f), Size(w * 0.9f, h * 0.6f), androidx.compose.ui.geometry.CornerRadius(h * 0.3f), style = stroke)
            if (icon == ControlIcon.REPEAT_ONE) drawCircle(color, w * 0.12f, Offset(w / 2, h / 2))
        }
    }
}
