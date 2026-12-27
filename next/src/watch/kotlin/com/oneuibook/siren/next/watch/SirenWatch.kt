package com.oneuibook.siren.next.watch

import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.oneuibook.siren.next.BuildConfig
import com.oneuibook.siren.next.PlayActions
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.browse.Images
import com.oneuibook.siren.next.lyrics.LyricsBorrow
import com.oneuibook.siren.next.lyrics.LyricsFor
import com.oneuibook.siren.next.lyrics.LyricsTimeline
import com.oneuibook.siren.next.output.DeviceForm
import com.oneuibook.siren.next.output.OutputPick
import com.oneuibook.siren.next.output.Outputs
import com.oneuibook.siren.next.output.of
import com.oneuibook.siren.next.playback.PlayerVolume
import com.oneuibook.siren.next.playlist.AppLike
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.state.PlayerState
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.watch.install.WatchApk
import com.oneuibook.siren.next.watch.install.WatchUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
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
        // (from now on this phone tells its watch what plays: [follow])
        val p = prefs(app)
        if (!p.getBoolean(KNOWN, false)) { p.edit().putBoolean(KNOWN, true).apply(); app.main.post { follow(app) } }
        app.main.post {
            if (a.what == WatchAsk.OPEN || a.what == WatchAsk.UPDATE) heard(app, e.sourceNodeId, a.build)
            if (a.what == WatchAsk.UPDATE) { WatchTold.of(a.have)?.let { Watch.update.told(e.sourceNodeId, it, a.build) }; return@post }
            // (a watch that was not there when this app was opened)
            if (a.what == WatchAsk.OPEN && a.build < BuildConfig.VERSION_CODE) Watch.update.follow()
            desk(app).ask(e.sourceNodeId, a)
        }
    }

    companion object {
        private var made: WatchDesk? = null

        private fun desk(app: SirenApp): WatchDesk = made ?: WatchDesk(PhonePlayer(app), port(app), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            android.os.SystemClock::elapsedRealtime, app.io.asCoroutineDispatcher()).also { made = it }

        /** Set once a watch's Siren has spoken to this phone: without one nothing is ever sent. */
        private const val KNOWN = "watch_known"
        private fun prefs(app: SirenApp) = app.getSharedPreferences("watch", android.content.Context.MODE_PRIVATE)
        private var news: WatchNews? = null

        /** The watch's Now Bar follows the player ([WatchNews]), and its Siren this app's build ([WatchUpdate]). */
        fun follow(app: SirenApp) {
            if (news != null || !prefs(app).getBoolean(KNOWN, false)) return
            Watch.update.follow()
            val n = WatchNews(object : WatchNews.Port {
                override fun put(p: WatchPlaying) {
                    Wearable.getDataClient(app).putDataItem(PutDataRequest.create(WatchWire.PLAYING).setData(p.bytes()).setUrgent())
                }
                override fun remove() {
                    Wearable.getDataClient(app).deleteDataItems(Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(WatchWire.PLAYING).build())
                }
            }, System::currentTimeMillis).also { news = it }
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).launch { app.store.state.collect { n.on(it, app.holdsSession(it)) } }
        }

        /** The last a watch's Siren said of its build since the app's start (Settings > 워치 waits for it after an install). */
        val said: StateFlow<WatchSaid?> get() = _said
        private val _said = MutableStateFlow<WatchSaid?>(null)

        private fun heard(app: SirenApp, node: String, build: Long) {
            _said.value = WatchSaid(build, android.os.SystemClock.elapsedRealtime())
            val p = prefs(app)
            if (p.getLong("build_$node", -1) != build) p.edit().putLong("build_$node", build).putLong("build_at_$node", System.currentTimeMillis()).apply()
        }

        /** The watches connected now, and the Siren on each ([WatchBuilds]); null: Google Play services does not say. */
        suspend fun watches(app: SirenApp): List<WatchSeen>? {
            val nodes = Wearable.getNodeClient(app).connectedNodes.orNull() ?: return null
            val all = Wearable.getCapabilityClient(app).getAllCapabilities(CapabilityClient.FILTER_ALL).orNull().orEmpty()
            val p = prefs(app)
            return nodes.map { n ->
                val can = all.filterValues { c -> c.nodes.any { it.id == n.id } }.keys
                WatchSeen(n.displayName, WatchBuilds.of(can, p.getLong("build_${n.id}", -1).takeIf { it >= 0 }, System.currentTimeMillis() - p.getLong("build_at_${n.id}", 0)),
                    WatchWire.WATCH_UPDATES in can, n.id)
            }
        }

        /** The watch app of this build brought to the watch over its own link. */
        internal fun update(app: SirenApp) = WatchUpdate(way(app), { WatchApk.inside(app) }, { WatchApk.take(app) }, { watches(app) }, { Watch.install.stage.value.busy }, BuildConfig.VERSION_CODE.toLong(), prefs(app),
            CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate), Dispatchers.IO.limitedParallelism(1))

        /** A channel to the watch. Google Play services itself reads the file and sends it. */
        private fun way(app: SirenApp) = object : WatchUpdate.Way {
            override suspend fun send(node: String, path: String, apk: ByteArray): Boolean {
                val f = File(app.cacheDir, "siren-watch.apk")
                val channels = Wearable.getChannelClient(app)
                var ear: ChannelClient.ChannelCallback? = null
                try {
                    withContext(Dispatchers.IO) { f.writeBytes(apk) }
                    val ch = channels.openChannel(node, path).orNull() ?: return false
                    return suspendCancellableCoroutine { c ->
                        fun done(all: Boolean) { if (c.isActive) c.resume(all) }
                        val e = object : ChannelClient.ChannelCallback() {
                            override fun onOutputClosed(ch: ChannelClient.Channel, reason: Int, code: Int) = done(reason == CLOSE_REASON_NORMAL)
                            override fun onChannelClosed(ch: ChannelClient.Channel, reason: Int, code: Int) = done(false)
                        }.also { ear = it }
                        c.invokeOnCancellation { channels.close(ch) }
                        // (the watch closes it when it has read all)
                        channels.registerChannelCallback(ch, e).continueWithTask { channels.sendFile(ch, Uri.fromFile(f)) }.addOnFailureListener { channels.close(ch); done(false) }
                    }
                } finally {
                    ear?.let(channels::unregisterChannelCallback)
                    f.delete()
                }
            }
        }

        private suspend fun <T> Task<T>.orNull(): T? =
            suspendCancellableCoroutine { c -> addOnCompleteListener { if (c.isActive) c.resume(if (it.isSuccessful) it.result else null) } }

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

    private val pick = OutputPick(app)
    /** Spotify's devices as last asked for ([look]); null: not yet. */
    private var connect: List<Device>? = null
    private var limited = false

    override val outputsChanged get() = combine(app.routes.now, app.link.peers, app.link.friends) { _, _, _ -> }
    /** As the plateau's label ([com.oneuibook.siren.next.outputLabel]). */
    override fun output(s: PlayerState) = Outputs.label(s.output, app.routes.now.value.current, Glyph.SPEAKER, app.link.peers.value, app.link.friends.value)
        .let { it.name.ifEmpty { app.getString(DeviceForm.labelRes(DeviceForm.of(app))) } to it.glyph.name }

    private fun rows() = pick.rows(connect, limited)
    override fun outputs(): WatchOutputs {
        val rows = rows()
        // ("no devices" only once Spotify has answered; finding a new Bluetooth device stays on the phone)
        val note = rows.firstNotNullOfOrNull { it as? Outputs.Row.ConnectNote }?.takeIf { connect != null }
        return WatchOutputs(rows.mapNotNull { r ->
            val key = keyOf(r) ?: return@mapNotNull null
            WatchOutputs.Row(key, pick.name(app, r), pick.glyph(app, r).name, r.current, (r as? Outputs.Row.Connect)?.device?.restricted != true)
        }, note?.let { app.getString(if (it.limited) R.string.output_limit else R.string.output_no_devices) }.orEmpty())
    }

    override fun look(then: () -> Unit) {
        app.routes.read()
        connect = null
        if (pick.spotify) pick.devices { l, over -> connect = l; limited = over; then() }
    }

    override fun pickOutput(key: String) { rows().firstOrNull { keyOf(it) == key }?.let { pick.pick(it, null) } }

    private val shelf = WatchShelf(app, app.browse, object : PlayActions(app) {
        override fun openPlayer() {}
        override fun login() {}
    })
    override fun firstShelf() = shelf.first()
    override fun shelf(key: String) = shelf.load(key)

    override suspend fun thumb(image: String): ByteArray? {
        val b = suspendCancellableCoroutine<ImageBitmap?> { c -> Images.load(image, WatchPainter.THUMB) { c.resume(it) } } ?: return null
        return withContext(Dispatchers.IO) { runCatching { WatchPainter.thumb(b.asAndroidBitmap()) }.getOrNull() }
    }

    private fun keyOf(r: Outputs.Row): String? = when (r) {
        is Outputs.Row.Local -> r.route?.let { "local:" + it.kind + ":" + it.name } ?: "local"
        is Outputs.Row.Connect -> "connect:" + r.device.id
        is Outputs.Row.Siren -> "siren:" + r.peer.id
        else -> null
    }
}
