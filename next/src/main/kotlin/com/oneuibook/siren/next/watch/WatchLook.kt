package com.oneuibook.siren.next.watch

/**
 * Where the cover is on the round screen, in shares of its width: the phone draws the picture, the watch lays its buttons
 * over it. 85 % of the screen's diameter wide (user 12-22 23:15 KST "지름의 85퍼센트가 폭이되게"), in the very
 * middle ("중앙엔 맞춰", "앨범이 네모니까"): the round edge cuts its four corners alike.
 */
object WatchLook {
    const val COVER = 0.85f
    const val COVER_TOP = (1f - COVER) / 2
}
