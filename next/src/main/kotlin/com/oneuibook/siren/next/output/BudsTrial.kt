package com.oneuibook.siren.next.output

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.ImageFormat
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ImageReader
import android.media.MediaMetadata
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.playback.BudsSigns
import com.oneuibook.siren.next.playback.EventLogs
import com.oneuibook.siren.next.playback.MediaClips
import com.oneuibook.siren.next.spotify.SpotifyWebDevice
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Settings > 디버그 > 버즈 진단 (test builds): which of the signs a silent Siren gives Android pulls the user's Buds over from
 * the device that sounds (01-02, "갤럭시 버즈 루프"). Each press gives the next sign alone for [Sign.holdMs], then watches
 * [WATCH_MS] more for a Bluetooth output to come to this device. Nothing of it is heard. Main thread.
 */
internal object BudsTrial {
    /** In this order; [words] in the copied lines. [SOUND] is the control: the Buds should come for it. */
    enum class Sign(val words: String, val holdMs: Long = 3_000L) {
        UNLOCK("unlock"), CLIP("muted clip"), CARD("session, no service"), SERVICE("session + foreground service"), SOUND("silent AudioTrack", 2_000L)
    }
    /** What came of a [sign]. [cameMs]: the Buds came so long after it began; [not]: it could not be given, why; neither: they stayed. */
    class Result(val sign: Sign, val cameMs: Long? = null, val not: String? = null, val beside: String = "") {
        val line: String get() = "${sign.ordinal + 1} ${sign.words}: " + (when {
            cameMs != null -> "buds came after ${cameMs / 1000}.${cameMs % 1000 / 100} s"
            not != null -> "not given, $not"
            else -> "stayed"
        }) + beside
    }
    /** Why a press did nothing. */
    enum class Held { PLAYS_HERE, BUDS_HERE }

    /** A sign being given: [stop] ends it, [given] says (before that) whether it really was. */
    class Giving(val given: () -> Boolean = { true }, val stop: () -> Unit)

    const val WATCH_MS = 6_000L
    private const val STEP_MS = 50L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val results = mutableStateListOf<Result>()
    var running by mutableStateOf<Sign?>(null)
        private set
    var held by mutableStateOf<Held?>(null)
        private set
    val next: Sign? get() = Sign.entries.getOrNull(results.size)

    /** Gives a sign; throws or null where it can't. A test has its own. */
    var give: (SirenApp, Sign) -> Giving? = ::giving

    /** The next sign; after the last one it begins anew. */
    fun press(app: SirenApp) {
        if (running != null) return
        if (next == null) results.clear()
        val sign = next ?: return
        held = when {
            app.store.value.let { it.playback.playing && !it.output.remote } -> Held.PLAYS_HERE
            BudsSigns.here(app) -> Held.BUDS_HERE
            else -> null
        }
        held?.let { EventLogs.buds.add("diagnosis ${sign.ordinal + 1} not begun: " + if (it == Held.BUDS_HERE) "a Bluetooth output is here" else "this device plays"); return }
        running = sign
        scope.launch {
            try { results += measure(app, sign) } finally { running = null; BudsSigns.came = null }
        }
    }

    private suspend fun measure(app: SirenApp, sign: Sign): Result {
        // (what else Android sees of this device meanwhile: a sign is not alone beside it)
        val beside = listOfNotNull(BudsSigns.sessionNow?.takeIf { "playing" in it }?.let { "Siren's own session $it" },
            "something sounds here".takeIf { runCatching { app.getSystemService(AudioManager::class.java)?.isMusicActive == true }.getOrDefault(false) })
            .let { if (it.isEmpty()) "" else " (beside: " + it.joinToString(", ") + ")" }
        EventLogs.buds.add("diagnosis ${sign.ordinal + 1} begins: ${sign.words}")
        var came: Long? = null
        val from = SystemClock.elapsedRealtime()
        BudsSigns.came = { if (came == null) came = SystemClock.elapsedRealtime() - from }
        suspend fun watch(until: Long) { while (came == null && SystemClock.elapsedRealtime() - from < until) delay(STEP_MS) }
        val giving = try { give(app, sign) } catch (e: Exception) { return Result(sign, not = e.javaClass.simpleName, beside = beside) }
            ?: return Result(sign, not = "no Spotify page", beside = beside)
        val given = try { watch(sign.holdMs); runCatching { giving.given() }.getOrDefault(false) } finally { runCatching { giving.stop() } }
        if (came == null && !given) return Result(sign, not = "it did not start", beside = beside)
        watch(sign.holdMs + WATCH_MS)
        return Result(sign, came, beside = beside)
    }

