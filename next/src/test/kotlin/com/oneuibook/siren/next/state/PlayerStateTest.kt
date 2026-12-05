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
        assertEquals(listOf("2", "3", "4"), s.prebuild.map { it.id.local })
    }

    @Test fun positionIsExtrapolatedEachFrame() {
        val pb = Playback(playing = true, positionMs = 1000, reportedAtMs = 10_000, durationMs = 3000)
        assertEquals(1500L, pb.positionAt(10_500))
        assertEquals(3000L, pb.positionAt(20_000))
        assertEquals(1000L, pb.copy(playing = false).positionAt(20_000))
    }

    @Test fun panelsOpenBesideEachOther() {
        var s = PlayerState()
        s = s.togglePanel(Panel.LYRICS).togglePanel(Panel.QUEUE)
        assertEquals(listOf(Panel.LYRICS, Panel.QUEUE), s.panels)
        assertEquals("a third kind replaces the second", listOf(Panel.LYRICS, Panel.INFO), s.togglePanel(Panel.INFO).panels)
        assertEquals("the same one again closes it", listOf(Panel.QUEUE), s.togglePanel(Panel.LYRICS).panels)
    }

    @Test fun progressValuesStayInRange() {
        assertTrue(runCatching { Progress(open = 1.2f) }.isFailure)
        assertTrue(runCatching { Progress(lyrics = -0.1f) }.isFailure)
    }

    @Test fun connectOutputHasNoSession() {
        assertTrue(OutputDevice("d", "TV", OutputDevice.Kind.CONNECT).remote)
        assertFalse(OutputDevice.THIS_PHONE.remote)
    }
}
