package com.oneuibook.siren.next.local

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.os.PowerManager
import android.provider.OpenableColumns
import com.oneuibook.siren.next.state.Quality

/** A song file played by android.media.MediaPlayer (old LocalMusic.start: media usage, a wake lock while it plays). */
class LocalVoice private constructor(
    private val mp: MediaPlayer,
    /** Told once when the player is ready to play (a stream's start times, [com.oneuibook.siren.next.ytm.YtmStream.starts]). */
    private val readied: () -> Unit = {},
    /**
     * A stream's data source made off the main thread before the player prepares (a YouTube Music song: its address
     * asked for first); it hands null when there is none. Null for a file, set at once.
     */
    private val source: ((done: (android.media.MediaDataSource?) -> Unit) -> Unit)? = null,
) : Voice {
    private var ready = false
    private var gone = false
    /** The player has its data source: only from then on does it take an output ([applyOutput]). */
    private var sourced = false
    private val onRouted = android.media.AudioRouting.OnRoutingChangedListener { MAIN.post { if (!gone) routed?.invoke() } }
    private var data: android.media.MediaDataSource? = null
    private var followedBy: LocalVoice? = null
    /** A stream's Wi-Fi lock (null for a file). */
    private var wifi: android.net.wifi.WifiManager.WifiLock? = null

    private fun keepWifi(on: Boolean) {
        val w = wifi ?: return
        runCatching { if (on && !gone) { if (!w.isHeld) w.acquire() } else if (w.isHeld) w.release() }
    }

    override fun prepare(seekTo: Long, play: Boolean, prepared: () -> Unit, completed: () -> Unit, failed: () -> Unit) {
        mp.setOnPreparedListener { p ->
            if (gone) return@setOnPreparedListener
            ready = true
            runCatching { readied() }
            if (seekTo > 0) runCatching { p.seekTo(seekTo.toInt()) }
            prepared()
        }
        // (a song handed over gaplessly starts by itself: its stream keeps Wi-Fi from here)
        mp.setOnCompletionListener { keepWifi(false); followedBy?.keepWifi(true); if (!gone) completed() }
        mp.setOnErrorListener { _, _, _ -> if (!gone) failed(); true }
        val src = source
        if (src == null) { runCatching { mp.prepareAsync() }.onFailure { failed() }; return }
        src { ds ->
            MAIN.post {
                if (gone) { runCatching { ds?.close() }; return@post }
                if (ds == null) { failed(); return@post }
                data = ds
                runCatching { mp.setDataSource(ds); sourced(); mp.prepareAsync() }.onFailure { failed() }
            }
        }
    }

    /** The data source is set (a file: when opened; a stream: when its address came): the picked output, and word when it moves. */
    private fun sourced() {
        sourced = true
        applyOutput()
        runCatching { mp.addOnRoutingChangedListener(onRouted, MAIN) }
    }

    /**
     * 3.7.4: this player to the picked output; false when it was refused. MediaPlayer forgets an output given before its
     * data source, without a word (native setOutputDevice answers NO_INIT): a YouTube Music song opened after the pick
     * played where the system says while the label kept the picked one. So a stream takes it once its source is set.
     */
    private fun applyOutput(clear: Boolean = false): Boolean {
        if (!sourced || gone) return true
        val d = preferred
        if (d == null && !clear) return true
        return runCatching { mp.setPreferredDevice(d) }.getOrDefault(false)
    }

    override fun start() { if (ready && !gone) { runCatching { mp.start() }; keepWifi(true) } }
    override fun pause() { if (ready && !gone) runCatching { mp.pause() }; keepWifi(false) }
    override fun seekTo(ms: Long) { if (ready && !gone) runCatching { mp.seekTo(ms.toInt()) } }
    override fun setVolume(left: Float, right: Float) { if (!gone) runCatching { mp.setVolume(left, right) } }
    override fun follow(next: Voice?): Boolean {
        if (gone || !ready) return false
        val n = (next as? LocalVoice)?.mp
        return runCatching { mp.setNextMediaPlayer(n) }.isSuccess.also { if (it) followedBy = next as? LocalVoice }
    }
    override val position: Long get() = if (ready && !gone) runCatching { mp.currentPosition.toLong() }.getOrDefault(0L) else 0L
    override val duration: Long get() = if (ready && !gone) runCatching { mp.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L) else 0L
    override val playing: Boolean get() = ready && !gone && runCatching { mp.isPlaying }.getOrDefault(false)
    override fun release() {
        gone = true
        keepWifi(false)
        synchronized(live) { live.remove(this) }
        runCatching { mp.removeOnRoutingChangedListener(onRouted) }
        runCatching { mp.release() }
        runCatching { data?.close() }
    }

    companion object {
        private val MAIN = android.os.Handler(android.os.Looper.getMainLooper())
        /** The stream's range fetches (a few at once: the one playing and the ones ahead). */
        private val FETCH = java.util.concurrent.Executors.newFixedThreadPool(3) { r -> Thread(r, "siren-ytm-range").apply { isDaemon = true } }
        /** b83 item 12: the players alive, so a picked output reaches the one playing at once. */
        private val live = HashSet<LocalVoice>()
        @Volatile private var preferred: android.media.AudioDeviceInfo? = null

        /** 3.7.4: told on the main thread when a player's sound moved to another output. */
        @Volatile var routed: (() -> Unit)? = null

        /**
         * b83 item 12: every on-device player, and the ones opened later, plays to [d] (null: where the system says).
         * False when the one playing refused it.
         */
        fun prefer(d: android.media.AudioDeviceInfo?): Boolean {
            preferred = d
            val now = synchronized(live) { live.toList() }
            var ok = true
            for (v in now) if (!v.applyOutput(clear = true) && v.playing) ok = false
            return ok
        }

        /** 3.7.4: where the on-device song playing now really goes; null when none plays or the system does not say. */
        fun playsTo(): android.media.AudioDeviceInfo? =
            synchronized(live) { live.toList() }.firstOrNull { it.playing }?.let { v -> runCatching { v.mp.routedDevice }.getOrNull() }


        /** Opens [t]'s file; null when it cannot be opened (deleted, unreadable). */
        fun open(c: Context, t: LocalSong): Voice? {
            val mp = MediaPlayer()
            return try {
                // (one audio session for every on-device player: the song fading in or following gaplessly plays
                // through the same system equalizer as the one before; old LocalMusic.session)
                runCatching { mp.audioSessionId = session(c) }
                mp.setWakeMode(c.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                mp.setDataSource(c.applicationContext, Uri.parse(t.uri))
                LocalVoice(mp).also { v -> synchronized(live) { live.add(v) }; v.sourced() }
            } catch (e: Exception) {
                runCatching { mp.release() }
                null
            }
        }

        /**
         * A YouTube Music song (user 12-12 "직접받기"): the same player and settings as a file, fed from YouTube's stream
         * in small ranges held in memory ([com.oneuibook.siren.next.ytm.YtmRange]); the address is asked for on [io]
         * first (remembered while good, [com.oneuibook.siren.next.ytm.YtmStream.resolve]). Nothing is written to a file.
         */
        fun openYtm(c: Context, videoId: String, io: java.util.concurrent.Executor): Voice {
            val mp = MediaPlayer()
            runCatching { mp.audioSessionId = session(c) }
            mp.setWakeMode(c.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            val yt = com.oneuibook.siren.next.ytm.YtmStream
            var onReady: (() -> Unit)? = null
            return LocalVoice(mp, { onReady?.invoke() }) { done ->
                io.execute {
                    // (2.8.5: how long each part of a start takes goes to the self test, [YtmStream.starts])
                    val t0 = android.os.SystemClock.elapsedRealtime()
                    val a = runCatching { yt.resolve(videoId) }.getOrNull()
                    val t1 = android.os.SystemClock.elapsedRealtime()
                    done(a?.let { first -> com.oneuibook.siren.next.ytm.YtmSource(com.oneuibook.siren.next.ytm.YtmRange(first,
                        com.oneuibook.siren.next.ytm.YtmRange::httpsFetch, { yt.resolve(videoId, fresh = true, itag = first.itag) }, FETCH,
                        broke = { au, at, e, again -> yt.noteBreak(au, at, e, again) }, head = yt.head(first.url))) })
                    onReady = { yt.noteStart(videoId, "player had the address after ${t1 - t0} ms, ready to play ${android.os.SystemClock.elapsedRealtime() - t1} ms later") }
                    if (a == null) yt.noteStart(videoId, "player got no address after ${t1 - t0} ms")
                }
            }.also { v -> v.wifi = wifiLock(c); synchronized(live) { live.add(v) } }
        }

        /**
         * A music server's song (docs/NETWORK_SOURCES_PLAN.md 6): the same player and settings as a file, fed in ranges
         * read over the network ([com.oneuibook.siren.next.net.NetRange]); [source] connects on [io] first and hands
         * null when the server cannot be had. Keeps Wi-Fi awake while it plays, as a stream does.
         */
        fun openNet(c: Context, io: java.util.concurrent.Executor, source: () -> android.media.MediaDataSource?): Voice {
            val mp = MediaPlayer()
            runCatching { mp.audioSessionId = session(c) }
            mp.setWakeMode(c.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            preferred?.let { d -> runCatching { mp.setPreferredDevice(d) } }
            return LocalVoice(mp) { done -> io.execute { done(runCatching { source() }.getOrNull()) } }
                .also { v -> v.wifi = wifiLock(c); synchronized(live) { live.add(v) } }
        }

        /**
         * A stream's song keeps Wi-Fi awake while it plays (the screen off: the radio would otherwise doze between
         * ranges); a file needs none. Released on pause, at the end and on release.
         */
        @Suppress("DEPRECATION")
        private fun wifiLock(c: Context): android.net.wifi.WifiManager.WifiLock? = runCatching {
            (c.applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager)
                .createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "siren:ytm").apply { setReferenceCounted(false) }
        }.getOrNull()

        private var sessionId = 0

        /** The on-device players' shared audio session, 0 before the first song (the system equalizer's panel takes it). */
        fun audioSession(): Int = sessionId

        private fun session(c: Context): Int {
            if (sessionId == 0) {
                val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                sessionId = am.generateAudioSessionId()
                // (the phone's equalizer may attach to it, as music players announce; old Eq.attach)
                com.oneuibook.siren.next.settings.SystemEq.attach(c, sessionId)
            }
            return sessionId
        }
    }
}

/**
 * The audio focus for music, and the "becoming noisy" broadcast while the app lives (old PlaybackGuard): [changed] gets
 * AudioManager's focus values, [noisy] the unplugged headphones; both on the main thread.
 */
class LocalFocus(c: Context, private val changed: (Int) -> Unit, private val noisy: () -> Unit) : Focus {
    private val app = c.applicationContext
    private val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val req: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setOnAudioFocusChangeListener { ch -> main.post { changed(ch) } }
        .build()
    private var receiver: BroadcastReceiver? = null

    override fun request(): Boolean {
        listen()
        return runCatching { am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }.getOrDefault(true)
    }

    override fun abandon() { runCatching { am.abandonAudioFocusRequest(req) } }

    private fun listen() {
        if (receiver != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, i: Intent) { if (i.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) noisy() }
        }
        runCatching { app.registerReceiver(r, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)); receiver = r }
    }
}

