package com.example.foldable.split

import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import com.example.foldable.fold.PlayerLayoutMode
import com.example.foldable.player.ArtworkState
import com.example.foldable.player.PlayerUiState
import com.example.foldable.player.PlayerViewModel
import com.example.foldable.ui.ArtworkView
import com.example.foldable.ui.BlurredBackdrop
import com.example.foldable.ui.MirrorView
import com.example.foldable.ui.PlayerControls
import com.example.foldable.ui.PlayerInformation
import com.example.foldable.ui.PlayerProgress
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

/** Places at [frame]'s size and scales it from the top-left corner; the content itself never re-lays out. */
fun Modifier.placeScaled(frame: () -> ElementFrame): Modifier =
    placeAt { frame().let { Rect(it.topLeft, it.size) } }.graphicsLayer {
        val f = frame()
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = f.scale
        scaleY = f.scale
        alpha = f.alpha
    }

/** Rounded only on the split-line side (start) — device edges are left square. */
private class PanelShape(private val rect: Rect, private val start: Float, private val end: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = CornerRadius(start)
        val e = CornerRadius(end)
        return Outline.Rounded(RoundRect(rect, topLeft = s, topRight = e, bottomRight = e, bottomLeft = s))
    }
}

/**
 * Home + now-playing shell. The music bar opens the player beside home (unfolded / tablet) or full screen (phone
 * width); the panel's top-left buttons go full screen and back.
 *
 * Every part is placed from one [ShellFrame] computed from two progress values (open, full). Only placement and
 * drawing re-run during the animation; the home grid re-lays out only when its width really changes.
 * When the window itself changes (fold / unfold), the frame blends from what was on screen to the new layout.
 */
