package com.oneuibook.siren.next.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** The one place the player's state lives (§2): sources write through [update], the UI and the media session read [state]. */
class PlayerStore(initial: PlayerState = PlayerState()) {
    private val flow = MutableStateFlow(initial)
    val state: StateFlow<PlayerState> = flow
    val value: PlayerState get() = flow.value

    fun update(f: (PlayerState) -> PlayerState) = flow.update(f)
}
