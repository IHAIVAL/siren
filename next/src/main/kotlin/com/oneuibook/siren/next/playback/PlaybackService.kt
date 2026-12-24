package com.oneuibook.siren.next.playback

import android.content.Intent
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp

/**
 * The media session and its notification (Media3), for the song playing here or on a remote Connect device (2.5.0
 * round C1; a local session, the volume keys the phone's own), see [SessionGate].
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        // the notification's (and the Now Bar's) small icon is Siren's mark, as in 0.20.0, not Media3's play circle
        // (b27, user "나우바 앞에 로고 뭐고")
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_siren) })
        val app = application as SirenApp
        session = MediaSession.Builder(this, app.sessionPlayer)
            .setSessionActivity(app.openAppIntent())
            // (12-25, battery: the place in the song is told when it is not where everyone's own clock has it, not every 3 s: SessionPlace)
            .setPeriodicPositionUpdateEnabled(false)
            .setCallback(object : MediaSession.Callback {
                // (2.0.0 item 20 G3: which apps connect, for the self-test; the answer is Media3's own)
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                    EventLogs.mediaKeys.add("connected " + controller.packageName)
                    return super.onConnect(session, controller)
                }
            })
            .build()
        app.sessionPlayer.sender = { session?.controllerForCurrentRequest?.packageName }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // closing the app from Recents keeps the song playing; nothing playing: go
        if (session?.player?.playWhenReady != true) stopSelf()
        (application as SirenApp).dormant.closed()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}
