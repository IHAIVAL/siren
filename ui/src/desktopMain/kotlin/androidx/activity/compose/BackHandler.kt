package androidx.activity.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import java.util.concurrent.CopyOnWriteArrayList

/** Who takes a step back next, the last one put on screen first: the PC shell calls [back] for Esc and the mouse's back button. */
object BackStack {
    internal class Entry { @Volatile var on = false; @Volatile var act: () -> Unit = {} }
    internal val entries = CopyOnWriteArrayList<Entry>()

    /** One step back; false when nothing on screen takes it. */
    fun back(): Boolean { val e = entries.lastOrNull { it.on } ?: return false; e.act(); return true }
}

@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) {
    val act by rememberUpdatedState(onBack)
    val e = remember { BackStack.Entry() }
    SideEffect { e.on = enabled }
    DisposableEffect(e) {
        e.act = { act() }
        BackStack.entries += e
        onDispose { BackStack.entries -= e }
    }
}
