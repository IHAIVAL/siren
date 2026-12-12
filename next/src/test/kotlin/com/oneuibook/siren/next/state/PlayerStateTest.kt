package com.oneuibook.siren.next.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerStateTest {
    private fun t(id: String) = Track(TrackId("spotify:$id"), "t$id", "a")

    @Test fun trackIdsCarryTheirSource() {
        assertEquals(Source.SPOTIFY, TrackId("spotify:abc").source)
        assertEquals("content://x:1", TrackId("local:content://x:1").local)
        assertEquals(Source.YTM, TrackId.of(Source.YTM, "v1").source)
        for (bad in listOf("abc", "foo:1", "spotify:")) {
            assertTrue(bad, runCatching { TrackId(bad) }.isFailure)
        }
    }

    @Test fun singIsForThisSongOnly() {
        val s = PlayerState(track = t("1")).withSing(on = true, hasPronunciation = true)
        assertTrue(s.singOn)
        val next = s.withTrack(t("2"), Palette.DEFAULT)
        assertFalse("Sing switches off on the next song", next.singOn)
        assertFalse("no pronunciation, no Sing", PlayerState(track = t("1")).withSing(true, hasPronunciation = false).singOn)
    }

    @Test fun songChangeSwapsEverythingInOneValue() {
        val p = Palette(1, listOf(2))
        val s = PlayerState(track = t("1"), playback = Playback(playing = true, positionMs = 5000)).withTrack(t("2"), p, listOf(t("3"), t("4"), t("5")))
        assertEquals(t("2"), s.track)
        assertEquals(p, s.palette)
        assertEquals(0L, s.playback.positionMs)
        // (skip latency K2(c): this song and the next three)
        assertEquals(listOf("2", "3", "4", "5"), s.prebuild.map { it.id.local })
    }

    @Test fun positionIsExtrapolatedEachFrame() {
        val pb = Playback(playing = true, positionMs = 1000, reportedAtMs = 10_000, durationMs = 3000)
        assertEquals(1500L, pb.positionAt(10_500))
        assertEquals(3000L, pb.positionAt(20_000))
        assertEquals(1000L, pb.copy(playing = false).positionAt(20_000))
    }

    @Test fun progressValuesStayInRange() {
        assertTrue(runCatching { Progress(open = 1.2f) }.isFailure)
        assertTrue(runCatching { Progress(lyrics = -0.1f) }.isFailure)
    }

    @Test fun connectOutputHasNoSession() {
        assertTrue(OutputDevice("d", "TV", OutputDevice.Kind.CONNECT).remote)
        assertFalse(OutputDevice.THIS_PHONE.remote)
    }

    /** b83 item 10: another Siren plays through the same web player, so its quality is known; any other remote one is not. */
    @Test fun qualityOnAnotherSirenOnly() {
        val song = Track(TrackId("spotify:track:x"), "S", "A")
        val sib = PlayerState(track = song, output = OutputDevice("t", "Siren Next (Tab S10+)", OutputDevice.Kind.CONNECT))
        assertEquals(Quality.SPOTIFY_WEB, Quality.of(sib))
        assertEquals(null, Quality.of(sib.copy(output = OutputDevice("tv", "Living room TV", OutputDevice.Kind.CONNECT))))
        assertEquals(Quality.SPOTIFY_WEB, Quality.of(sib.copy(output = OutputDevice.THIS_PHONE)))
    }

    /** User 12-12 "현재 재생중인 곡 재생소스 확인법 필요함": the quality line starts with where the song plays from, and keeps it when short. */
    @Test fun theQualityLineSaysWhereTheSongPlaysFrom() {
        val ytm = PlayerState(track = Track(TrackId("ytm:abcdefghijk"), "怪獣の花唄", "Vaundy"), fileQuality = Quality("AAC", 130, 0, 44.1f), bpm = 140f)
        assertEquals(Source.YTM, Quality.source(ytm))
        val l = Quality.line(ytm, "YouTube Music")
        assertEquals("YouTube Music · AAC 130kbps 44.1kHz · 140 BPM", l.first())
        assertEquals("YouTube Music · AAC", l.last())
        assertTrue(l.all { it.startsWith("YouTube Music · ") })
        // (without a name the line is as before)
        assertEquals(Quality.line(ytm), Quality.line(ytm, null))
        assertEquals("AAC 130kbps 44.1kHz · 140 BPM", Quality.line(ytm).first())
        // (a song on another device: no source named, its quality is unknown)
        val tv = PlayerState(track = Track(TrackId("ytm:abcdefghijk"), "t", "a"), output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT))
        assertEquals(null, Quality.source(tv))
        assertEquals(listOf("Spotify"), Quality.line(PlayerState(track = Track(TrackId("spotify:x"), "t", "a"), output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT)), "Spotify"))
    }
}
