package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.state.Track

/** What the share sheet is for: the song, its lines' texts as shown, and the line sung when it opened (−1: none). */
class ShareLines(val track: Track, val texts: List<String>, val at: Int)
