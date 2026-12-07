package com.oneuibook.siren.next.spotify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.IBinder
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp

/**
 * 2.0.0 item 30, stand-by mode (user's card 12-08 08:43 KST "설정으로 대기 모드 추가"): with Siren behind another app
 * Android freezes the process and a transfer from another device finds no one. Settings > 재생 > 커넥트 대기 모드 keeps
 * a foreground service (one quiet notification) while signed in, so the process stays alive, keeps its network in
 * Doze, and the in-app Connect device's page stays awake ([SpotifyWebDevice.holds]). Started only from the app on
 * screen (Android refuses a background start); not restarted by the system (the page needs the app's window first).
 */
object ConnectStandby {
    const val PREF = "connect_standby"
    private const val CH = "connect_standby"
    private const val ID = 7301

    /** Whether the service runs now (the page is kept awake meanwhile). */
    @Volatile var running = false
        internal set

    fun wanted(prefs: SharedPreferences, signedIn: Boolean) = signedIn && prefs.getBoolean(PREF, false)

    /** Starts or stops the service as the setting and the sign-in say. Call with the app on screen. */
    fun sync(c: Context, prefs: SharedPreferences, signedIn: Boolean) {
        val i = Intent(c, Service::class.java)
        if (wanted(prefs, signedIn)) runCatching { c.startForegroundService(i) }
        else if (running) runCatching { c.stopService(i) }
    }

    internal fun notification(c: Context): Notification {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(CH, c.getString(R.string.connect_standby), NotificationManager.IMPORTANCE_MIN))
        return Notification.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_stat_siren)
            .setContentTitle(c.getString(R.string.connect_standby_title))
            .setContentText(c.getString(R.string.connect_standby_text))
            .setOngoing(true)
            .setShowWhen(false)
            .apply { (c.applicationContext as? SirenApp)?.let { setContentIntent(it.openAppIntent()) } }
            .build()
    }

    class Service : android.app.Service() {
        override fun onBind(intent: Intent?): IBinder? = null

        override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
            val ok = runCatching { startForeground(ID, notification(this), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE) }.isSuccess
            if (!ok) { stopSelf(); return START_NOT_STICKY }
            running = true
            SpotifyWebDevice.wakeForBackground()
            return START_NOT_STICKY
        }

        override fun onDestroy() {
            running = false
            super.onDestroy()
        }
    }
}