    /** What the copy button copies under the device's own line: the results, then the record of [BudsSigns]. */
    fun report(): String = (results.map { it.line }.ifEmpty { listOf("diagnosis not run") } +
        EventLogs.buds.lines().map { "buds: $it" }).joinToString("\n")

    fun reset() { results.clear(); held = null }

    private fun giving(app: SirenApp, sign: Sign): Giving? = when (sign) {
        // (the page had it at its start already: this is once more)
        Sign.UNLOCK -> if (SpotifyWebDevice.unlockAgain()) Giving {} else null
        Sign.CLIP -> clip(app)
        Sign.CARD -> card(app, service = false)
        Sign.SERVICE -> card(app, service = true)
        Sign.SOUND -> silence()
    }

    /** A clip with no sound track, by the player Canvas and the moving covers have. */
    private fun clip(app: Context): Giving {
        val file = File(app.cacheDir, CLIP)
        app.assets.open(CLIP).use { from -> file.outputStream().use { from.copyTo(it) } }
        val pictures = ImageReader.newInstance(128, 128, ImageFormat.PRIVATE, 3)
        // (taken and dropped, so the player never waits)
        pictures.setOnImageAvailableListener({ r -> runCatching { r.acquireLatestImage()?.close() } }, Handler(Looper.getMainLooper()))
        var shown = false
        val p = MediaClips.make()
        p.open(file, pictures.surface) { shown = true }
        p.play(true)
        return Giving({ shown }) { p.release(); MediaClips.after { pictures.close() } }
    }

    /** A session that says "playing, elsewhere" and its media card, as a remote has them ([com.oneuibook.siren.next.playback.StorePlayer]). */
    private fun card(app: Context, service: Boolean): Giving {
        val s = MediaSession(app, "siren-buds-trial")
        val notes = app.getSystemService(NotificationManager::class.java)
        fun stop() {
            app.stopService(Intent(app, BudsTrialService::class.java))
            notes.cancel(NOTE)
            s.isActive = false; s.release()
            notes.deleteNotificationChannel(CHANNEL)
            BudsTrialService.note = null
        }
        try {
            s.setCallback(object : MediaSession.Callback() {})
            s.setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_FIXED, 1, 1) {})
            s.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, app.getString(R.string.buds_trial)).putLong(MediaMetadata.METADATA_KEY_DURATION, 200_000L).build())
            s.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0L, 1f).setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY).build())
            s.isActive = true
            notes.createNotificationChannel(NotificationChannel(CHANNEL, app.getString(R.string.buds_trial), NotificationManager.IMPORTANCE_LOW))
            val note = Notification.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_stat_siren).setContentTitle(app.getString(R.string.buds_trial))
                .setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken)).setOngoing(true).build()
            if (service) {
                BudsTrialService.note = note; BudsTrialService.up = false
                // (the app is on screen: a plain start, which owes the system nothing if it is stopped at once)
                app.startService(Intent(app, BudsTrialService::class.java))
            } else notes.notify(NOTE, note)
        } catch (e: Exception) { stop(); throw e }
        return Giving({ !service || BudsTrialService.up }, ::stop)
    }

    /** Real playback of nothing but silence. */
    private fun silence(): Giving {
        val rate = 48_000
        val data = ByteArray(rate * 2 * (Sign.SOUND.holdMs / 1000).toInt())
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.size).build()
        try { t.write(data, 0, data.size); t.play() } catch (e: Exception) { t.release(); throw e }
        return Giving({ t.playbackHeadPosition > 0 }) { t.release() }
    }

    private const val CLIP = "buds_trial.mp4"
    private const val CHANNEL = "buds_trial"
    const val NOTE = 7301
}

/** Sign 4's: the card's service in the foreground as Media3 has its own. In the test app's manifest only. */
class BudsTrialService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = note
        up = n != null && runCatching { startForeground(BudsTrial.NOTE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) }.isSuccess
        if (!up) stopSelf()
        return START_NOT_STICKY
    }

    internal companion object {
        var note: Notification? = null
        /** It stands in the foreground. */
        var up = false
    }
}
