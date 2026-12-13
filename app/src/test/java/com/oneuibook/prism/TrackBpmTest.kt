package com.oneuibook.prism

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A song's tempo (user 2026-12-02, "가운데 비트레이트 정보에 bpm 추가"): file tags and Deezer's answers, no network. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackBpmTest {

    private fun bytes(vararg parts: Any): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        for (p in parts) when (p) {
            is String -> out.write(p.toByteArray(Charsets.ISO_8859_1))
            is Int -> out.write(p)
            is ByteArray -> out.write(p)
        }
        return out.toByteArray()
    }

    @Test fun id3TempoFrame() {
        // ID3v2.3 header, a title frame, then TBPM "128" (Latin-1)
        val tag = bytes("ID3", 3, 0, 0, 0, 0, 0, 40, "TIT2", 0, 0, 0, 5, 0, 0, 0, "Song", "TBPM", 0, 0, 0, 4, 0, 0, 0, "128")
        assertEquals(128f, TrackBpm.parseTag(tag), 0f)
        // UTF-16 with a byte order mark
        val u16 = bytes("ID3", 3, 0, 0, 0, 0, 0, 40, "TBPM", 0, 0, 0, 11, 0, 0, 1, 0xff, 0xfe, "9", 0, "5", 0, ".", 0, "5", 0)
        assertEquals(95.5f, TrackBpm.parseTag(u16), 0.01f)
    }

    @Test fun vorbisAndMp4Tempo() {
        assertEquals(140f, TrackBpm.parseTag(bytes("fLaC", 0, 0, 0, 0, 7, 0, 0, 0, "BPM=140", 9, 0, 0, 0, "TITLE=Abc")), 0f)
        assertEquals(87f, TrackBpm.parseTag(bytes("ftyp....", 0, 0, 0, 26, "tmpo", 0, 0, 0, 18, "data", 0, 0, 0, 21, 0, 0, 0, 0, 0, 87)), 0f)
        assertEquals("no tempo", 0f, TrackBpm.parseTag(bytes("fLaC", 0, 0, 0, 0, "TITLE=MBPM=4 songs")), 0f)
        assertEquals("out of range", 0f, TrackBpm.parseTag(bytes("BPM=12")), 0f)
    }

    @Test fun deezerSearchTakesTheSameArtistNearestLength() {
        val o = JSONObject("""{"data":[
            {"id":1,"title":"Made Up Song (Live)","duration":262,"artist":{"name":"Some Band"}},
            {"id":2,"title":"Made Up Song","duration":201,"artist":{"name":"Some Band"}},
            {"id":3,"title":"Made Up Song","duration":200,"artist":{"name":"Other Singer"}},
            {"id":4,"title":"Made Up Song","duration":199,"artist":{"name":"Some Band"}}
        ]}""")
        assertEquals(4L, TrackBpm.pick(o, "Some Band", 199_400))
        assertEquals(1L, TrackBpm.pick(o, "Some Band", 260_500))
        assertNull("nothing within 3 s", TrackBpm.pick(o, "Some Band", 230_000))
        assertEquals("128 BPM", TrackBpm.label(127.6f))
        assertNull(TrackBpm.label(0f))
    }
}
