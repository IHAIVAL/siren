package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The songs came and the releases did not: the songs stay, and the releases' place says so. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h2200dp-night-mdpi")
class ArtistRetryPartTest {
    @Test fun whatCameStaysAndTheRestIsAskedForAgain() {
        val r = ArtistRetryRig("artist_retry_part") { it.startsWith("/artists/a1/albums") }
        try {
            assertTrue("${r.texts()}", "Supernova Love" in r.texts())
            assertEquals("${r.texts()}", listOf(1, 1), listOf(r.failures, r.said(R.string.discography)))
            r.up(); r.retry()
            assertEquals(0, r.failures)
            assertTrue("${r.texts()}", "Supernova Love" in r.texts() && r.texts().any { it.startsWith("IVE album") })
        } finally { r.close() }
    }
}
