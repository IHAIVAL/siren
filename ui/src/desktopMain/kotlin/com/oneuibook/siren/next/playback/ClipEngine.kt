package com.oneuibook.siren.next.playback

import java.io.File

/**
 * What reads a video on the PC: Windows' own decoder, which this module does not know. The app puts it into [MediaClips.engine]
 * when it starts. Everything waits for its result and throws when there is none.
 */
interface ClipEngine {
    /** Not for the screen's thread; everything of what comes back by one thread. */
    fun open(file: File): ClipPictures
    fun facts(file: File): ClipFacts
    /** Writes [from]'s video alone, without sound, to [to]: the same pictures in a file that can be begun again. */
    fun bare(from: File, to: File): ClipFacts
}

/** [kind]: how the pictures are packed, in four letters ("avc1" is H.264). [w] and [h] as shown, a turned video turned already. */
data class ClipFacts(val kind: String, val w: Int, val h: Int, val ms: Long, val pictures: Int, val hdr: Boolean)

/** An open video's pictures, one after another. */
interface ClipPictures : AutoCloseable {
    val w: Int
    val h: Int
    /** Goes on to the next picture and says when it is shown, ms from the beginning; -1 after the last one, and then the first comes again. */
    fun next(): Long
    /** The next picture is the last one before [ms] that needs no other. */
    fun seek(ms: Long)
    /** Draws the picture at hand as [w] times [h] points of blue, green, red and a full fourth, [pitch] bytes a line, to the memory at [at]. */
    fun draw(at: Long, pitch: Int, w: Int, h: Int)
}
