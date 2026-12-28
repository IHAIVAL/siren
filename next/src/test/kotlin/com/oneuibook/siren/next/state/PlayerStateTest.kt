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

    /** The PC's Soloist (docs/SOLOIST_PLAN.md §7.3) may bring lossless or not: the phone it plays for as a remote cannot know, its web player beside it is as before. */
    @Test fun qualityOnThePcsSoloistIsNotGuessed() {
        val pc = PlayerState(track = Track(TrackId("spotify:track:x"), "S", "A"), output = OutputDevice("p", "Siren PC", OutputDevice.Kind.CONNECT))
        assertEquals(Quality.SPOTIFY_WEB, Quality.of(pc))
        assertEquals(Quality.SPOTIFY_WEB, Quality.of(pc.copy(output = pc.output.copy(name = "Siren PC (ALLY)", type = "Computer"))))
        assertEquals(null, Quality.of(pc.copy(output = pc.output.copy(name = "Siren PC (ALLY)", type = "Speaker"))))
        // (where Soloist plays, what it gets counts, and nothing when it has not said; a song of another source is not its)
        val here = pc.copy(output = OutputDevice.THIS_PHONE, fileQuality = Quality("PCM", 1411))
        val was = Quality.ofSpotify
        try {
            for (q in listOf(Quality("FLAC", 0, 24, 44.1f), Quality("Vorbis", 160), null)) { Quality.ofSpotify = { q }; assertEquals(q, Quality.of(here)) }
            assertEquals("PCM", Quality.of(here.copy(track = Track(TrackId("local:1"), "S", "A")))!!.codec)
            assertEquals(Quality.SPOTIFY_WEB, Quality.of(pc))
        } finally { Quality.ofSpotify = was }
        assertEquals(Quality.SPOTIFY_WEB, Quality.of(here))
    }

    /** User 12-27 "리모컨에서 음질 보아게 해달라니까": what the Siren over there told of its song comes before the rule, whichever player it has; another source's is never a Connect device's. */
    @Test fun qualityOnConnectIsWhatTheSirenThereTold() {
        val flac = Quality("FLAC", 0, 24, 44.1f)
        val pc = PlayerState(track = Track(TrackId("spotify:track:x"), "S", "A"), output = OutputDevice("p", "Siren PC (ALLY)", OutputDevice.Kind.CONNECT, "Speaker"), fileQuality = flac)
        assertEquals(flac, Quality.of(pc))
        assertEquals(listOf("FLAC 24bit/44.1kHz", "FLAC"), Quality.remoteLine(pc, "app", named = false))
        assertEquals(flac, Quality.of(pc.copy(output = pc.output.copy(type = "Computer"))))
        assertEquals(null, Quality.of(pc.copy(track = Track(TrackId("local:1"), "S", "A"))))
    }

    /** User 12-24: Spotify's own app on the PC Siren runs on is no other device: no mark and no name before the words. The phone knows none such. */
    @Test fun anAppOnThisVeryMachineIsNotElsewhere() {
        val s = PlayerState(track = Track(TrackId("spotify:track:x"), "S", "A"), output = OutputDevice("p", "MY-PC", OutputDevice.Kind.CONNECT, "Computer"), bpm = 128f)
        assertTrue(s.output.elsewhere); assertFalse(OutputDevice.THIS_PHONE.elsewhere)
        assertEquals("MY-PC · by the app · 128 BPM", Quality.remoteLine(s, "by the app").first())
        assertEquals("by the name the player has for it", "거실PC · by the app · 128 BPM", Quality.remoteLine(s, "by the app", device = "거실PC").first())
        val was = OutputDevice.alsoHere
        try {
            OutputDevice.alsoHere = { it.name == "MY-PC" || it.name == "Siren PC (MY-PC)" }
            assertEquals(false to true, s.output.elsewhere to s.output.remote)
            assertEquals(listOf("by the app · 128 BPM", "by the app"), Quality.remoteLine(s, "by the app"))
            // (Siren's own player here before it is recognised: nothing is claimed)
            assertEquals(listOf("128 BPM"), Quality.remoteLine(s.copy(output = s.output.copy(name = "Siren PC (MY-PC)", type = "Speaker")), "by the app"))
            assertTrue(s.output.copy(name = "TV").elsewhere)
            assertTrue("another Siren this one is the remote of", s.output.copy(kind = OutputDevice.Kind.SIREN).elsewhere)
        } finally { OutputDevice.alsoHere = was }
    }

    /** User 12-23 "사이렌 커넥트 네트워크로 보내주면 되잖아": as another Siren's remote, what that one says; nothing said, nothing shown. */
    @Test fun qualityOnARemoteIsWhatTheOtherSirenSays() {
        val far = PlayerState(track = Track(TrackId("spotify:x"), "S", "A"), output = OutputDevice("b", "RogAlly", OutputDevice.Kind.SIREN), fileQuality = Quality("FLAC", 0, 24, 44.1f))
        assertEquals(Quality("FLAC", 0, 24, 44.1f), Quality.of(far))
        assertEquals("not guessed for a Spotify song either", null, Quality.of(far.copy(fileQuality = null, output = far.output.copy(name = "Siren PC"))))
    }

    /** User 12-23 "리모컨인건 구분 가능해야해": every step but the last names the playing device; the last is the codec beside the mark. */
    @Test fun aRemotesLineNamesTheDevice() {
        val far = PlayerState(track = Track(TrackId("local:link.b.1"), "S", "A"), output = OutputDevice("b", "RogAlly", OutputDevice.Kind.SIREN), fileQuality = Quality("FLAC", 1411, 24, 44.1f), bpm = 128f)
        assertEquals(listOf("RogAlly · FLAC 24bit/44.1kHz 1411kbps · 128 BPM", "RogAlly · FLAC 24bit/44.1kHz 1411kbps", "RogAlly · FLAC 24bit/44.1kHz", "RogAlly · FLAC", "FLAC"),
            Quality.remoteLine(far, "app"))
        // (a long name is cut before a figure goes)
        val long = Quality.remoteLine(far.copy(output = far.output.copy(name = "거실에 있는 Galaxy Tab S10+ Ultra")), "app")
        assertEquals("거실에 있는 Gal… · FLAC 24bit/44.1kHz 1411kbps", long[2])
        assertEquals("거실에 있는 Gal… · FLAC", long[long.size - 2])
        // (not known yet: the device alone)
        assertEquals(listOf("RogAlly · 128 BPM", "RogAlly"), Quality.remoteLine(far.copy(fileQuality = null), "app"))
        // the Spotify app plays: it is said to follow that app's setting; a speaker or a TV is not the app
        val app = PlayerState(track = Track(TrackId("spotify:x"), "S", "A"), output = OutputDevice("c", "RogAlly", OutputDevice.Kind.CONNECT, "Computer"))
        assertEquals(listOf("RogAlly · app", "RogAlly"), Quality.remoteLine(app, "app"))
        assertEquals(listOf("RogAlly"), Quality.remoteLine(app.copy(output = app.output.copy(type = "Speaker")), "app"))
    }

    /** User 12-25 "음질줄에 왜 또나오는거더라": the same steps without the name where the player says it elsewhere. */
    @Test fun aRemotesLineWithoutTheNameItHasElsewhere() {
        val far = PlayerState(track = Track(TrackId("local:link.b.1"), "S", "A"), output = OutputDevice("b", "RogAlly", OutputDevice.Kind.SIREN), fileQuality = Quality("FLAC", 1411, 24, 44.1f), bpm = 128f)
        assertEquals(listOf("FLAC 24bit/44.1kHz 1411kbps · 128 BPM", "FLAC 24bit/44.1kHz 1411kbps", "FLAC 24bit/44.1kHz", "FLAC"), Quality.remoteLine(far, "app", named = false))
        assertEquals(listOf("128 BPM"), Quality.remoteLine(far.copy(fileQuality = null), "app", named = false))
        assertEquals("the marks alone", emptyList<String>(), Quality.remoteLine(far.copy(fileQuality = null, bpm = null), "app", named = false))
        val app = PlayerState(track = Track(TrackId("spotify:x"), "S", "A"), output = OutputDevice("c", "RogAlly", OutputDevice.Kind.CONNECT, "Computer"))
        assertEquals(listOf("app"), Quality.remoteLine(app, "app", named = false))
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
        // (the play bar: the tempo goes before any figure does)
        assertEquals(listOf("AAC 130kbps 44.1kHz · 140 BPM", "AAC 130kbps 44.1kHz"), Quality.figures(ytm).take(2)); assertEquals(Quality.line(ytm).toSet(), Quality.figures(ytm).toSet() - "AAC 130kbps 44.1kHz")
        // (a song on another device: no source named, its quality is unknown)
        val tv = PlayerState(track = Track(TrackId("ytm:abcdefghijk"), "t", "a"), output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT))
        assertEquals(null, Quality.source(tv))
        assertEquals(listOf("Spotify"), Quality.line(PlayerState(track = Track(TrackId("spotify:x"), "t", "a"), output = OutputDevice("tv", "TV", OutputDevice.Kind.CONNECT)), "Spotify"))
    }
}
