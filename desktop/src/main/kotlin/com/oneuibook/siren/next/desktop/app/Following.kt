package com.oneuibook.siren.next.desktop.app

import android.os.SystemClock
import androidx.compose.runtime.snapshotFlow
import com.oneuibook.siren.next.art.Clip
import com.oneuibook.siren.next.art.ClipColors
import com.oneuibook.siren.next.art.CoverPalette
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.browse.KeptPics
import com.oneuibook.siren.next.browse.RecapStore
import com.oneuibook.siren.next.desktop.PcApp
import com.oneuibook.siren.next.desktop.design.clipOf
import com.oneuibook.siren.next.desktop.design.tall
import com.oneuibook.siren.next.desktop.main
import com.oneuibook.siren.next.desktop.meter.Meter
import com.oneuibook.siren.next.keep.ArtistSoon
import com.oneuibook.siren.next.look.Ambient
import com.oneuibook.siren.next.lyrics.LyricsHttp
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.playback.SongStages
import com.oneuibook.siren.next.playback.TrackBpm
import com.oneuibook.siren.next.settings.CanvasLook
import com.oneuibook.siren.next.settings.Looks
import com.oneuibook.siren.next.spotify.SpotifyPlayback
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.state.Source
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.ui.ClipShow
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What goes along with the playing song: its cover, colours, lyrics and tempo are made in time, and what nobody sees is let go. On the window's thread. */
internal class Following(private val app: PcApp, private val scope: CoroutineScope) {
    /** False while the window is minimized or in the tray. */
    @Volatile var visible = true
        set(v) {
            if (field == v) return
            field = v
            app.openSpotify()
            app.clipRest.visible = v
            // (as on the phone: a preview is not heard while its picture is out of sight)
            app.browse.preview?.onScreen(v)
            if (v) { resting?.cancel(); resting = null; ahead(app.store.value) } else rest()
        }
    private var resting: Job? = null
    /** How long the window is out of sight, or a song plays there, before the pictures are let go: a glance away costs nothing. */
    var restAfterMs = 5_000L
    /** Has the covers, mirrors and lyrics made that a state needs; set by [start]. */
    private var ahead: (PlayerState) -> Unit = {}

    /**
     * The window is out of sight: a moment later the pictures nobody sees are let go, but for the playing song's; and so
     * again after each song that comes while it stays so.
     */
    private fun rest() {
        resting?.cancel()
        resting = scope.launch {
            app.store.state.map { it.track?.id }.distinctUntilChanged().collectLatest { id ->
                delay(restAfterMs)
                app.art.keepOnly(id)
                app.motionArt.keepOnly(id)
                Images.clearMemory()
                KeptPics.clearMemory()
                // (their pixels are Skia's, not Java's: Java does not notice how much they are and would clean up much later)
                withContext(Dispatchers.IO) { System.gc() }
            }
        }
    }

    /** What the playing song and the next ones need is looked at once more: something new can be shown. */
    fun again() = ahead(app.store.value)

