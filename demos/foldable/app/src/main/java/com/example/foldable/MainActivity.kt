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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.window.layout.WindowLayoutInfo
import com.example.foldable.fold.FoldableLayoutInfo
import com.example.foldable.fold.FoldableLayoutResolver
import com.example.foldable.fold.FoldableObserver
import com.example.foldable.fold.toHingeInfo
import com.example.foldable.player.PlayerViewModel
import com.example.foldable.split.ShellGeometry
import com.example.foldable.split.ShellViewModel
import com.example.foldable.split.SplitMotion
import com.example.foldable.split.SplitShell
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Size changes (fold, unfold, rotation, split screen) are handled in place (configChanges in the manifest), so the
 * running animations survive and the layout can blend. Other changes re-create the activity; the ViewModels keep
 * playback and the panel state.
 */
class MainActivity : ComponentActivity() {

    private val player: PlayerViewModel by viewModels()
    private val shell: ShellViewModel by viewModels()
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
        val motion = SplitMotion.load(this)
        val hasHinge = observer.deviceHasHinge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                App(observer, windowLayout, hasHinge, motion, player, shell)
            }
        }
    }
}

@Composable
private fun App(
    observer: FoldableObserver,
    windowLayout: MutableStateFlow<WindowLayoutInfo?>,
    hasHinge: Boolean,
    motion: SplitMotion,
    player: PlayerViewModel,
    shell: ShellViewModel,
) {
    val layoutInfo by windowLayout.collectAsState()
    val ui by player.ui.collectAsState()
    val artwork by player.artwork.collectAsState()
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
            .background(Color(0xFF0E0E12))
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
            val safe = Rect(
                insets.getLeft(density, direction).toFloat(),
                insets.getTop(density).toFloat(),
                rootSize.width - insets.getRight(density, direction).toFloat(),
                rootSize.height - insets.getBottom(density).toFloat(),
            )
            val geometry = ShellGeometry(rootSize.width.toFloat(), rootSize.height.toFloat(), density.density, safe, state.layoutMode)
            val status = "${state.posture} · ${state.layoutMode} · ${info.widthDp.roundToInt()}×${info.heightDp.roundToInt()}dp · " +
                "${shell.controller.target} · art ${ui.artworkLoads}"
            SplitShell(geometry, shell.controller, player, ui, art, motion, status)
        }
    }
}
