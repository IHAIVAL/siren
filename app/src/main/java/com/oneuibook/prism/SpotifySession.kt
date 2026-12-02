package com.oneuibook.prism

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService

/**
 * The Spotify app's own playback notification (its media session) as the player's state and remote control, so the
 * developer API is kept for what only it can do (user 2026-12-02: "커넥트는 웹 api로만 되는거지? 그러면 api 호출은
 * 중요한거에만 써야겠네", chose "전부 진행").
 *
 * Before, a song playing on another device was asked for every 15–22 s (`GET /me/player`, about 200 requests an hour
 * with the app open) and four more times after each ⏭. With notification access granted, the Spotify app's session says
 * when the song changes and when it plays or pauses, and takes ⏯ ⏭ ⏮ and seeking; `/me/player` is asked once per song
 * (for its id, device and context) and otherwise every few minutes. Without the access, or when the Spotify app has no
 * session (it is not running on this phone), everything works as before.
 *
 * Only Spotify's media session is read; notifications themselves are not read or kept.
 */
object SpotifySession {
    private const val SPOTIFY = "com.spotify.music"

    @Volatile private var controller: MediaController? = null
    private var manager: MediaSessionManager? = null
    private var attached = false

    /** Title and artist the session last named (to tell a new song from the one shown). */
    @JvmStatic @Volatile var title: String? = null
        private set
    @JvmStatic @Volatile var artist: String? = null
        private set

    @JvmStatic fun component(c: Context): ComponentName = ComponentName(c, Listener::class.java)

    /** Notification access is granted to Siren. */
    @JvmStatic fun allowed(c: Context): Boolean = try {
        (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationListenerAccessGranted(component(c))
    } catch (_: Throwable) { false }

    /** The system's page where Siren's notification access is switched on. */
    @JvmStatic fun settingsIntent(c: Context): Intent =
        Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS")
            .putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", component(c).flattenToString())

    /** Starts watching the Spotify app's session (again), if the access is there. Main thread. */
    @JvmStatic fun attach(c: Context) {
        val app = c.applicationContext
        if (!allowed(app)) { detach(); return }
        val m = manager ?: (app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager).also { manager = it }
        try {
            if (!attached) {
                m.addOnActiveSessionsChangedListener(sessionsChanged, component(app), Spotify.MAIN)
                attached = true
            }
            pick(m.getActiveSessions(component(app)))
        } catch (_: SecurityException) {
            detach()
        }
    }

    private fun detach() {
        try { manager?.removeOnActiveSessionsChangedListener(sessionsChanged) } catch (_: Throwable) {}
        attached = false
        controller?.unregisterCallback(callback)
        controller = null
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list) }

    private fun pick(list: List<MediaController>?) {
        val c = list?.firstOrNull { it.packageName == SPOTIFY }
        if (c?.sessionToken == controller?.sessionToken) return
        controller?.unregisterCallback(callback)
        controller = c
        if (c != null) {
            c.registerCallback(callback, Spotify.MAIN)
            read(c.metadata)
            Player.sessionChanged(true)
        } else {
            title = null; artist = null
        }
    }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val was = title to artist
            read(metadata)
            if (was != (title to artist)) Player.sessionChanged(true)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            Player.sessionChanged(false)
        }

        override fun onSessionDestroyed() {
            controller?.unregisterCallback(this)
            controller = null
            title = null; artist = null
        }
    }

    private fun read(m: MediaMetadata?) {
        title = m?.getString(MediaMetadata.METADATA_KEY_TITLE)
        artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST)
    }

    /** The Spotify app has a session that is playing or paused on something (here or on another device). */
    @JvmStatic fun live(): Boolean {
        val s = controller?.playbackState?.state ?: return false
        return title != null && (s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_PAUSED ||
            s == PlaybackState.STATE_BUFFERING || s == PlaybackState.STATE_FAST_FORWARDING || s == PlaybackState.STATE_REWINDING ||
            s == PlaybackState.STATE_SKIPPING_TO_NEXT || s == PlaybackState.STATE_SKIPPING_TO_PREVIOUS)
    }

    /** The session names [name] (the song the player shows): its play state and position can be taken as the song's. */
    @JvmStatic fun names(name: String?): Boolean = live() && name != null && same(name, title)

    private fun same(a: String, b: String?): Boolean =
        b != null && a.trim().equals(b.trim(), ignoreCase = true)

    @JvmStatic fun playing(): Boolean = controller?.playbackState?.state == PlaybackState.STATE_PLAYING

    /** The session's position now (ms), or -1. */
    @JvmStatic fun position(): Long {
        val s = controller?.playbackState ?: return -1
        if (s.position < 0) return -1
        if (s.state != PlaybackState.STATE_PLAYING) return s.position
        val since = SystemClock.elapsedRealtime() - s.lastPositionUpdateTime
        return s.position + (since * s.playbackSpeed).toLong()
    }

    /** ⏯ ⏭ ⏮ and seeking through the Spotify app (no request to the developer API); false when there is no session. */
    @JvmStatic fun play(): Boolean = tc()?.let { it.play(); true } ?: false
    @JvmStatic fun pause(): Boolean = tc()?.let { it.pause(); true } ?: false
    @JvmStatic fun next(): Boolean = tc()?.let { it.skipToNext(); true } ?: false
    @JvmStatic fun previous(): Boolean = tc()?.let { it.skipToPrevious(); true } ?: false
    @JvmStatic fun seek(ms: Long): Boolean = tc()?.let { it.seekTo(ms); true } ?: false

    private fun tc(): MediaController.TransportControls? = if (live()) controller?.transportControls else null

    /** For the self test. */
    @JvmStatic fun describe(c: Context): String {
        val s = controller?.playbackState
        return "notification access " + allowed(c) + ", Spotify session " + (controller != null) +
            ", state " + (s?.state ?: "-") + ", names a song " + (title != null)
    }

    /**
     * Needed only for the system to hand Siren the media sessions (MediaSessionManager.getActiveSessions); the
     * notifications themselves are ignored.
     */
    class Listener : NotificationListenerService() {
        override fun onListenerConnected() {
            Spotify.MAIN.post { attach(this) }
        }
    }
}
