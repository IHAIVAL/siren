package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** An artist whose songs and releases both did not come: said once, and the button brings the page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h2200dp-night-mdpi")
class ArtistRetryTest {
    @Test fun aPageOfNothingSaysSoAndIsAskedForAgain() {
        val r = ArtistRetryRig("artist_retry") { it.startsWith("/artists/") }
        try {
            assertEquals("said once: ${r.texts()}", 1, r.failures)
            assertEquals("no heading over nothing", 0, r.said(R.string.popular_songs) + r.said(R.string.discography))
            r.up(); r.retry()
            assertEquals(0, r.failures)
            assertTrue("${r.texts()}", "Supernova Love" in r.texts() && r.texts().any { it.startsWith("IVE album") })
        } finally { r.close() }
    }
}
