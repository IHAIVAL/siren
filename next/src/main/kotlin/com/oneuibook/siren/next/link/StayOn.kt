package com.oneuibook.siren.next.link

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp

/**
 * "쓰지 않을 때도 연결" ([Link.PREF_STAYS], off until the user switches it on): Android freezes an app that is neither on screen nor
 * playing and closes its connections, so the user's other devices can't have the song files on this phone. With this service
 * in the foreground it does not, and in return a notification stays. It does nothing itself: the talk is the link's.
 *
 * It starts only while the app is on screen (Android lets none start later), so after a restart of the phone Siren has to be
 * opened once. It holds the phone awake at no time; what comes over the Wi-Fi wakes it.
 */
class StayOn : Service() {
    private val app get() = application as SirenApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_OFF) { app.link.setStays(false); return START_NOT_STICKY }
        // (begun again by the system after it ended the app: as the user left it, if Android lets it)
        val began = runCatching { startForeground(NOTIFY_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) }
        began.exceptionOrNull()?.let { com.oneuibook.siren.next.playback.EventLogs.link.add("stay on refused: " + it.javaClass.simpleName) }
        up = began.isSuccess
        if (!up) { stopSelf(); return START_NOT_STICKY }
        app.dormant.wake("stays on")
        app.link.staysOn()
        return START_STICKY
    }

    override fun onDestroy() {
        up = false
        app.dormant.look()
        super.onDestroy()
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.link_stays), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        val off = PendingIntent.getService(this, 0, Intent(this, StayOn::class.java).setAction(ACTION_OFF), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_siren)
            .setContentTitle(getString(R.string.link_stays_on))
            .setContentText(getString(R.string.link_stays_on_note))
            .setContentIntent(app.openAppIntent())
            .addAction(Notification.Action.Builder(null, getString(R.string.link_stays_off), off).build())
            .setOngoing(true)
            .build()
    }

    companion object {
        internal const val CHANNEL = "stay_on"
        internal const val NOTIFY_ID = 4109
        internal const val ACTION_OFF = "com.oneuibook.siren.next.link.STAY_OFF"

        /** It is in the foreground: Android does not freeze the app. */
        @Volatile var up = false
            private set

        /** Main thread. */
        fun look(app: SirenApp, want: Boolean) {
            val i = Intent(app, StayOn::class.java)
            if (!want) { if (up) app.stopService(i) }
            // (not by startForegroundService: where Android refuses the foreground, that ends the app)
            else if (!up && app.onScreen) runCatching { app.startService(i) }
        }
    }
}
