package com.oneuibook.siren.next.ytm

/** YouTube Music's sound: its stage has not come to the PC, so no address is found and nothing plays from it. */
object YtmStream {
    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    fun isVideoId(id: String): Boolean = VIDEO_ID.matches(id)
    @Suppress("UNUSED_PARAMETER") fun ready(videoId: String): Boolean = false
    @Suppress("UNUSED_PARAMETER") fun resolve(videoId: String): Any? = null
}
