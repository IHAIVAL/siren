package com.oneuibook.siren.next.watch

/**
 * Where the cover is on the round screen, in shares of its width: the phone draws the picture, the watch lays its buttons
 * over it. Halfway between the whole cover (0.49 wide, 0.1 down) and one that fills the screen (user 12-22 23:10 KST
 * "반으로 맞추라고 반으로"): the round edge takes only its corners.
 */
object WatchLook {
    const val COVER = 0.745f
    const val COVER_TOP = 0.05f
}
