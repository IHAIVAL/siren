package com.oneuibook.siren.next.playback

import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A song's tempo (old TrackBpmTest, moved as it was): file tags and Deezer's answers, no network; then Next's wiring. */
@RunWith(RobolectricTestRunner::class)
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

    private val tmp = java.io.File(System.getProperty("java.io.tmpdir"), "bpm_test_" + System.nanoTime())

    @Test fun spotifySongByKeptIsrcThenNameSearch() {
        val asked = mutableListOf<String>()
        val http = LyricsHttp { url, _, _ ->
            asked += url
            when {
                url.contains("/track/isrc:KRA401200001") -> """{"id":11,"bpm":123.4}"""
                url.contains("/search") -> """{"data":[{"id":7,"duration":200,"artist":{"name":"Some Band"}}]}"""
                url.endsWith("/track/7") -> """{"id":7,"bpm":96}"""
                else -> null
            }
        }
        val b = TrackBpm(http, { it.run() }, java.io.File(tmp, "a.json"), isrcOf = { id -> if (id == "S1") "kra401200001" else null })
        var got = 0f
        b.request(Track(TrackId("spotify:S1"), "Made Up", "Some Band", durationMs = 200_000)) { got = it }
        assertEquals(123.4f, got, 0.01f)
        assertTrue(asked.single().startsWith("https://api.deezer.com/track/isrc:KRA401200001"))
        // no ISRC kept: the name search, the nearest length
        b.request(Track(TrackId("spotify:S2"), "Made Up (feat. X)", "Some Band, Other", durationMs = 199_000)) { got = it }
        assertEquals(96f, got, 0f)
        assertTrue(asked.all { TrackBpm.isAllowedUrl(it) })
        // known: at once, nothing asked again (also after a restart, from the file)
        asked.clear()
        val again = TrackBpm(http, { it.run() }, java.io.File(tmp, "a.json"))
        again.request(Track(TrackId("spotify:S1"), "Made Up", "Some Band", durationMs = 200_000)) { got = it }
        assertEquals(123.4f, got, 0.01f); assertTrue(asked.isEmpty())
        assertEquals(96f, again.cached(Track(TrackId("spotify:S2"), "x", "y")), 0f)
    }

    @Test fun aMissIsNotAskedAgainForAWeek() {
        var asks = 0
        var now = 1_000_000L
        val b = TrackBpm(LyricsHttp { _, _, _ -> asks++; null }, { it.run() }, null, now = { now })
        val t = Track(TrackId("spotify:S3"), "Nothing", "Nobody", durationMs = 100_000)
        b.request(t) { }
        val first = asks
        assertTrue(first > 0)
        b.request(t) { }
        assertEquals(first, asks)
        now += TrackBpm.MISS_TTL_MS + 1
        b.request(t) { }
        assertTrue(asks > first)
    }

    @Test fun onDeviceSongReadsItsFileNeverTheNetwork() {
        var net = 0
        val tag = bytes("fLaC", 0, 0, 0, 0, 7, 0, 0, 0, "BPM=140")
        val b = TrackBpm(LyricsHttp { _, _, _ -> net++; null }, { it.run() }, null,
            uriOf = { "content://media/external/audio/media/5" }, readHead = { if (it.endsWith("/5")) tag else null })
        var got = 0f
        b.request(Track(TrackId("local:5"), "Song", "Artist")) { got = it }
        assertEquals(140f, got, 0f)
        assertEquals(0, net)
        assertFalse(TrackBpm.isAllowedUrl("https://evil.example/api.deezer.com/"))
        assertFalse(TrackBpm.isAllowedUrl("http://api.deezer.com/track/1"))
    }

    @Test fun anotherRecordingsTempoForBorrowedLyrics() {
        var asks = 0
        val http = LyricsHttp { url, _, _ ->
            asks++
            when {
                url.contains("/search") -> """{"data":[{"id":8,"duration":230,"artist":{"name":"Some Band"}}]}"""
                url.endsWith("/track/8") -> """{"id":8,"bpm":101}"""
                else -> null
            }
        }
        val b = TrackBpm(http, { it.run() }, null)
        assertEquals(101f, b.forVersion("Some Band", "Made Up", 231_000), 0f)
        val n = asks
        assertEquals("kept", 101f, b.forVersion("Some Band", "Made Up", 231_400), 0f)
        assertEquals(n, asks)
        assertEquals(0f, b.forVersion("", "Made Up", 231_000), 0f)
    }
}