/** A file's own codec and figures (old SourceQuality.readFile). */
object LocalQuality {
    /**
     * A music server song's figures (plan 6), read from its first ranges ([data], closed here); [size] its length in
     * bytes for the bitrate when the file does not say it.
     */
    fun read(data: android.media.MediaDataSource, size: Long): Quality? = runCatching {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(data)
            of(ex) { size }
        } finally { ex.release(); runCatching { data.close() } }
    }.getOrNull()

    fun read(c: Context, uri: String): Quality? = runCatching {
        val u = Uri.parse(uri)
        val ex = MediaExtractor()
        try {
            ex.setDataSource(c, u, null)
            of(ex) { runCatching { c.contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else 0L } }.getOrNull() ?: 0L }
        } finally { ex.release() }
    }.getOrNull()

    /** The figures of [ex]'s first audio track; [size]: the file's bytes, asked only when the bitrate is not given. */
    private fun of(ex: MediaExtractor, size: () -> Long): Quality? {
        run {
            val f = (0 until ex.trackCount).map { ex.getTrackFormat(it) }.firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: return null
            val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
            val khz = if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) f.getInteger(MediaFormat.KEY_SAMPLE_RATE) / 1000f else 0f
            val bits = when {
                f.containsKey("bits-per-sample") -> f.getInteger("bits-per-sample")
                f.containsKey(MediaFormat.KEY_PCM_ENCODING) -> when (f.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
                    AudioFormat.ENCODING_PCM_8BIT -> 8
                    AudioFormat.ENCODING_PCM_16BIT -> 16
                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                    AudioFormat.ENCODING_PCM_32BIT, AudioFormat.ENCODING_PCM_FLOAT -> 32
                    else -> 0
                }
                else -> 0
            }
            var kbps = if (f.containsKey(MediaFormat.KEY_BIT_RATE)) f.getInteger(MediaFormat.KEY_BIT_RATE) / 1000 else 0
            if (kbps <= 0) {
                val us = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else 0L
                val bytes = if (us > 0) size() else 0L
                if (us > 0 && bytes > 0) kbps = (bytes * 8L * 1000L / us).toInt()
            }
            return Quality(codecName(mime), kbps, bits, khz)
        }
    }

    fun codecName(mime: String): String = when (mime.lowercase()) {
        "audio/flac" -> "FLAC"
        "audio/mpeg" -> "MP3"
        "audio/mp4a-latm", "audio/aac" -> "AAC"
        "audio/alac" -> "ALAC"
        "audio/opus" -> "Opus"
        "audio/vorbis" -> "Vorbis"
        "audio/raw", "audio/wav", "audio/x-wav" -> "PCM"
        "audio/ac3" -> "AC-3"
        "audio/eac3" -> "E-AC-3"
        "audio/x-ape", "audio/ape" -> "APE"
        else -> mime.substringAfter('/').uppercase()
    }
}
