package com.oneuibook.siren.next.playback

import android.view.Surface
import java.io.File

/** The PC plays no moving covers yet: a clip's player that never gets a picture, so the still cover stays. */
object MediaClips : ClipPlayers {
    override val needsSurface = false
    override fun make(): ClipPlayer = object : ClipPlayer {
        override fun open(file: File, surface: Surface?, firstFrame: () -> Unit) {}
        override fun play(on: Boolean) {}
        override val durationMs = 0L
        override fun release() {}
    }
    override fun frames(file: File, everyMs: Long, w: Int, h: Int): List<IntArray>? = null
}
