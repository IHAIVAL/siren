package io.github.ihaival.siren.soloistprobe

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.PowerManager

/** Keeps the app going while Soloist is on, with the screen off too. */
class DeviceService : Service() {
    private lateinit var probe: Probe
    private lateinit var awake: PowerManager.WakeLock
    private val watch = { if (probe.device == null && probe.busy != Step.DEVICE) stopSelf() else show() }
    private var shown = ""

    override fun onBind(i: Intent?) = null

    override fun onCreate() {
        probe = Probe.of(this)
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "soloistprobe:device")
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "켜 둔 기기", NotificationManager.IMPORTANCE_LOW))
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == STOP) {
            probe.device?.stop() ?: stopSelf()
            return START_NOT_STICKY
        }
        startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        if (!awake.isHeld) awake.acquire(6 * 3600_000L)
        probe.deviceStarts()
        probe.watch(watch)
        watch()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        probe.unwatch(watch)
        probe.device?.stop()
        if (awake.isHeld) awake.release()
    }

    private fun show() {
        val now = probe.device?.stage ?: return
        if (now == shown) return
        shown = now
        getSystemService(NotificationManager::class.java).notify(1, notification())
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, DeviceService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.icon_small).setContentTitle("${Device.NAME} (Soloist 시험)")
            .setContentText(probe.device?.stage ?: "켜는 중").setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(Notification.Action.Builder(null, "끄기", stop).build()).build()
    }

    companion object {
        private const val CHANNEL = "device"
        private const val STOP = "stop"
        fun start(c: Context) { c.startForegroundService(Intent(c, DeviceService::class.java)) }
    }
}
