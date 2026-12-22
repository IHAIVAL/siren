package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.local.LocalSong

/** What the shared screens ask of the sound: the PC app's own player is one. The phone's has the same calls. */
interface PlayRouter : PlayerControls {
    fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int, positionMs: Long = 0, here: Boolean = false)
    fun playUris(uris: List<String>, index: Int, positionMs: Long = 0, here: Boolean = false)
    fun playLocal(list: List<LocalSong>, index: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false)
}