@Composable
fun SplitShell(
    geometry: ShellGeometry,
    controller: ShellController,
    player: PlayerViewModel,
    ui: PlayerUiState,
    art: ArtworkState,
    motion: SplitMotion,
    status: String,
) {
    val compact = geometry.mode == PlayerLayoutMode.COMPACT
    val target = controller.target
    val open = remember { Animatable(if (target == PanelState.CLOSED) 0f else 1f) }
    val full = remember { Animatable(if (target == PanelState.FULL) 1f else 0f) }

    LaunchedEffect(target) {
        val toOpen = if (target == PanelState.CLOSED) 0f else 1f
        val toFull = if (target == PanelState.FULL) 1f else 0f
        val opening = toOpen > open.value || toFull > full.value
        val spec = tween<Float>(motion.duration(opening, controller.speed), easing = FastOutSlowInEasing)
        coroutineScope {
            launch { open.animateTo(toOpen, spec) }
            launch { full.animateTo(toFull, spec) }
        }
    }

    BackHandler(enabled = target != PanelState.CLOSED) { controller.back(compact) }

    val settled = remember { derivedStateOf { !open.isRunning && open.value >= 1f } }

    // Fold / unfold: blend from the frame that was showing to the new window's frame.
    val blend = remember { Animatable(1f) }
    val holder = remember { GeometryHolder(geometry) }
    if (holder.geometry != geometry) {
        holder.from = holder.shown
        holder.geometry = geometry
        holder.pending = true
    }
    LaunchedEffect(geometry) {
        if (holder.pending) {
            holder.pending = false
            blend.snapTo(0f)
            blend.animateTo(1f, tween(motion.duration(true, controller.speed), easing = FastOutSlowInEasing))
        }
    }

    val entry = controller.entry
    val homeMotion = controller.homeMotion
    val frameState: State<ShellFrame> = remember(geometry, entry, homeMotion) {
        derivedStateOf {
            val now = SplitLayouts.frame(geometry, entry, homeMotion, open.value, full.value, settled.value)
            val from = holder.from
            // Read blend.value every time so this state follows the blend even when it starts out pending.
            val b = blend.value
            val t = if (holder.pending) 0f else b
            val shown = if (from == null || t >= 1f) now else ShellFrame.lerp(from, now, t)
            holder.shown = shown
            shown
        }
    }
    val fr = { frameState.value }
    val panelShown by remember { derivedStateOf { open.value > 0.01f || target != PanelState.CLOSED } }
    val homeScroll = rememberScrollState()
    val homeWidths = remember(geometry) { SplitLayouts.closed(geometry).home.width to SplitLayouts.split(geometry).home.width }

    Box(Modifier.fillMaxSize().background(Color(0xFF0E0E12))) {
        // Home: laid out at homeContent, shown through homeClip.
        Box(Modifier.placeAt { fr().homeClip }.clipToBounds()) {
            Box(
                Modifier.layout { m, c ->
                    val f = fr()
                    val pl = m.measure(Constraints.fixed(f.homeContent.width.roundToInt().coerceAtLeast(0), f.homeContent.height.roundToInt().coerceAtLeast(0)))
                    layout(c.maxWidth, c.maxHeight) {
                        pl.place((f.homeContent.left - f.homeClip.left).roundToInt(), (f.homeContent.top - f.homeClip.top).roundToInt())
                    }
                },
            ) {
                HomePage(homeScroll, ui.tracks, controller, status, homeWidths.first, homeWidths.second, onAlbum = { i ->
                    player.playAt(i)
                    controller.open(compact)
                })
            }
        }

        if (geometry.mode == PlayerLayoutMode.EXPANDED) {
            SideMenu(Modifier.placeAt { fr().menu.bounds }.graphicsLayer { alpha = fr().menu.alpha })
        }
        TabsBar(Modifier.placeAt { fr().tabs.bounds }.graphicsLayer { alpha = fr().tabs.alpha })

        // The separate music bar card (all entry styles but MORPH). Tapping the bar opens the player.
        Box(
            Modifier
                .placeAt { fr().bar }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = target == PanelState.CLOSED,
                ) { controller.open(compact) },
        ) {
            MiniBarCard(art, ui, motion.lowEnd, Modifier.fillMaxSize().graphicsLayer { alpha = fr().barCardAlpha })
        }

        // Panel: one layer clipped to the panel shape. In MORPH it starts as the music bar.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val f = fr()
                    alpha = f.panelAlpha
                    clip = true
                    shape = PanelShape(f.panel, f.panelCornerStart, f.panelCornerEnd)
                },
        ) {
            BlurredBackdrop(
                art.blurred, art.dominant, motion.lowEnd,
                focus = {
                    val c = fr().art.bounds.center
                    Offset(c.x / geometry.width, c.y / geometry.height)
                },
                modifier = Modifier.placeAt { fr().panel },
            )
            if (!motion.lowEnd) {
                MirrorView(
                    art.image,
                    artworkHeight = { fr().art.bounds.height },
                    modifier = Modifier.placeAt {
                        val r = fr().art.bounds
                        val gap = r.height * 0.02f
                        Rect(r.left, r.bottom + gap, r.right, r.bottom + gap + r.height * fr().mirror)
                    },
                )
            }
            ArtworkView(art.image, RoundedCornerShape(12.dp), Modifier.placeAt { fr().art.bounds })
            PlayerInformation(ui, { fr().infoBias }, Modifier.placeScaled { fr().info })
            if (panelShown) {
                PlayerProgress(ui, player::seekTo, Modifier.placeScaled { fr().progress })
                PlayerControls(
                    ui, { fr().infoBias },
                    onShuffle = player::toggleShuffle, onPrevious = player::previous, onPlayPause = player::togglePlay,
                    onNext = player::next, onRepeat = player::cycleRepeat,
                    modifier = Modifier.placeScaled { fr().controls },
                )
                PanelButtons(
                    full = target == PanelState.FULL,
                    canExpand = !compact,
                    onClose = { controller.back(compact) },
                    onExpand = { if (target == PanelState.FULL) controller.back(compact) else controller.expand() },
                    modifier = Modifier.placeScaled { fr().buttons },
                )
            }
        }

        // Music bar buttons stay on top so they work while closed; they fade as the panel opens.
        MiniBarButtons(
            ui, player::togglePlay, player::next,
            Modifier
                .placeAt { SplitLayouts.barButtons(fr().bar, geometry) }
                .graphicsLayer { alpha = fr().barButtonsAlpha },
        )
    }
}

/** What the shell last showed, so a window change can blend from it. Not snapshot state on purpose. */
private class GeometryHolder(var geometry: ShellGeometry) {
    var from: ShellFrame? = null
    var shown: ShellFrame? = null
    var pending = false
}
