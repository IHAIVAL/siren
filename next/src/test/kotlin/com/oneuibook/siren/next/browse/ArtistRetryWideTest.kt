package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The same on a wide page, where nothing at all left the waiting rows there for good. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w800dp-h2000dp-night-mdpi")
class ArtistRetryWideTest {
    @Test fun aWidePageOfNothingSaysSoAndIsAskedForAgain() {
        val r = ArtistRetryRig("artist_retry_wide") { it.startsWith("/artists/") }
        try {
            assertEquals("${r.texts()}", 1, r.failures)
            r.up(); r.retry()
            assertEquals(0, r.failures)
            assertTrue("${r.texts()}", r.said(R.string.artist_latest) == 1 && "Supernova Love" in r.texts())
        } finally { r.close() }
    }
}
