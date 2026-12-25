package com.oneuibook.siren.next.lyrics

import android.content.Context

// Parts of the lyrics' search that need Android's own web view or video reader; without them the other sources stand.

/** Google's results page, read in a hidden web view on the phone. */
object GoogleSearch { @Suppress("UNUSED_PARAMETER") fun search(q: String): List<String>? = null }

/** Android's own translator; a PC has none, and its settings do not offer it. */
@Suppress("UNUSED_PARAMETER")
object OnDevice {
    fun available(c: Context): Boolean = false
    fun translate(c: Context, src: List<String>, source: String, target: String): List<String>? = null
}
