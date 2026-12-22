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

    /**
     * Siren 링크 (plan §5): while this device is another Siren's remote, what that device plays is laid over every
     * write ([com.oneuibook.siren.next.link.LinkRemote]), so this phone's own players, still reporting, never show
     * through; the layout's values (Sing) still change. Null: nothing laid over.
     */
    @Volatile var pin: ((PlayerState) -> PlayerState)? = null
        set(v) { field = v; update { it } }

    /** What the core changed; the answer is what [pin] laid over it. */
    private inner class Watcher : StateWatcher {
        override fun changed(c: StateChange): StateChange? = synchronized(flow) {
            val n = flow.value.with(c)
            val shown = pin?.invoke(n) ?: n
            flow.value = shown
            if (shown === n) null else shown.changeFrom(n)
        }
    }

    internal val core = StateStore(Watcher()).also { c -> initial.changeFrom(PlayerState())?.let(c::put) }

    fun update(f: (PlayerState) -> PlayerState) = synchronized(flow) {
        val was = flow.value
        val n = f(was).let { pin?.invoke(it) ?: it }
        // (the core first: what follows the state may ask the core about it)
        n.changeFrom(was)?.let(core::put)
        flow.value = n
    }
}
