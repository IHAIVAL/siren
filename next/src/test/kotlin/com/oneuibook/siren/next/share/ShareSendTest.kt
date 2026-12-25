package com.oneuibook.siren.next.share

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.oneuibook.siren.next.ShareProvider
import com.oneuibook.siren.next.browse.ShareLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A picture to share handed to another app (from [ShareCardTest], whose other tests run on the PC's half too). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ShareSendTest {
    @Test fun thePictureIsWrittenAndOnlyPlainNamesInItsFolderAreServed() {
        val ctx = RuntimeEnvironment.getApplication() as Context
        val b = ShareCard.draw(ShareCard.plan(ShareCard.Look.GLASS, ShareCard.Size.CARD, ShareCard.Words("Paper Moon", "Made Up Band", listOf(ShareLine("one line of it", "그 한 줄")))), null)
        val f = ShareCard.write(ctx, b, "lyrics")
        assertNotNull(f)
        assertTrue(f!!.length() > 0)
        assertTrue(BitmapFactory.decodeFile(f.path).let { it.width == b.width && it.height == b.height })
        val sp = ShareProvider
        assertEquals(f.canonicalFile, sp.fileFor(ctx, sp.uriFor(ctx, "lyrics.png")))
        assertNull(sp.fileFor(ctx, Uri.parse("content://" + sp.authority(ctx) + "/..%2Fprefs.xml")))
        assertNull(sp.fileFor(ctx, Uri.parse("content://" + sp.authority(ctx) + "/a/lyrics.png")))
        assertNull(sp.fileFor(ctx, sp.uriFor(ctx, "nothing.png")))
        // a film goes the same way; one not whole yet, or anything else in the folder, is not served
        for (n in listOf("lyrics.mp4", "lyrics.part", "lyrics.txt")) java.io.File(sp.dir(ctx), n).writeText("x")
        assertNotNull(sp.fileFor(ctx, sp.uriFor(ctx, "lyrics.mp4")))
        for (n in listOf("lyrics.part", "lyrics.txt")) assertNull(n, sp.fileFor(ctx, sp.uriFor(ctx, n)))
        assertEquals(listOf("image/png", "video/mp4", "application/zip"), listOf("lyrics.png", "lyrics.mp4", "a.zip").map { n -> ShareProvider().getType(sp.uriFor(ctx, n)) })
        assertEquals("video/mp4", ShareCard.intent(ctx, java.io.File(sp.dir(ctx), "lyrics.mp4"), "", "").getParcelableExtra(android.content.Intent.EXTRA_INTENT, android.content.Intent::class.java)!!.type)
    }
}
