package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.local.LocalSong

/** What the shared screens ask of the sound: the phone's PlayRouter has the same calls, and the PC app builds that one in its place. */
interface PlayRouter : PlayerControls {
    fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int, positionMs: Long = 0, here: Boolean = false)
    fun playUris(uris: List<String>, index: Int, positionMs: Long = 0, here: Boolean = false)
    fun playLocal(list: List<LocalSong>, index: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false)
}
