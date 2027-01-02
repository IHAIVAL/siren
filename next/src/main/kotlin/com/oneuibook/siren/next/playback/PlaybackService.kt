package com.oneuibook.siren.next.playback

import android.content.Intent
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.car.CarLibrary

/**
 * The media session and its notification (Media3), for the song playing here or on the device this phone is the remote
 * of ([SessionGate]; what the session shows is [StorePlayer]'s, also while others keep this service alive after its time).
 * Android Auto looks through the library and starts songs by it too ([CarLibrary]).
 */
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null

    override fun onCreate() {
        super.onCreate()
        // the notification's (and the Now Bar's) small icon is Siren's mark, as in 0.20.0, not Media3's play circle
        // (b27, user "나우바 앞에 로고 뭐고")
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_stat_siren) })
        // (another device first heard of with the app off screen: Android lets no card begin then; it comes with the next
        // change once the app is on screen)
        setListener(object : Listener {
            override fun onForegroundServiceStartNotAllowedException() { 
                EventLogs.mediaKeys.add("session card not allowed off screen")
                BudsSigns.refused()
            }
        })
        val app = application as SirenApp
        session = MediaLibrarySession.Builder(this, app.sessionPlayer, CarLibrary(app.car) { app.store.value.let { it.track != null && it.output.remote } })
            .setSessionActivity(app.openAppIntent())
            // (12-25, battery: the place in the song is told when it is not where everyone's own clock has it, not every 3 s: SessionPlace)
            .setPeriodicPositionUpdateEnabled(false)
            // (a list that could not be read is an empty one here, never the player's error)
            .setLibraryErrorReplicationMode(MediaLibrarySession.LIBRARY_ERROR_REPLICATION_MODE_NONE)
            .build().also(app.car::opened)
        BudsSigns.opened()
        app.sessionPlayer.sender = { session?.controllerForCurrentRequest?.packageName }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        BudsSigns.foreground(startInForegroundRequired)
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // closing the app from Recents keeps the song playing; nothing playing: go
        if (session?.player?.playWhenReady != true) stopSelf()
        (application as SirenApp).dormant.closed()
    }

    override fun onDestroy() {
        (application as SirenApp).car.closed()
        session?.release()
        session = null
        BudsSigns.closed()
        super.onDestroy()
    }
}
