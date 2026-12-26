package com.oneuibook.siren.next.lyrics

import android.content.Context

// Parts of the lyrics' search that are Android's own on the phone; without them the other sources stand.

/** Google's results page, read in a hidden page of the browser engine by what the PC app puts in ([engine]). */
object GoogleSearch {
    /** The result links for a search, in Google's order; null when Google could not be read. Worker thread. */
    @Volatile var engine: ((String) -> List<String>?)? = null
    fun search(q: String): List<String>? = engine?.invoke(q)
}

/** Android's own translator; a PC has none, and its settings do not offer it. */
@Suppress("UNUSED_PARAMETER")
object OnDevice {
    fun available(c: Context): Boolean = false
    fun translate(c: Context, src: List<String>, source: String, target: String): List<String>? = null
}
