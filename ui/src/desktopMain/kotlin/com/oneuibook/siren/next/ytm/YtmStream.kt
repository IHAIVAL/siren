package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.ffi.YtmFilm

/** YouTube Music's sound: this build plays nothing, so no address is found and nothing comes from it (the PC app takes the phone's own). */
object YtmStream {
    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    fun isVideoId(id: String): Boolean = VIDEO_ID.matches(id)
    @Suppress("UNUSED_PARAMETER") fun ready(videoId: String): Boolean = false
    @Suppress("UNUSED_PARAMETER") fun resolve(videoId: String): Any? = null
    @Suppress("UNUSED_PARAMETER") fun typeOf(videoId: String): String = ""
    fun film(videoId: String): YtmFilm = error("no picture of $videoId here")
}
