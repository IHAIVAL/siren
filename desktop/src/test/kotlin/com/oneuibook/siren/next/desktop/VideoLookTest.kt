package com.oneuibook.siren.next.desktop

import com.oneuibook.siren.next.browse.Tab
import com.oneuibook.siren.next.desktop.shell.PanelTab
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.Track
import com.oneuibook.siren.next.state.TrackId
import java.io.File
import javax.imageio.ImageIO
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Test

/** A song that is a video in the windows the user has ([PcDrawRig]): [PC_AUDIT_FILM], a wide picture, stands for the video. */
class VideoLookTest : PcDrawRig() {
    private val picture by lazy { System.getenv("PC_AUDIT_FILM")?.let { ImageIO.read(File(it)) } }

    override fun before() { MediaClips.rest = false }
    @After fun after() { MediaClips.rest = false }

    private fun walk(tag: String) {
        // (the sound's own engine plays nothing: what plays is said below, and it stays so)
        val next = app.library.songs.filter { it.album == "replica" }.take(3).map { Track(TrackId.of(Source.LOCAL, it.uri), it.title, it.artist, it.album, it.durationMs, it.art) }
        val film = FakeFilm(app, still = picture!!, picture = FakeFilm.of(picture!!))
        ui { film.into().show(true); app.browse.app.setTheme("light"); app.browse.select(Tab.HOME); app.shell.open(PanelTab.NOW) }
        fun song(id: String) = ui { app.store.update { it.copy(track = film.song(id, "カーニバル").copy(artist = "Vaundy", album = "replica"), upNext = next, playback = it.playback.copy(playing = true, positionMs = 200, reportedAtMs = android.os.SystemClock.elapsedRealtime())) } }
        song("v1")
        pic("${tag}_panel", 2f)
        ui { app.shell.whole(true) }
        pic("${tag}_beside", 2f)
        song("v2")
        for (i in 1..3) pic("${tag}_change_$i", 0.05f)
        ui { app.shell.wholeShow(PanelTab.LYRICS) }
        pic("${tag}_wide", 0.5f)
        // (the way there took its time)
        ui { app.shortcuts.heard() }
        pic("${tag}_alone", 0.4f)
        pic("${tag}_still", 2.5f)
        ui { app.shortcuts.heard(); app.videos.show(false) }
        for (i in 1..4) pic("${tag}_off_$i", 0.05f)
        pic("${tag}_none", 0.6f)
    }

    @Test fun book() { only("book"); assumeTrue(picture != null); ready(); win(1186, 754, 1.25f); walk("book") }
    @Test fun ally() { only("ally"); assumeTrue(picture != null); ready(); win(1280, 672, 1.5f); walk("ally") }
    @Test fun small() { only("small"); assumeTrue(picture != null); ready(); win(760, 560, 1.25f); walk("small") }
}
