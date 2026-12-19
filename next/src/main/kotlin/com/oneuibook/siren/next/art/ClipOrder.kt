package com.oneuibook.siren.next.art

import com.oneuibook.siren.next.state.TrackId

/**
 * Which clip a song shows on the player when more than one source has one (3.2.0 C2): the user's own moving cover first
 * (user card 12-19 19:21 KST "내 영상 먼저"), then Canvas, then Apple's moving cover (user card 12-08 "Canvas 먼저, 없으면
 * 애플"; with Settings' "Canvas 대신 움직이는 커버 우선" Apple's before Canvas). A phone on its side shows no Canvas (b65
 * "폰 가로만!!"): there only clips in the cover's own place, Apple's and the user's square ones.
 */
object ClipOrder {
    fun shown(canvas: Map<TrackId, Clip>, apple: Map<TrackId, Clip>, mine: Map<TrackId, Clip>, appleFirst: Boolean, phoneSide: Boolean): Map<TrackId, Clip> =
        if (phoneSide) apple + mine.filterValues { it.onCover }
        else (if (apple.isEmpty()) canvas else if (appleFirst) canvas + apple else apple + canvas) + mine
}
