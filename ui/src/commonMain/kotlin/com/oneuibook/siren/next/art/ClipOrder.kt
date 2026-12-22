package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.state.TrackId

/**
 * Which clip a song shows on the player when more than one source has one (3.2.0 C2): the user's own moving cover first
 * (user card 12-19 19:21 KST "내 영상 먼저"), then Canvas, then Apple's moving cover (user card 12-08 "Canvas 먼저, 없으면
 * 애플"; with Settings' "Canvas 대신 움직이는 커버 우선" Apple's before Canvas). A phone on its side shows no Canvas (b65
 * "폰 가로만!!"): there only clips in the cover's own place, Apple's and the user's square ones.
 */
object ClipOrder {
    /**
     * [hide] (3.3.0 E4): songs a photo of the user's stands for: no Canvas or Apple clip plays over it (its square is the
     * cover; a tall one is in [mine] as a still-only clip, which a phone on its side does not show, the square there).
     */
    fun shown(canvas: Map<TrackId, Clip>, apple: Map<TrackId, Clip>, mine: Map<TrackId, Clip>, appleFirst: Boolean, phoneSide: Boolean,
              hide: Set<TrackId> = emptySet()): Map<TrackId, Clip> {
        val c = if (hide.isEmpty()) canvas else canvas - hide
        val a = if (hide.isEmpty()) apple else apple - hide
        return if (phoneSide) a + mine.filterValues { it.onCover }
            else (if (a.isEmpty()) c else if (appleFirst) c + a else a + c) + mine
    }
}
