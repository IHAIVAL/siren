package com.oneuibook.siren.next.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.SirenApp
import com.oneuibook.siren.next.state.TrackId
import com.oneuibook.siren.next.widget.NowPlayingWidget

/**
 * [RemoteCard] as a notification. Standard style with text buttons, not MediaStyle: only that kind can be a Live Update
 * (Android 16; One UI's Now Bar), and nothing about it says "media is playing on this phone". One UI lets other apps'
 * Live Updates into the Now Bar by its own list or the developer option "Live notifications for all apps". There is an
 * undocumented Samsung key that gets around that list; it is not used (it is not meant for apps, and One UI 9 then shows
 * the card under Gemini's name).
 */
class RemoteCardFace(private val app: SirenApp, private val coverOf: (TrackId) -> Bitmap?) : RemoteCard.Face {
    private var large: Pair<Bitmap, Bitmap>? = null

    override fun show(c: RemoteCard.Card) {
        val nm = manager(app) ?: return
        val n = build(app, c, coverOf(c.id)?.let(::small))
        last = n
        val s = RemoteCardService.live
        when {
            s != null -> nm.notify(NOTIFY_ID, n)
            // (asked for already, about to start: it takes [last])
            RemoteCardService.starting -> {}
            !RemoteCardService.start(app) ->
                // (not allowed from the background: a plain notification, which the system takes away by itself if this
                // process stands still and nobody does)
                nm.notify(NOTIFY_ID, Notification.Builder.recoverBuilder(app, n).setTimeoutAfter(leftMs(c)).build())
        }
    }

    override fun hide() {
        last = null
        RemoteCardService.live?.end()
        manager(app)?.cancel(NOTIFY_ID)
    }

    private fun small(b: Bitmap): Bitmap {
        large?.let { (from, to) -> if (from === b) return to }
        val k = LARGE_PX.toFloat() / maxOf(b.width, b.height)
        val to = if (k >= 1f) b else Bitmap.createScaledBitmap(b, maxOf(1, (b.width * k).toInt()), maxOf(1, (b.height * k).toInt()), true)
        large = b to to
        return to
    }

    companion object {
        const val CHANNEL = "remote"
        const val NOTIFY_ID = 4109
        private const val LARGE_PX = 320
        /** The card as last drawn; null: none is wanted. */
        @Volatile internal var last: Notification? = null

        private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)

        /** Siren's notifications, or this kind of them, are off on this phone. */
        fun blocked(c: Context): Boolean {
            val nm = manager(c) ?: return true
            return !nm.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
        }

        /** Whether the phone lets Siren's Live Updates through (Android 16 on); null: it has none. */
        fun promotable(c: Context): Boolean? =
            if (Build.VERSION.SDK_INT < 36) null else runCatching { manager(c)?.canPostPromotedNotifications() }.getOrNull()

        /** The phone's page for Live Updates; One UI has none and its switch is in the developer options. */
        fun openPromotion(c: Context) {
            val pages = listOf(
                Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName),
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
            for (i in pages) if (runCatching { c.startActivity(i) }.isSuccess) return
        }

        private fun leftMs(c: RemoteCard.Card): Long =
            if (!c.playing || c.endsAt <= 0) RemoteCard.PAUSED_MS else (c.endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0) + RemoteCard.STALE_MS

        internal fun build(c: SirenApp, card: RemoteCard.Card, cover: Bitmap?): Notification {
            // (no sound of its own, but not a "silent" one: those are put away on the lock screen and at the shade's foot)
            manager(c)?.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.remote_card_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null); enableVibration(false); setShowBadge(false)
            })
            fun button(icon: Int, text: Int, what: String, code: Int) =
                Notification.Action.Builder(Icon.createWithResource(c, icon), c.getString(text), NowPlayingWidget.action(c, what, code)).build()
            val b = Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_siren)
                .setContentTitle(card.title.ifBlank { c.getString(R.string.app_name) })
                .setContentText(card.artist)
                .setSubText(if (card.device.isEmpty()) c.getString(R.string.remote_card_channel) else if (card.playing) c.getString(R.string.remote_card_playing_on, card.device) else card.device)
                .setContentIntent(c.openAppIntent())
                .setDeleteIntent(PendingIntent.getService(c, 0, Intent(c, RemoteCardService::class.java).setAction(RemoteCardService.GONE), PendingIntent.FLAG_IMMUTABLE))
                .setOngoing(true).setOnlyAlertOnce(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                // (the watch has Siren's own app for this)
                .setLocalOnly(true)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .addAction(button(android.R.drawable.ic_media_previous, R.string.widget_previous, NowPlayingWidget.ACTION_PREVIOUS, 3))
                .addAction(if (card.playing) button(android.R.drawable.ic_media_pause, R.string.widget_pause, NowPlayingWidget.ACTION_TOGGLE, 1)
                    else button(android.R.drawable.ic_media_play, R.string.widget_play, NowPlayingWidget.ACTION_TOGGLE, 1))
                .addAction(button(android.R.drawable.ic_media_next, R.string.widget_next, NowPlayingWidget.ACTION_NEXT, 2))
            if (cover != null) b.setLargeIcon(cover)
            // the place in the song counts up by itself (the system's own clock: no updates sent for it)
            if (card.playing) b.setShowWhen(true).setUsesChronometer(true).setWhen(System.currentTimeMillis() - (SystemClock.elapsedRealtime() - card.startedAt))
            else b.setShowWhen(false)
            if (Build.VERSION.SDK_INT >= 36) b.extras.putBoolean(PROMOTE, true)
            return b.build()
        }

        /** Notification.EXTRA_REQUEST_PROMOTED_ONGOING (Android 16 QPR). */
        internal const val PROMOTE = "android.requestPromotedOngoing"
    }
}

/**
 * Keeps the app running while [RemoteCard]'s card is up: without it the system freezes the app off screen, the other
 * Siren is not heard any more and the card stands still. No wake lock: with the phone asleep it sleeps too.
 */
class RemoteCardService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        if (i?.action == GONE) {
            (application as? SirenApp)?.remoteCard?.dismiss()
            if (live == null) stopSelf()
            return START_NOT_STICKY
        }
        starting = false
        live = this
        val n = RemoteCardFace.last
        // (a start asked for must come to the foreground, also when the card is gone again meanwhile)
        val up = runCatching {
            startForeground(RemoteCardFace.NOTIFY_ID, n ?: Notification.Builder(this, RemoteCardFace.CHANNEL).setSmallIcon(R.drawable.ic_stat_siren).build(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        }.isSuccess
        if (n == null || !up) end()
        return START_NOT_STICKY
    }

    fun end() {
        live = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (live === this) live = null
        super.onDestroy()
    }

    companion object {
        const val GONE = "com.oneuibook.siren.next.playback.REMOTE_CARD_GONE"
        internal var live: RemoteCardService? = null
        internal var starting = false

        /** False when the system does not let it start now. */
        fun start(c: Context): Boolean {
            starting = runCatching { c.startForegroundService(Intent(c, RemoteCardService::class.java)) != null }.getOrDefault(false)
            return starting
        }
    }
}
