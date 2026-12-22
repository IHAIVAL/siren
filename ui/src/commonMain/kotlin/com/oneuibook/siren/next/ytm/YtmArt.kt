package com.oneuibook.siren.next.ytm

import com.oneuibook.siren.next.core.ffi.ytmArtBest
import com.oneuibook.siren.next.core.ffi.ytmArtBig
import com.oneuibook.siren.next.core.ffi.ytmArtSquare
import com.oneuibook.siren.next.core.ffi.ytmArtSteps
import com.oneuibook.siren.next.core.ffi.ytmArtVideo
import com.oneuibook.siren.next.core.ffi.ytmArtWide
import com.oneuibook.siren.next.core.wire

/**
 * YouTube Music's pictures at the size they are drawn (b106, user 12-13 "썸네일로 만든 앨범커버 화질은 이게 최선이야?").
 * Pure, addresses only: the core's (core/siren-sources/src/ytm/art.rs).
 */
object YtmArt {
    /** The video a picture's address is of, null when it is not a video's picture. */
    fun videoId(url: String): String? = ytmArtVideo(url.wire())

    /** A video's own 16:9 picture for a list's row (320×180, there for every video). */
    fun wide(videoId: String): String? = ytmArtWide(videoId.wire())

    /** A page head's picture: a video's largest (asked down [steps] where a video has none that large), else [url]. */
    fun big(url: String): String = ytmArtBig(url.wire())

    /** What to ask for [url] in turn until one answers: a video's largest picture down to its smallest, else [url] alone. */
    fun steps(url: String): List<String> = ytmArtSteps(url.wire())

    /** The player's cover for a song whose picture is [url]: the addresses to ask in turn, the largest first, [url] itself among them. */
    fun best(url: String): List<String> = ytmArtBest(url.wire())

    /**
     * The middle square of a video's picture [w]×[h], as (left, top, side): the whole height of a 16:9 picture; of a
     * 4:3 one the 16:9 band in its middle, without the black bars above and under it.
     */
    fun square(w: Int, h: Int): Triple<Int, Int, Int> = ytmArtSquare(w, h).let { Triple(it.left, it.top, it.side) }
}
