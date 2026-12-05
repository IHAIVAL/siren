package com.oneuibook.siren.next.spotify

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService

/** The Spotify app's own media session as the controller sees it (the real one on a phone, a fake in tests). */
interface AppSession {
    /** The session plays or holds a song (here or on another device). */
    val live: Boolean
    val title: String?
    val playing: Boolean
    /** Its position now (ms), or -1. */
    fun position(): Long
    fun play(): Boolean
    fun pause(): Boolean
    fun next(): Boolean
    fun previous(): Boolean
    fun seek(ms: Long): Boolean

    /** The session names [title] (the song the player shows): its play state and position are that song's. */
    fun names(title: String?): Boolean = live && title != null && this.title?.trim()?.equals(title.trim(), ignoreCase = true) == true

    companion object {
        val NONE = object : AppSession {
            override val live = false
            override val title: String? = null
            override val playing = false
            override fun position() = -1L
            override fun play() = false
            override fun pause() = false
            override fun next() = false
            override fun previous() = false
            override fun seek(ms: Long) = false
        }
    }
}

/**
 * The Spotify app's playback notification session as state and remote (old SpotifySession, user 12-02 "api 호출은
 * 중요한거에만"): with notification access, a song on another device is followed by the session (song changes, play /
 * pause, position) and ⏯ ⏭ ⏮ and seeking go through it, so `/me/player` is asked once per song instead of every few
 * seconds. Without the access, or with no Spotify session on this phone, everything goes through the Web API as before.
 * Only Spotify's media session is read; notifications themselves are not read or kept.
 */
object SpotifyAppSession : AppSession {
    private const val SPOTIFY = "com.spotify.music"
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var controller: MediaController? = null
    private var manager: MediaSessionManager? = null
    private var attached = false

    /** Called on the main thread: [songChanged] when the session names another song (or a session came / went). */
    var onChange: (songChanged: Boolean) -> Unit = {}

    @Volatile override var title: String? = null
        private set

    fun component(c: Context) = ComponentName(c, Listener::class.java)

    fun allowed(c: Context): Boolean = runCatching {
        (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationListenerAccessGranted(component(c))
    }.getOrDefault(false)

    /** The system's page where this app's notification access is switched on. */
    fun settingsIntent(c: Context): Intent = Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS")
        .putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", component(c).flattenToString())

    /** Starts (again) watching the Spotify app's session, if the access is there. Main thread. */
    fun attach(c: Context) {
        val app = c.applicationContext
        if (!allowed(app)) { detach(); return }
        val m = manager ?: (app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager).also { manager = it }
        try {
            if (!attached) { m.addOnActiveSessionsChangedListener(sessionsChanged, component(app), main); attached = true }
            pick(m.getActiveSessions(component(app)))
        } catch (_: SecurityException) {
            detach()
        }
    }

    private fun detach() {
        runCatching { manager?.removeOnActiveSessionsChangedListener(sessionsChanged) }
        attached = false
        controller?.unregisterCallback(callback)
        controller = null
        title = null
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }

    private fun pick(list: List<MediaController>?) {
        val c = list?.firstOrNull { it.packageName == SPOTIFY }
        if (c?.sessionToken == controller?.sessionToken) return
        controller?.unregisterCallback(callback)
        controller = c
        title = c?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
        c?.registerCallback(callback, main)
        onChange(true)
    }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val was = title
            title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            onChange(was != title)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) = onChange(false)

        override fun onSessionDestroyed() {
            controller?.unregisterCallback(this)
            controller = null
            title = null
            onChange(true)
        }
    }

    override val live: Boolean get() {
        val s = controller?.playbackState?.state ?: return false
        return title != null && s in LIVE
    }

    private val LIVE = setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING, PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS)

    override val playing: Boolean get() = controller?.playbackState?.state == PlaybackState.STATE_PLAYING

    override fun position(): Long {
        val s = controller?.playbackState ?: return -1
        if (s.position < 0) return -1
        if (s.state != PlaybackState.STATE_PLAYING) return s.position
        return s.position + ((SystemClock.elapsedRealtime() - s.lastPositionUpdateTime) * s.playbackSpeed).toLong()
    }

    private fun tc(): MediaController.TransportControls? = if (live) controller?.transportControls else null
    override fun play() = tc()?.let { it.play(); true } ?: false
    override fun pause() = tc()?.let { it.pause(); true } ?: false
    override fun next() = tc()?.let { it.skipToNext(); true } ?: false
    override fun previous() = tc()?.let { it.skipToPrevious(); true } ?: false
    override fun seek(ms: Long) = tc()?.let { it.seekTo(ms); true } ?: false

    /** Needed only for the system to hand this app the media sessions; notifications are ignored. */
    class Listener : NotificationListenerService() {
        override fun onListenerConnected() { main.post { attach(this) } }
    }
}
