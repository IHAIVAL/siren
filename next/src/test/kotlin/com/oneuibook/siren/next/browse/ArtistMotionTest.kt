package com.oneuibook.siren.next.browse

import com.oneuibook.siren.next.art.AppleMotion
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 2.8.7 (user 12-13 "아티스트 영상 아직도 안됨", Imagine Dragons: the phone had the moving photo's address and the photo
 * stood still): the player is given the stream's one .mp4, not the playlist; and each step is written down for the
 * self test, without the address.
 *
 * The playlists below have the shape the live probe read on 12-13 (run 49114831941): a master of H.264 variants, the
 * 1080 one a single .mp4 in byte ranges.
 */
@RunWith(RobolectricTestRunner::class)
class ArtistMotionTest {
    private val base = "https://mvod.itunes.apple.com/itunes-assets/a"
    private val master = """#EXTM3U
#EXT-X-STREAM-INF:BANDWIDTH=900000,RESOLUTION=720x720,CODECS="avc1.640020"
v720.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1080x1080,CODECS="avc1.640028"
v1080.m3u8"""
    private val oneMedia = """#EXTM3U
#EXT-X-MAP:URI="clip.mp4",BYTERANGE="800@0"
#EXTINF:6.0,
#EXT-X-BYTERANGE:500000@800
clip.mp4"""

    private fun net(answers: Map<String, String>) {
        AppleMotion.net = AppleMotion.Net { url, _ ->
            answers.entries.firstOrNull { url.startsWith(it.key) }?.let { AppleMotion.Got(200, it.value.toByteArray()) } ?: AppleMotion.Got(404, null)
        }
    }

    @After fun back() { AppleMotion.net = AppleMotion.Net { _, _ -> null }; ArtistMotion.last = "none since the app started" }

    @Test fun thePlayerGetsTheOneFileNotThePlaylist() {
        net(mapOf("$base/P.m3u8" to master, "$base/v1080.m3u8" to oneMedia))
        val (address, kind) = ArtistMotion.source("$base/P.m3u8?x=1")
        assertEquals("$base/clip.mp4", address)
        assertEquals("one file .mp4 1080x1080", kind)
    }

    @Test fun aStreamInPiecesOrWithoutAnAnswerIsLeftAsThePlaylist() {
        net(mapOf("$base/P.m3u8" to master, "$base/v1080.m3u8" to "#EXTM3U\n#EXTINF:6.0,\ns1.ts\n#EXTINF:6.0,\ns2.ts"))
        val (address, kind) = ArtistMotion.source("$base/P.m3u8")
        assertEquals("$base/P.m3u8", address)
        assertEquals("the playlist itself (2 pieces)", kind)
        AppleMotion.net = AppleMotion.Net { _, _ -> null }
        val (again, why) = ArtistMotion.source("$base/P.m3u8")
        assertEquals("no answer: still the playlist, never nothing", "$base/P.m3u8", again)
        assertTrue(why, why.startsWith("the playlist itself ("))
    }

    @Test fun eachStepIsWrittenDownWithoutTheAddress() {
        var t = 0L
        val n = ArtistMotion.Note("one file .mp4 1080x1080") { t }
        assertEquals("one file .mp4 1080x1080: asked", ArtistMotion.last)
        t = 300; n.opened()
        assertEquals("one file .mp4 1080x1080: opened after 300 ms, no picture yet", ArtistMotion.last)
        t = 900; n.picture("surface")
        assertEquals("one file .mp4 1080x1080: first picture after 900 ms (surface)", ArtistMotion.last)
        // (the player's own word a little later, and the page left, change nothing once a picture was seen)
        t = 950; n.picture("player"); n.opened(); n.left()
        assertEquals("one file .mp4 1080x1080: first picture after 900 ms (surface)", ArtistMotion.last)

        t = 0
        val gone = ArtistMotion.Note("the playlist itself (2 pieces)") { t }
        t = 4000; gone.opened(); gone.left()
        assertTrue(ArtistMotion.last, ArtistMotion.last.startsWith("the playlist itself (2 pieces): left after 4000 ms without a picture; clip player: opens "))
        assertTrue("no address in the line", "http" !in ArtistMotion.last)
    }
}
