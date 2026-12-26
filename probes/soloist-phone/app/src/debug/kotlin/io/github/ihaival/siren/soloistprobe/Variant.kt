package io.github.ihaival.siren.soloistprobe

import android.content.Context

/** For CI's emulator only: our own stand-in for Soloist (native/test/fake_soloist.c), packed as the real one is. */
object Variant {
    fun fetch(c: Context) = Fetch { u -> check(u.toString() == Fetch.ADDRESS); Answer(200, null, -1, c.assets.open("fake.tgz.bin")) }
    val more = mapOf("FAKE_SONG_S" to "8")
    const val SAMPLE_MS = 2_000L
}
