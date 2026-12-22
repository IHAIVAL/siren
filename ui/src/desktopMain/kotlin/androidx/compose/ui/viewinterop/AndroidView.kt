package androidx.compose.ui.viewinterop

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A phone's own view among Compose's: none on a PC. Only the clips' phone branch asks (ClipPlayers.needsSurface). */
@Suppress("UNUSED_PARAMETER")
@Composable
fun <T : View> AndroidView(factory: (Context) -> T, modifier: Modifier = Modifier, onRelease: (T) -> Unit = {}, update: (T) -> Unit = {}) {}
