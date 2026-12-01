package com.example.foldable.transition

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.layout.PlayerLayoutSpec
import com.example.foldable.player.ArtworkState
import com.example.foldable.player.PlayerUiState
import com.example.foldable.player.PlayerViewModel
import com.example.foldable.ui.PlayerControls
import com.example.foldable.ui.PlayerInformation
import com.example.foldable.ui.PlayerProgress
import com.example.foldable.ui.SidePanelContent
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Places this element at [rect] (parent coordinates) with exactly its size. Read during layout only. */
fun Modifier.placeAt(rect: () -> Rect): Modifier = layout { measurable, constraints ->
    val r = rect()
    val w = r.width.roundToInt().coerceAtLeast(0)
    val h = r.height.roundToInt().coerceAtLeast(0)
    val p = measurable.measure(Constraints.fixed(w, h))
    layout(constraints.maxWidth, constraints.maxHeight) { p.place(r.left.roundToInt(), r.top.roundToInt()) }
}

/** The animated values of every shared element. One instance for the whole screen; never re-created by a fold. */
class MorphState(initial: PlayerLayoutSpec) {
    val artwork = rect(initial.artwork)
    val mirror = Animatable(initial.mirrorFraction)
    val info = rect(initial.info)
    val progress = rect(initial.progress)
    val controls = rect(initial.controls)
    val bias = Animatable(initial.contentBias)
    val navigation = rect(initial.navigation)
    val rail = Animatable(initial.navRail)
    val side = rect(initial.side)
    val sideAlpha = Animatable(initial.sideAlpha)

    /**
     * Moves every element toward [target]. If a newer target arrives, the caller cancels this and starts again: each
     * Animatable continues from its current value and velocity, so nothing stops half-way or jumps.
     *
     * Order (all inside the scene's total time): growing, the artwork leads and title, progress and controls follow
     * 30/60 ms later; shrinking, the side panel folds away first.
     */
    suspend fun animateTo(target: PlayerLayoutSpec, t: SceneTiming, collapsing: Boolean) = coroutineScope {
        val e = FastOutSlowInEasing
        fun <T, V : androidx.compose.animation.core.AnimationVector> Animatable<T, V>.go(value: T, ms: Int, delay: Int = 0) =
            launch { animateTo(value, tween(ms, delayMillis = if (ms == 0) 0 else delay, easing = e)) }
        val lead = if (collapsing) 40 else 0
        artwork.go(target.artwork, t.artwork, lead)
        mirror.go(target.mirrorFraction, t.artwork, lead)
        info.go(target.info, t.content, lead + 30)
        bias.go(target.contentBias, t.content, lead + 30)
        progress.go(target.progress, t.content, lead + 45)
        controls.go(target.controls, t.content, lead + 60)
        navigation.go(target.navigation, t.navigation)
        rail.go(target.navRail, t.navigation)
        side.go(target.side, if (collapsing) t.fade else t.transition)
        sideAlpha.go(target.sideAlpha, t.fade, if (target.sideAlpha > 0f && !collapsing) 80 else 0)
    }

    fun snapshot(mode: PlayerLayoutMode, hinge: Rect?) = PlayerLayoutSpec(
        mode, artwork.value, mirror.value, info.value, progress.value, controls.value, bias.value,
        navigation.value, rail.value, side.value, sideAlpha.value, hinge,
    )

    private companion object {
        fun rect(r: Rect): Animatable<Rect, AnimationVector4D> = Animatable(r, Rect.VectorConverter)
    }
}

/**
 * The player screen and its morph between layouts.
 *
 * All elements (artwork + reflection + background, title, progress, controls, side panel, navigation) exist once and
 * are placed from [MorphState]. When [spec] changes (fold, unfold, posture, rotation, split screen, tab), every element
 * animates from where it is to its new rect, using the timing of the current [FoldTransitionManager] direction.
 *
 * AnimatedContent (with the fade + 1/12 slide spec) is used only for content that differs between layouts:
 * the side panel's page.
 */
@Composable
fun LayoutMorphTransition(
    spec: PlayerLayoutSpec,
    manager: FoldTransitionManager,
    motion: FoldMotion,
    startFrom: PlayerLayoutSpec?,
    onTargetChanged: (PlayerLayoutSpec) -> Unit,
    window: () -> Size,
    artwork: ArtworkState,
    ui: PlayerUiState,
    player: PlayerViewModel,
    tab: NavTab,
    onTab: (NavTab) -> Unit,
) {
    val morph = remember { MorphState(startFrom ?: spec) }
    val targetChanged by rememberUpdatedState(onTargetChanged)

    LaunchedEffect(spec) {
        targetChanged(spec)
        val s = manager.state.value
        morph.animateTo(spec, motion.timing(s.direction), collapsing = s.direction == TransitionDirection.COLLAPSE && s.isAnimating)
        manager.onAnimationFinished(s.generation)
    }

    val fadeMs = motion.timing(TransitionDirection.EXPAND).fade
    Box(Modifier.fillMaxSize()) {
        SharedArtworkTransition(artwork, { morph.artwork.value }, { morph.mirror.value }, window, motion.lowEnd, fadeMs)

        spec.hinge?.let { h ->
            // Keeps the fold visibly clear (a soft shadow on the crease) in BOOK / TABLETOP.
            Canvas(Modifier.placeAt { h }) {
                val vertical = size.height > size.width
                val brush = if (vertical) Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f), Color.Transparent))
                else Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f), Color.Transparent))
                drawRect(brush)
            }
        }

        PlayerInformation(ui, { morph.bias.value }, Modifier.placeAt { morph.info.value })
        PlayerProgress(ui, player::seekTo, Modifier.placeAt { morph.progress.value })
        PlayerControls(
            ui, { morph.bias.value },
            onShuffle = player::toggleShuffle, onPrevious = player::previous, onPlayPause = player::togglePlay,
            onNext = player::next, onRepeat = player::cycleRepeat,
            modifier = Modifier.placeAt { morph.controls.value },
        )

        val sideShown by remember { derivedStateOf { morph.sideAlpha.value > 0.01f } }
        if (sideShown || spec.sideAlpha > 0f) {
            val page = if (tab == NavTab.LIBRARY) NavTab.LIBRARY else NavTab.QUEUE
            val solid = spec.mode == PlayerLayoutMode.COMPACT
            Box(
                Modifier
                    .placeAt { morph.side.value }
                    .graphicsLayer { alpha = morph.sideAlpha.value },
            ) {
                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        if (motion.reduceMotion) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            fadeIn(animationSpec = tween(300)) + slideInHorizontally(
                                animationSpec = tween(350),
                                initialOffsetX = { it / 12 },
                            ) togetherWith fadeOut(animationSpec = tween(180))
                        }
                    },
                    label = "FoldTransition",
                ) { p ->
                    SidePanelContent(p, ui, player::playAt, solid, Modifier.fillMaxSize())
                }
            }
        }

        MorphingNavigation({ morph.rail.value }, tab, onTab, Modifier.placeAt { morph.navigation.value })
    }
}
