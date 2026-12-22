package com.oneuibook.siren.next.watch

import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.lyrics.LyricsBorrow
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.playback.PlayerVolume
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.state.PlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlin.math.roundToInt

/**
 * The one place the watch app hooks into the phone app (docs/WATCH_PLAN.md 3): Google Play services hands over the
 * watch's messages here (only from an app with this package and signing key), and [WatchDesk] does the rest. Nothing of
 * it runs until a watch says something. In the test app asleep this service is switched off with the others
 * ([com.oneuibook.siren.next.rest.Dormant]): a watch never wakes it.
 */
class SirenWatch : WearableListenerService() {
    override fun onMessageReceived(e: MessageEvent) {
        if (e.path != WatchWire.ASK) return
        val a = WatchAsk.of(e.data) ?: return
        val app = application as? SirenApp ?: return
        app.main.post { desk(app).ask(e.sourceNodeId, a) }
    }

    companion object {
        private var made: WatchDesk? = null

        private fun desk(app: SirenApp): WatchDesk = made ?: WatchDesk(PhonePlayer(app), port(app), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            android.os.SystemClock::elapsedRealtime, app.io.asCoroutineDispatcher()).also { made = it }

        private fun port(app: SirenApp) = object : WatchDesk.Port {
            override fun send(node: String, path: String, bytes: ByteArray, lost: () -> Unit) {
                Wearable.getMessageClient(app).sendMessage(node, path, bytes).addOnFailureListener { lost() }
            }
        }
    }
}

/** The app's player as the watch's desk sees it: the same ways in as the widget and the plateau. */
private class PhonePlayer(private val app: SirenApp) : WatchDesk.Player {
    override val state get() = app.store.state
    override val art get() = app.art.ready
    override val lyricsChanged get() = app.lyrics.lyrics

    override val likesChanged get() = app.browse.checks
    override fun liked() = app.store.value.track?.let { AppLike.isLiked(app, it) } == true

    override fun lyrics(s: PlayerState): WatchDesk.Words? {
        val t = s.track ?: return null
        val raw = (app.lyrics.lyrics.value[t.id] as? LyricsFor.Found)?.lyrics ?: return null
        // (timed as the lyrics page and the card widget time them)
        val l = LyricsBorrow.forTrack(raw, t.title, t.durationMs, app.lyricOffsets.startOf(t.id), null, s.bpm ?: 0f) ?: raw
        return WatchDesk.Words(LyricsTimeline.shown(l, sing = false, preview = true), l.synced, app.lyricOffsets.shiftOf(t.id))
    }

    override fun volume(): Int = PlayerVolume.level(app, app.store.value.output, app.spotify.remoteVolume).let { if (it < 0) -1 else (it * 100).roundToInt() }
    override fun setVolume(pct: Int) = PlayerVolume.set(app, app.store.value.output, pct / 100f, true) { p, d -> app.spotify.setRemoteVolume(p, d) }
    override fun toggle() = app.play.toggle()
    override fun next() = app.play.next()
    override fun previous() = app.play.previous()
    override fun seek(ms: Long) = app.play.seek(ms)
    override fun like() = AppLike.toggle(app)
}
