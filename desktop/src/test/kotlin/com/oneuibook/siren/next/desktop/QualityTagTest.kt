package com.oneuibook.siren.next.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.pointer.PointerEventType
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.desktop.shell.TAG_BAR
import com.oneuibook.siren.next.desktop.shell.TAG_CARD_PLAYER
import com.oneuibook.siren.next.desktop.shell.TAG_PANEL
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.Quality
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.EventQueue

/** What the window says of the playing song's sound (user 12-27 "음질표시 더 자세하게"): the figures that are known, in the panel, the bar and on the card. */
@OptIn(InternalComposeUiApi::class, ExperimentalComposeUiApi::class)
class QualityTagTest : PcWindowRig() {
    private val lossless = Quality("FLAC", 0, 24, 44.1f)

    private fun ui(f: () -> Unit) = EventQueue.invokeAndWait(f)
    private fun size(w: Int, h: Int) = ui { scene.close(); scene = window(w, h) }
    private fun plays(source: Source, q: Quality?, out: OutputDevice = OutputDevice.THIS_PHONE) = ui {
        Quality.ofSpotify = { q }
        app.shell.open(PanelTab.NOW)
        app.store.update { it.copy(track = Track(TrackId.of(source, "x"), "カーニバル", "Vaundy", "replica", 215_000), fileQuality = q, output = out) }
    }
    private fun said(tag: String) = parts(tag).map { it.first }.filter { w -> listOf("FLAC", "AAC", "Opus", "Vorbis").any { w.startsWith(it) } }

    @Test fun `Spotify's lossless shows its bits and rate, not the codec alone, and no bitrate, which nobody tells`() {
        size(1707, 1019)
        plays(Source.SPOTIFY, lossless)
        shot("quality_lossless", 2f)
        assertEquals(listOf("FLAC 24bit/44.1kHz"), said(TAG_PANEL))
        assertEquals(listOf("FLAC 24bit/44.1kHz"), said(TAG_BAR))
        // (in a window of 1280 there is room for them too)
        size(1280, 720)
        shot("quality_lossless_1280", 1f)
        assertEquals(listOf("FLAC 24bit/44.1kHz"), said(TAG_BAR))
        size(1707, 1019)
        // (its bits come a moment after the song)
        plays(Source.SPOTIFY, lossless.copy(bits = 0))
        shot("quality_no_bits", 1f)
        assertEquals(listOf("FLAC 44.1kHz"), said(TAG_PANEL))
        plays(Source.SPOTIFY, null)
        shot("quality_unknown", 1f)
        assertTrue(said(TAG_PANEL).isEmpty() && said(TAG_BAR).isEmpty())
    }

    @Test fun `the panel has every figure, the bar the codec's first, and the mouse on it all of them`() {
        size(1707, 1019)
        plays(Source.YTM, Quality("Opus", 141, 0, 48f))
        shot("quality_ytm", 2f)
        assertEquals(listOf("Opus 141kbps 48kHz"), said(TAG_PANEL))
        assertEquals(listOf("Opus 141kbps"), said(TAG_BAR))
        plays(Source.LOCAL, Quality("FLAC", 4600, 24, 96f))
        shot("quality_file", 1f)
        assertEquals(listOf("FLAC 24bit/96kHz 4600kbps"), said(TAG_PANEL))
        assertEquals(listOf("FLAC 24bit/96kHz"), said(TAG_BAR))
        val at = parts(TAG_BAR).first { it.first.startsWith("FLAC") }.second.center
        mouse(PointerEventType.Move, at.x, at.y)
        shot("quality_tip", 2f)
        assertTrue(findAll(words = app.getString(R.string.pc_quality) + " · FLAC 24bit/96kHz 4600kbps").isNotEmpty())
    }

    @Test fun `another device's figures are shown when it told them, and in the menu`() {
        size(1707, 1019)
        plays(Source.SPOTIFY, lossless, OutputDevice("b", "거실 PC", OutputDevice.Kind.SIREN))
        shot("quality_far", 2f)
        assertEquals(listOf("FLAC 24bit/44.1kHz"), said(TAG_PANEL))
        parts(TAG_BAR).first { it.first.startsWith("FLAC") }.second.center.let { click(it.x, it.y) }
        shot("quality_far_menu", 1f)
        assertTrue(findAll(words = app.getString(R.string.snd_song_fmt, "Spotify · FLAC 24bit/44.1kHz")).isNotEmpty())
    }

    @Test fun `the longest figures leave what stands beside them alone, in every window`() {
        plays(Source.LOCAL, Quality("FLAC", 9216, 24, 176.4f))
        for ((w, h) in listOf(1920 to 1000, 1344 to 800, 1343 to 720, 1280 to 720, 1186 to 754, 1164 to 640, 1024 to 640, 760 to 560)) {
            size(w, h)
            shot("quality_$w", 1f)
            for (tag in listOf(TAG_BAR, TAG_PANEL)) apart("$w $tag", tag)
            ui { app.shell.whole(true) }
            shot("quality_whole_$w", 1.5f)
            apart("$w card", TAG_CARD_PLAYER)
            ui { app.shell.whole(false) }
        }
    }

    private fun apart(what: String, tag: String) {
        val all = parts(tag)
        val (words, at) = all.firstOrNull { it.first.startsWith("FLAC") } ?: return
        assertFalse("$what: $words", "…" in words)
        // (whole, not ending in dots: a letter of 11 sp is over 5 wide on the average)
        assertTrue("$what: $words in ${at.width}", at.width > words.length * 5f)
        for ((other, r) in all) if (r != at && !(r.left <= at.left && r.right >= at.right)) at.intersect(r).let { assertFalse("$what: $words over $other", it.width > 1f && it.height > 1f) }
    }

    @Test fun `a figure is not said twice, and the short words have one when one is known`() {
        assertEquals(listOf("FLAC 900kbps", "FLAC"), Quality("FLAC", 900).steps())
        assertEquals(listOf("AAC 44.1kHz", "AAC"), Quality("AAC", 0, 0, 44.1f).steps())
        assertEquals("FLAC 900kbps", Quality("FLAC", 900).short())
        assertEquals("FLAC 24bit/44.1kHz", lossless.short())
        assertEquals("FLAC 16bit/44.1kHz", Quality("FLAC", 900, 16, 44.1f).short())
        assertEquals("FLAC · way", Quality("FLAC", 900, 16, 44.1f, "way").short())
        assertEquals("AAC", Quality("AAC").short())
    }
}
