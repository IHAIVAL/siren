package com.oneuibook.siren.next.playback

/** What the media session (notification, lock screen, Bluetooth buttons) can ask the playing source to do. */
interface PlayerControls {
    fun toggle()
    fun next()
    fun previous()
    fun seek(ms: Long)
    fun toggleShuffle()
    fun cycleRepeat()
}
