package com.oneuibook.siren.next.net

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A server's scan kept on the phone (filesDir/net/<id>/index.json) comes back the same. */
@RunWith(RobolectricTestRunner::class)
class NetIndexTest {
    @Test fun indexSurvivesItsFile() {
        val fs = FakeFs().apply { put("Music/A/01 - a.flac"); put("Music/A/cover.jpg") }
        val sc = NetScanner(fs, listOf("Music"), { NetTags("t", "a", "b", "c", 1, 2, 3) }) { 5000L }
        val i = sc.tag(sc.list(NetIndex()))
        val f = java.io.File.createTempFile("netindex", ".json")
        NetIndex.save(f, i)
        assertEquals(i, NetIndex.load(f))
        f.delete()
        assertEquals(NetIndex(), NetIndex.load(f))
    }
}
