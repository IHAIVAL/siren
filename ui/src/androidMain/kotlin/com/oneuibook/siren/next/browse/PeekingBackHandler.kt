package com.oneuibook.siren.next.browse

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * [androidx.activity.compose.BackHandler], and [peek] told how far a finger swiping back from the edge has come before it
 * lets go (Android 14 and later, with gestures). `PredictiveBackHandler` would do both, but it hands even a plain Back to a
 * coroutine, a moment later than now.
 */
@Composable
internal fun PeekingBackHandler(peek: BackPeek, enabled: Boolean, onBack: () -> Unit) {
    val owner = checkNotNull(LocalOnBackPressedDispatcherOwner.current) { "no back dispatcher" }
    val life = LocalLifecycleOwner.current
    val act by rememberUpdatedState(onBack)
    val now by rememberUpdatedState(peek)
    val callback = remember {
        object : OnBackPressedCallback(false) {
            override fun handleOnBackStarted(backEvent: BackEventCompat) = now.start()
            override fun handleOnBackProgressed(backEvent: BackEventCompat) = now.move(backEvent.progress)
            override fun handleOnBackPressed() = act()
            override fun handleOnBackCancelled() = now.cancel()
        }
    }
    SideEffect { callback.isEnabled = enabled }
    DisposableEffect(owner, life) {
        owner.onBackPressedDispatcher.addCallback(life, callback)
        onDispose { callback.remove() }
    }
}
