package com.oneuibook.siren.next.state

import com.oneuibook.siren.next.core.ffi.StateChange
import com.oneuibook.siren.next.core.ffi.StateStore
import com.oneuibook.siren.next.core.ffi.StateWatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The player's state (§2) as the app sees it: the core has it ([core]), and every change made there is here at once. What is
 * still Kotlin writes through [update], the UI and the media session read [state].
 */
class PlayerStore(initial: PlayerState = PlayerState()) {
    private val flow = MutableStateFlow(initial)
    val state: StateFlow<PlayerState> = flow
    val value: PlayerState get() = flow.value

    private inner class Watcher : StateWatcher {
        override fun changed(c: StateChange) = synchronized(flow) { flow.value = flow.value.with(c) }
    }

    internal val core = StateStore(Watcher()).also { c -> initial.changeFrom(PlayerState())?.let(c::put) }

    /** While this device is another Siren's remote, what that one plays lies over whatever is written here (the core has it). */
    fun update(f: (PlayerState) -> PlayerState) = synchronized(flow) {
        val was = flow.value
        val n = f(was)
        // (the core first: what follows the state may ask the core about it)
        val over = n.changeFrom(was)?.let(core::put)
        flow.value = if (over == null) n else n.with(over)
    }
}
