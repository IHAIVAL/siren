package com.example.foldable

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.WindowLayoutInfo
import com.example.foldable.fold.FoldableLayoutInfo
import com.example.foldable.fold.FoldableLayoutResolver
import com.example.foldable.fold.FoldableObserver
import com.example.foldable.fold.FoldableState
import com.example.foldable.fold.toHingeInfo
import com.example.foldable.layout.LayoutGeometry
import com.example.foldable.layout.PlayerLayouts
import com.example.foldable.player.PlayerViewModel
import com.example.foldable.transition.FoldMotion
import com.example.foldable.transition.FoldTransitionState
import com.example.foldable.transition.FoldTransitionViewModel
import com.example.foldable.transition.LayoutMorphTransition
import com.example.foldable.transition.NavTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Size changes (fold, unfold, rotation, split screen) are handled in place (see configChanges in the manifest), so
 * the composition and its running animations survive and the layout can morph. Everything else (locale, theme,
 * density…) still re-creates the activity; the ViewModels and rememberSaveable keep playback, the tab and the last
 * layout, and the new screen morphs on from the last layout.
 */
class MainActivity : ComponentActivity() {

    private val player: PlayerViewModel by viewModels()
    private val transitions: FoldTransitionViewModel by viewModels()
    private val windowLayout = MutableStateFlow<WindowLayoutInfo?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val observer = FoldableObserver(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                observer.observe().collect { windowLayout.value = it }
            }
        }
        val motion = FoldMotion.load(this)
        val hasHinge = observer.deviceHasHinge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                FoldableApp(observer, windowLayout, hasHinge, motion, player, transitions)
            }
        }
    }
}

@Composable
private fun FoldableApp(
    observer: FoldableObserver,
    windowLayout: MutableStateFlow<WindowLayoutInfo?>,
    hasHinge: Boolean,
    motion: FoldMotion,
    player: PlayerViewModel,
    transitions: FoldTransitionViewModel,
) {
    val layoutInfo by windowLayout.collectAsState()
    val ui by player.ui.collectAsState()
    val artwork by player.artwork.collectAsState()
    var tab by rememberSaveable { mutableStateOf(NavTab.NOW_PLAYING) }
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var rootPos by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val configuration = LocalConfiguration.current
    val displaySmallestDp = remember(configuration) { observer.displaySmallestDp() }
    val insets = WindowInsets.safeDrawing

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101014))
            .onGloballyPositioned {
                rootSize = it.size
                rootPos = it.positionInWindow()
            },
    ) {
        val art = artwork
        if (rootSize != IntSize.Zero && art != null) {
            val feature = layoutInfo?.let { FoldableObserver.foldingFeature(it) }
            val info = FoldableLayoutInfo(
                windowWidthPx = rootSize.width,
                windowHeightPx = rootSize.height,
                density = density.density,
                hinge = feature?.toHingeInfo(rootPos.x, rootPos.y),
                deviceHasHinge = hasHinge,
                displaySmallestDp = displaySmallestDp,
            )
            val state = FoldableLayoutResolver.resolve(info)
            val manager = transitions.manager(state.layoutMode)
            SideEffect { manager.onTarget(state.layoutMode) }
            val transition by manager.state.collectAsState()

            val statusChip = with(density) { 30.dp.toPx() }
            val safe = Rect(
                insets.getLeft(density, direction).toFloat(),
                insets.getTop(density).toFloat() + statusChip,
                rootSize.width - insets.getRight(density, direction).toFloat(),
                rootSize.height - insets.getBottom(density).toFloat(),
            )
            val geometry = LayoutGeometry(rootSize.width.toFloat(), rootSize.height.toFloat(), density.density, safe, info.hinge)
            val spec = PlayerLayouts.spec(state.layoutMode, geometry, sidePanel = tab != NavTab.NOW_PLAYING)
            val size = Size(rootSize.width.toFloat(), rootSize.height.toFloat())

            LayoutMorphTransition(
                spec = spec,
                manager = manager,
                motion = motion,
                startFrom = transitions.lastSpec,
                onTargetChanged = { transitions.lastSpec = it },
                window = { size },
                artwork = art,
                ui = ui,
                player = player,
                tab = tab,
                onTab = { tab = it },
            )
            StatusChip(state, info, transition, ui.artworkLoads, Modifier.align(Alignment.TopCenter).windowInsetsPadding(insets))
        }
    }
}

/** One line for testing on a device: posture, layout, window size, fold bounds, artwork loads. */
@Composable
private fun StatusChip(state: FoldableState, info: FoldableLayoutInfo, transition: FoldTransitionState, artworkLoads: Int, modifier: Modifier) {
    val hinge = state.hingeBounds?.let { h ->
        " · fold ${(h.left / info.density).roundToInt()},${(h.top / info.density).roundToInt()} " +
            "${(h.width / info.density).roundToInt()}×${(h.height / info.density).roundToInt()}dp" +
            if (state.isSeparating) " split" else ""
    } ?: ""
    val moving = if (transition.isAnimating) " ⇢" else ""
    Text(
        "${state.posture} · ${state.layoutMode}$moving · ${info.widthDp.roundToInt()}×${info.heightDp.roundToInt()}dp$hinge · art $artworkLoads",
        color = Color.White.copy(alpha = 0.8f),
        fontSize = 11.sp,
        maxLines = 1,
        modifier = modifier
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.4f))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}
