package androidx.compose.ui.viewinterop

import android.content.Context
import android.view.TextureView
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.oneuibook.siren.next.playback.ClipView

/**
 * A phone's own view among Compose's. The one the shared screens ask for on a PC is a [TextureView], the place of a clip: it is
 * told of its place once it has one, and when it leaves, as Android does.
 */
@Composable
fun <T : View> AndroidView(factory: (Context) -> T, modifier: Modifier = Modifier, onRelease: (T) -> Unit = {}, update: (T) -> Unit = {}) {
    val context = LocalContext.current
    val view = remember { factory(context) }
    SideEffect { update(view) }
    val texture = view as? TextureView
    DisposableEffect(view) { onDispose { onRelease(view); texture?.gone() } }
    if (texture == null) return
    var size by remember { mutableStateOf(IntSize.Zero) }
    var there by remember { mutableStateOf(texture.surfaceTexture) }
    // (not within the layout that gave it its size: what is told opens files and writes states)
    LaunchedEffect(texture) {
        snapshotFlow { size }.collect { if (it.width > 0 && it.height > 0) { texture.sized(it.width, it.height); there = texture.surfaceTexture } }
    }
    ClipView(there?.target, modifier.onSizeChanged { size = it })
}
