package com.oneuibook.siren.next.browse

/**
 * Where the bottom bar's tab pill stands over the pages, its [top] and its [foot] in dp above the pages' foot. Both are
 * read as a page is measured and drawn, so the backing under the pill (PageFoot) goes with the bar's fold and with the
 * keyboard without composing the page again. [shows]: how much of it there is, 0 (none, and no backing) .. 1; read as drawn.
 * [room]: how far over the foot a page's list ends for it.
 */
internal class PillPlace(val top: () -> Float, val foot: () -> Float, val room: () -> Float = top, val shows: () -> Float = { 1f })
