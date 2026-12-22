package com.oneuibook.siren.next.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** The one place the player's state lives (§2): sources write through [update], the UI and the media session read [state]. */
class PlayerStore(initial: PlayerState = PlayerState()) {
    private val flow = MutableStateFlow(initial)
    val state: StateFlow<PlayerState> = flow
    val value: PlayerState get() = flow.value

    /**
     * Siren 링크 (plan §5): while this device is another Siren's remote, what that device plays is laid over every
     * write ([com.oneuibook.siren.next.link.LinkRemote]), so this phone's own players, still reporting, never show
     * through; the layout's values (progress, Sing) still change. Null: nothing laid over.
     */
    @Volatile var pin: ((PlayerState) -> PlayerState)? = null
        set(v) { field = v; update { it } }

    fun update(f: (PlayerState) -> PlayerState) = flow.update { s -> f(s).let { n -> pin?.invoke(n) ?: n } }
}
