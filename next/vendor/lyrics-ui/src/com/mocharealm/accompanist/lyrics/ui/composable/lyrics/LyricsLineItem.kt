package com.mocharealm.accompanist.lyrics.ui.composable.lyrics

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mocharealm.accompanist.lyrics.ui.internal.effects.LyricsFocusBlurEffects
import com.mocharealm.accompanist.lyrics.ui.internal.effects.lyricsVisualLayer
import com.mocharealm.accompanist.lyrics.ui.LyricsHooks
import com.mocharealm.gaze.capsule.ContinuousRoundedRectangle
import com.oneuibook.siren.next.browse.mark
import kotlin.math.roundToInt

@Composable
fun LyricsLineItem(
    isFocused: Boolean,
    isRightAligned: Boolean,
    onLineClicked: () -> Unit,
    onLinePressed: () -> Unit,
    blurRadius: () -> Float,
    modifier: Modifier = Modifier,
    activeAlpha: Float = 1f,
    inactiveAlpha: Float = 0.4f,
    blendMode: BlendMode = BlendMode.SrcOver,
    isInteractive: Boolean = true,
    // (Siren: what the line says, for a screen reader: the letters are drawn, and it heard of a button without a name)
    name: String = "",
    content: @Composable () -> Unit,
) {
    val scaleState by
        animateFloatAsState(
            targetValue = if (isFocused) 1f else 0.98f,
            animationSpec =
                if (isFocused) {
                    tween(durationMillis = 600, easing = LinearOutSlowInEasing)
                } else {
                    tween(durationMillis = 300, easing = EaseInOut)
                },
            label = "scale",
        )

    val alphaState by
        animateFloatAsState(
            targetValue = if (isFocused) activeAlpha else inactiveAlpha,
            label = "alpha",
        )

    Box(
        modifier =
            modifier.fillMaxWidth().lyricsVisualLayer(observePaint = {
                alphaState
                blurRadius()
            }) {
                scaleX = scaleState
                scaleY = scaleState
                alpha = alphaState
                transformOrigin = TransformOrigin(if (isRightAligned) 1f else 0f, 1f)
                this.blendMode = blendMode
                compositingStrategy = CompositingStrategy.Auto

                val radius =
                    blurRadius()
                        .takeIf { it.isFinite() }
                        ?: 0f
                renderEffect = LyricsFocusBlurEffects[radius.roundToInt().coerceIn(0, 64)]
            }
    ) {
        // Clip the ripple, never the lyrics that can draw beyond their animated layout height.
        if (isInteractive)
            Box(
                Modifier.matchParentSize()
                    .then(if (LyricsHooks.out(LyricsHooks.OFF_LINE_CLIP)) Modifier else Modifier.clip(ContinuousRoundedRectangle(8.dp)))
                    // (Siren: on the PC the mouse's right button does what a long press does; nothing on the phone)
                    .mark(null, menu = onLinePressed)
                    .combinedClickable(onClick = onLineClicked, onLongClick = onLinePressed)
                    .then(if (name.isEmpty()) Modifier else Modifier.semantics { contentDescription = name })
            )
        content()
    }
}
