package com.oneuibook.siren.next.wear

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import com.oneuibook.siren.next.watch.WatchPlaying
import com.oneuibook.siren.next.watch.WatchWire

/**
 * Siren's own entry in the watch's Now Bar while the phone's Siren plays (docs/WATCH_PLAN.md 8): a tap opens Siren. Before
 * Wear OS 7.1 the entry the watch makes of the phone's player opens the system's controls and can't be told otherwise, so
 * this one stands beside it; from 7.1 on the system's opens Siren, and this is only there for a song the phone has no
 * player notification for (it is the remote of another device).
 *
 * The phone's word starts this service, a few times an hour at most ([WatchPlaying]); nothing of it stays running.
 */
class NowBar : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        for (e in events) if (e.dataItem.uri.path == WatchWire.PLAYING) {
            val p = if (e.type == DataEvent.TYPE_DELETED) null else e.dataItem.data?.let(WatchPlaying::of)
            FaceSong.keep(this, p)
            show(this, p)
        }
    }

    companion object {
        private const val CHANNEL = "now_playing"
        const val ID = 1

        /** Whether the watch itself opens Siren from its entry for the phone's player: Wear OS 7.1 (API 37.2). */
        private fun systems() = Build.VERSION.SDK_INT >= 36 && Build.VERSION.SDK_INT_FULL >= 37 * 100_000 + 2

        fun allowed(c: Context) = c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        /** The phone plays [p]; null: nothing any more. */
        fun show(c: Context, p: WatchPlaying?, systems: Boolean = systems()) {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (p == null || p.session && systems || !allowed(c)) { nm.cancel(ID); return }
            nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.now_playing), NotificationManager.IMPORTANCE_LOW))
            nm.notify(ID, entry(c, p))
        }

        internal fun entry(c: Context, p: WatchPlaying): Notification {
            val b = NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_siren).setContentTitle(p.title).setContentText(p.artist)
                .setContentIntent(open(c)).setOngoing(true).setOnlyAlertOnce(true).setLocalOnly(true).setShowWhen(false).setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                // (a phone gone out of reach says nothing more: the entry goes by itself)
                .setTimeoutAfter(p.life)
            OngoingActivity.Builder(c, ID, b).setStaticIcon(R.drawable.ic_siren).setTouchIntent(open(c)).setTitle(p.title)
                .setStatus(Status.Builder().addTemplate("#song#").addPart("song", Status.TextPart(p.title)).build()).build().apply(c)
            return b.build()
        }

        /** Siren, as its icon opens it. */
        internal fun open(c: Context): PendingIntent = PendingIntent.getActivity(c, 0, Intent(c, WatchActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

/** How long this stays true without another word from the phone. */
internal val WatchPlaying.life get() = if (playing) WatchPlaying.LIFE_MS else WatchPlaying.PAUSED_MS
