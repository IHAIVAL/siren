package io.github.ihaival.siren.soloistprobe

import android.content.Context

/** The app people get: Soloist comes from Spotify's own address and there is no other way in. */
object Variant {
    fun fetch(@Suppress("UNUSED_PARAMETER") c: Context) = Fetch()
    val more = emptyMap<String, String>()
    const val SAMPLE_MS = 10_000L
}
