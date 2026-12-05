package com.oneuibook.siren.next.playback

import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.oneuibook.siren.next.SirenApp

/**
 * The media session and its notification (Media3), for sound this phone makes. While a remote Connect device plays
 * there is no session (the old rule: volume keys then stay the phone's own), see [SessionGate].
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as SirenApp
        session = MediaSession.Builder(this, app.sessionPlayer)
            .setSessionActivity(app.openAppIntent())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // closing the app from Recents keeps the song playing; nothing playing: go
        if (session?.player?.playWhenReady != true) stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}