    fun start() {
        watch()
        val stages = SongStages(SystemClock::elapsedRealtime) { ms, f -> app.main.postDelayed(f, ms) }
        val tempo = TrackBpm(LyricsHttp.URL, app.io, File(app.cacheDir, TrackBpm.FILE), uriOf = { t -> app.folders.file(t.id.value)?.file },
            readHead = { f -> TrackBpm.head { File(f).inputStream() } }, isrcOf = { app.isrcOf("spotify:$it") })
        var tempoFor: TrackId? = null
        ahead = { s ->
            // (out of sight only the playing song's: Windows' media controls show it)
            val near = if (!visible) 0 else if (stages.due(SongStages.ART_AHEAD_MS)) Int.MAX_VALUE else SongStages.ART_AT_ONCE
            app.art.follow(s.copy(upNext = s.upNext.take(near)))
            val later = stages.due(SongStages.LYRICS_AHEAD_MS)
            app.lyrics.follow(s, ahead = later)
            if (visible && later) ArtistSoon.follow(app, s)
            // (nobody sees a cover move out of sight, and in the small window none does: neither is one looked for there)
            if (visible && !app.shell.mini) { app.canvas.follow(s); app.motion.follow(s); app.motionArt.follow(s) }
        }
        scope.launch {
            app.store.state.collect { s ->
                Meter.frames.playing = s.playback.playing
                val t = s.track
                app.songNames.follow(s)
                if (t != null && t.id != tempoFor) {
                    tempoFor = t.id
                    tempo.request(t) { bpm -> app.main.post { app.store.update { if (it.track?.id == t.id && it.bpm != bpm) it.copy(bpm = bpm) else it } } }
                }
                stages.follow(t?.id) { ahead(app.store.value) }
                ahead(s)
                app.myMotion.follow(s)
                app.lyricOffsets.follow(listOfNotNull(t?.id) + s.upNext.take(1).map { it.id })
                app.play.follow()
                if (!app.play.mixed.isActive && t?.id?.source == Source.SPOTIFY) app.upNext.follow(s)
                RecapStore.onState(app, t, s.playback.playing)
                listened()
                app.browse.onState(s)
            }
        }
        scope.launch {
            var first = true
            app.browse.lyrics.version.collect { if (!first) app.lyrics.reset(app.store.value, clearDisk = false); first = false }
        }
        scope.launch {
            app.myMotion.changes.collect { n -> if (n > 0) { app.store.value.prebuild.forEach { app.art.remake(it) }; Images.version++ } }
        }
        // (a moving cover found after its song came: its first picture's own mirror and colours are made then)
        scope.launch { app.motion.ready.collect { if (visible && !app.shell.mini) app.motionArt.follow(app.store.value) } }
        scope.launch { snapshotFlow { app.shell.mini }.drop(1).collect { if (!it) again() } }
        val clips = combine(app.canvas.ready, app.motion.ready, app.myMotion.ready, app.myMotion.hides, app.canvas.covers) { _, _, _, _, _ -> }
        // (read in there: what is on)
        val playing = combine(app.store.state, clips, snapshotFlow { listOf(Looks.appleMotion, Looks.canvas, Looks.motionFirst, CanvasLook.offForNow) }) { s, _, _ -> s.track?.id?.let { it to app.clipOf(it) } }
            .distinctUntilChanged()
        // the cover's colours become the player's once its art is made; of one that moves, those of its first picture, and of a tall clip its pictures'
        scope.launch {
            combine(playing, app.art.ready, app.motionArt.ready, ClipColors.ready) { now, ready, own, read ->
                now?.let { (id, clip) -> (if (clip != null && clip === app.motion.ready.value[id]) own[id]?.palette else null) ?: ClipColors.forTrack(clip, true, read, ready[id]?.palette) }
            }
                .collect { p -> if (p != null && p != app.store.value.palette) app.store.update { it.copy(palette = p) } }
        }
        scope.launch { playing.collectLatest { now -> now?.second?.takeIf { it.tall && !it.stillOnly && it.file.path !in ClipColors.ready.value }?.let { withContext(Dispatchers.IO) { readColours(it) } } } }
    }

    /** The colours of the tall clip [c], of all its pictures made into one, as on the phone. */
    private fun readColours(c: Clip) {
        val w = ClipShow.FRAME_W
        val h = ClipShow.frameH(c)
        val one = MediaClips.frames(c.file, ClipShow.FRAME_EVERY_MS, w, h)?.let(Ambient::average) ?: return
        val k = h / c.h.toFloat()
        CoverPalette.ofFrame(one, w, h, ((c.cut?.top ?: 0) * k).toInt(), h - ((c.cut?.bottom ?: 0) * k).toInt())?.let { ClipColors.put(c.file, it) }
    }

    /** A listen counts from the song's half on, and nothing in the state changes there: so this is asked every second too. */
    private fun listened() = app.store.value.let { app.browse.scrobbler.onState(it.track, it.playback.playing) }

    private fun watch() {
        scope.launch { app.store.state.collect { app.play.watch() } }
        scope.launch { while (true) { delay(1000); app.play.watch(); listened(); if (app.soloist.on && !app.soloist.ready) app.connect.reportedDevice?.let(app.soloist::meets) } }
        // (the phone's MainActivity.poll)
        scope.launch {
            while (true) {
                val ms = if (visible && app.auth.loggedIn) app.connect.pollMs() else 0
                delay(if (ms > 0) ms else SpotifyPlayback.POLL_MAX_MS)
                if (visible && app.auth.loggedIn && app.connect.pollMs() > 0) app.connect.refresh()
            }
        }
    }
}
