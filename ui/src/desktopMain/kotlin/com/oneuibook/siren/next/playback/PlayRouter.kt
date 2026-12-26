package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.local.LocalSong
import com.oneuibook.siren.next.playlist.UnifiedPlaylists.Entry

/** What the shared screens ask of the sound: the phone's PlayRouter has the same calls, and the PC app builds that one in its place. */
interface PlayRouter : PlayerControls {
    fun playContext(contextUri: String, offsetUri: String?, fallbackUris: List<String>, fallbackIndex: Int, positionMs: Long = 0, here: Boolean = false)
    fun playUris(uris: List<String>, index: Int, positionMs: Long = 0, here: Boolean = false)
    fun playLocal(list: List<LocalSong>, index: Int, sourceKey: String? = null, sourceTitle: String? = null, shuffle: Boolean = false)
    /** [e] plays now, from its start, with what was to come after it; false: nothing plays here that it could be put into. */
    fun playNow(e: Entry): Boolean
    /** The preview feed is to sound: the song playing here fades out and waits; [stepBack]: it goes on, unless [stayAside] was said since. */
    fun stepAside()
    fun stepBack()
    fun stayAside()
}
