package com.oneuibook.siren.next.lyrics

// Parts of the lyrics' search that need Android's own web view or video reader; without them the other sources stand.

/** Google's results page, read in a hidden web view on the phone. */
object GoogleSearch { @Suppress("UNUSED_PARAMETER") fun search(q: String): List<String>? = null }

/** Reads burnt-in subtitles on the phone; here only the self test's answer shape. */
object VideoOcr { class Probe(val status: String, val summary: String, val detail: String = "") }
