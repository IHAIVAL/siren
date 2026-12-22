package com.oneuibook.siren.next.lyrics

import com.oneuibook.siren.next.core.ffi.htmlDecode
import com.oneuibook.siren.next.core.ffi.htmlLines
import com.oneuibook.siren.next.core.wire

/** Web pages as text (core/siren-lyrics, html.rs). */
object Html {
    val TAG = Regex("<[^>]+>")

    /** Named and numeric entities decoded; text escaped twice ("&amp;lsquo;") decoded again (at most three times). */
    fun decode(s: String?): String = htmlDecode(s.wire())

    /** A page's text, one line per line break or paragraph, without scripts and empty lines. */
    fun lines(html: String?): List<String> = htmlLines(html.wire())
}
